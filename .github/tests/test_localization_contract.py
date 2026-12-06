"""Validate localization documents/examples, not implemented product i18n or coverage."""
from decimal import Decimal
import json
from pathlib import Path
import re
import unittest
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parents[2]
DESIGN = ROOT / 'docs/design'
DIGITS = str.maketrans('۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩٫', '01234567890123456789.')


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError('Duplicate JSON key: ' + key)
        result[key] = value
    return result


def example_number(text, kind):
    """Test-only lexical oracle for fixture consistency; no app parser is installed."""
    normalized = text.strip(' \t').translate(DIGITS)
    grammar = r'[0-9]+' if kind == 'count' else r'[0-9]+(?:\.[0-9]+)?'
    if not re.fullmatch(grammar, normalized):
        raise ValueError('Invalid documentation numeric example')
    value = format(Decimal(normalized), 'f')
    integer, dot, fraction = value.partition('.')
    integer = integer.lstrip('0') or '0'
    fraction = fraction.rstrip('0')
    return integer + ('.' + fraction if dot and fraction else '')


class LocalizationContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.glossary = json.loads((DESIGN / 'glossary.json').read_text(), object_pairs_hook=unique_object)
        cls.cases = json.loads((DESIGN / 'localization-cases.json').read_text(), object_pairs_hook=unique_object)
        cls.text = (DESIGN / 'localization.md').read_text()

    def test_exact_languages_and_glossary_terms_have_reviewable_meanings(self):
        self.assertEqual(self.glossary['languages'], {'en': {'direction': 'ltr'}, 'fa': {'direction': 'rtl'}})
        terms = self.glossary['terms']
        self.assertEqual(len(terms), len({t['id'] for t in terms}))
        self.assertEqual({t['group'] for t in terms}, {'workout', 'preferences', 'purchase', 'privacy', 'authentication'})
        required = {'program', 'program_version', 'session', 'prescribed_set', 'recorded_set', 'unrecorded',
                    'pending_confirmation', 'publish', 'assign', 'sandbox_payment', 'verified_payment', 'refund',
                    'currency', 'entitlement', 'consent', 'withdraw_consent', 'retention', 'delete_account',
                    'mobile_number', 'verification_code', 'sign_in_or_create'}
        self.assertTrue(required <= {t['id'] for t in terms})
        for term in terms:
            with self.subTest(term=term['id']):
                self.assertEqual(set(term), {'id', 'group', 'en', 'fa', 'meaning'})
                self.assertTrue(all(isinstance(v, str) and v.strip() for v in term.values()))
                self.assertRegex(term['id'], r'^[a-z][a-z_]+$')
                self.assertRegex(term['fa'], r'[\u0600-\u06ff]')
                self.assertNotEqual(term['en'], term['fa'])
        self.assertIn('not-complete-production-resources', self.glossary['status'])
        self.assertIn('independent human, legal and provider approvals are not claimed', self.glossary['review'])

    def test_bilingual_messages_and_plural_placeholders_match(self):
        for key, values in self.glossary['messages'].items():
            with self.subTest(key=key):
                self.assertEqual(set(values), {'en', 'fa'})
                self.assertTrue(all(v.strip() for v in values.values()))
                self.assertEqual(re.findall(r'\{(\w+)\}', values['en']), re.findall(r'\{(\w+)\}', values['fa']))
        plurals = self.glossary['plurals']['sets.recorded_count']
        self.assertEqual((plurals['argument'], plurals['type']), ('count', 'nonnegative-integer'))
        for language in ('en', 'fa'):
            self.assertEqual(set(plurals[language]), {'one', 'other'})
            for message in plurals[language].values():
                self.assertEqual(re.findall(r'\{(\w+)\}', message), ['count'])
        self.assertEqual(self.cases['pluralCounts'], [
            {'count': 0, 'en': 'other', 'fa': 'one'},
            {'count': 1, 'en': 'one', 'fa': 'one'},
            {'count': 2, 'en': 'other', 'fa': 'other'},
        ])

    def test_locale_table_covers_overrides_regions_unsupported_and_malformed_tags(self):
        expected = [
            (None, 'fa', 'fa'), (None, 'fa-IR', 'fa'), (None, 'fa-AF', 'fa'),
            (None, 'FA_ir', 'fa'), (None, 'en-GB', 'en'), (None, 'ar-IR', 'en'),
            (None, 'de-DE', 'en'), (None, None, 'en'), (None, 'not_fa_locale!', 'en'),
            (None, 'fa-!', 'en'), ('en', 'fa-IR', 'en'), ('fa', 'fr-FR', 'fa'),
            ('fa-IR', 'en-US', 'en'), ('ar', 'fa-IR', 'fa'),
        ]
        self.assertEqual([(c['override'], c['system'], c['language']) for c in self.cases['localeResolution']], expected)
        for case in self.cases['localeResolution']:
            self.assertEqual(case['direction'], {'en': 'ltr', 'fa': 'rtl'}[case['language']])
            if case['override'] not in (None, 'en', 'fa'):
                self.assertEqual(case['warning'], 'invalid-override')

    def test_numeric_examples_are_consistent_without_claiming_an_app_parser(self):
        valid = self.cases['numericAccepted']
        for case in valid:
            with self.subTest(input=case['input']):
                self.assertIn(case['kind'], {'count', 'weight'})
                self.assertEqual(example_number(case['input'], case['kind']), case['canonical'])
                self.assertRegex(case['canonical'], r'^[0-9]+(?:\.[0-9]+)?$')
        self.assertTrue({'12', '۱۲', '١٢', '۱۲3', '۱۲٫۵', '١٢.٥'} <= {c['input'] for c in valid})
        for case in self.cases['numericRejected']:
            with self.subTest(input=case['input']), self.assertRaises(ValueError):
                example_number(case['input'], case['kind'])
        self.assertIn('12\n', {c['input'] for c in self.cases['numericRejected']})
        self.assertIn('documentation-review-examples-not-production-parser', self.cases['status'])

    def test_credentials_ids_and_user_text_are_not_normalized(self):
        examples = self.cases['neverNormalize']
        self.assertEqual({c['kind'] for c in examples}, {'challenge-id', 'token', 'id', 'user-text'})
        for case in examples:
            self.assertEqual(case['original'], case['preserved'])
            self.assertNotEqual(case['preserved'], case['preserved'].translate(DIGITS))
        for phrase in ('dedicated phone/code parsers', 'Never run numeric', 'remain exactly as authored', 'no automatic machine translation'):
            # Case-insensitive editorial checklist, not proof of runtime secret handling.
            self.assertIn(phrase.lower(), self.text.lower())

    def test_error_map_has_canonical_codes_valid_targets_and_safe_unknown_fallback(self):
        mapping = self.glossary['errorMap']
        self.assertEqual(len(mapping), len({m['code'] for m in mapping}))
        self.assertEqual({m['code'] for m in mapping}, {
            'UNAUTHENTICATED', 'FORBIDDEN', 'INVALID_PHONE_NUMBER', 'OTP_INVALID_OR_EXPIRED',
            'OTP_DELIVERY_UNAVAILABLE', 'OTP_RESEND_TOO_SOON', 'OTP_ATTEMPT_LIMIT', 'VALIDATION_FAILED',
            'REVISION_CONFLICT', 'INVITATION_UNAVAILABLE', 'RATE_LIMITED', 'MEDIA_UNAVAILABLE', 'NETWORK_UNCERTAIN',
        })
        for entry in mapping:
            self.assertRegex(entry['code'], r'^[A-Z_]+$')
            self.assertIn(entry['key'], self.glossary['messages'])
            self.assertEqual(entry['source'], 'client' if entry['code'] == 'NETWORK_UNCERTAIN' else 'server')
        self.assertEqual(self.glossary['unknownErrorKey'], 'errors.unexpected')
        self.assertIn(self.glossary['unknownErrorKey'], self.glossary['messages'])
        self.assertEqual(self.glossary['errorMapStatus'], 'proposed-not-implemented-api-schema')

    def test_catalog_fallback_is_only_marked_reviewed_english_not_missing_seed_acceptance(self):
        self.assertEqual(self.cases['catalogFallback'], [
            {'requested': 'fa', 'available': ['en', 'fa'], 'outcome': 'fa', 'marked': False},
            {'requested': 'fa', 'available': ['en'], 'outcome': 'en', 'marked': True},
            {'requested': 'fa', 'available': [], 'outcome': 'unavailable', 'marked': False},
            {'requested': 'en', 'available': ['fa'], 'outcome': 'unavailable', 'marked': False},
            {'requested': 'en', 'available': ['en', 'fa'], 'outcome': 'en', 'marked': False},
        ])
        self.assertIn('fail ingestion/seed validation', self.text)
        self.assertIn('No silent whole-UI English', self.text)
        self.assertIn('marked', self.text)

    def test_canonical_format_examples_preserve_values_time_currency_and_calendar(self):
        formats = self.cases['formatExamples']
        self.assertEqual(formats['weight'], {'canonicalKg': '12.5', 'en': '12.5 kg', 'fa': '۱۲٫۵ کیلوگرم'})
        self.assertEqual(formats['timer'], {'remainingSeconds': 45, 'en': '00:45', 'fa': '00:45'})
        self.assertEqual((formats['date']['calendar'], formats['date']['exampleZone']), ('gregory', 'UTC'))
        self.assertEqual(formats['date']['utc'], '2026-01-02T00:00:00Z')
        money = formats['money']
        self.assertEqual((money['minorUnits'], money['currency'], money['scale']), (1234, 'USD', 2))
        self.assertEqual((money['en'], money['fa']), ('12.34 USD', '۱۲٫۳۴ USD'))
        self.assertIn('Do not silently convert IRR to toman', self.text)

    def test_review_checklist_keeps_purchase_privacy_and_workout_meanings_distinct(self):
        # These checks keep review clauses present; they cannot certify translations.
        self.assertEqual(re.findall(r'^\| (LOC-\d{2}) ', self.text, re.M), [f'LOC-{i:02d}' for i in range(1, 9)])
        messages = self.glossary['messages']
        self.assertIn('No real money', messages['purchase.sandbox_notice']['en'])
        self.assertIn('هیچ مبلغ واقعی', messages['purchase.sandbox_notice']['fa'])
        self.assertIn('does not instantly erase', messages['privacy.withdrawal_notice']['en'])
        self.assertIn('فوراً پاک نمی‌کند', messages['privacy.withdrawal_notice']['fa'])
        terms = {t['id']: t for t in self.glossary['terms']}
        for first, second in [('program', 'session'), ('prescribed_set', 'recorded_set'), ('publish', 'assign')]:
            for lang in ('en', 'fa'):
                self.assertNotEqual(terms[first][lang], terms[second][lang])

    def test_runtime_matrix_and_preservation_are_requirements_not_claimed_results(self):
        self.assertEqual(self.cases['matrix'], {
            'targets': ['Android', 'Desktop', 'Web'], 'languages': ['en', 'fa'],
            'resolvedThemes': ['light', 'dark'], 'additionalModes': ['system'],
            'runtimeStatus': 'pending-implementation-and-real-target-evidence',
        })
        for phrase in ('dirty form/raw numeric', 'timer deadline', 'stable', 'request/clientSetId',
                       'fail validation in either language', 'first-party line AND branch', 'not a complete runtime'):
            self.assertIn(phrase, self.text)

    def test_duplicate_json_keys_are_rejected_and_links_and_text_are_clean(self):
        with self.assertRaises(ValueError):
            json.loads('{"en": "first", "en": "hidden"}', object_pairs_hook=unique_object)
        for name in ('localization.md', 'glossary.json', 'localization-cases.json'):
            path = DESIGN / name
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
