"""Documentation integrity checks, not evidence of implemented R1 behavior."""

from pathlib import Path
import re
import unittest
from urllib.parse import unquote, urlsplit


ROOT = Path(__file__).resolve().parents[2]
PRODUCT = ROOT / "docs" / "product-v1.md"
EXPECTED_CRITERIA = {f"R1-{number:02d}" for number in range(1, 17)}
EXPECTED_CARDS = {f"SW-{number:03d}" for number in range(1, 84)} | {
    "SW-005A", "SW-005B", "SW-005C", "SW-026A", "SW-026B", "SW-026C",
    "SW-027A", "SW-027B", "SW-028A", "SW-028B", "SW-045A",
    "SW-045B", "SW-051A",
}


class ProductV1Tests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.text = PRODUCT.read_text(encoding="utf-8")

    def test_every_r1_card_has_a_feature_or_release_gate_owner(self):
        rows = re.findall(r"^\| (R1-\d{2}) \| ([^|]+) \| ([^|]+) \|$", self.text, re.M)
        self.assertEqual(len(rows), len(EXPECTED_CRITERIA))
        self.assertEqual({row[0] for row in rows}, EXPECTED_CRITERIA)
        actual_cards = set()
        for criterion, outcome, owners in rows:
            with self.subTest(criterion=criterion):
                self.assertTrue(outcome.strip())
                cards = set(re.findall(r"SW-\d{3}[A-Z]?", owners))
                self.assertTrue(cards, "Every outcome needs planned implementation owners")
                actual_cards.update(cards)
        self.assertEqual(actual_cards, EXPECTED_CARDS)

    def test_each_criterion_defines_success_and_three_failure_state_groups(self):
        blocks = re.findall(
            r"^### (R1-\d{2}) — [^\n]+\n(.*?)(?=^### |^## |\Z)",
            self.text, re.M | re.S,
        )
        self.assertEqual(len(blocks), len(EXPECTED_CRITERIA))
        self.assertEqual({block[0] for block in blocks}, EXPECTED_CRITERIA)
        for criterion, body in blocks:
            for label in ("Success", "Denied/invalid", "Empty/loading", "Network/recovery"):
                with self.subTest(criterion=criterion, state=label):
                    self.assertRegex(body, rf"(?m)^- \*\*{re.escape(label)}:\*\* \S")

    def test_runtime_matrix_is_explicit_and_not_marked_as_passed(self):
        self.assertIn("| Client | en/light | en/dark | fa/light | fa/dark |", self.text)
        rows = re.findall(r"^\| (Android|Desktop|Web) \| (.+) \|$", self.text, re.M)
        self.assertEqual(len(rows), 3)
        self.assertEqual({row[0] for row in rows}, {"Android", "Desktop", "Web"})
        for client, cells in rows:
            with self.subTest(client=client):
                self.assertEqual(
                    [cell.strip() for cell in cells.split("|")],
                    ["Pending runtime evidence"] * 4,
                )

    def test_local_document_links_resolve(self):
        documents = [PRODUCT, ROOT / "docs/project-brief.md", ROOT / "docs/session-guide.md"]
        for document in documents:
            text = document.read_text(encoding="utf-8")
            for destination in re.findall(r"\[[^\]]*\]\(([^)]+)\)", text):
                url = urlsplit(destination)
                if url.scheme or url.netloc:
                    continue
                with self.subTest(document=document.name, link=destination):
                    self.assertTrue((document.parent / unquote(url.path)).exists())

    def test_edited_documents_have_clean_text(self):
        for document in [PRODUCT, ROOT / "docs/project-brief.md", ROOT / "docs/session-guide.md"]:
            data = document.read_bytes()
            with self.subTest(document=document.name):
                self.assertTrue(data.endswith(b"\n"))
                self.assertNotIn(b"\r", data)
                text = data.decode("utf-8")
                self.assertTrue(all(line == line.rstrip() for line in text.splitlines()))
                self.assertNotIn("\ufffd", text)


if __name__ == "__main__":
    unittest.main()
