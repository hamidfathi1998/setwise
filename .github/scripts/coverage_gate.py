"""Fail closed on missing coverage provenance, source inventory or integer metrics."""

import argparse
import hashlib
import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET


# The Skia decoder is added as a source directory to both JVM and Web source sets.
SKIA = ["shared/src/commonMain/kotlin", "shared/src/skiaMain/kotlin"]
WEB = [*SKIA, "shared/src/webMain/kotlin", "webApp/src/webMain"]
ROOTS = {
    "jvm": [*SKIA, "shared/src/jvmMain/kotlin", "desktopApp/src/main/kotlin"],
    "android": ["shared/src/commonMain/kotlin", "shared/src/androidMain/kotlin", "androidApp/src/main/kotlin"],
    "js": [*WEB, "shared/src/jsMain/kotlin", "webApp/src/jsMain"],
    "wasm": [*WEB, "shared/src/wasmJsMain/kotlin", "webApp/src/wasmJsMain"],
}


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def inventory(repo, roots):
    """Include every handwritten release source, whether it was loaded or executed."""
    sources = {}
    for root in roots:
        for path in sorted((repo / root).rglob("*")):
            if not path.is_file() or path.suffix not in {".kt", ".java", ".js", ".ts"}:
                continue
            name = path.relative_to(repo).as_posix()
            package = re.search(r"^package\s+([\w.]+)", path.read_text(), re.M)
            key = (package.group(1).replace(".", "/") + "/" if package else "") + path.name
            if key in sources:
                raise ValueError("Ambiguous source mapping: " + key)
            sources[key] = name
    if not sources:
        raise ValueError("Empty release source inventory")
    return sources


def integer(value):
    if value is None or not re.fullmatch(r"0|[1-9][0-9]*", value):
        raise ValueError("Missing or invalid integer coverage counter")
    return int(value)


def metrics(node, *, branch_free=False):
    result = {}
    for unit in ["LINE", "BRANCH"]:
        counters = [c for c in node.findall("counter") if c.get("type") == unit]
        if unit == "BRANCH" and branch_free and not counters:
            result[unit] = {"covered": 0, "missed": 0}
            continue
        if len(counters) != 1:
            raise ValueError("Missing or duplicate " + unit + " metric")
        counter = counters[0]
        result[unit] = {key: integer(counter.get(key)) for key in ["covered", "missed"]}
    return result


def mapped_lines(source, values):
    """Reconcile per-line JaCoCo hits with the two source counters."""
    lines = {}
    for item in source.findall("line"):
        number = integer(item.get("nr"))
        hits = {key: integer(item.get(key)) for key in ("ci", "mi", "cb", "mb")}
        if not number or number in lines or not (hits["ci"] or hits["mi"]):
            raise ValueError("Duplicate or invalid executable line")
        lines[number] = hits
    branches = {key: sum(row[hit] for row in lines.values()) for key, hit in [("covered", "cb"), ("missed", "mb")]}
    if branches != values["BRANCH"]:
        raise ValueError("Source-line branch mapping does not reconcile with report counters")
    covered = sum(row["ci"] > 0 for row in lines.values())
    if {"covered": covered, "missed": len(lines) - covered} != values["LINE"]:
        raise ValueError("Source-line hits do not reconcile with line counters")
    return lines


def evaluate(repo, target, scope, measurement_path):
    result = {"target": target, "scope": scope, "status": "BLOCKED", "blockers": [], "sources": []}
    try:
        measurement = json.loads(measurement_path.read_text())
        if measurement["target"] != target:
            raise ValueError("Measurement target does not match the required runner")
        if measurement.get("status") == "unsupported":
            raise ValueError(measurement["reason"])
        if measurement["tool"] != "jacoco" or target not in {"jvm", "android"}:
            raise ValueError("No validated original-source line/branch report reader for this target/tool")
        if measurement["runnerExitCode"] != 0:
            raise ValueError("Measurement runner did not pass")
        report = Path(measurement["report"])
        if digest(report) != measurement["reportSha256"]:
            raise ValueError("Report hash differs from the measured report")
        root = ET.parse(report).getroot()
        if root.tag != "report":
            raise ValueError("Expected an actual JaCoCo report")
        rows = {}
        for package in root.findall("package"):
            for source in package.findall("sourcefile"):
                key = package.get("name", "") + "/" + source.get("name", "")
                if key in rows:
                    raise ValueError("Duplicate report source: " + key)
                rows[key] = source
        contract = None
        if scope in {"fixture", "render"}:
            contract = json.loads((repo / (".github/probes/coverage/" + scope + "-contract.json")).read_text())
            selected = {contract["reportKey"]: contract["source"]}
        else:
            selected = inventory(repo, ROOTS[target])
            result["unmappedReportSources"] = sorted(set(rows) - set(selected))
        missing = sorted(set(selected) - set(rows))
        if missing:
            raise ValueError("Sources absent from report: " + ", ".join(missing))
        if scope == "product" and result["unmappedReportSources"]:
            raise ValueError("Report sources need an explicit mapping/fixture/generated ledger: " +
                             ", ".join(result["unmappedReportSources"]))
        total = {unit: {"covered": 0, "missed": 0} for unit in ["LINE", "BRANCH"]}
        for key, name in selected.items():
            if digest(repo / name) != measurement["inputSha256"].get(name):
                raise ValueError("Source hash differs from measured input: " + name)
            values = metrics(rows[key])
            if contract:
                if sorted(mapped_lines(rows[key], values)) != contract["executableLines"]:
                    raise ValueError("Original-source executable lines do not match the independent fixture contract")
                if sum(values["BRANCH"].values()) != contract["branchOutcomes"]:
                    raise ValueError("Branch outcomes do not match the independent fixture contract")
            result["sources"].append({"path": name, **values})
            for unit in total:
                for key in total[unit]:
                    total[unit][key] += values[unit][key]
        if sum(total["LINE"].values()) == 0 or sum(total["BRANCH"].values()) == 0:
            raise ValueError("Empty executable line/branch denominator")
        result["metrics"] = total
        result["status"] = "PASS" if all(total[unit]["missed"] == 0 for unit in total) else "FAIL"
        if contract:
            result["note"] = "Tooling fixture gate only; the complete product gate is separate"
    except (OSError, ValueError, KeyError, TypeError, ET.ParseError) as error:
        result["blockers"].append(str(error))
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--target", choices=ROOTS, required=True)
    parser.add_argument("--scope", choices=["fixture", "render", "product"], required=True)
    parser.add_argument("--measurement", type=Path, required=True)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    result = evaluate(args.repo.resolve(), args.target, args.scope, args.measurement)
    text = json.dumps(result, ensure_ascii=False, indent=2) + "\n"
    if args.output:
        args.output.write_text(text)
    print(text, end="")
    return 0 if result["status"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
