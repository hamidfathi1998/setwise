"""Check packaged catalog inputs; runtime behavior is tested by the Kotlin suites."""
import copy
import json
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
FILES = ROOT / 'shared/src/commonMain/composeResources/files'
PLACEHOLDER = re.compile(r'\{([a-z]+)\}')


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError('Duplicate catalog key: ' + key)
        result[key] = value
    return result


def manifest():
    source = (ROOT / 'shared/src/commonMain/kotlin/ir/hfathi/setwise/resources/UiText.kt').read_text()
    result = {}
    for line in source.splitlines():
        match = re.fullmatch(r'    \w+\("([a-z_.]+)"(.*)\)[,;]', line)
        if match:
            key, tail = match.groups()
            if key in result:
                raise ValueError('Duplicate manifest key: ' + key)
            result[key] = ({name for name in re.findall(r'"([a-z]+)" to ArgumentType\.', tail)},
                           'plural = true' in tail)
    if not result:
        raise ValueError('Required-key manifest was not found')
    return result


def validate(data, required):
    if set(data) != {'version', 'entries'} or type(data['version']) is not int or data['version'] != 1:
        raise ValueError('Invalid catalog version/shape')
    if set(data['entries']) != set(required):
        raise ValueError('Required-key mismatch')
    for key, (arguments, plural) in required.items():
        translations = data['entries'][key]
        if set(translations) != {'en', 'fa'}:
            raise ValueError('Invalid catalog languages')
        for translation in translations.values():
            forms = translation if plural else {'other': translation}
            if not isinstance(forms, dict) or set(forms) != ({'one', 'other'} if plural else {'other'}):
                raise ValueError('Invalid plural forms')
            for text in forms.values():
                if not isinstance(text, str) or not text.strip():
                    raise ValueError('Blank/non-text translation')
                if set(PLACEHOLDER.findall(text)) != arguments or re.search(r'[{}]', PLACEHOLDER.sub('', text)):
                    raise ValueError('Invalid named arguments')


class UiCatalogInputTests(unittest.TestCase):
    def setUp(self):
        self.data = json.loads((FILES / 'ui-strings.json').read_text(), object_pairs_hook=unique_object)
        self.required = manifest()

    def test_required_key_inventory_languages_arguments_and_plural_forms(self):
        validate(self.data, self.required)
        # Independent anchors prevent accidentally accepting an empty/partial inventory reader.
        self.assertTrue({'video.android.title', 'video.browser.title', 'video.desktop.title', 'video.play',
                         'video.media_description', 'validation.field', 'state.empty', 'state.loading',
                         'preferences.language_choice', 'sets.recorded_count'} <= set(self.required))
        self.assertEqual(self.required['validation.field'], ({'field', 'reason'}, False))
        self.assertEqual(self.required['sets.recorded_count'], ({'count'}, True))

    def test_missing_extra_and_third_language_keys_fail(self):
        for language in ('en', 'fa'):
            bad = copy.deepcopy(self.data)
            del bad['entries']['video.play'][language]
            with self.assertRaises(ValueError):
                validate(bad, self.required)
        for change in ('missing', 'extra', 'third-language'):
            bad = copy.deepcopy(self.data)
            if change == 'missing':
                del bad['entries']['video.play']
            elif change == 'extra':
                bad['entries']['unused.key'] = {'en': 'unused', 'fa': 'بلااستفاده'}
            else:
                bad['entries']['video.play']['ar'] = 'third'
            with self.assertRaises(ValueError):
                validate(bad, self.required)

    def test_blank_bad_arguments_and_missing_plural_forms_fail(self):
        for language in ('en', 'fa'):
            for text in ('', ' ', 1, '{extra}', '{{language}', '{language} }'):
                bad = copy.deepcopy(self.data)
                bad['entries']['preferences.language_choice'][language] = text
                with self.assertRaises(ValueError):
                    validate(bad, self.required)
            for category in ('one', 'other'):
                bad = copy.deepcopy(self.data)
                del bad['entries']['sets.recorded_count'][language][category]
                with self.assertRaises(ValueError):
                    validate(bad, self.required)

    def test_duplicate_keys_fail_even_when_the_last_value_would_be_valid(self):
        with self.assertRaises(ValueError):
            json.loads('{"en":"hidden","en":"last"}', object_pairs_hook=unique_object)

    def test_critical_fallback_and_plural_copy_matches_existing_reviewed_contracts(self):
        errors = json.loads((FILES / 'api-errors.json').read_text(), object_pairs_hook=unique_object)
        glossary = json.loads((ROOT / 'docs/design/glossary.json').read_text(), object_pairs_hook=unique_object)
        self.assertEqual(self.data['entries']['errors.unexpected'], errors['clientErrors']['UNKNOWN'])
        for language in ('en', 'fa'):
            self.assertEqual(self.data['entries']['sets.recorded_count'][language],
                             glossary['plurals']['sets.recorded_count'][language])
        self.assertIn('No video or network connection', self.data['entries']['video.simulation']['en'])
        self.assertIn('not workout content', self.data['entries']['video.public_sample_notice']['en'])

    def test_catalog_text_is_utf8_clean_and_has_no_remote_resource_dependency(self):
        raw = (FILES / 'ui-strings.json').read_bytes()
        text = raw.decode('utf-8')
        self.assertTrue(raw.endswith(b'\n'))
        self.assertNotIn(b'\r', raw)
        self.assertTrue(all(line == line.rstrip() for line in text.splitlines()))
        self.assertNotIn('https://', text)


if __name__ == '__main__':
    unittest.main()
