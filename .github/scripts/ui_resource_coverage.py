"""Check shared resource selection in the full JVM or Android device JaCoCo report."""

import argparse
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

from coverage_gate import ROOTS, digest, integer, inventory, mapped_lines, metrics


REPORTS = {
    "jvm": "shared/build/reports/client-contracts/jvm/report.xml",
    "android": "build/reports/android-device/report.xml",
}
RESOURCES = "ir/hfathi/setwise/resources/"
CONSUMERS = {"ir/hfathi/setwise/video/" + name for name in (
    "VideoLabApp.kt", "VideoPlayerLabels.kt", "VideoPlayerScreen.kt",
)}
# JaCoCo omits the branch counter for this straight-line typography mapping.
TYPOGRAPHY_SHA256 = "97d1c6769a30f64e95fff05b2ecbac94435cd13a9e20917d5a8425d63510dfd1"


def selection(repo, target):
    shared = inventory(repo, [root for root in ROOTS[target] if root.startswith("shared/")])
    sources = {key: repo / path for key, path in shared.items()
               if key.startswith(RESOURCES) or key in CONSUMERS}
    decoder = "UiFont.android.kt" if target == "android" else "UiFont.skia.kt"
    required = CONSUMERS | {RESOURCES + name for name in (
        "AppLanguage.kt", "BundledCatalog.kt", "UiCatalog.kt", "UiFont.kt", "UiText.kt", "UiTypography.kt", decoder,
    )}
    missing = required - sources.keys()
    if missing:
        raise ValueError("Missing resource sources: " + ", ".join(sorted(missing)))
    return sources


def check_classes(classes, values):
    # Inlined Kotlin can map multiple classes to one line. Branch outcomes stay additive.
    covered = {"LINE": 0, "BRANCH": 0}
    for node in classes:
        for unit in covered:
            counters = node.findall(f"counter[@type='{unit}']")
            if len(counters) > 1:
                raise ValueError(f"Duplicate class {unit} counter")
            if not counters:
                continue
            if integer(counters[0].get("missed")):
                raise ValueError(f"Missed class {unit} coverage in {node.attrib['name']}")
            covered[unit] += integer(counters[0].get("covered"))
    if covered["LINE"] < values["LINE"]["covered"] or covered["BRANCH"] != values["BRANCH"]["covered"]:
        raise ValueError("Class counters do not reconcile with source counters")


def verify(repo, target):
    sources = selection(repo, target)
    xml = repo / REPORTS[target]
    report = ET.parse(xml).getroot()
    sessions = [s.attrib["id"] for s in report.findall("sessioninfo")]
    if target == "jvm":
        expected = report.get("name") == "shared" and sessions == ["shared-client-contracts"]
    else:
        expected = report.get("name") == "SetWise" and len(set(sessions)) == len(sessions) >= 2
    if report.tag != "report" or not expected or not all(sessions):
        raise ValueError(f"Wrong or incomplete {target} coverage sessions")
    report_time = xml.stat().st_mtime_ns
    if any(path.stat().st_mtime_ns > report_time for path in sources.values()):
        raise ValueError("A resource source is newer than the coverage report")

    rows = {}
    for package in report.findall("package"):
        prefix = package.attrib["name"] + "/"
        mapped = {}
        for node in package.findall("class"):
            mapped.setdefault(node.get("sourcefilename"), []).append(node)
        for source in package.findall("sourcefile"):
            name = source.attrib["name"]
            key = prefix + name
            if key not in sources and not key.startswith(RESOURCES):
                continue
            if key in rows or key not in sources or name not in mapped:
                raise ValueError("Duplicate or unmapped resource source: " + key)
            rows[key] = source, mapped[name]
    missing = sources.keys() - rows.keys()
    if missing:
        raise ValueError("Absent from JaCoCo report: " + ", ".join(sorted(missing)))

    totals = {"LINE": 0, "BRANCH": 0}
    for key, path in sources.items():
        reviewed = key == RESOURCES + "UiTypography.kt" and digest(path) == TYPOGRAPHY_SHA256
        source, classes = rows[key]
        try:
            values = metrics(source, branch_free=reviewed)
            lines = mapped_lines(source, values)
            if not lines or max(lines) > len(path.read_text().splitlines()):
                raise ValueError("Empty or out-of-range source mapping")
            if not reviewed and not sum(values["BRANCH"].values()):
                raise ValueError("Unreviewed zero branch count")
            missed = [nr for nr, hits in lines.items() if not hits["ci"] or hits["mb"]]
            if missed:
                raise ValueError(f"Missed lines or branches at {missed}")
            check_classes(classes, values)
        except ValueError as error:
            raise ValueError(f"{key}: {error}") from error
        for unit in totals:
            totals[unit] += values[unit]["covered"]
    return totals


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=REPORTS)
    target = parser.parse_args().target
    try:
        totals = verify(Path(__file__).resolve().parents[2], target)
    except (OSError, ValueError, KeyError, ET.ParseError) as error:
        sys.exit(f"{target} shared UI resource coverage check failed: {error}")
    print(f"{target} shared UI resources and consumers: {totals['LINE']} lines, "
          f"{totals['BRANCH']} branch outcomes, zero misses (full product gate separate)")
