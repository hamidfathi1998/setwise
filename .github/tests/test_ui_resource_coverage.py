"""Synthetic XML controls for the resource check, not product coverage evidence."""

import os
from pathlib import Path
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / ".github/scripts"))
import ui_resource_coverage as coverage


class ResourceCoverageTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.repo = Path(temp.name)
        self.xml = self.repo / coverage.REPORTS["jvm"]
        self.xml.parent.mkdir(parents=True)
        self.report = ET.Element("report", name="shared")
        ET.SubElement(self.report, "sessioninfo", id="shared-client-contracts")
        self.paths = {}
        for key, source in coverage.selection(ROOT, "jvm").items():
            path = self.repo / source.relative_to(ROOT)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(source.read_bytes())
            self.paths[path.name] = path
            package, _, name = key.rpartition("/")
            group = self.report.find(f"package[@name='{package}']")
            if group is None:
                group = ET.SubElement(self.report, "package", name=package)
            cls = ET.SubElement(group, "class", name=key.removesuffix(".kt"), sourcefilename=name)
            row = ET.SubElement(group, "sourcefile", name=name)
            branches = "0" if name == "UiTypography.kt" else "2"
            ET.SubElement(row, "line", nr="11", ci="2", mi="0", cb=branches, mb="0")
            for node in (cls, row):
                ET.SubElement(node, "counter", type="LINE", covered="1", missed="0")
                if branches != "0":
                    ET.SubElement(node, "counter", type="BRANCH", covered=branches, missed="0")

    def check(self):
        ET.ElementTree(self.report).write(self.xml)
        return coverage.verify(self.repo, "jvm")

    def test_exact_counters_include_rendering_and_the_correct_decoder(self):
        self.assertEqual(self.check(), {"LINE": len(self.paths), "BRANCH": 2 * (len(self.paths) - 1)})
        self.assertTrue({"VideoLabApp.kt", "VideoPlayerLabels.kt", "VideoPlayerScreen.kt",
                         "UiFont.skia.kt", "UiTypography.kt"} <= self.paths.keys())
        self.assertNotIn("UiFont.android.kt", self.paths)
        android = {p.name for p in coverage.selection(ROOT, "android").values()}
        self.assertIn("UiFont.android.kt", android)
        self.assertNotIn("UiFont.skia.kt", android)

    def test_new_unmeasured_resource_cannot_disappear(self):
        new = self.paths["UiCatalog.kt"].with_name("New.kt")
        new.write_text("package ir.hfathi.setwise.resources\nfun newKey() = 1\n")
        with self.assertRaisesRegex(ValueError, "Absent.*New.kt"):
            self.check()

    def test_language_controller_is_required_even_if_its_source_is_missing(self):
        self.paths["AppLanguage.kt"].unlink()
        for target in ("jvm", "android"):
            with self.subTest(target=target), self.assertRaisesRegex(ValueError, "Missing resource sources: .*AppLanguage.kt"):
                coverage.selection(self.repo, target)

    def test_full_lines_do_not_hide_a_missed_ui_branch(self):
        row = self.report.find(".//sourcefile[@name='VideoLabApp.kt']")
        row.find("line").attrib.update(cb="1", mb="1")
        row.find("counter[@type='BRANCH']").attrib.update(covered="1", missed="1")
        with self.assertRaisesRegex(ValueError, "VideoLabApp.kt.*Missed.*11"):
            self.check()

    def test_matching_line_and_file_totals_cannot_drop_class_outcomes(self):
        row = self.report.find(".//sourcefile[@name='VideoLabApp.kt']")
        row.find("line").set("cb", "1")
        row.find("counter[@type='BRANCH']").set("covered", "1")
        with self.assertRaisesRegex(ValueError, "VideoLabApp.kt.*Class counters"):
            self.check()

    def test_a_line_shared_between_classes_cannot_hide_a_miss(self):
        group = self.report.find("package")
        name = group.find("sourcefile").get("name")
        cls = ET.SubElement(group, "class", name="Inline", sourcefilename=name)
        counter = ET.SubElement(cls, "counter", type="LINE", covered="1", missed="0")
        self.assertEqual(self.check()["LINE"], len(self.paths))
        counter.attrib.update(covered="0", missed="1")
        with self.assertRaisesRegex(ValueError, "Missed class LINE.*Inline"):
            self.check()

    def test_inconsistent_line_hits_or_a_real_missed_line_fail(self):
        row = self.report.find(".//sourcefile[@name='UiTypography.kt']")
        row.find("line").attrib.update(ci="0", mi="2")
        with self.assertRaisesRegex(ValueError, "reconcile"):
            self.check()
        row.find("counter").attrib.update(covered="0", missed="1")
        with self.assertRaisesRegex(ValueError, "UiTypography.kt.*Missed"):
            self.check()

    def test_unreviewed_absent_branch_counter_fails(self):
        path = self.paths["UiTypography.kt"]
        path.write_text(path.read_text() + "fun changed(b: Boolean) = if (b) 1 else 0\n")
        with self.assertRaisesRegex(ValueError, "BRANCH"):
            self.check()

    def test_wrong_session_and_stale_report_fail(self):
        self.check()
        os.utime(self.xml, (1, 1))
        with self.assertRaisesRegex(ValueError, "newer"):
            coverage.verify(self.repo, "jvm")
        self.report.find("sessioninfo").set("id", "different-suite")
        with self.assertRaisesRegex(ValueError, "sessions"):
            self.check()

    def test_android_needs_distinct_sessions_and_its_own_decoder(self):
        xml = self.repo / coverage.REPORTS["android"]
        xml.parent.mkdir(parents=True)
        source = ROOT / "shared/src/androidMain/kotlin/ir/hfathi/setwise/resources/UiFont.android.kt"
        path = self.repo / source.relative_to(ROOT)
        path.parent.mkdir(parents=True)
        path.write_bytes(source.read_bytes())
        self.report.set("name", "SetWise")
        self.report.find("sessioninfo").set("id", "shared-device")
        app = ET.SubElement(self.report, "sessioninfo", id="shared-device")
        ET.ElementTree(self.report).write(xml)
        with self.assertRaisesRegex(ValueError, "sessions"):
            coverage.verify(self.repo, "android")
        app.set("id", "app-device")
        ET.ElementTree(self.report).write(xml)
        with self.assertRaisesRegex(ValueError, "UiFont.skia.kt"):
            coverage.verify(self.repo, "android")

    def test_duplicate_file_or_missing_class_mapping_fails(self):
        group = self.report.find("package")
        duplicate = ET.SubElement(group, "sourcefile", name=group.find("sourcefile").get("name"))
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            self.check()
        group.remove(duplicate)
        group.remove(group.find("class"))
        with self.assertRaisesRegex(ValueError, "unmapped"):
            self.check()
