"""Synthetic report-reader controls; these are not runtime coverage evidence."""

import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
import xml.etree.ElementTree as ET

SCRIPT = Path(__file__).resolve().parents[1] / "scripts/coverage_gate.py"
SPEC = importlib.util.spec_from_file_location("coverage_gate", SCRIPT)
gate = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(gate)


class CoverageGateTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name)
        self.source = self.repo / "fixture.kt"
        self.source.write_text("// synthetic reader fixture\n")
        contract_dir = self.repo / ".github/probes/coverage"
        contract_dir.mkdir(parents=True)
        self.contract = {"source": "fixture.kt", "reportKey": "probe/fixture.kt",
                         "executableLines": [4, 6, 8, 10], "branchOutcomes": 10}
        (contract_dir / "fixture-contract.json").write_text(json.dumps(self.contract))
        self.report = self.repo / "report.xml"
        self.measurement = self.repo / "measurement.json"
        self.meta = {"target": "jvm", "tool": "jacoco", "runnerExitCode": 0,
                     "report": str(self.report), "inputSha256": {"fixture.kt": gate.digest(self.source)}}
        self.xml = ET.fromstring('<report><package name="probe"><sourcefile name="fixture.kt">'
                                 '<line nr="4" ci="1" mi="0" cb="2" mb="0"/><line nr="6" ci="1" mi="0" cb="2" mb="0"/>'
                                 '<line nr="8" ci="1" mi="0" cb="4" mb="0"/><line nr="10" ci="1" mi="0" cb="2" mb="0"/>'
                                 '<counter type="LINE" covered="4" missed="0"/>'
                                 '<counter type="BRANCH" covered="10" missed="0"/>'
                                 '</sourcefile></package></report>')

    def run_gate(self, scope="fixture", target="jvm"):
        ET.ElementTree(self.xml).write(self.report)
        self.meta["reportSha256"] = gate.digest(self.report)
        self.measurement.write_text(json.dumps(self.meta))
        return gate.evaluate(self.repo, target, scope, self.measurement)

    def test_exact_integer_full_fixture_passes_only_its_declared_scope(self):
        result = self.run_gate()
        self.assertEqual("PASS", result["status"])
        self.assertIn("product gate is separate", result["note"])

    def test_full_lines_with_one_missed_branch_fails(self):
        branch = self.xml.find('.//counter[@type="BRANCH"]')
        branch.set("covered", "9")
        branch.set("missed", "1")
        line = self.xml.find(".//line")
        line.set("cb", "1")
        line.set("mb", "1")
        result = self.run_gate()
        self.assertEqual("FAIL", result["status"])
        self.assertEqual(0, result["metrics"]["LINE"]["missed"])
        self.assertEqual(1, result["metrics"]["BRANCH"]["missed"])

    def test_missing_metric_is_blocked(self):
        node = self.xml.find(".//sourcefile")
        node.remove(node.find('counter[@type="BRANCH"]'))
        self.assertEqual("BLOCKED", self.run_gate()["status"])

    def test_negative_or_rounded_counter_is_blocked(self):
        for value in ["-1", "99.995", ""]:
            self.xml.find('.//counter[@type="BRANCH"]').set("missed", value)
            self.assertEqual("BLOCKED", self.run_gate()["status"])

    def test_source_mapping_must_reconcile_independent_lines_and_branches(self):
        self.xml.find(".//line").set("nr", "5")
        self.assertEqual("BLOCKED", self.run_gate()["status"])

    def test_contradictory_source_hits_cannot_pass_full_summary_counters(self):
        self.xml.find(".//line").set("ci", "0")
        self.xml.find(".//line").set("mi", "1")
        self.assertEqual("BLOCKED", self.run_gate()["status"])

    def test_an_unmeasured_release_file_cannot_disappear(self):
        directory = self.repo / "shared/src/commonMain/kotlin/probe"
        directory.mkdir(parents=True)
        (directory / "Untouched.kt").write_text("package probe\nfun untouched() = 42\n")
        result = self.run_gate(scope="product")
        self.assertEqual("BLOCKED", result["status"])
        self.assertIn("probe/Untouched.kt", result["blockers"][0])

    def test_empty_product_inventory_cannot_pass(self):
        self.assertEqual("BLOCKED", self.run_gate(scope="product")["status"])

    def test_skia_font_and_shared_browser_sources_reach_each_compiling_target(self):
        repo = SCRIPT.parents[2]
        for target, roots in gate.ROOTS.items():
            with self.subTest(target=target):
                files = set(gate.inventory(repo, roots).values())
                self.assertEqual("shared/src/skiaMain/kotlin/ir/hfathi/setwise/resources/UiFont.skia.kt" in files,
                                 target in {"jvm", "js", "wasm"})
                self.assertEqual("shared/src/webMain/kotlin/ir/hfathi/setwise/http/BrowserNetworkFailures.kt" in files,
                                 target in {"js", "wasm"})

    def test_changed_source_and_nonpassing_runner_are_blocked(self):
        self.source.write_text("changed\n")
        self.assertEqual("BLOCKED", self.run_gate()["status"])
        self.meta["runnerExitCode"] = 1
        self.assertEqual("BLOCKED", self.run_gate()["status"])

    def test_jvm_cannot_substitute_for_android_or_wasm(self):
        for target in ["android", "wasm"]:
            self.assertEqual("BLOCKED", self.run_gate(target=target)["status"])

    def test_missing_stale_and_malformed_reports_are_blocked(self):
        self.run_gate()
        self.report.write_text("malformed XML")
        self.assertEqual("BLOCKED", gate.evaluate(self.repo, "jvm", "fixture", self.measurement)["status"])
        self.meta["reportSha256"] = gate.digest(self.report)
        self.measurement.write_text(json.dumps(self.meta))
        self.assertEqual("BLOCKED", gate.evaluate(self.repo, "jvm", "fixture", self.measurement)["status"])
        self.report.unlink()
        self.assertEqual("BLOCKED", gate.evaluate(self.repo, "jvm", "fixture", self.measurement)["status"])

    def test_unsupported_metric_is_explicitly_blocked(self):
        self.meta.update(target="wasm", status="unsupported", reason="Original Kotlin branch metric unavailable")
        result = self.run_gate(target="wasm")
        self.assertEqual("BLOCKED", result["status"])
        self.assertIn("Original Kotlin branch", result["blockers"][0])


if __name__ == "__main__":
    unittest.main()
