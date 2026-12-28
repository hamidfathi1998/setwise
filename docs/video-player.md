# Shared video player contract (SW-008)

This feasibility lab introduces a platform-independent `VideoPlayerPort`, an observable
immutable `VideoState`, a deterministic `FakeVideoPlayer` and shared Compose controls.
It opens no media, makes no media request and claims no Android/Desktop/browser
decoder implementation. Actual adapters belong to SW-009, SW-010 and SW-011; see
[R1-03](product-v1.md#r1-03--exercise-library-and-video) and the
[testing strategy](testing-strategy.md).

SW-009 adds a separate [Android real-playback lab](android-video.md) through an
optional composable slot. The default shared fake and its deterministic controls
remain available; Desktop/Web do not gain a decoder from the Android implementation.
SW-010 adds the corresponding [Desktop real-playback lab](desktop-video.md) with
its own OpenJFX adapter. SW-011 adds a separate [Web HTML video lab](web-video.md)
for JS and Wasm; the deterministic shared fake remains available on every target.

## Ownership and state

An adapter confines commands, callbacks and state publication to the UI thread.
`StateFlow` is read-only to consumers. Do not mutate a platform player concurrently
from arbitrary background callbacks; marshal them to its owner first.

| State | Entry | Permitted result |
| --- | --- | --- |
| Idle | New owned player | Prepare -> Preparing or InvalidSource error |
| Preparing | Valid source; no autoplay | Current completion -> Paused at zero; current failure -> Error |
| Paused | Prepared media, pause or seek from Ended | Play -> Playing; bounded seek retains pause |
| Playing | Explicit play | Pause/background -> Paused; seek/manual clock -> Playing or Ended |
| Ended | Position reaches duration | Play replays from zero; seek before end -> Paused |
| Error | Invalid source or typed adapter failure | Valid-source retry -> new Preparing generation; new source may replace it |
| Disposed | Release or navigation away | Terminal; all subsequent commands/callbacks have no effect |

`prepare` supersedes the prior source and resets position/duration/error. Native
adapters must release the old source's resources and discard callbacks for an old
generation. The fake's monotonically increasing `preparationId` exercises that
boundary: callbacks take the ID from the request they represent, never the current
ID at callback-delivery time. A duplicate ready callback outside Preparing is ignored.
There is no autoplay after prepare, retry, foreground return or preference changes.

Durations must be positive. Seeking clamps to zero/duration; reaching duration means
Ended even while paused. `advanceBy` is a fake-only manually supplied elapsed duration,
not a real clock or rest timer. Negative/zero elapsed time has no effect; saturation
prevents overflow. Retry after invalid input cannot replay an earlier valid source.
Repeated release/navigation cleanup runs once. A returned screen owns a fresh player.

## Source and privacy boundary

`VideoSource.parse` accepts absolute HTTPS addresses with ASCII DNS/IPv4 host labels
and optional port 1–65535. Reject empty/invalid hosts/ports, credentials, fragments,
backslashes, whitespace/control characters and malformed percent escapes. Unicode
host/path input must already be encoded; IPv6, local files and cleartext HTTP require
a future explicit source policy. Signed path/query bytes are preserved unchanged.

This structural check is not authorization, an SSRF filter, a network probe or codec
validation. Real adapters receive only backend-authorized, short-lived media sources
under the [security contract](security-model.md). Never put an opaque URL in an error,
state label, trace or analytics payload. `VideoSource.toString()` is redacted; failures
are stable `InvalidSource`, `Unavailable`, `UnsupportedMedia` or `PlaybackDenied` codes. Server/native
error prose and credentials are not shown to the user. Refresh of an expired URL
belongs to the authorized repository, not an unbounded player retry loop.

## Shared screen and deterministic fake

The current app entry point opens a clearly labelled simulation lab. Open it, prepare
the sample and explicitly complete preparation, then play/pause, seek to start,
advance the manual clock, simulate failure, retry or release. Back disposes the
current player. Reopening creates Idle, not a revived disposed instance. Manual fake
completion and failure buttons are development tools, not a video playback promise.

`VideoPlayerScreen` accepts the port, a catalog-backed `VideoPlayerLabels` projection, semantic
`VideoPlayerColors`, a back callback and a composable media surface. The media slot
always uses LTR without a scale/rotation transform; surrounding controls follow the
chosen UI direction. Its ASCII `A -> B` marker makes orientation review observable
using glyphs present in the bundled font. Time
values also remain LTR. State announcements use a polite live region rather than
announcing every position change; buttons use their localized visible names.

The lab provides English/Persian copy for every phase, failure and action through the
validated [shared UI catalogs](ui-resources.md), including the Android, Desktop and
browser-specific controls and media descriptions. Invalid catalogs render only the
selected-language bootstrap failure surface, never a partially translated player.
Changing language or appearance preserves player identity, phase and position.
Android, Desktop and Web restore the [saved language](ui-resources.md#language-preferences)
before the first localized content. The System/Light/Dark choice and playback
position are temporary. `ON_STOP` pauses; leaving the composable
releases through `DisposableEffect`. Actual OS lifecycle/resource behavior still
requires each real native/browser adapter.

The bundled, unmodified Vazirmatn font reuses the verified SW-007 font asset:

- Source: `google/fonts`, Git blob `b02ceb054d5f1f9ac563e79248ce1bf8e35d60ca`.
- SHA-256: `696249a2c74b39ffdef55de4df2809c5b639d3ff80d618d8160a095d2fd49dca`.
- License/copyright: [SIL OFL 1.1](../shared/src/commonMain/composeResources/files/vazirmatn-OFL.txt);
  packaged alongside the font, with trailing whitespace removed from the license.
  Web startup disables Compose's automatic external fallback-font downloads.

SW-026A adds bundled Noto Sans Arabic as the offline Persian/Latin fallback. Fonts
are decoded before use; a missing or corrupt preferred font tries that local fallback,
with a localized notice. If both fonts fail, Web shows a selected-language native
HTML recovery message rather than unreadable canvas controls. See
[font provenance and verification](ui-resources.md#bundled-fonts-and-offline-loading)
for hashes, licenses and failure-test boundaries. Every Material typography style has
the selected font and language metadata. The fake lab uses no remote media asset.

The lab keeps the charcoal/emerald direction and readable light tokens. It preserves
all supplied PNG assets; the media placeholder is text, not a redrawn logo.

## Validation and acceptance status

Common contract tests use independent expected states and synthetic sources. They
exercise valid/invalid URL input and redaction, all playback states, stale/duplicate
callbacks, replacement, seek/clock boundaries including overflow, retry, background,
navigation, repeated disposal and English/Persian copy completeness. The fake never
sleeps, opens a URL or depends on wall-clock time. Tests are compiled into the real
Android host/device, JVM, JS browser and Wasm browser suites.

Run the [contributing commands](../CONTRIBUTING.md), including the actual available
Android runner. For the focused test use `:shared:jvmTest --tests '*VideoPlayerContractTest'`.
Raw reports, commands, screenshots, source hashes and input manifests are retained
outside the repository under `SetWise-task-artifacts/SW-008/`.

### Verified local build (2026-12-07 UTC)

The final source snapshot was built in an isolated clone based on `fe31c03`, with
the SW-008 inputs recorded by SHA-256. macOS arm64, the configured Java 21 toolchain,
Android SDK 37.1, the selected Genymotion Android 15/API 35 device and Chrome 158
were used. SDK/JDK/browser paths were configured outside Git.

```sh
./gradlew :shared:testAndroidHostTest :shared:jvmTest \
  :shared:jsTest :shared:wasmJsTest :shared:connectedAndroidDeviceTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --no-configuration-cache \
  --max-workers=2 --console=plain
```

Exit status was 0: 57 tasks executed and 165 up-to-date. The preceding fresh-clone
build also succeeded with all 222 tasks executed; the final build additionally
verified the corrected ASCII marker. Final JUnit reports contain:

| Target | Tests | Failures/errors/skipped |
| --- | ---: | ---: |
| Android host | 14 | 0 |
| Desktop JVM | 14 | 0 |
| Web JS / ChromeHeadless | 14 | 0 |
| Web Wasm / ChromeHeadless | 14 | 0 |
| Android device | 13 | 0 |
| Total | 69 | 0 |

These include the existing scaffold tests, not 69 distinct new contract scenarios.
The unchanged font and its copyright/license were verified inside both the APK
and Desktop JAR. Existing Gradle deprecation and Webpack size warnings remain.

### Runtime checks and limits

The final APK was installed on the selected emulator, the displayed Desktop JAR
was driven through public Compose semantics, and both Web distributions were
driven in Chrome with actual pointer actions. All 61 recorded state/appearance
checks passed: Android 13, Desktop 16, JS 16 and Wasm 16. They cover preparation,
play/pause, seeking/end/replay, error/retry, release and fresh-player navigation,
plus English/Persian and light/dark without losing the current position. Desktop
and Web additionally cover compact/wide layouts. The unmirrored `A -> B` marker
and Persian shaping were reviewed in the final screenshots.

Android background testing waits for the actual Activity `STOPPED` state before
returning; playback remains paused at the same position. The initial `am start -W`
reported a wait timeout, after which the visible target hierarchy and all expected
states were verified. This run is not cold-start performance evidence. The earlier
background check returned before STOPPED, and the earlier Desktop driver clicked
before controls updated; those failed attempts remain retained, not relabelled.

Both final Web runs verified the pinned local font bytes and recorded no page
errors, failed requests or external requests. Earlier runs exposed an automatic
Compose fallback-font CDN request; Web configuration now disables that downloader.
The original Unicode arrow was absent from the font's character map and was
replaced by the verified ASCII marker rather than depending on an external font.

Evidence, drivers and raw reports are under
`SetWise-task-artifacts/SW-008/resume-20261207T133317Z/` outside the repository.
This is macOS/selected-emulator/Chrome feasibility evidence, not iOS, native
installer, real-decoder, OS screen-reader, keyboard or high-speed-input certification.
The SW-008 run used in-memory preferences. See the later
[language restart checks](ui-resources.md#sw-026b-language-verification).
Documentation validation uses
`python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v` and
`git diff --check`; it does not measure executable coverage.

**Coverage acceptance is BLOCKED.** No compatible line/branch instrumenter and
original-source mapping is configured/proven for Android, Desktop, JS or Wasm UI.
Passing tests, a working fake and screenshots are not a measured 100% report. No
handwritten controls, lab entry point, fake, adapter or difficult branch is excluded.
SW-015 owns the planned tooling proof. Keep SW-008 in Progress until this requirement
is resolved or the user explicitly changes its acceptance policy; implementation and
a local commit do not silently waive that gate. No release, deployment or iOS
validation is claimed.
