"""Static design contract/contrast checks, not product UI or coverage evidence."""
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import unittest
from urllib.parse import urlsplit, unquote

ROOT = Path(__file__).resolve().parents[2]
DESIGN = ROOT / 'docs/design'


def contrast(first, second):
    def luminance(color):
        channels = [int(color[i:i + 2], 16) / 255 for i in (1, 3, 5)]
        values = [v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4 for v in channels]
        return sum(a * b for a, b in zip(values, (0.2126, 0.7152, 0.0722)))
    light, dark = sorted((luminance(first), luminance(second)), reverse=True)
    return (light + 0.05) / (dark + 0.05)


class SheetParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.cases, self.ids, self.labels = {}, [], []

    def handle_starttag(self, tag, attributes):
        values = dict(attributes)
        if 'data-case' in values:
            self.cases[values['data-case']] = (values.get('lang'), values.get('dir'))
        if 'id' in values:
            self.ids.append(values['id'])
        if tag == 'label':
            self.labels.append(values.get('for'))


class VisualSpecTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tokens = json.loads((DESIGN / 'tokens.json').read_text())
        cls.text = (DESIGN / 'visual-spec.md').read_text()
        cls.sheet = (DESIGN / 'review-sheet.html').read_text()

    def test_contrast_formula_has_independent_extreme_and_failure_cases(self):
        self.assertAlmostEqual(contrast('#000000', '#FFFFFF'), 21)
        self.assertAlmostEqual(contrast('#34424C', '#34424C'), 1)
        self.assertLess(contrast('#FFFFFF', '#00C887'), 4.5)

    def test_semantic_text_and_control_pairs_pass_candidate_thresholds(self):
        for theme, values in self.tokens['themes'].items():
            for pairs, minimum in [('textPairs', 4.5), ('controlPairs', 3)]:
                for foreground, background in self.tokens[pairs]:
                    with self.subTest(theme=theme, pair=(foreground, background)):
                        self.assertGreaterEqual(contrast(values[foreground], values[background]), minimum)

    def test_all_four_layouts_have_correct_direction_and_unique_label_targets(self):
        parser = SheetParser()
        parser.feed(self.sheet)
        self.assertEqual(parser.cases, {f'{lang}-{theme}': (lang, direction)
                         for lang, direction in [('en', 'ltr'), ('fa', 'rtl')] for theme in ('light', 'dark')})
        self.assertEqual(len(parser.ids), len(set(parser.ids)))
        self.assertEqual(len(parser.labels), 8)
        self.assertTrue(set(parser.labels) <= set(parser.ids))
        self.assertNotIn('<script', self.sheet.lower())
        self.assertNotRegex(self.sheet, r'(?:src|href)=["\']https?://')
        self.assertIn('input::placeholder { color: var(--secondary); opacity: 1; }', self.sheet)

    def test_exact_reference_fingerprints_and_panel_counts_are_recorded(self):
        index = json.loads((DESIGN / 'references/index.json').read_text())
        self.assertEqual(index['binaryCopies'], 'not-committed-pending-redistribution-permission')
        references = index['references']
        self.assertEqual({r['id']: r['panels'] for r in references}, {'web': 4, 'mobile': 7})
        for reference in references:
            self.assertRegex(reference['sha256'], r'^[a-f0-9]{64}$')
            self.assertGreater(reference['width'], 0)
            self.assertGreater(reference['height'], 0)
        self.assertIn('sho…_bf634255', references[1]['originalPath'])
        self.assertEqual(len(re.findall(r'^\| Web 0[1-4] ', self.text, re.M)), 4)
        self.assertEqual(len(re.findall(r'^\| Mobile 0[1-7] ', self.text, re.M)), 7)

    def test_candidate_colors_in_review_sheet_match_tokens_and_are_not_baselines(self):
        properties = {'background': 'bg', 'surface': 'surface', 'foreground': 'fg',
                      'secondary': 'secondary', 'action': 'action', 'onAction': 'on-action',
                      'boundary': 'boundary', 'focus': 'focus'}
        for theme, values in self.tokens['themes'].items():
            rule = re.search(r'\.' + theme + r'\s*\{([^}]+)\}', self.sheet)
            self.assertIsNotNone(rule)
            actual = dict(re.findall(r'--([\w-]+):\s*(#[\da-fA-F]{6})', rule[1]))
            self.assertEqual(actual, {css: values[key] for key, css in properties.items()})
        self.assertIn('not-pixel-samples', self.tokens['status'])
        self.assertIn('No production baseline is accepted', self.text)
        self.assertGreaterEqual(self.tokens['minimumTarget'], 48)

    def test_timer_scales_with_text_instead_of_clipping_inside_a_fixed_ring(self):
        rule = re.search(r'\.timer\s*\{([^}]+)\}', self.sheet)[1]
        self.assertIn('inline-size: min(100%, 4.5em)', rule)
        self.assertIn('aspect-ratio: 1', rule)
        self.assertNotRegex(rule, r'(?<![\w-])(?:width|height):\s*\d+px')
        self.assertEqual(len(re.findall(r'<bdi dir="ltr">00:45</bdi>', self.sheet)), 4)

    def test_links_and_text_hygiene(self):
        for relative in ('visual-spec.md', 'tokens.json', 'references/index.json', 'review-sheet.html'):
            path = DESIGN / relative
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
