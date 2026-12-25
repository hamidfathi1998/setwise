"""Check packaged catalog inputs; runtime behavior is tested by the Kotlin suites."""
import copy
import hashlib
import json
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
FILES = ROOT / 'shared/src/commonMain/composeResources/files'
PLACEHOLDER = re.compile(r'\{([a-z]+)\}')
KOTLIN_TOKEN = re.compile(r'//[^\n]*|/\*.*?\*/|""".*?"""|"(?:\\.|[^"\\])*"', re.S)

# Reviewed non-prose values only. New UI literals need a catalog key, not a broad exception.
MACHINE_LITERALS = {
    'VideoLabApp.kt': {'"fa"'},
    'VideoPlayerLabels.kt': {'"language"', '"appearance"', '"position"', '"duration"'},
    'VideoPlayerScreen.kt': {'"https://media.example.test/sample.mp4"'},
    'UiFont.kt': {'"font/vazirmatn.ttf"', '"font/notosansarabic.ttf"'},
    'UiFont.android.kt': {'"file:///android_asset/"'},
    'main.kt': {'"app"', '"lang"', '"dir"', '"rtl"', '"ltr"'},
    'BrowserFontFailure.kt': {
        '"div"', '"role"', '"alert"', '"lang"', '"dir"', '"rtl"', '"ltr"',
        '"system-ui, sans-serif"', '"1rem"', '"1.6"', '"CanvasText"', '"Canvas"',
        '"16px"', '"border-box"', '"auto"', '"overflow"', '"color-scheme"', '"light dark"',
    },
    'DesktopVideoPlayerLab.kt': {
        '"https://media.w3.org/2010/05/sintel/trailer.mp4"',
        '"https://media.w3.org/2010/05/sintel/trailer.ogv"',
        '"https://media.w3.org/2010/05/sintel/setwise-missing-sample.mp4"', '"invalid"',
    },
    'WebVideoPlayerLab.kt': {
        '"https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"',
        '"https://media.w3.org/2010/05/sintel/trailer.mp4"',
        '"https://raw.githubusercontent.com/mdn/interactive-examples/main/LICENSE"',
        '"https://interactive-examples.mdn.mozilla.net/media/cc0-videos/setwise-missing.mp4"',
        '"visibilitychange"', '"pagehide"', '"div"', '"dir"', '"ltr"', '"aria-label"', '"lang"',
        '"invalid"', '"document.visibilityState === \'hidden\'"',
    },
}


def ui_literals(source):
    """A conservative lexical guard, not a Kotlin parser or proof of arbitrary data flow."""
    return {match.group() for match in KOTLIN_TOKEN.finditer(source) if match.group().startswith('"')}


def production_kotlin():
    for module in ('shared', 'androidApp', 'desktopApp', 'webApp'):
        for path in (ROOT / module / 'src').rglob('*.kt'):
            source_set = path.relative_to(ROOT / module / 'src').parts[0]
            if source_set == 'main' or source_set.endswith('Main'):
                yield path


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

    def test_ui_sources_do_not_reintroduce_inline_copy(self):
        checked = set()
        for path in production_kotlin():
            source = path.read_text()
            if ('@Composable' not in source and path.name not in ('VideoPlayerLabels.kt', 'main.kt')
                    and not re.search(r'\b(?:PlayerButton|LabButton)\s*\(|contentDescription\s*=', source)):
                continue
            allowed = MACHINE_LITERALS.get(path.name, set())
            # A nonlocalized OS-shell brand is identical in both languages; it is not app copy.
            if path.relative_to(ROOT).as_posix() == 'desktopApp/src/main/kotlin/ir/hfathi/setwise/main.kt':
                allowed = {'"SetWise"'}
            self.assertFalse(ui_literals(source) - allowed, str(path.relative_to(ROOT)))
            checked.add(path.name)
        self.assertTrue({'VideoLabApp.kt', 'VideoPlayerLabels.kt', 'VideoPlayerScreen.kt',
                         'AndroidVideoPlayerLab.kt', 'DesktopVideoPlayerLab.kt', 'WebVideoPlayerLab.kt'} <= checked)

    def test_inline_guard_rejects_visible_accessible_and_indirect_copy(self):
        for source in ('Text("New inline copy")', 'contentDescription = "Untranslated"',
                       'val title = "متن تازه"; Text(title)', 'Text("""Multiline\ncopy""")'):
            self.assertTrue(ui_literals(source) - MACHINE_LITERALS['VideoLabApp.kt'])
        self.assertEqual(ui_literals('// Text("comment")\n/* "comment" */ Text(labels.play)'), set())

    def test_actual_ui_resource_references_exist_in_the_manifest(self):
        source = (ROOT / 'shared/src/commonMain/kotlin/ir/hfathi/setwise/resources/UiText.kt').read_text()
        symbols = set(re.findall(r'^    (\w+)\("[a-z_.]+"', source, re.M))
        used = set()
        for path in production_kotlin():
            used.update(re.findall(r'\bUiText\.(\w+)', path.read_text()))
        used.discard('entries')
        self.assertFalse(used - symbols)
        self.assertTrue({'VideoPlay', 'AndroidVideoTitle', 'BrowserVideoTitle', 'DesktopVideoTitle',
                         'FontFallbackNotice', 'LanguageChoice', 'AppearanceChoice'} <= used)

    def test_bundled_font_bytes_licenses_and_remote_fallback_policy(self):
        resources = FILES.parent
        for name, digest, copyright_text in (
                ('vazirmatn', '696249a2c74b39ffdef55de4df2809c5b639d3ff80d618d8160a095d2fd49dca', 'Copyright'),
                ('notosansarabic', '63111b5b2e074dd48cc67692e0a2726d86ee94c1c37fe8598257b7b4e87e869e',
                 'Copyright 2022 The Noto Project Authors')):
            self.assertEqual(hashlib.sha256((resources / 'font' / (name + '.ttf')).read_bytes()).hexdigest(), digest)
            license_text = (FILES / (name + '-OFL.txt')).read_text()
            self.assertIn(copyright_text, license_text)
            self.assertIn('SIL OPEN FONT LICENSE Version 1.1', license_text)
            self.assertIn('PERMISSION & CONDITIONS', license_text)
        startup = (ROOT / 'webApp/src/webMain/kotlin/ir/hfathi/setwise/main.kt').read_text()
        self.assertRegex(startup, r'fontFallbackUrl\s*=\s*null')


if __name__ == '__main__':
    unittest.main()
