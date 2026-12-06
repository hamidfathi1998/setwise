import contextlib
import importlib.util
import io
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch


SCRIPT = Path(__file__).parents[1] / "scripts" / "test_summary.py"
SPEC = importlib.util.spec_from_file_location("test_summary", SCRIPT)
reporter = importlib.util.module_from_spec(SPEC)
sys.modules[SPEC.name] = reporter
SPEC.loader.exec_module(reporter)


class TestSummaryTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)

    def report(self, body, name="TEST-example.xml"):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(body)
        return path

    def run_reader(self, *directories):
        output = io.StringIO()
        with patch.dict(os.environ, {"GITHUB_STEP_SUMMARY": ""}), contextlib.redirect_stdout(output):
            code = reporter.main(["--label", "Tests", *map(str, directories or [self.root])])
        return code, output.getvalue()

    def test_passed_cases_are_counted(self):
        path = self.report('<testsuite tests="2"><testcase name="one"/><testcase name="two"/></testsuite>')
        counts, problems = reporter.read_report(path)
        self.assertEqual(counts, reporter.Counts(tests=2))
        self.assertEqual(problems, [])
        self.assertEqual(self.run_reader()[0], 0)

    def test_nested_testsuites_are_not_double_counted(self):
        self.report('<testsuites><testsuite tests="1"><testcase name="one"/></testsuite></testsuites>')
        rows, problems = reporter.collect([self.root])
        self.assertEqual(rows[0][1].tests, 1)
        self.assertEqual(problems, [])

    def test_failures_identify_the_case(self):
        self.report('<testsuite tests="1" failures="1"><testcase classname="Workout" name="retry"><failure>private payload</failure></testcase></testsuite>')
        code, output = self.run_reader()
        self.assertEqual(code, 1)
        self.assertIn('::error title=Test report::failure: Workout.retry', output)
        self.assertNotIn('private payload', output)

    def test_errors_fail_the_check(self):
        self.report('<testsuite tests="1" errors="1"><testcase name="crash"><error/></testcase></testsuite>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_skipped_tests_do_not_pass_silently(self):
        self.report('<testsuite tests="1" skipped="1"><testcase name="ignored"><skipped/></testcase></testsuite>')
        code, output = self.run_reader()
        self.assertEqual(code, 1)
        self.assertIn('skipped: ignored', output)

    def test_missing_directory_fails(self):
        code, output = self.run_reader(self.root / 'missing')
        self.assertEqual(code, 1)
        self.assertIn('Missing JUnit reports', output)

    def test_every_expected_group_must_have_reports(self):
        self.report('<testsuite><testcase name="pass"/></testsuite>')
        self.assertEqual(self.run_reader(self.root, self.root / 'missing')[0], 1)

    def test_empty_suite_fails(self):
        self.report('<testsuite tests="0"/>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_malformed_xml_fails(self):
        self.report('<testsuite>')
        code, output = self.run_reader()
        self.assertEqual(code, 1)
        self.assertIn('Invalid report', output)

    def test_non_junit_xml_fails(self):
        self.report('<report><testcase/></report>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_inconsistent_counts_fail(self):
        self.report('<testsuite tests="2"><testcase name="only-one"/></testsuite>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_unrepresented_suite_failure_fails(self):
        self.report('<testsuite tests="1" failures="1"><testcase name="one"/></testsuite>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_non_numeric_counts_fail(self):
        self.report('<testsuite tests="many"><testcase name="one"/></testsuite>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_outer_testsuites_counts_must_match(self):
        self.report('<testsuites failures="1"><testsuite><testcase name="one"/></testsuite></testsuites>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_negative_counts_fail(self):
        self.report('<testsuite errors="-1"><testcase name="one"/></testsuite>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_a_hidden_failure_cannot_match_a_zero_declaration(self):
        self.report('<testsuite failures="0"><testcase name="one"><failure/></testcase></testsuite>')
        self.assertEqual(self.run_reader()[0], 1)

    def test_unreadable_report_fails(self):
        self.report('<testsuite><testcase name="one"/></testsuite>')
        with patch.object(reporter.ET, 'parse', side_effect=OSError('Cannot read report')):
            code, output = self.run_reader()
        self.assertEqual(code, 1)
        self.assertIn('Cannot read report', output)

    def test_multiple_reports_accumulate(self):
        self.report('<testsuite><testcase name="one"/></testsuite>')
        self.report('<testsuite><testcase name="two"/></testsuite>', 'device/TEST-another.xml')
        rows, problems = reporter.collect([self.root])
        self.assertEqual(rows[0][1].tests, 2)
        self.assertEqual(problems, [])

    def test_annotations_cannot_inject_workflow_commands(self):
        self.assertEqual(reporter.annotation_escape('100%\r\n::warning::'), '100%25%0D%0A::warning::')

    def test_summary_is_escaped_and_appended(self):
        self.report('<testsuite><testcase name="pass"/></testsuite>')
        summary = self.root / 'summary.md'
        summary.write_text('Earlier summary\n')
        with patch.dict(os.environ, {'GITHUB_STEP_SUMMARY': str(summary)}), contextlib.redirect_stdout(io.StringIO()):
            code = reporter.main(['--label', '<script>|bad\nheading', str(self.root)])
        text = summary.read_text()
        self.assertEqual(code, 0)
        self.assertTrue(text.startswith('Earlier summary\n'))
        self.assertIn('&lt;script&gt;&#124;bad heading', text)
        self.assertNotIn('<script>', text)


if __name__ == '__main__':
    unittest.main()
