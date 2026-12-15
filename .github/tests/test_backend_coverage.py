"""Synthetic inventory/report controls, separate from measured backend coverage."""

from contextlib import redirect_stderr, redirect_stdout
import importlib.util
import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / ".github/scripts/backend_coverage.py"
SPEC = importlib.util.spec_from_file_location("backend_coverage", SCRIPT)
coverage = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(coverage)


class BackendCoverageTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name)
        self.src = self.repo / "backend/src/main/kotlin/probe"
        self.src.mkdir(parents=True)
        self.source = self.src / "Measured.kt"
        self.source.write_text("package probe\nfun choose(value: Boolean) = if (value) 1 else 2\n")
        self.class_root = self.repo / "backend/build/classes/kotlin/main/probe"
        self.class_root.mkdir(parents=True)
        self.compiled = self.class_root / "Measured.class"
        self.compiled.write_bytes(b"fixture-class-bytecode")
        self.inputs = {self.source.relative_to(self.repo).as_posix(): coverage.digest(self.source),
                       self.compiled.relative_to(self.repo).as_posix(): coverage.digest(self.compiled)}
        build = self.repo / "backend/build"
        self.snapshot = build / "jacoco/inputs.json"
        self.junit = build / "test-results/test/TEST-probe.xml"
        self.xml = build / "reports/jacoco/test/jacocoTestReport.xml"
        self.output = build / "reports/backend-coverage/coverage.json"
        for file in (self.snapshot, self.junit, self.xml):
            file.parent.mkdir(parents=True, exist_ok=True)
        self.junit.write_text('<testsuite><testcase name="probe"/><system-out>private fixture</system-out></testsuite>')
        self.report = ET.fromstring("""<report name="backend">
          <sessioninfo id="backend-jvm" start="10" dump="20"/>
          <sessioninfo id="backend-child" start="11" dump="19"/>
          <package name="probe"><class name="probe/Measured" sourcefilename="Measured.kt"/>
          <sourcefile name="Measured.kt"><line nr="2" ci="1" mi="0" cb="2" mb="0"/>
          <counter type="LINE" covered="1" missed="0"/><counter type="BRANCH" covered="2" missed="0"/></sourcefile></package>
          <counter type="LINE" covered="1" missed="0"/><counter type="BRANCH" covered="2" missed="0"/></report>""")

    def run_gate(self, expected_exit):
        self.snapshot.write_text(json.dumps({"started": 10, "inputs": self.inputs}))
        ET.ElementTree(self.report).write(self.xml)
        log = io.StringIO()
        with patch.dict(os.environ, GITHUB_STEP_SUMMARY=""), redirect_stdout(log), redirect_stderr(log):
            self.assertEqual(expected_exit, coverage.main(self.repo), log.getvalue())
        return log.getvalue()

    def test_pass_archives_exact_inventory_without_sources_or_test_output(self):
        self.assertIn("coverage PASS", self.run_gate(0))
        text = self.output.read_text()
        result = json.loads(text)
        self.assertNotIn("private fixture", text)
        self.assertNotIn("fun choose", text)
        self.assertEqual([], result["exclusions"])
        self.assertEqual(coverage.digest(self.xml), result["reportSha256"])
        self.assertEqual({"LINE": {"covered": 1, "missed": 0},
                          "BRANCH": {"covered": 2, "missed": 0}}, result["metrics"])
        row, = result["sources"]
        self.assertEqual(self.source.relative_to(self.repo).as_posix(), row["path"])
        self.assertEqual(["probe/Measured"], row["classes"])

    def test_stale_or_missing_fork_cannot_reuse_passing_summary(self):
        self.run_gate(0)
        child = self.report.find("sessioninfo[@id='backend-child']")
        child.set("start", "9")
        self.assertIn("Stale", self.run_gate(1))
        self.assertFalse(self.output.exists())
        child.set("start", "11")
        child.set("id", "backend-jvm")
        self.assertIn("forked JVMs", self.run_gate(1))

    def test_inputs_and_executed_tests_are_required(self):
        self.junit.write_text('<testsuite><testcase name="probe"><skipped/></testcase></testsuite>')
        self.assertIn("skipped", self.run_gate(1))
        self.source.write_text("package probe\nfun changed() = false\n")
        self.assertIn("input changed", self.run_gate(1))
        self.assertFalse(self.output.exists())

    def test_uncalled_production_class_fails_inventory(self):
        extra = self.class_root / "Uncalled.class"
        extra.write_bytes(b"uncovered class")
        with self.assertRaisesRegex(ValueError, "Unmeasured production source or class"):
            coverage.check_inputs(self.repo, self.inputs)

    def test_missed_branch_with_full_line_fails(self):
        self.report.find(".//line").set("mb", "1")
        self.report.find(".//line").set("cb", "1")
        self.report.find(".//sourcefile/counter[@type='BRANCH']").set("covered", "1")
        self.report.find(".//sourcefile/counter[@type='BRANCH']").set("missed", "1")
        self.report.find("counter[@type='BRANCH']").set("covered", "1")
        self.report.find("counter[@type='BRANCH']").set("missed", "1")
        self.assertIn("coverage FAIL", self.run_gate(1))
        result = json.loads(self.output.read_text())
        self.assertEqual({"covered": 1, "missed": 1}, result["metrics"]["BRANCH"])
        self.assertEqual(1, result["sources"][0]["lines"]["2"]["mb"])

    def test_unexecuted_line_fails_with_all_branches_hit(self):
        source = self.report.find(".//sourcefile")
        ET.SubElement(source, "line", nr="1", ci="0", mi="1", cb="0", mb="0")
        for counter in self.report.findall(".//counter[@type='LINE']"):
            counter.set("missed", "1")
        self.assertIn("LINE 1/2, BRANCH 2/2", self.run_gate(1))

    def test_missing_branch_counter_requires_exact_reviewed_source(self):
        path = self.src / "Constant.kt"
        path.write_text("package probe\nfun constant() = 42\n")
        compiled = self.class_root / "Constant.class"
        compiled.write_bytes(b"fixture-constant")
        for file in (path, compiled):
            self.inputs[file.relative_to(self.repo).as_posix()] = coverage.digest(file)
        package = self.report.find("package")
        ET.SubElement(package, "class", name="probe/Constant", sourcefilename="Constant.kt")
        source = ET.SubElement(package, "sourcefile", name="Constant.kt")
        ET.SubElement(source, "line", nr="2", ci="1", mi="0", cb="0", mb="0")
        ET.SubElement(source, "counter", type="LINE", covered="1", missed="0")
        self.report.find("counter[@type='LINE']").set("covered", "2")
        key = path.relative_to(self.repo).as_posix()
        with patch.dict(coverage.BRANCH_FREE, {key: coverage.digest(path)}):
            self.run_gate(0)
            path.write_text("package probe\nfun constant() = 43\n")
            self.inputs[key] = coverage.digest(path)
            self.assertIn("BRANCH metric", self.run_gate(1))

    def test_uncalled_source_cannot_disappear_from_report(self):
        other = self.src / "Other.kt"
        other.write_text("package probe\nfun other(value: Boolean) = if (value) 0 else 1\n")
        self.inputs[other.relative_to(self.repo).as_posix()] = coverage.digest(other)
        self.assertIn("Incomplete JaCoCo", self.run_gate(1))

    def test_missing_mapping_and_duplicate_classes_fail_closed(self):
        sources, classes = coverage.check_inputs(self.repo, self.inputs)
        missing = ET.fromstring(ET.tostring(self.report))
        missing.find(".//sourcefile").set("name", "Missing.kt")
        with self.assertRaisesRegex(ValueError, "unmapped JaCoCo source"):
            coverage.reconcile(self.repo, missing, sources, classes, self.inputs)
        package = self.report.find("package")
        ET.SubElement(package, "class", name="probe/Measured", sourcefilename="Measured.kt")
        with self.assertRaisesRegex(ValueError, "Duplicate or unmapped JaCoCo class"):
            coverage.reconcile(self.repo, self.report, sources, classes, self.inputs)


if __name__ == "__main__":
    unittest.main()
