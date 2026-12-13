"""Phone-auth specification and static worksheet checks, not product OTP security."""
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import unittest
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parents[2]
DIGITS = str.maketrans('۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩', '01234567890123456789')


class AuthSheetParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.stack = []
        self.steps = {}

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag not in {'input', 'meta', 'link', 'br', 'hr', 'img'}:
            self.stack.append((tag, attrs))
        case = next((a['data-case'] for _, a in reversed(self.stack) if 'data-case' in a), None)
        step = next((a['data-auth-step'] for _, a in reversed(self.stack) if 'data-auth-step' in a), None)
        if case and step:
            record = self.steps.setdefault((case, step), {'inputs': [], 'buttons': 0})
            if tag == 'input':
                record['inputs'].append(attrs)
            elif tag == 'button':
                record['buttons'] += 1

    def handle_endtag(self, tag):
        for index in range(len(self.stack) - 1, -1, -1):
            if self.stack[index][0] == tag:
                del self.stack[index:]
                break


class PhoneAuthContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.text = (ROOT / 'docs/authentication.md').read_text()
        cls.cases = json.loads((ROOT / 'docs/authentication-cases.json').read_text())
        cls.sheet = (ROOT / 'docs/design/review-sheet.html').read_text()
        cls.glossary = json.loads((ROOT / 'docs/design/glossary.json').read_text())

    def test_first_step_is_mobile_only_with_a_separate_string_code_step(self):
        parser = AuthSheetParser()
        parser.feed(self.sheet)
        cases = {f'{language}-{theme}' for language in ('en', 'fa') for theme in ('light', 'dark')}
        self.assertEqual(set(parser.steps), {(case, step) for case in cases for step in ('phone', 'code')})
        for case in cases:
            with self.subTest(case=case):
                phone, code = (parser.steps[(case, step)] for step in ('phone', 'code'))
                self.assertEqual(len(phone['inputs']), 1)
                self.assertEqual(phone['buttons'], 1)
                self.assertEqual(phone['inputs'][0]['type'], 'tel')
                self.assertEqual(phone['inputs'][0]['autocomplete'], 'tel')
                self.assertEqual(phone['inputs'][0]['dir'], 'ltr')
                self.assertEqual(len(code['inputs']), 1)
                self.assertEqual(code['buttons'], 3)
                self.assertEqual(code['inputs'][0]['type'], 'text')
                self.assertEqual(code['inputs'][0]['inputmode'], 'numeric')
                self.assertEqual(code['inputs'][0]['autocomplete'], 'one-time-code')
                self.assertEqual(code['inputs'][0]['dir'], 'ltr')
        self.assertNotRegex(self.sheet, r'type=["\'](?:email|password|number)["\']')
        self.assertNotIn('<script', self.sheet.lower())
        self.assertNotRegex(self.sheet, r'(?i)\bon(?:click|submit|input)\s*=')
        self.assertIn('no SMS send', self.sheet)

    def test_new_and_existing_number_outcomes_require_verified_phone(self):
        self.assertEqual(self.cases['method'], 'mobile_sms_otp')
        self.assertEqual(self.cases['firstStepFields'], ['mobileNumber'])
        self.assertEqual(self.cases['steps'], ['phone', 'code', 'role_gate'])
        self.assertEqual(self.cases['accountCreation'], 'only-after-successful-server-verification')
        self.assertEqual(self.cases['roleAssignment'], 'server-owned-not-phone-possession')
        flows = {c['case']: c for c in self.cases['flowCases']}
        self.assertEqual(flows['verified-existing-number']['newAccounts'], 0)
        self.assertEqual(flows['verified-new-number']['newAccounts'], 1)
        self.assertEqual(flows['request-code-only']['newAccounts'], 0)
        self.assertEqual(flows['parallel-new-number-verification']['newAccounts'], 1)
        self.assertIsNone(flows['verification-response-lost']['newAccounts'], 'Unknown outcome is not zero accounts')
        self.assertEqual(set(self.cases['forbidBeforeVerification']), {
            'accountCreation', 'sessionCreation', 'roleGrant', 'isRegisteredDisclosure', 'rawCodeResponse',
        })

    def test_failure_and_race_review_cases_are_not_omitted(self):
        flows = self.cases['flowCases']
        self.assertEqual([c['id'] for c in flows], [f'AUTH-{i:02d}' for i in range(1, 13)])
        expected = {
            'wrong-or-expired-code', 'consumed-or-wrong-phone-challenge', 'parallel-new-number-verification',
            'resend-old-code-race', 'change-number-late-response', 'delivery-failure-or-budget-limit',
            'verification-response-lost', 'language-or-theme-change', 'verified-existing-number-without-role',
        }
        self.assertTrue(expected <= {c['case'] for c in flows})
        self.assertTrue(all(c['outcome'].strip() for c in flows))
        for phrase in ('single-use challenges', 'SIM-swap', 'recycled-number', 'delivery callback',
                       'before verification', 'keyed verifier', 'CSRF', 'global provider budget',
                       'within that auth flow', 'code possession'):
            # Editorial checklist only; these clauses are not an implemented defense.
            self.assertIn(phrase.lower(), self.text.lower())

    def test_phone_examples_are_canonical_without_claiming_a_number_library(self):
        examples = self.cases['phoneExamples']
        self.assertEqual(examples['canonical'], '+447700900123')
        self.assertIn('fictional', examples['notice'])
        for value in examples['equivalentInternationalInputs']:
            self.assertEqual(value.translate(DIGITS), examples['canonical'])
        self.assertEqual(examples['missingCountryContext']['outcome'], 'require-explicit-country-context')
        self.assertIn('approved country/', self.text)
        self.assertIn('A regex', self.text)
        self.assertIn('at most 15 digits', self.text)

    def test_code_examples_preserve_leading_zeros_and_reject_number_formatting(self):
        examples = self.cases['codeExamples']
        self.assertIs(examples['preserveLeadingZeros'], True)
        self.assertEqual(examples['canonical'], '001234')
        self.assertIn('real length comes from approved server policy', examples['notice'])
        # A test-only lexical oracle, not the future app code parser or policy.
        pattern = rf'[0-9]{{{len(examples["canonical"])}}}'
        for value in examples['equivalentInputs']:
            self.assertEqual(value.strip(' \t').translate(DIGITS), '001234')
        for value in examples['rejectInputs']:
            self.assertIsNone(re.fullmatch(pattern, value.strip(' \t').translate(DIGITS)), value)
        self.assertNotEqual(examples['canonical'], str(int(examples['canonical'])))

    def test_provider_and_numeric_policy_are_gates_not_approved_defaults(self):
        self.assertIs(self.cases['productionApproved'], False)
        self.assertEqual(set(self.cases['requiredPolicy']), {
            'supportedCountries', 'smsProvider', 'otpLength', 'otpTtlSeconds', 'maxVerifyAttempts',
            'resendCooldownSeconds', 'perPhoneRateLimit', 'perIpRateLimit', 'globalSendLimit',
            'providerBudgetCap', 'phoneChangeAndRecovery',
        })
        self.assertIn('No real SMS', self.text)
        self.assertIn('not implemented backend', self.text)
        self.assertIn('fake delivery', self.text)
        self.assertIn('never an unverified production-login', self.text)

    def test_phone_and_challenge_state_survive_presentation_changes_without_sending(self):
        self.assertEqual(set(self.cases['preserveOnPreferenceChange']), {
            'route', 'phoneNumber', 'challengeId', 'challengeRevision', 'resendDeadline',
            'pendingInvitation', 'requestIdentity',
        })
        matrix = self.cases['matrix']
        self.assertEqual(matrix['targets'], ['Android', 'Desktop', 'Web'])
        self.assertEqual(matrix['languages'], ['en', 'fa'])
        self.assertEqual(matrix['themes'], ['light', 'dark'])
        self.assertTrue({'System', 'compact', 'wide', 'keyboard', 'largerText'} <= set(matrix['additional']))
        self.assertIn('verify automatically on a preference switch', self.text)

    def test_bilingual_auth_terms_and_errors_replace_email_password_copy(self):
        terms = {t['id']: t for t in self.glossary['terms']}
        self.assertEqual((terms['mobile_number']['en'], terms['mobile_number']['fa']), ('Mobile number', 'شماره موبایل'))
        self.assertEqual((terms['verification_code']['en'], terms['verification_code']['fa']), ('Verification code', 'کد تأیید'))
        self.assertEqual(terms['sign_in_or_create']['fa'], 'ورود یا ساخت حساب')
        self.assertNotIn('errors.credentials', self.glossary['messages'])
        self.assertNotIn('INVALID_CREDENTIALS', {m['code'] for m in self.glossary['errorMap']})
        for key in ('errors.phone', 'errors.verification', 'errors.delivery', 'errors.resend'):
            self.assertEqual(set(self.glossary['messages'][key]), {'en', 'fa'})
        for language in ('en', 'fa'):
            self.assertEqual(re.findall(r'\{(\w+)\}', self.glossary['messages']['errors.resend'][language]), ['seconds'])

    def test_superseded_positive_requirements_do_not_survive_in_current_contracts(self):
        paths = ['project-brief.md', 'product-v1.md', 'security-model.md', 'design/README.md',
                 'design/wireflows.md', 'design/visual-spec.md']
        obsolete = ['retain email/password scope', 'Keep email/password authentication', 'use approved email/password',
                    'No SMS branch', 'secure password hashing', 'Hash passwords with']
        for name in paths:
            text = (ROOT / 'docs' / name).read_text()
            for phrase in obsolete:
                self.assertNotIn(phrase, text, name)
        self.assertIn('SW-005C', self.text)
        self.assertIn('one **mobile number -> SMS verification code -> existing or new account**', self.text)
        self.assertIn('[authentication contract](authentication.md)', (ROOT / 'docs/project-brief.md').read_text())

    def test_new_document_links_and_text_are_clean(self):
        for name in ('authentication.md', 'authentication-cases.json'):
            path = ROOT / 'docs' / name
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
