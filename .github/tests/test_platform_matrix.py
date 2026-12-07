"""Check the SW-007 evidence document; these are not platform runtime tests."""

from pathlib import Path
import re
import unittest
from urllib.parse import unquote, urlsplit


ROOT = Path(__file__).resolve().parents[2]
DOCUMENT = ROOT / "docs/platform-matrix.md"


class PlatformMatrixTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.text = DOCUMENT.read_text(encoding="utf-8")

    def test_actual_test_groups_have_explicit_counts_and_no_hidden_skips(self):
        table = self.text.split("| Runner | Tests | Failures | Errors | Skipped |\n", 1)[1].split("\n\n", 1)[0]
        rows = re.findall(r"^\| ([^|]+) \| (\d+) \| (\d+) \| (\d+) \| (\d+) \|$", table, re.M)
        self.assertEqual(rows, [
            ("Android host", "2", "0", "0", "0"),
            ("Desktop JVM", "2", "0", "0", "0"),
            ("Web JS / ChromeHeadless", "2", "0", "0", "0"),
            ("Web Wasm / ChromeHeadless", "2", "0", "0", "0"),
            ("Android device / Genymotion API 35", "1", "0", "0", "0"),
        ])
        self.assertEqual(sum(int(row[1]) for row in rows), 9)
        self.assertIn("9 scaffold arithmetic tests", self.text)
        self.assertIn("not workout", self.text)
        self.assertIn("222 actionable", self.text)

    def test_baseline_versions_inputs_and_prerequisite_are_identifiable(self):
        for row in (
            "| Gradle wrapper | 9.9.3;", "| Kotlin / Compose compiler plugin | 2.4.21 / 2.4.21 |",
            "| Compose Multiplatform / Material3 | 1.13.0 / 1.13.0 |",
            "| Android Gradle Plugin | 9.3.1 |", "| Android compile / minimum / target SDK | 37.1 / 24 / 37 |",
        ):
            with self.subTest(version=row):
                self.assertIn(row, self.text)
        self.assertRegex(self.text, r"Base commit: `[0-9a-f]{40}`")
        self.assertRegex(self.text, r"SW-006 SHA-256:\s+`[0-9a-f]{64}`")
        self.assertRegex(self.text, r"Completion base commit: `[0-9a-f]{40}`")
        self.assertIn("not counted as a new run", self.text)
        self.assertIn("no prerequisite", self.text)
        self.assertIn("local SDK configuration", self.text)
        self.assertIn("not copied", self.text)

    def test_commands_cover_host_browser_device_and_build_outputs(self):
        for task in (
            ":shared:testAndroidHostTest", ":shared:jvmTest", ":shared:jsTest",
            ":shared:wasmJsTest", ":shared:connectedAndroidDeviceTest",
            ":androidApp:assembleDebug", ":desktopApp:packageUberJarForCurrentOS",
            ":webApp:jsBrowserDistribution", ":webApp:wasmJsBrowserDistribution",
        ):
            with self.subTest(task=task):
                self.assertIn(task, self.text)
        for flag in ("--no-build-cache", "--no-configuration-cache", "--rerun-tasks"):
            self.assertIn(flag, self.text)
        self.assertIn('ANDROID_SERIAL=127.0.0.1:6555', self.text)
        self.assertIn('install -r', self.text)
        self.assertIn('shell am start -W', self.text)
        self.assertIn('python3 -m http.server 8047 --bind 127.0.0.1', self.text)
        self.assertIn('python3 -m http.server 8048 --bind 127.0.0.1', self.text)

    def test_runtime_inventory_distinguishes_artifacts_from_execution(self):
        table = self.text.split("| Target | Built artifact | Runtime observation |\n", 1)[1].split("\n\n", 1)[0]
        rows = re.findall(r"^\| (Android|Desktop macOS arm64|Web JS|Web Wasm) \| ([^|]+) \| ([^|]+) \|$", table, re.M)
        self.assertEqual({row[0] for row in rows}, {"Android", "Desktop macOS arm64", "Web JS", "Web Wasm"})
        self.assertEqual(len(rows), 4)
        for target, artifact, observation in rows:
            with self.subTest(target=target):
                self.assertTrue(artifact.strip())
                self.assertTrue(observation.strip())
        self.assertIn("installed-app", self.text)
        self.assertIn("native input/accessibility permission was not granted or claimed", self.text)
        self.assertIn("failed run is retained", self.text)
        matrix = self.text.split(
            "| Rendering target | en/light | en/dark | fa/light | fa/dark | Executed states |\n", 1
        )[1].split("\n\n", 1)[0]
        rendering_rows = re.findall(
            r"^\| ([^|]+) \| (PASS) \| (PASS) \| (PASS) \| (PASS) \| ([^|]+) \|$",
            matrix, re.M,
        )
        self.assertEqual([row[0] for row in rendering_rows], [
            "Android / Genymotion API 35", "Desktop / macOS arm64",
            "Web JS / Chrome 158", "Web Wasm / Chrome 158",
        ])
        self.assertEqual([row[-1] for row in rendering_rows], [
            "4 compact", "8 wide/compact", "8 wide/compact", "8 wide/compact",
        ])
        for result in ("android-rendering-result.json", "desktop-rendering-result.json",
                       "web-js-rendering-result.json", "web-wasm-rendering-result.json"):
            self.assertIn(result, self.text)
        self.assertIn("The failed runs remain failed evidence", self.text)

    def test_scope_retains_unverified_release_and_measurement_boundaries(self):
        for phrase in (
            "public iOS", "Full Xcode/`simctl` is unavailable", "not a workout feature",
            "Both `js { browser() }` and `wasmJs { browser() }` remain configured",
            "WasmGC", "exception handling", "Windows/Linux", "100% first-party line AND",
            "not a modification to", "shipped `App.kt`", "No percentage",
        ):
            with self.subTest(boundary=phrase):
                self.assertIn(phrase, self.text)

    def test_links_and_document_text_are_valid(self):
        data = DOCUMENT.read_bytes()
        self.assertTrue(data.endswith(b"\n"))
        self.assertNotIn(b"\r", data)
        self.assertNotIn("\ufffd", self.text)
        self.assertTrue(all(line == line.rstrip() for line in self.text.splitlines()))
        for destination in re.findall(r"\[[^\]]*\]\(([^)]+)\)", self.text):
            url = urlsplit(destination)
            if not url.scheme and not url.netloc:
                with self.subTest(link=destination):
                    self.assertTrue((DOCUMENT.parent / unquote(url.path)).exists())


if __name__ == "__main__":
    unittest.main()
