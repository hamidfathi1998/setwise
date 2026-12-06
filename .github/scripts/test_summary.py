"""Report real JUnit XML results without creating issues or requiring write access."""

import argparse
from dataclasses import dataclass
import html
import os
from pathlib import Path
import sys
import xml.etree.ElementTree as ET


@dataclass
class Counts:
    tests: int = 0
    failures: int = 0
    errors: int = 0
    skipped: int = 0

    def add(self, other):
        for field in ("tests", "failures", "errors", "skipped"):
            setattr(self, field, getattr(self, field) + getattr(other, field))


def read_report(path):
    root = ET.parse(path).getroot()
    if root.tag not in ("testsuite", "testsuites"):
        raise ValueError("Expected a JUnit testsuite or testsuites root")
    cases = list(root.iter("testcase"))
    if not cases:
        raise ValueError("Report contains no executed test cases")
    for suite in root.iter():
        if suite.tag not in ("testsuite", "testsuites"):
            continue
        suite_cases = list(suite.iter("testcase"))
        for field, tag in (("tests", None), ("failures", "failure"), ("errors", "error"), ("skipped", "skipped")):
            if field in suite.attrib:
                actual = len(suite_cases) if tag is None else sum(case.find(tag) is not None for case in suite_cases)
                if int(suite.attrib[field]) != actual:
                    raise ValueError(f"Declared {field} count does not match the test cases")
    counts = Counts(tests=len(cases))
    problems = []
    for case in cases:
        name = ".".join(filter(None, (case.get("classname"), case.get("name", "unnamed"))))
        for tag, field in (("failure", "failures"), ("error", "errors"), ("skipped", "skipped")):
            if case.find(tag) is not None:
                setattr(counts, field, getattr(counts, field) + 1)
                problems.append(f"{tag}: {name}")
    return counts, problems


def collect(directories):
    rows, problems = [], []
    for directory in directories:
        counts = Counts()
        paths = sorted(directory.rglob("TEST-*.xml"))
        if not paths:
            problems.append(f"Missing JUnit reports: {directory}")
        for path in paths:
            try:
                result, reported_problems = read_report(path)
            except (ET.ParseError, OSError, ValueError) as error:
                problems.append(f"Invalid report {path}: {error}")
            else:
                counts.add(result)
                problems.extend(reported_problems)
        rows.append((str(directory), counts))
    return rows, problems


def annotation_escape(value):
    return value.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def markdown_escape(value):
    return html.escape(value).replace("|", "&#124;").replace("\r", " ").replace("\n", " ")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--label", required=True)
    parser.add_argument("directories", type=Path, nargs="+")
    args = parser.parse_args(argv)
    rows, problems = collect(args.directories)
    lines = [
        f"## {markdown_escape(args.label)}", "",
        "| Reports | Tests | Failures | Errors | Skipped |",
        "| --- | ---: | ---: | ---: | ---: |",
    ]
    for name, counts in rows:
        lines.append(
            f"| {markdown_escape(name)} | {counts.tests} | {counts.failures} | "
            f"{counts.errors} | {counts.skipped} |"
        )
    lines += ["", "Missing, empty or invalid reports and skipped tests fail this check."]
    if problems:
        lines += ["", "### Problems"] + [f"- {markdown_escape(p)}" for p in problems]
    summary = "\n".join(lines) + "\n"
    print(summary)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with Path(os.environ["GITHUB_STEP_SUMMARY"]).open("a", encoding="utf-8") as output:
            output.write(summary)
    for problem in problems[:20]:
        print("::error title=Test report::" + annotation_escape(problem))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
