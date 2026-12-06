"""Validate the planned wireflow graph; not real UI/navigation test coverage."""
import json
from pathlib import Path
import re
import unittest
from urllib.parse import urlsplit, unquote

ROOT = Path(__file__).resolve().parents[2]
DOC = ROOT / 'docs/design/wireflows.md'
GRAPH = ROOT / 'docs/design/wireflows.json'


class WireflowTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.graph = json.loads(GRAPH.read_text(encoding='utf-8'))
        cls.text = DOC.read_text(encoding='utf-8')

    def test_inventory_defines_inputs_exits_and_nonempty_failure_states(self):
        screens = self.graph['screens']
        expected = {'landing', 'auth', 'auth_code', 'role_gate', 'coach_home', 'roster', 'join', 'library', 'exercise',
                    'builder', 'assignment', 'athlete_home', 'day', 'session', 'timer', 'summary', 'reports', 'settings', 'progress'}
        self.assertEqual({s['id'] for s in screens}, expected)
        self.assertEqual(len(screens), len(expected))
        self.assertEqual(set(self.graph['stateGroups']), {'loading', 'empty', 'error', 'ready'})
        for screen in screens:
            with self.subTest(screen=screen['id']):
                self.assertTrue(screen['inputs'])
                self.assertTrue(screen['exits'])
                self.assertTrue(screen['empty'].strip())
                self.assertTrue(screen['failure'].strip())

    def test_graph_has_no_dangling_exits_and_every_node_is_reachable(self):
        screens = {s['id']: s for s in self.graph['screens']}
        for screen in screens.values():
            self.assertTrue(set(screen['exits']) <= set(screens))
        reachable, pending = set(), [self.graph['entry']]
        while pending:
            node = pending.pop()
            if node not in reachable:
                reachable.add(node)
                pending.extend(screens[node]['exits'])
        self.assertEqual(reachable, set(screens))

    def test_sensitive_transitions_have_explicit_guards_and_progress_is_r2(self):
        guards = self.graph['guards']
        self.assertEqual(guards['auth_code.role_gate'], ['phoneChallengeVerifiedAndConsumed', 'serverSessionEstablished'])
        self.assertEqual(next(s['exits'] for s in self.graph['screens'] if s['id'] == 'auth'), ['auth_code', 'landing'])
        self.assertEqual(guards['session.summary'], ['completionConfirmedByServer'])
        self.assertIn('matchingActiveLink', guards['assignment.deliver'])
        self.assertIn('publicationConfirmed', guards['builder.assignment'])
        self.assertIn('deduplicatedStart', guards['day.session'])
        self.assertEqual(self.graph['r1Hidden'], ['progress'])
        self.assertEqual(guards['athlete_home.progress'], ['R2Enabled'])
        self.assertEqual(next(s['scope'] for s in self.graph['screens'] if s['id'] == 'progress'), 'R2')

    def test_review_matrix_and_preference_invariants_cover_the_contract(self):
        matrix = self.graph['reviewMatrix']
        self.assertEqual(set(matrix['targets']), {'Android', 'Desktop', 'Web'})
        self.assertEqual(matrix['languages'], {'en': 'ltr', 'fa': 'rtl'})
        self.assertEqual(set(matrix['resolvedThemes']), {'light', 'dark'})
        self.assertEqual(set(matrix['widths']), {'compact', 'wide'})
        self.assertTrue({'keyboardOnly', 'longText', 'networkFailure', 'SystemPersistence'} <= set(matrix['additional']))
        self.assertEqual(set(self.graph['preserveOnPreferenceChange']), {
            'route', 'dirtyForm', 'canonicalValues', 'sessionId', 'clientSetId', 'requestIdentity', 'timerDeadline',
        })
        settings = next(s for s in self.graph['screens'] if s['id'] == 'settings')
        self.assertTrue({'auth', 'builder', 'session'} <= set(settings['exits']))

    def test_review_cases_and_directions_are_explicit_not_runtime_claims(self):
        rows = re.findall(r'^\| (WF-\d{2}) ([^|]+) \| ([^|]+) \|$', self.text, re.M)
        self.assertEqual(len(rows), 8)
        self.assertEqual({row[0] for row in rows}, {f'WF-{i:02d}' for i in range(1, 9)})
        self.assertEqual(self.graph['status'], 'wireflow-contract-not-implemented-ui')
        for phrase in ('bottom navigation', 'side navigation', 'dirty editor', 'not runtime/screenshot acceptance', 'PNG mark'):
            self.assertIn(phrase, self.text)

    def test_links_and_hygiene(self):
        for path in (DOC, GRAPH, ROOT / 'docs/design/README.md'):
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
