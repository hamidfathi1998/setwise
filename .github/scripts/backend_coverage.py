"""Check the backend JVM inventory and publish only measured coverage data."""

import json
import os
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parent))
from coverage_gate import digest, integer, inventory, mapped_lines, metrics
from test_summary import collect


# JaCoCo omits the BRANCH counter for these reviewed, decision-free sources.
# A source edit requires another review if it still has no measured branches.
BRANCH_FREE = {
    "backend/src/main/java/ir/hfathi/setwise/backend/BackendEntrypoint.java":
        "3e2dc218a69093508251429c04ae0a271aaaa95457591807ced7c303eac63ec7",
    "backend/src/main/kotlin/ir/hfathi/setwise/backend/Main.kt":
        "dc13797c64b05807cbfa6c8943ba8a4b2d449d7b3dee24895ea99e990e96cb79",
    "backend/contract/src/main/kotlin/ir/hfathi/setwise/contract/ApiError.kt":
        "18e4af936355fa8585ee7993b1c657f16c3408975e56377fef265b799e21c80b",
}


def check_inputs(repo, inputs):
    for name, expected in inputs.items():
        if Path(name).is_absolute() or ".." in Path(name).parts or digest(repo / name) != expected:
            raise ValueError("Coverage input changed since test startup")
    backend = repo / "backend"
    sources = inventory(repo, backend.glob("**/src/main"))
    classes = {}
    for root in backend.glob("**/build/classes/*/main"):
        for path in root.rglob("*.class"):
            name = path.relative_to(root).with_suffix("").as_posix()
            if name in classes or not re.fullmatch(r"[\w$/-]+", name):
                raise ValueError("Duplicate or invalid compiled class")
            classes[name] = path.relative_to(repo).as_posix()
    if not classes or not set(classes.values()).union(sources.values()) <= inputs.keys():
        raise ValueError("Unmeasured production source or class")
    return sources, classes


def reconcile(repo, report, sources, classes, inputs):
    rows = {}
    mapped = {key: [] for key in sources}
    seen = set()
    for package in report.findall("package"):
        prefix = package.attrib["name"] + "/"
        for node in package.findall("class"):
            name = node.attrib["name"]
            key = prefix + node.attrib["sourcefilename"]
            if name in seen or name not in classes or key not in sources or name.rpartition("/")[0] != prefix[:-1]:
                raise ValueError("Duplicate or unmapped JaCoCo class")
            seen.add(name)
            mapped[key].append(name)
        for node in package.findall("sourcefile"):
            key = prefix + node.attrib["name"]
            if key in rows or key not in sources:
                raise ValueError("Duplicate or unmapped JaCoCo source")
            rows[key] = node
    if seen != classes.keys() or rows.keys() != sources.keys() or not all(mapped.values()):
        raise ValueError("Incomplete JaCoCo source or class inventory")

    totals = metrics(report)
    files = []
    for key, path in sorted(sources.items()):
        reviewed = BRANCH_FREE.get(path) == inputs[path]
        values = metrics(rows[key], branch_free=reviewed)
        lines = mapped_lines(rows[key], values)
        if not lines or max(lines) > len((repo / path).read_text().splitlines()):
            raise ValueError(f"Empty or unmapped executable lines in {path}")
        if not sum(values["BRANCH"].values()) and not reviewed:
            raise ValueError(f"Unreviewed zero branch count in {path}")
        files.append({"path": path, "sha256": inputs[path], "classes": sorted(mapped[key]),
                      **values, "lines": lines})
    for unit, counts in totals.items():
        if not sum(counts.values()):
            raise ValueError(f"Empty {unit} denominator")
        if {kind: sum(row[unit][kind] for row in files) for kind in counts} != counts:
            raise ValueError(f"JaCoCo project {unit} total does not match the complete source inventory")
    return totals, files


def verify(repo):
    build = repo / "backend/build"
    snapshot = build / "jacoco/inputs.json"
    data = json.loads(snapshot.read_text())
    inputs = data["inputs"]
    sources, classes = check_inputs(repo, inputs)
    tests, problems = collect([build / "test-results/test"])
    if problems:
        raise ValueError("Missing, invalid, skipped or unsuccessful backend tests")

    xml = build / "reports/jacoco/test/jacocoTestReport.xml"
    report = ET.parse(xml).getroot()
    sessions = report.findall("sessioninfo")
    if report.tag != "report" or report.get("name") != "backend":
        raise ValueError("Expected the backend JaCoCo report")
    if {session.get("id") for session in sessions} != {"backend-jvm", "backend-child"}:
        raise ValueError("Expected JaCoCo data from backend tests and forked JVMs")
    for session in sessions:
        if not data["started"] <= integer(session.get("start")) <= integer(session.get("dump")):
            raise ValueError("Stale or unrelated JaCoCo session")
    totals, files = reconcile(repo, report, sources, classes, inputs)
    # Never copy raw XML, session details, rendered sources, test output or environment values.
    return {"target": "backend-jvm", "tool": "JaCoCo", "tests": tests[0][1].tests,
            "status": "FAIL" if any(c["missed"] for c in totals.values()) else "PASS",
            "reportSha256": digest(xml), "inputsSha256": digest(snapshot),
            "metrics": totals, "sources": files, "exclusions": []}


def main(repo):
    output = repo / "backend/build/reports/backend-coverage/coverage.json"
    output.unlink(missing_ok=True)
    try:
        result = verify(repo)
    except (OSError, ValueError, KeyError, TypeError, ET.ParseError) as error:
        print(f"Backend coverage BLOCKED: {error}", file=sys.stderr)
        return 1
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(result, indent=2) + "\n")
    counts = [f"{unit} {c['covered']}/{sum(c.values())}" for unit, c in result["metrics"].items()]
    classes = sum(len(source["classes"]) for source in result["sources"])
    summary = (f"Backend JVM coverage {result['status']} — {', '.join(counts)}, "
               f"{len(result['sources'])} sources, {classes} classes\n")
    print(summary, end="")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as out:
            out.write(summary)
    for source in result["sources"]:
        missed = [nr for nr, hits in source["lines"].items() if not hits["ci"] or hits["mb"]]
        if missed:
            print(f"Uncovered lines or branches in {source['path']}: {missed}")
    return 0 if result["status"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main(Path(__file__).resolve().parents[2]))
