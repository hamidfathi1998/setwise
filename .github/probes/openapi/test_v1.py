"""Validate the design contract against existing v1 shapes and synthetic examples."""

import json
from pathlib import Path
import unittest

from jsonschema import Draft202012Validator
from openapi_spec_validator import validate


DOCS = Path(__file__).resolve().parents[3] / "docs"
SPEC = json.loads((DOCS / "openapi/v1.json").read_text(encoding="utf-8"))
SCHEMAS = SPEC["components"]["schemas"]
VALIDATOR = Draft202012Validator(SPEC, format_checker=Draft202012Validator.FORMAT_CHECKER)


def json_body(message):
    return VALIDATOR.evolve(schema=message["content"]["application/json"]["schema"])


class WorkoutApiV1Tests(unittest.TestCase):
    def test_openapi_and_all_component_examples(self):
        validate(SPEC)
        for name, schema in SCHEMAS.items():
            with self.subTest(schema=name):
                Draft202012Validator.check_schema(schema)
                self.assertTrue(schema["examples"])
                for example in schema["examples"]:
                    VALIDATOR.evolve(schema=schema).validate(example)

    def test_previous_paging_and_error_contracts_remain_valid(self):
        limit = SPEC["components"]["parameters"]["Limit"]["schema"]
        self.assertEqual(20, limit["default"])
        for count in (1, 20, 100):
            VALIDATOR.evolve(schema=limit).validate(count)
        for count in (0, 101):
            self.assertFalse(VALIDATOR.evolve(schema=limit).is_valid(count))

        error = json_body(SPEC["components"]["responses"]["Error"])
        issue = {"code": "VALIDATION_FAILED", "requestId": "588fd3a4-a308-443a-ae72-92a6fb52e5de",
                 "fields": [{"path": "query.limit", "code": "OUT_OF_RANGE"}]}
        error.validate({"error": issue})
        self.assertFalse(error.is_valid({"error": {**issue, "message": "internal detail"}}))
        self.assertFalse(error.is_valid({"error": {**issue, "fields": [{"path": "query.value", "code": "REQUIRED"}]}}))

    def test_existing_v1_requests_and_responses_still_fit_the_operations(self):
        self.assertEqual(SPEC["servers"][0]["url"], "/api/v1")
        self.assertRegex(SPEC["info"]["version"], r"^1\.")
        paths = SPEC["paths"]
        domain = json.loads((DOCS / "domain-examples.json").read_text(encoding="utf-8"))
        catalog = domain["catalog"].copy()
        catalog["exerciseId"] = catalog.pop("id")
        json_body(paths["/exercises/{id}"]["get"]["responses"]["200"]).validate(catalog)
        page = json_body(paths["/exercises"]["get"]["responses"]["200"])
        page.validate({"items": [], "nextCursor": None})
        page.validate({"items": [catalog], "nextCursor": "v1.12345678-1234-4000-8000-123456789abc"})

        put = paths["/sessions/{id}/sets/{clientSetId}"]["put"]
        self.assertTrue(put["requestBody"]["required"])
        log = domain["setLog"]
        request = {key: log[key] for key in ("prescriptionId", "performedReps", "performedWeightKg", "recordedAt")}
        json_body(put["requestBody"]).validate(request)
        response = json_body(put["responses"]["200"])
        response.validate({**request, "sessionId": "session-a", "clientSetId": "0012", "revision": 1})
        self.assertFalse(response.is_valid(log), "The domain log contains a private owner field")

    def test_set_writes_reject_missing_unexpected_and_invalid_fields(self):
        put = SPEC["paths"]["/sessions/{id}/sets/{clientSetId}"]["put"]
        validator = json_body(put["requestBody"])
        body = SCHEMAS["RecordSet"]["examples"][0]
        for key in body:
            with self.subTest(missing=key):
                self.assertFalse(validator.is_valid({k: v for k, v in body.items() if k != key}))
                self.assertFalse(validator.is_valid({**body, key: None}))
        for key, values in {
            "revision": [1], "athleteId": ["other"], "theme": ["dark"],
            "prescriptionId": [12, "", "\u00a0\u2007", "\u0085", "\ufeff"],
            "performedReps": [-1, 1.5, "10", 2147483648],
            "performedWeightKg": [12.5, "۱۲٫۵", "01", "1.0", "1.0001", "1000000", "12\n"],
            "recordedAt": ["0000-01-01T00:00:00Z", "2026-02-29T12:00:00Z", "2026-01-01T12:00:00+03:30"],
        }.items():
            for value in values:
                with self.subTest(field=key, value=value):
                    self.assertFalse(validator.is_valid({**body, key: value}))

    def test_authored_and_system_text_cannot_be_interchanged(self):
        catalog = VALIDATOR.evolve(schema=SCHEMAS["CatalogText"])
        for text in ("قدرت A", {"en": "Set"}, {"fa": "ست"}, {"en": "Set", "fa": "  "},
                     {"en": "Set", "fa": "ست", "fr": "Série"}):
            self.assertFalse(catalog.is_valid(text))
        summary = VALIDATOR.evolve(schema=SCHEMAS["ProgramVersionSummary"])
        item = SCHEMAS["ProgramVersionSummary"]["examples"][0]
        summary.validate({**item, "notes": None})
        self.assertFalse(summary.is_valid({**item, "title": {"en": "Set", "fa": "ست"}}))


if __name__ == "__main__":
    unittest.main()
