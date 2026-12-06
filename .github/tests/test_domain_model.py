"""Validate documentation/examples only; no production domain implementation exists."""

from datetime import datetime, timedelta
from decimal import Decimal
import json
from pathlib import Path
import re
import unittest
from urllib.parse import unquote, urlsplit


ROOT = Path(__file__).resolve().parents[2]
DOCUMENT = ROOT / "docs/domain-model.md"
EXAMPLES = ROOT / "docs/domain-examples.json"


class DomainDocumentationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.text = DOCUMENT.read_text(encoding="utf-8")
        cls.examples = json.loads(EXAMPLES.read_text(encoding="utf-8"))

    def test_required_entities_have_distinct_definitions(self):
        self.assertEqual(set(re.findall(r"^### (\w+)$", self.text, re.M)), {
            "User", "CoachAthleteLink", "Exercise", "Program", "Day",
            "SetPrescription", "ProgramVersion", "Assignment", "Session", "SetLog",
        })

    def test_every_required_review_case_has_outcome_and_owners(self):
        rows = re.findall(r"^\| (DM-\d{2}) \| ([^|]+) \| ([^|]+) \| ([^|]+) \|$", self.text, re.M)
        self.assertEqual(len(rows), 10)
        self.assertEqual({row[0] for row in rows}, {f"DM-{i:02d}" for i in range(1, 11)})
        for identifier, scenario, outcome, owners in rows:
            with self.subTest(case=identifier):
                self.assertTrue(scenario.strip())
                self.assertTrue(outcome.strip())
                self.assertRegex(owners, r"SW-\d{3}")

    def test_old_session_example_pins_v1_not_new_publication_or_draft(self):
        data = self.examples
        self.assertEqual(data["contractExampleVersion"], 1)
        self.assertNotEqual(data["v1"]["id"], data["v2"]["id"])
        self.assertLess(data["v1"]["versionNumber"], data["v2"]["versionNumber"])
        self.assertEqual(data["assignment"]["programVersionId"], data["v1"]["id"])
        self.assertEqual(data["session"]["programVersionId"], data["v1"]["id"])
        self.assertEqual(data["session"]["daySnapshot"], data["v1"]["day"])
        for version, values in [("v1", (12, "12.5", 60)), ("v2", (10, "15", 90)), ("draftAfterV2", (8, "20", 120))]:
            prescription = data[version]["day"]["prescriptions"][0]
            with self.subTest(version=version):
                self.assertEqual(tuple(prescription[key] for key in ("targetReps", "targetWeightKg", "restSeconds")), values)
        self.assertNotEqual(data["session"]["daySnapshot"], data["v2"]["day"])
        self.assertNotEqual(data["session"]["daySnapshot"], data["draftAfterV2"]["day"])

    def test_example_reference_chain_keeps_ownership_and_prescription_context(self):
        data = self.examples
        for key in ("v1", "v2", "draftAfterV2", "assignment"):
            with self.subTest(record=key):
                self.assertEqual(data[key]["programId"], data["program"]["id"])
                self.assertEqual(data[key]["coachId"], data["program"]["coachId"])
        self.assertEqual(data["link"]["coachId"], data["assignment"]["coachId"])
        self.assertEqual(data["link"]["athleteId"], data["assignment"]["athleteId"])
        self.assertEqual(data["link"]["id"], data["assignment"]["linkId"])
        self.assertNotEqual(data["link"]["coachId"], data["link"]["athleteId"])
        self.assertEqual(data["session"]["assignmentId"], data["assignment"]["id"])
        self.assertEqual(data["session"]["athleteId"], data["assignment"]["athleteId"])
        self.assertEqual(data["setLog"]["sessionId"], data["session"]["id"])
        self.assertEqual(data["setLog"]["athleteId"], data["session"]["athleteId"])
        snapshot = data["session"]["daySnapshot"]
        self.assertEqual(snapshot["exerciseId"], data["catalog"]["id"])
        self.assertIn(data["setLog"]["prescriptionId"], {item["id"] for item in snapshot["prescriptions"]})

    def test_prescribed_and_performed_values_are_separate_and_units_exact(self):
        data = self.examples
        self.assertEqual(data["units"], {"weight": "kg", "rest": "s", "elapsed": "ms", "repetitions": "count"})
        target = data["session"]["daySnapshot"]["prescriptions"][0]
        log = data["setLog"]
        self.assertEqual(target["targetReps"], 12)
        self.assertEqual(log["performedReps"], 10)
        self.assertNotEqual(target["targetReps"], log["performedReps"])
        self.assertNotIn("performedReps", target)
        self.assertNotIn("targetReps", log)
        self.assertEqual(Decimal(log["performedWeightKg"]) * log["performedReps"], Decimal("125"))
        self.assertRegex(log["performedWeightKg"], r"^[0-9]+(?:\.[0-9]+)?$")

    def test_start_review_truth_table_denies_inactive_revoked_and_foreign_cases(self):
        # Check documentation expectations only, not a server authorization policy.
        cases = self.examples["startReviewCases"]
        self.assertEqual(len(cases), 4)
        self.assertEqual({case["id"] for case in cases}, {
            "active_link", "inactive_link", "revoked_assignment", "foreign_athlete",
        })
        for case in cases:
            with self.subTest(case=case["id"]):
                allowed = (
                    case["actorId"] == self.examples["assignment"]["athleteId"]
                    and case["linkState"] == "active"
                    and case["assignmentState"] == "active"
                )
                self.assertEqual(case["expected"], "allow" if allowed else "deny")

    def test_numeric_review_vectors_match_the_documented_lower_bounds(self):
        # Validate independently authored fixture expectations, not a product validator.
        cases = self.examples["numericReviewCases"]
        self.assertEqual({item["id"] for item in cases}, {
            "zero_sets", "zero_target_reps", "negative_target_reps", "fractional_target_reps",
            "one_target_rep", "negative_rest", "fractional_rest", "zero_rest",
            "negative_weight", "zero_weight", "zero_performed_reps", "negative_performed_reps",
            "missing_performed_weight", "no_target_weight", "negative_target_weight", "zero_target_weight",
        })
        self.assertEqual(len(cases), 16)
        for case in cases:
            value, field = case["value"], case["field"]
            with self.subTest(case=case["id"]):
                if field == "prescriptions":
                    valid = isinstance(value, list) and bool(value)
                elif field in {"performedWeightKg", "targetWeightKg"}:
                    valid = (field == "targetWeightKg" and value is None) or (
                        isinstance(value, str) and bool(re.fullmatch(r"[0-9]+(?:\.[0-9]+)?", value))
                    )
                else:
                    self.assertIn(field, {"targetReps", "performedReps", "restSeconds"})
                    valid = type(value) is int and value >= (1 if field == "targetReps" else 0)
                self.assertIs(type(case["valid"]), bool)
                self.assertEqual(valid, case["valid"])

    def test_language_and_theme_examples_preserve_the_same_canonical_payload(self):
        data = self.examples
        examples = data["presentationExamples"]
        self.assertEqual(len(examples), 4)
        self.assertEqual({(item["language"], item["resolvedTheme"]) for item in examples}, {
            (language, theme) for language in ("en", "fa") for theme in ("light", "dark")
        })
        # Fixture-only digit mapping; production parsing/error handling is SW-026C.
        digits = str.maketrans("۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩٫", "01234567890123456789.")
        expected = {
            "sessionId": data["session"]["id"], "programVersionId": data["v1"]["id"],
            "clientSetId": data["setLog"]["clientSetId"], "targetReps": 12,
            "targetWeightKg": "12.5", "restSeconds": 60, "order": 0,
            "programTitle": data["program"]["title"],
        }
        for item in examples:
            with self.subTest(language=item["language"], theme=item["resolvedTheme"]):
                self.assertEqual(item["direction"], {"en": "ltr", "fa": "rtl"}[item["language"]])
                self.assertEqual(item["canonicalAfterSwitch"], expected)
                self.assertEqual(int(item["repsInput"].translate(digits)), expected["targetReps"])
                self.assertEqual(Decimal(item["weightInput"].translate(digits)), Decimal(expected["targetWeightKg"]))
                self.assertEqual(int(item["restInput"].translate(digits)), expected["restSeconds"])

    def test_catalog_examples_have_exactly_both_languages_and_times_are_utc(self):
        for field in ("name", "instructions", "categoryLabel"):
            values = self.examples["catalog"][field]
            with self.subTest(field=field):
                self.assertEqual(set(values), {"en", "fa"})
                self.assertTrue(all(isinstance(value, str) and value.strip() for value in values.values()))
        instants = []
        for record, field in [("v1", "publishedAt"), ("session", "startedAt"), ("setLog", "recordedAt"), ("v2", "publishedAt")]:
            value = self.examples[record][field]
            instant = datetime.fromisoformat(value.replace("Z", "+00:00"))
            self.assertEqual(instant.utcoffset(), timedelta(0))
            instants.append(instant)
        self.assertEqual(instants, sorted(instants))

    def test_links_discovery_and_text_hygiene(self):
        self.assertIn("[Domain contract](docs/domain-model.md)", (ROOT / "README.md").read_text())
        for path in (DOCUMENT, EXAMPLES, ROOT / "README.md"):
            data = path.read_bytes()
            text = data.decode("utf-8")
            with self.subTest(path=path.name):
                self.assertTrue(data.endswith(b"\n"))
                self.assertNotIn(b"\r", data)
                self.assertTrue(all(line == line.rstrip() for line in text.splitlines()))
                self.assertNotIn("\ufffd", text)
            if path.suffix != ".md":
                continue
            for destination in re.findall(r"\[[^\]]*\]\(([^)]+)\)", text):
                url = urlsplit(destination)
                if url.scheme or url.netloc:
                    continue
                with self.subTest(link=destination):
                    self.assertTrue((path.parent / unquote(url.path)).exists())


if __name__ == "__main__":
    unittest.main()
