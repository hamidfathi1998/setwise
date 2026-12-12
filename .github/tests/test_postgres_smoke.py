"""The Compose reporter must retain setup/subtest failures without SQL payloads."""

import contextlib
import importlib.util
import io
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch


SCRIPT = Path(__file__).parents[1] / "scripts" / "postgres_smoke.py"
SPEC = importlib.util.spec_from_file_location("postgres_smoke", SCRIPT)
smoke = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(smoke)


class PostgresReporterTests(unittest.TestCase):
    def run_probe(self, case):
        with tempfile.TemporaryDirectory() as directory:
            output = io.StringIO()
            with patch.object(smoke, "PostgresSmoke", case), \
                    patch.object(sys, "argv", [str(SCRIPT), "--output", directory]), \
                    contextlib.redirect_stderr(output):
                code = smoke.main()
            report = Path(directory, "TEST-postgres-smoke.xml").read_text(encoding="utf-8")
            return code, smoke.ET.fromstring(report), report + output.getvalue()

    def test_success_is_recorded_once(self):
        class Probe(unittest.TestCase):
            def test_probe(self):
                self.assertEqual(42, 6 * 7)

        code, root, _ = self.run_probe(Probe)
        self.assertEqual(0, code)
        self.assertEqual("1", root.get("tests"))
        self.assertEqual("0", root.get("failures"))
        self.assertEqual("0", root.get("errors"))
        self.assertIsNone(root.find("testcase/failure"))

    def test_setup_and_cleanup_errors_cannot_disappear(self):
        class SetupError(unittest.TestCase):
            @classmethod
            def setUpClass(cls):
                raise RuntimeError("synthetic-private-setup-detail")

            def test_probe(self):
                self.fail("Setup must prevent execution")

        class CleanupError(unittest.TestCase):
            @classmethod
            def tearDownClass(cls):
                raise RuntimeError("synthetic-private-cleanup-detail")

            def test_probe(self):
                pass

        for case, count in ((SetupError, "1"), (CleanupError, "2")):
            with self.subTest(case=case.__name__):
                code, root, output = self.run_probe(case)
                self.assertEqual(1, code)
                self.assertEqual(count, root.get("tests"))
                self.assertEqual("1", root.get("errors"))
                self.assertIsNotNone(root.find("testcase/error"))
                self.assertNotIn("synthetic-private-", output)

    def test_failed_subtests_fail_the_process_and_xml(self):
        class Probe(unittest.TestCase):
            def test_probe(self):
                with self.subTest(case="denial"):
                    self.fail("synthetic-private-query-result")

        code, root, output = self.run_probe(Probe)
        self.assertEqual(1, code)
        self.assertEqual("1", root.get("failures"))
        self.assertIsNotNone(root.find("testcase/failure"))
        self.assertNotIn("synthetic-private-query-result", output)

    def test_skips_do_not_count_as_success(self):
        class Probe(unittest.TestCase):
            @unittest.skip("Missing runner")
            def test_probe(self):
                pass

        code, root, _ = self.run_probe(Probe)
        self.assertEqual(1, code)
        self.assertEqual("1", root.get("skipped"))


if __name__ == "__main__":
    unittest.main()
