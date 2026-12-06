"""Security-document structure/copy validation, not proof of enforced authorization."""
import json
from pathlib import Path
import re
import unittest
from urllib.parse import urlsplit, unquote

ROOT = Path(__file__).resolve().parents[2]
DOC = ROOT / 'docs/security-model.md'
COPY = ROOT / 'docs/privacy-copy.json'


class SecurityContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.text = DOC.read_text(encoding='utf-8')
        cls.copy = json.loads(COPY.read_text(encoding='utf-8'))

    def test_matrix_has_explicit_rules_and_verification_owners(self):
        rows = re.findall(r'^\| (AC-\d{2}) \| ([^|]+) \| ([^|]+) \| ([^|]+) \| ([^|]+) \|$', self.text, re.M)
        self.assertEqual(len(rows), 14)
        self.assertEqual({r[0] for r in rows}, {f'AC-{i:02d}' for i in range(1, 15)})
        self.assertIn('Unlisted actor/resource/action combinations are denied.', self.text)
        for identifier, actor, resource, condition, owners in rows:
            with self.subTest(rule=identifier):
                self.assertTrue(all(value.strip() for value in (actor, resource, condition)))
                self.assertRegex(owners, r'SW-\d{3}')

    def test_required_threats_are_mapped_to_future_tests(self):
        rows = re.findall(r'^\| (TH-\d{2}) ([^|]+) \| ([^|]+) \| ([^|]+) \|$', self.text, re.M)
        self.assertEqual(len(rows), 9)
        self.assertEqual({r[0] for r in rows}, {f'TH-{i:02d}' for i in range(1, 10)})
        self.assertEqual([r[1].strip() for r in rows[:4]], ['IDOR', 'Privilege escalation', 'Invitation replay', 'Data disclosure'])
        for identifier, threat, observation, owners in rows:
            with self.subTest(threat=identifier):
                self.assertTrue(observation.strip())
                self.assertRegex(owners, r'SW-\d{3}')

    def test_privacy_copy_has_exactly_two_languages_and_equal_keys(self):
        languages = self.copy['languages']
        self.assertEqual(set(languages), {'en', 'fa'})
        expected = {'voluntary', 'purpose', 'visibility', 'retention', 'withdrawal', 'consent'}
        for language, values in languages.items():
            self.assertEqual(set(values), expected)
            self.assertTrue(all(isinstance(v, str) and v.strip() for v in values.values()))
        self.assertEqual(self.copy['status'], 'draft-for-approved-pilot-review-not-live-policy')
        self.assertTrue(self.copy['noticeVersion'])

    def test_bilingual_interpolation_contract_matches_without_fake_policy_dates(self):
        expected = {'voluntary': {'contact'}, 'retention': {'retentionEnd', 'backupExpiry'}}
        for key in self.copy['languages']['en']:
            for language in ('en', 'fa'):
                with self.subTest(language=language, key=key):
                    arguments = set(re.findall(r'\{(\w+)\}', self.copy['languages'][language][key]))
                    self.assertEqual(arguments, expected.get(key, set()))
        self.assertIn('mandatory before collection', self.text)
        self.assertIn('initially unchecked opt-in', self.text)

    def test_critical_privacy_clauses_are_present_in_both_drafts(self):
        # A review checklist, not an automated claim of translation equivalence.
        en, fa = (self.copy['languages'][lang] for lang in ('en', 'fa'))
        self.assertIn('not public', en['visibility'])
        self.assertIn('عمومی نیست', fa['visibility'])
        self.assertIn('currently linked', en['visibility'])
        self.assertIn('ارتباط فعال', fa['visibility'])
        self.assertIn('does not instantly erase every backup', en['withdrawal'])
        self.assertIn('فوراً پاک نمی‌کند', fa['withdrawal'])

    def test_public_private_logs_and_bearer_url_limits_are_explicit(self):
        for phrase in ('no public coach/athlete directory', 'Account-private', 'Relationship-private', 'Secret/operator-only',
                       'Do not log bodies/query strings', 'Authorization headers', 'sensitive', 'until expiry', 'deletion ledger'):
            with self.subTest(phrase=phrase):
                self.assertIn(phrase, self.text)

    def test_links_and_text_hygiene(self):
        for path in (DOC, COPY):
            data = path.read_bytes()
            text = data.decode('utf-8')
            self.assertTrue(data.endswith(b'\n'))
            self.assertNotIn(b'\r', data)
            self.assertTrue(all(line == line.rstrip() for line in text.splitlines()))
            if path.suffix == '.md':
                for destination in re.findall(r'\[[^\]]*\]\(([^)]+)\)', text):
                    url = urlsplit(destination)
                    if not url.scheme and not url.netloc:
                        self.assertTrue((path.parent / unquote(url.path)).exists(), destination)


if __name__ == '__main__':
    unittest.main()
