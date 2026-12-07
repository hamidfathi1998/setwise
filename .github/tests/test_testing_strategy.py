"""Policy integrity checks, not executable product coverage or tool proof."""

from pathlib import Path
import re
import unittest
from urllib.parse import unquote, urlsplit


ROOT = Path(__file__).resolve().parents[2]
POLICY = ROOT / "docs/testing-strategy.md"


class TestingStrategyTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.text = POLICY.read_text(encoding="utf-8")

    def test_measurement_inventory_is_target_specific_and_not_claimed_implemented(self):
        rows = re.findall(
            r"^\| (Android host \+ device|Desktop JVM|Web JS browser|Web Wasm browser|Backend JVM) \| ([^|]+) \| ([^|]+) \|$",
            self.text, re.M,
        )
        self.assertEqual(len(rows), 5)
        self.assertEqual({row[0] for row in rows}, {
            "Android host + device", "Desktop JVM", "Web JS browser",
            "Web Wasm browser", "Backend JVM",
        })
        for target, candidate, status in rows:
            with self.subTest(target=target):
                self.assertTrue(candidate.strip())
                self.assertTrue(status.strip().startswith(
                    "PENDING:" if target == "Backend JVM" else "BLOCKED:"
                ))
        for phrase in ("SW-015", "SW-016", "not implemented instrumentation",
                       "No coverage", "Public iOS release is not"):
            self.assertIn(phrase, self.text)

    def test_denominators_and_exclusions_are_explicit(self):
        for phrase in (
            "covered executable source lines / total executable source lines",
            "covered source decision outcomes / total source decision outcomes",
            "Compare integer counters", "missed equals zero", "Rounded displays",
            "Gate each target separately", "unexecuted files with zero hits",
            "Only documented generated and third-party sources may be excluded",
            "Handwritten UI, adapters and difficult branches cannot be excluded",
            "No new exclusions are approved here", "exclusion ledger",
        ):
            with self.subTest(clause=phrase):
                self.assertIn(phrase, self.text)
        scope_table = self.text.split("| Scope | Required inclusion / treatment |\n", 1)[1].split("\n\n", 1)[0]
        scopes = re.findall(r"^\| ([A-Z][^|]+) \| [^|]+ \|$", scope_table, re.M)
        self.assertEqual(scopes, ["Shared product", "Android", "Desktop", "Web JS",
                                  "Web Wasm", "Backend", "Engineering support"])
        for path in ("shared/src/*Main/", "androidApp/src/main/", "desktopApp/src/", "webApp/src/"):
            self.assertIn(path, self.text)

    def test_proof_has_reproducible_positive_and_negative_controls(self):
        rows = re.findall(r"^\| (PROOF-\d{2}) \| (.+) \|$", self.text, re.M)
        self.assertEqual([row[0] for row in rows], [f"PROOF-{n:02d}" for n in range(1, 9)])
        expected = ["base commit", "manually counted", "exact install/test/instrument/report/gate commands",
                    "Positive control", "Negative branch control", "Negative inventory control",
                    "Negative report controls", "fresh checkout"]
        for (step, body), requirement in zip(rows, expected):
            with self.subTest(step=step):
                self.assertIn(requirement, body)
        self.assertIn("an explicit user decision changing scope/policy", self.text)
        self.assertIn("not reported as 100%", self.text)

    def test_counterexamples_do_not_become_green(self):
        rows = re.findall(r"^\| ([^|]+) \| (PASS|FAIL|BLOCKED) \| ([^|]+) \|$", self.text, re.M)
        self.assertEqual(len(rows), 8)
        self.assertEqual([row[1] for row in rows], [
            "PASS", "FAIL", "FAIL", "BLOCKED", "FAIL", "FAIL", "BLOCKED", "FAIL",
        ])
        for case, verdict, reason in rows:
            with self.subTest(case=case):
                self.assertTrue(reason.strip())
        self.assertIn("other release gates still apply", rows[0][2])

    def test_evidence_layers_have_failure_paths_and_acceptance_traceability(self):
        rows = re.findall(
            r"^\| (Unit/property|API/contract|Database/integration|Adapter/media|Security/privacy|Phone authentication|UI/semantics|Accessibility|Visual|E2E/operational) \| ([^|]+) \| ([^|]+) \|$",
            self.text, re.M,
        )
        self.assertEqual(len(rows), 10)
        self.assertEqual(len({row[0] for row in rows}), 10)
        for layer, scenarios, boundary in rows:
            with self.subTest(layer=layer):
                self.assertTrue(scenarios.strip())
                self.assertRegex(boundary, r"R1-\d{2}|SW-08[23]")
        auth = next(row for row in rows if row[0] == "Phone authentication")
        for phrase in ("no account/session on send", "lost verify response"):
            self.assertIn(phrase, auth[1])
        self.assertIn("preserve leading zeros", auth[2])

    def test_presentation_matrix_is_complete_and_runtime_evidence_pending(self):
        self.assertIn("| Client | en/light | en/dark | fa/light | fa/dark |", self.text)
        matrix = self.text.split("| Client | en/light | en/dark | fa/light | fa/dark |\n", 1)[1].split("\n\n", 1)[0]
        rows = re.findall(r"^\| (Android|Desktop|Web) \| (.+) \|$", matrix, re.M)
        self.assertEqual({row[0] for row in rows}, {"Android", "Desktop", "Web"})
        self.assertEqual(len(rows), 3)
        for client, cells in rows:
            with self.subTest(client=client):
                self.assertEqual([cell.strip() for cell in cells.split("|")],
                                 ["Required, pending evidence"] * 4)
        for phrase in ("Light/Dark/System", "independent language/theme persistence",
                       "unsupported languages to en/LTR", "larger fonts", "screen readers",
                       "timer deadline", "challenge revision/cooldown", "queued operations",
                       "user-authored text unchanged", "no-blur/reduced-motion"):
            with self.subTest(invariant=phrase):
                self.assertIn(phrase, self.text)

    def test_links_entry_points_and_text_are_valid(self):
        for document in (POLICY, ROOT / "CONTRIBUTING.md", ROOT / "README.md", ROOT / "docs/ci.md"):
            data = document.read_bytes()
            text = data.decode("utf-8")
            with self.subTest(document=str(document.relative_to(ROOT))):
                self.assertTrue(data.endswith(b"\n"))
                self.assertNotIn(b"\r", data)
                self.assertNotIn("\ufffd", text)
                self.assertTrue(all(line == line.rstrip() for line in text.splitlines()))
                for destination in re.findall(r"\[[^\]]*\]\(([^)]+)\)", text):
                    url = urlsplit(destination)
                    if not url.scheme and not url.netloc:
                        self.assertTrue((document.parent / unquote(url.path)).exists(), destination)
            if document != POLICY:
                self.assertIn("testing-strategy.md", text)


if __name__ == "__main__":
    unittest.main()
