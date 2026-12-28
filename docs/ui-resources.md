# Shared UI resources and language preferences

The current shared, Android, Desktop and browser video labs use these catalogs for
visible text, accessibility, loading/failure surfaces and platform-specific controls.
Licensed preferred/fallback fonts are packaged locally. The [scoped review](#scoped-review)
passed for the SW-026A resources. The launcher is still the video lab. Android,
Desktop and Web now restore the [language preference](#language-preferences) at startup.

Run the [current sample](../README.md#how-i-keep-the-work-manageable), choose
**Open video lab**, then **Prepare sample → Complete preparation → Play → Advance
5 seconds → Pause**. Switch language and appearance. The position should stay at
5000 of 10000 ms, with Persian digits in Persian and the same `A -> B` orientation.
See [remaining gates](#remaining-acceptance-gates) for the measurement and
accessibility limits.

## Catalog and API

The [bundled catalog](../shared/src/commonMain/composeResources/files/ui-strings.json)
contains 66 English/Persian keys inventoried from the existing shared, Android,
Desktop and browser video labs, plus common loading/empty/action/validation copy
and the reviewed recorded-set plural. It does not invent resources for unimplemented
screens, system exercise seeds, approved legal policies or provider-specific SMS.
The [required-key manifest](../shared/src/commonMain/kotlin/ir/hfathi/setwise/resources/UiText.kt)
declares each stable key, named argument types and plural use.

`UiCatalog.parse` validates the entire manifest, exact en/fa parity, nonblank string
values, argument names and both plural categories before constructing a catalog.
Missing or extra keys, unsupported languages, wrong JSON shapes and invalid versions
fail. The Python input checks additionally reject duplicate JSON keys before packaging.
The existing [API error resource](../shared/src/commonMain/composeResources/files/api-errors.json)
remains the single source of error, field-reason and field-path translations; it is
validated against the client vocabulary and allowlists, not copied into a second table.

`loadBundledCatalog()` reads both local packaged resources through Compose resources,
using strict UTF-8 decoding. Read/validation Exceptions return null without retaining
exception text or partially loading one language. Cancellation and fatal Errors
propagate. A host must render the selected-language `ResourceBootstrap` loading/failure
copy until a valid catalog exists; these small compiled-in resources do not require
the failed reader. Loading a bundle does not choose/persist a language or contact an API.

`UiLanguage` has exactly English/en and Persian/fa. The host supplies the selected
value independently of appearance.

`text(UiText, language, arguments)` requires the exact named arguments and their declared
`Text`/nonnegative-`Count` types. It substitutes in one pass, inserts text literally
with FSI/PDI isolation, and inserts displayed counts with LRI/PDI isolation. An argument
containing braces is not recursively interpolated. Render results as plain text, never
HTML/markup. Original arguments, user-authored strings and canonical values are unchanged.
This is not a general numeric, phone/code, timer, date, currency or locale parser.

Recorded-set plurals pin the [CLDR 48 cardinal rules](https://github.com/unicode-org/cldr/blob/release-48/common/supplemental/plurals.xml)
to nonnegative **integer** counts: English one only for 1; Persian one for 0 and 1;
otherwise other. Both categories must exist even when their Persian wording is equal.
Counts use Latin display digits in English and Persian display digits in Persian,
without binary floating-point conversion. Fractional counts and ordinals are not accepted.

`error` accepts a `ClientError`; `apiError` accepts only allowlisted server codes.
Unknown dynamic keys/codes produce safe selected-language copy, never the identifier
or backend prose. `validation` maps allowlisted paths/reasons to a complete phrase;
unknown paths/reasons use the generic submitted-data/invalid-value labels.

## Language preferences

SW-026B implements the [language selection contract](design/localization.md#locale-and-independent-preference-resolution)
for the current clients. On a fresh installation, a Persian system locale such as
`fa`, `fa-AF`, `fa-Arab-IR` or `FA_ir` selects Persian/RTL. Missing, malformed and
other languages select English/LTR. The resolver checks the whole tag, including
variant and extension uniqueness, without consulting a remote registry.

**Language / زبان** toggles the choice. Only the exact strings `en` and `fa` are
valid stored overrides, even when the choice matches the system. No override is
written on startup. Until a user chooses, system changes update the language.
Afterwards the explicit choice wins, including on restart. The lab's System,
Light and Dark setting remains independent and is not yet a durable preference.

The shared [AppLanguage](../shared/src/commonMain/kotlin/ir/hfathi/setwise/resources/AppLanguage.kt)
owner exposes no choice until the initial read completes. Even localized font
and catalog status wait for it. A missing value uses the system silently; a read
failure or corrupt value adds a localized warning and leaves the data alone.
Selections update the current UI immediately. Storage calls run in sequence;
a failed older write cannot attach an error to a later selection. On a current
write failure the chosen language stays active, with a polite warning and **Retry
saving language**. A retry writes that same choice. Cancelling an operation does
not turn it into a user-facing error. A process exit before commit can lose a
pending change.

| Client | System input and lifetime | Storage |
| --- | --- | --- |
| [Android](../androidApp/src/main/kotlin/ir/hfathi/setwise/AndroidLanguageStore.kt) | Compose locale; the Activity handles changes to locale, layout direction and screen layout together and retains the language owner in a ViewModel | `noBackupFilesDir/language`, synced temporary file and same-directory rename |
| [Desktop](../desktopApp/src/main/kotlin/ir/hfathi/setwise/DesktopLanguageStore.kt) | JVM display locale, sampled at startup and on window focus changes; OS changes not reflected by the JVM require a restart | `${user.home}/.setwise/language`, temporary file and atomic replacement |
| [JS and Wasm](../webApp/src/webMain/kotlin/ir/hfathi/setwise/BrowserLanguageStore.kt) | `navigator.language` and `languagechange`, scoped to the mounted client | Same-origin IndexedDB `setwise-preferences` v1, store `preferences`, key `language` |

Native reads run off the UI thread and inspect at most three bytes: any third
byte invalidates the two-byte value. Both Web builds share one origin's committed
choice. They wait for **transaction completion**, not request success, and close
each connection after scheduling its transaction. A three-second limit bounds
each attempt. Cancellation aborts a pending transaction when possible; an already
committing transaction may finish. Clearing site data, eviction or ending a private
session can remove browser preferences. These stores contain no credentials or
workout data.

## UI integration and ownership

`VideoPlayerLabels` projects a validated catalog for one language and optional
platform; its former static translation bundles are removed. Preference and player
position labels are complete resource phrases with typed, isolated arguments, not
fragments joined by the UI. Canonical position/duration values remain milliseconds;
only their display digits change. Platform credits preserve the original attribution.

`VideoLabApp` loads the catalog and font once per composition lifetime. Loading is
accessible in the selected language; catalog failure does not expose raw errors or
resource IDs. Neither resource loading nor player ownership is keyed by language or
theme. Shared fake state and the platform slot remain mounted during lab preference
changes. Native/platform player disposal remains controlled by their existing owners.
Previews without a store keep a session-only choice.
The lab also publishes its resolved dark/light value after composition. Android
uses it for status-bar contrast, including when the app's explicit choice differs
from the device theme. The navigation surface follows the device appearance to
match the system's navigation icons.

All 30 normal/emphasized Material typography styles receive the chosen font and
explicit en/fa locale metadata. Logical layout direction follows the selected
language; the media surface, orientation marker and position phrase stay LTR. Web
root `lang`/`dir` and the HTML video's accessible description/language update with
the UI, without replacing the media element.

Python source checks inventory `UiText` references and reject new string literals
in the current UI-bearing Kotlin sources except explicitly reviewed machine values.
The lexical check is conservative, not a Kotlin parser or proof of arbitrary data
flow; runtime catalog validation and UI tests remain necessary.

## Bundled fonts and offline loading

| Font | Provenance | SHA-256 |
| --- | --- | --- |
| Vazirmatn (preferred, unchanged) | `google/fonts` blob `b02ceb054d5f1f9ac563e79248ce1bf8e35d60ca` | `696249a2c74b39ffdef55de4df2809c5b639d3ff80d618d8160a095d2fd49dca` |
| Noto Sans Arabic (fallback, unmodified) | `google/fonts` blob `f1d01edce4ebaedcbe9a06fc75fec07b304ec3df` | `63111b5b2e074dd48cc67692e0a2726d86ee94c1c37fe8598257b7b4e87e869e` |

Both variable TTFs contain Persian and Latin glyphs. Their SIL OFL 1.1 licenses are
packaged as [Vazirmatn](../shared/src/commonMain/composeResources/files/vazirmatn-OFL.txt)
and [Noto Sans Arabic](../shared/src/commonMain/composeResources/files/notosansarabic-OFL.txt).
The latter retains “Copyright 2022 The Noto Project Authors”. Do not rename modified
fonts using reserved names or remove attribution/license copies.

The loader reads and decodes before publishing a font family. Android uses the
AssetManager/Typeface API compatible with minSdk 24. For an existing but unreadable
asset, `Typeface.createFromAsset` can return `Typeface.DEFAULT` instead of throwing.
The [Android decoder](../shared/src/androidMain/kotlin/ir/hfathi/setwise/resources/UiFont.android.kt)
rejects that result so it cannot mask a failed decode. Desktop, Web and the preserved
iOS scaffold share the Skia decoder. Missing/corrupt preferred bytes try the bundled
fallback. If both fail, the UI uses platform SansSerif; a localized fallback notice
is shown whenever the preferred font is unavailable on native clients. Web cannot
assume its canvas SansSerif includes Persian. While a font is pending, the
[native HTML surface](../webApp/src/webMain/kotlin/ir/hfathi/setwise/resources/BrowserFontStatus.kt)
shows static, localized system text with `role="status"`. On double failure it
shows recovery instructions with `role="alert"` instead of the lab. Both states
set `lang` and `dir` and need neither a catalog nor a downloaded font. They use
the available viewport outside the scrolling lab. The persistent alert accepts
keyboard focus and scrolls if text outgrows the viewport. On success the native
status is removed, even if the catalog is still loading. Cancellation and fatal
errors propagate. Exception details are not retained or logged.

Web's `fontFallbackUrl = null` disables automatic remote-font downloads. This removes
a default external font dependency; it is not a service worker or a promise that a
never-loaded browser application starts without its local hosting resources.

## Verification

`UiCatalogContractTest` exercises the actual asset bytes on JVM and browsers, source
asset bytes on Android host, and packaged assets when the Android device runner is
available. Its malformed fixtures mutate those same assets; there is no duplicate
hand-maintained translation fixture. Cases cover missing/blank/unknown translations,
arguments/types, plural categories, 0/1/2 and maximum integer counts, mixed-script/literal
arguments, every error/path/reason, unknown server input, invalid UTF-8, I/O failure,
cancellation and fatal errors. These assertions do not prove visual shaping.

Font policy/typography tests run in the common suites. JVM tests decode both actual
packaged fonts, reject corrupt bytes, check every bundled catalog/bootstrap character,
and verify joining forms and ZWNJ text using Skia. Real Desktop Compose interaction
tests exercise resource/bootstrap/font failures, preference changes during playback
and platform-slot retention. Android AssetManager/fallback device tests require an
actual device runner; compiling those tests is not execution evidence.

Karma serves the compiled `composeResources/` tree at its production-relative URL.
The configuration fails an empty test suite instead of treating zero selected cases
as success. Public HTTPS fixture configuration below belongs to the existing HTTP
regression suites, not resource loading:

```sh
export SETWISE_HTTP_PROBE_BASE=https://httpbingo.org/
export SETWISE_HTTP_PROBE_CORS_DENIED=https://example.com/
# Configure CHROME_BIN for the installed Chrome/Chromium outside Git when needed.

./gradlew :shared:testAndroidHostTest :shared:jvmTest :shared:jsTest :shared:wasmJsTest \
  :shared:clientContractsJvmReport -Psetwise.clientContractCoverage=true \
  :desktopApp:test :webApp:jsTest :webApp:wasmJsTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  :shared:compileTestKotlinIosSimulatorArm64 :shared:compileAndroidDeviceTest \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain

python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
python3 .github/scripts/test_summary.py --label 'Resource catalog regression' \
  shared/build/test-results/testAndroidHostTest shared/build/test-results/jvmTest \
  shared/build/test-results/jsBrowserTest shared/build/test-results/wasmJsBrowserTest \
  desktopApp/build/test-results/test webApp/build/test-results/jsBrowserTest \
  webApp/build/test-results/wasmJsBrowserTest
```

### Catalog foundation verification on 2026-12-23

An isolated 302-file source export, without Git metadata, SDK configuration or build
outputs, completed all 210 Gradle tasks with both build/configuration caches disabled.
Normal dependency caches and explicitly configured host SDK/Chrome were reused. All
exported input files, including both lockfiles, remained unchanged; only verification
prose was finalized afterward.

The full shared suites passed 68 Android-host, 80 JVM, 76 JavaScript and 76 Wasm
cases in ChromeHeadless 159 on macOS arm64, with no failures, errors or skips. These
include 14 new catalog cases per target and one additional JVM packaged-reader case.
All 120 Python checks passed, including six new catalog-input checks. Android APK,
macOS JAR and both Web distributions built; preserved iOS main/test and Android device
test sources compiled. Each packaged client contains one byte-identical copy of each
catalog (`ui-strings.json` and `api-errors.json`).

The full shared JVM JaCoCo report, with no configured exclusions, maps all three new
resource source files: **165/165 lines and 88/88 branch outcomes**. Its remaining
uncovered existing UI/lab sources remain visible. All 15 compiled resource classes
reconcile to 12 mapped report entries and three compiler-generated enum tables,
whose synthetic flags were checked in bytecode. These package counters do not claim
complete client coverage or waive the [original Kotlin JS/Wasm measurement blockers](feasibility-checkpoint.md#coverage-decision-in-exact-counters).

Earlier filtered browser invocations selected zero cases and are not passing evidence.
The first full browser run failed 12 new cases per browser target because Karma did
not serve the resource tree (404s). The resource-serving configuration fixed that
cause; the subsequent full browser suites passed without replacing resources with mocks.
An explicit empty-suite control, `:shared:jsBrowserTest --tests
'ir.hfathi.setwise.resources.DoesNotExist.*'`, then failed with exit 1 as required;
the ordinary browser suite was rerun afterward.
Existing Gradle deprecation/configuration-time resolution and Webpack size warnings remain.
The clean build also reported duplicate main/test Skiko runtime copy warnings.

Those observations describe the catalog-only foundation, before UI/font integration.
No Android device was connected and this host has only Xcode Command Line Tools;
device/simulator execution is not claimed.

### UI/font integration verification on 2026-12-23

Implementation commit: `7c37344`.

A fresh 314-file source export completed the full command above: **236 Gradle tasks
executed, exit 0, in 5m37s**, with build/configuration caches disabled and the same
explicit host toolchains/dependency-cache boundary. All 314 input hashes, including
both lockfiles, remained unchanged. Only documentation was finalized afterward.

The actual JUnit XML reports contain the following executed cases, with **zero
failures, errors or skips**:

| Runner | Tests |
| --- | ---: |
| Android host | 72 |
| Shared JVM | 92 |
| Shared JavaScript / ChromeHeadless | 80 |
| Shared Wasm / ChromeHeadless | 80 |
| Desktop | 9 |
| Web JavaScript / ChromeHeadless | 9 |
| Web Wasm / ChromeHeadless | 9 |
| **Total** | **351** |

Both browser shared suites executed all 16 catalog contract cases, including the
two inherited player-label cases. JVM additionally executed the real packaged-reader
case, two font decoding/glyph/shaping tests and six Compose interaction tests. Each
Web suite executed the native recovery DOM test. Android device and preserved iOS
main/test sources compiled; no device/simulator execution is implied. Both catalogs,
both fonts and both license files occur exactly once and byte-identically in the
Android APK, macOS arm64 JAR and each Web distribution.

The unfiltered shared JVM report maps all six resource source files, including the
Skia decoder: **222/222 lines and 94/94 branch outcomes**. All 24 compiled resource
classes reconcile to 21 mapped report entries and three omitted enum-switch tables
with verified `ACC_SYNTHETIC` flags; all six source HTML reports exist. Other measured
UI sources and the complete report retain their misses:

| Report scope | Covered / total lines | Covered / total branch outcomes |
| --- | ---: | ---: |
| `VideoPlayerLabels.kt` | 49 / 49 | 10 / 10 |
| `VideoLabApp.kt` | 86 / 86 | 68 / 72 |
| `VideoPlayerScreen.kt` | 54 / 58 | 28 / 40 |
| Full shared JVM report, including generated sources | 722 / 771 | 477 / 495 |

These counters do not establish complete first-party client coverage: native/Web
adapters and entry points require their own measurement, and the original Kotlin
JS/Wasm blockers remain. No handwritten source or difficult branch was excluded.

Local production-bundle Chrome observations covered JS/Wasm at 360/1280 CSS pixels:
24 normal/preference/error observations, 24 font-failure observations and 12 catalog
failure observations, **60 total**. The probe used real pointer actions and verified
preserved simulated route/phase/position across en/fa and light/dark changes, safe
selected-language failures, preferred-font missing/corrupt fallback, and double-font
failure. No non-loopback request or page exception occurred. All 16 double-font-failure
records had native visible alerts, correct en/fa direction metadata, system fonts
and no content overflow. Representative screenshots confirmed shaped Persian,
readable bundled fallback and readable native recovery in both themes. These local
observations are not other-browser, OS-screen-reader or full platform acceptance.

Earlier outcomes are recorded, not counted as a final pass: the 312-file integration
build passed, but its browser screenshots exposed Persian boxes after both fonts
failed. The native HTML recovery surface addresses that defect. Its first 314-file
build then failed both Web compilers on an unavailable typed CSS `overflow` property;
using `setProperty`/`getPropertyValue` corrected that binding. The fresh regression
and 60 observations above ran the corrected source. Existing configuration-time
resolution, Skiko copy, Gradle deprecation and Webpack size warnings remain.

All 124 Python checks passed, including ten resource/usage/font checks. Staged paths,
ignore behavior, whitespace and relative documentation links were reviewed. The
limited credential-signature audit retained only the unchanged reserved-domain
invalid-URL fixture; this is not a guarantee against arbitrary secrets. The temporary
exports, raw JUnit/coverage/browser reports and probe screenshots became unavailable
after a subsequent server restart. The completed runs and reconciled counters above
were observed beforehand; the Gradle console log remains. No completed test was rerun
after that restart. These observations are not retained CI artifacts or accepted
production screenshot baselines.

### Control and lifecycle regression follow-up on 2026-12-23

Three additional JVM Compose tests exercise localized pause/seek/retry/replay/release
controls in en/fa and light/dark, every player failure in both languages, and lifecycle
observer/player ownership replacement. The existing preference test now switches
Persian back to English and then Persian without resetting the active player. No
production behavior or coverage exclusions changed. An initial targeted run failed
because its helper tried to scroll a standalone, non-scrollable screen; using a direct
click there fixed the test, followed by a passing full JVM run and clean regression.

A fresh **315-file source export** ran the command above with
`:backend:jacocoTestCoverageVerification :backend:installDist` additionally selected:
**exit 0 in 4m20s; 251 tasks executed, one up-to-date**. Build/configuration caches
were disabled, with the same explicit host-toolchain/dependency-cache boundary.
All 315 input hashes, including both lockfiles, remained unchanged. Only this
verification prose was finalized afterward.

The retained JUnit XML reports reconcile to **391 tests, no failures/errors/skips**:
72 Android host, 95 shared JVM, 80 shared JS, 80 shared Wasm, nine Desktop, nine Web
JS, nine Web Wasm and 37 backend. All **124 Python checks** passed. Android APK,
Desktop JAR, both Web distributions and the backend distribution built; Android
device and preserved iOS simulator test sources compiled, but did not execute.

| Report scope | Covered / total lines | Covered / total branch outcomes |
| --- | ---: | ---: |
| Six resource source files, shared JVM | 222 / 222 | 94 / 94 |
| `VideoPlayerLabels.kt` | 49 / 49 | 10 / 10 |
| `VideoLabApp.kt` | 86 / 86 | 69 / 72 |
| `VideoPlayerScreen.kt` | 58 / 58 | 36 / 40 |
| Full shared JVM report, including generated sources | 726 / 771 | 486 / 495 |
| Backend gate | 338 / 338 | 166 / 166 |

Eight fresh, normal-font browser observations used the clean JS/Wasm distributions
at **1000 x 700 CSS pixels** in embedded Chromium 152: en/fa x light/dark per target.
Retained screenshots and accessibility snapshots show shaped Persian, selected-language
controls, matching root `lang`/`dir`, and an unmirrored `A -> B` media marker. The
paused simulated player stayed on its route at 5000/10000 ms across preference changes;
these screenshots do not claim uninterrupted playing or real-media decoding. Both
documents had zero captured warning/error messages; all captured application requests
succeeded over loopback (seven JS, eight Wasm; no truncated/dropped diagnostics).
The HTTP server log additionally shows a `favicon.ico` 404 per document, absent from
the browser diagnostics; this is not a claim that every request succeeded. Preliminary
workspace-bundle captures and snapshots taken before rendering settled are not
counted. This follow-up does not rerun the earlier font/catalog-failure browser matrix
or establish other-browser, narrow-layout or OS-screen-reader acceptance.

The clean command, input hashes/source archive, logs, raw JUnit and unfiltered
coverage reports, bundle hashes and eight screenshots are retained locally under
the ignored `build/reports/sw026a-followup/` directory. These are local evidence,
not retained CI artifacts or accepted production screenshot baselines.

### Recomposition and platform-slot regression follow-up on 2026-12-23

Three further JVM Compose tests cover system-locale and explicit-initial-language
selection, temporary removal/restoration of the nullable platform slot, and
recomposition with replacement labels, callbacks, players and lifecycle owners.
They preserve the active lab choice and playback state, verify each platform owner
is disposed once, and keep catalog/font loading single-shot. The targeted suites
passed 12 tests. An unfiltered JVM run first exposed two existing HTTP fixture tests
without their required public fixture variables; that run is retained as a failure,
not counted as passing evidence. Supplying the documented `SETWISE_HTTP_PROBE_BASE`
and `SETWISE_HTTP_PROBE_CORS_DENIED` values produced **98/98 JVM tests with zero
failures, errors or skips** and the unfiltered report below.

A fresh **315-file tracked-source export** included the two test-file changes and
completed the full regression command with **252 tasks, 251 executed, one
up-to-date, exit 0 in 7m48s**. Build and configuration caches were disabled; the
declared host SDK, Chrome and normal dependency caches were reused. The export
archive, hashes, commands, logs, reports and result are retained under the ignored
`build/reports/sw026a-recomposition/` directory. All exported inputs remained
unchanged during the run; the documentation was edited afterward. The clean export
also ran all **124 Python checks** and reconciled the following **394 JUnit tests**:
72 Android host, 98 shared JVM, 80 shared JS, 80 Wasm, nine Desktop, nine Web JS,
nine Web Wasm and 37 backend, with no failures, errors or skips. Android APK,
Desktop JAR, both Web distributions and the backend distribution built; Android
device and preserved iOS simulator test sources compiled, but no device or
simulator executed.

The unfiltered shared JVM report maps resource sources at **222/222 lines and
94/94 branch outcomes**. The affected UI counters are:

| Report scope | Covered / total lines | Covered / total branch outcomes |
| --- | ---: | ---: |
| `VideoPlayerLabels.kt` | 49 / 49 | 10 / 10 |
| `VideoLabApp.kt` | 86 / 86 | 71 / 72 |
| `VideoPlayerScreen.kt` | 58 / 58 | 40 / 40 |
| Full shared JVM report, including generated sources | 726 / 771 | 492 / 495 |
| Backend gate | 338 / 338 | 166 / 166 |

The remaining shared JVM misses include one `VideoLabApp` compiler-generated/default
parameter branch, one `VideoPlayerPort` branch and one `FakeVideoPlayer` branch,
alongside generated resource and unchanged sample sources. No handwritten source,
difficult branch or client target was excluded. The 40 production Kotlin input
hashes match the pre-follow-up record. This follow-up adds no browser screenshots;
the previous eight settled JS/Wasm observations remain the available visual matrix.

### Default-argument regression follow-up on 2026-12-25

A fourth JVM Compose regression invokes the public `VideoLabApp()` entry point with
all default arguments and waits for the real bundled catalog/font surface. It
exercises the default resource loaders and confirms that the resulting English or
Persian open control is displayed. The affected suites now pass **13 tests with
zero failures, errors or skips**. Supplying the documented HTTP fixture variables
to the full JVM command produced **99/99 tests with zero failures, errors or
skips**. The updated unfiltered report maps `VideoLabApp.kt` at **86/86 lines and
72/72 branch outcomes**, and the full shared JVM report at **726/771 lines and
493/495 branch outcomes**. The default-parameter branch is covered; the remaining
handwritten JVM branch misses are one host-character branch in `VideoPlayerPort`
and one disposal/failure branch in `FakeVideoPlayer`. The latter remains
unreachable after disposal because disposal clears the source, so no artificial
coverage mechanism is used.

### Host-character boundary follow-up on 2026-12-25

The shared video-source contract test now includes a printable tilde inside a host
label. It passes the URL-character filter but is rejected by the ASCII DNS-label
rule, exercising the remaining false outcome in `VideoSource.isHostLetterOrDigit`
with the existing observable invalid-source assertions. The configured JVM suite
passed **99/99 tests**. The unfiltered report now maps `VideoPlayerPort.kt` at
**31/31 lines and 78/78 branch outcomes**; shared JVM totals are **726/771 lines
and 494/495 branch outcomes**. Only the unreachable disposal/failure branch in
`FakeVideoPlayer` remains among these handwritten player sources.

An isolated **315-file tracked-source export** from commit `3995b93` completed the
full regression command with **252 tasks, 251 executed, one up-to-date, exit 0 in
3m44s**. Gradle and configuration caches were disabled while the declared host SDK,
Chrome and normal dependency/toolchain caches were reused. The run archive, input
hashes, exact commands, logs, reports and result are retained under the ignored
`build/reports/sw026a-default-arguments/` directory. All reports were present; no
exported input or workspace input changed. The clean export ran all **124 Python
checks** and reconciled **395 JUnit tests**: 72 Android host, 99 shared JVM, 80
shared JS, 80 Wasm, nine Desktop, nine Web JS, nine Web Wasm and 37 backend, with
no failures, errors or skips. Android APK, Desktop JAR, both Web distributions and
the backend distribution built; Android device and preserved iOS simulator test
sources compiled, but no device or simulator executed. Its unfiltered shared JVM
report confirms **726/771 lines and 494/495 branch outcomes**; `VideoPlayerPort.kt`
remains **31/31 lines and 78/78 branch outcomes**, with only the unreachable
`FakeVideoPlayer` disposal/failure branch missed among these player sources.

### Fake-player guard and clean-export follow-up on 2026-12-25

`FakeVideoPlayer.fail` had a redundant disposed-phase condition after its
`source == null` return; `dispose()` clears the source, so that condition could
never be reached. Removing it was committed as `57eaf64`. The configured JVM suite
and JaCoCo report passed **99/99 tests** and now measure **726/771 shared lines**
and **493/493 branch outcomes**. `FakeVideoPlayer.kt` measures **55/55 lines and
35/35 branch outcomes**.

A fresh **315-file tracked-source export** from `57eaf64` did **not** pass the full
regression command: Gradle exited 1 after 239.023 seconds, the Python checks passed
**124/124**, and the JUnit summary exited 1 for **one failure among 395 tests**.
`WasmHttpProbeTest.realHttpsStatusAndPayload` expected the public HTTPS fixture's
ready response but received the stable timeout result. All reports were present;
the export had no mutated inputs or workspace differences.

An immediate diagnostic rerun of `:shared:wasmJsTest` in that same export exited 0
with **80/80 tests and no failures, errors or skips**. This subsequent suite success
is retained separately under the ignored
`build/reports/sw026a-default-arguments/diagnostic-wasmJsTest/` directory. It does
not change the failed status of the full clean export; the public HTTPS probe still
needed a successful full clean regression.

A later **315-file tracked-source export** from `ec5eb79` completed the full
regression successfully: **252 tasks, 251 executed, one up-to-date, exit 0 in
346.708 seconds**. Its **124 Python checks and 395 JUnit tests** passed without
failures, errors or skips. All reports were present and neither exported nor
workspace inputs changed. This successful run supersedes the earlier timeout as the
latest clean regression at that point; it does not erase the retained failed run.

### Shared JVM coverage and clean regression follow-up on 2026-12-25

Two focused JVM tests now exercise the `Greeting`/JVM platform sample and the
generated Compose resource inventory; the existing default-resource render test
enters through the public shared `App()` composable. The resource inventory test
asserts the exact bundled font/drawable names, empty unused resource groups and the
catalog URI. The full unfiltered shared JVM report now measures **771/771 lines and
493/493 branch outcomes**, with no line or branch misses. The JVM suite passed
**101/101 tests**.

A fresh **316-file tracked-source export** from `8e6224e` completed all regression
steps. Gradle exited 0 in **258.939 seconds** (**252 tasks, 251 executed, one
up-to-date**); Python exited 0 with **124/124 checks**, and the JUnit summary exited
0 with **397/397 tests** and no failures, errors or skips: 72 Android host, 101
shared JVM, 80 shared JS, 80 shared Wasm, nine Desktop, nine Web JS, nine Web Wasm
and 37 backend. All reports were present, with no exported-input mutation or
workspace differences. Android APK, Desktop JAR, JS/Wasm Web distributions and the
backend distribution built. Android device and iOS simulator test sources compiled,
but neither a device nor simulator ran. `adb devices -l` found no connected device;
this host has only Xcode Command Line Tools and no `simctl`.

The clean report also confirms the unfiltered shared JVM totals at **771/771 lines
and 493/493 branch outcomes**, and the backend gate at **338/338 lines and 166/166
branch outcomes**. These counters do not prove Android device, Desktop application,
or original Kotlin JS/Wasm line/branch coverage.

### Web landmark and production-bundle regression

Compose mounts inside the full-viewport `<main id="app">`. Mounting replaces its
loading indicator, leaving one main landmark around the canvas, accessibility tree
and native font recovery. The [Playwright suite](../.github/probes/web-resources/catalog.spec.cjs)
uses the browser storage probe's locked test dependencies and an installed Chrome
with sandboxing enabled. From the repository root, configure `CHROME_BIN` and the
two HTTPS fixture variables above. Leave loopback port 8767 free.

```sh
./gradlew :shared:jsTest :shared:wasmJsTest :webApp:jsTest :webApp:wasmJsTest \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain
npm ci --prefix .github/probes/browser-storage --ignore-scripts --no-audit --no-fund
.github/probes/browser-storage/node_modules/.bin/playwright test --config=.github/probes/web-resources/playwright.config.cjs
python3 -B .github/scripts/test_summary.py --label 'Web resources' \
  shared/build/test-results/jsBrowserTest shared/build/test-results/wasmJsBrowserTest \
  webApp/build/test-results/jsBrowserTest webApp/build/test-results/wasmJsBrowserTest \
  webApp/build/test-results/web-resources
```

On 2026-12-25 the two keyboard cases failed against the original `8e6224e` clean
bundles: the open control was present but the main count was zero. A fresh export
of 316 tracked files based on `3716b28` with the host fix executed **129 Gradle
tasks** successfully, with no changes to the exported inputs. Both distributions
contained byte-identical copies of the source HTML, CSS, catalogs, fonts and
licenses. The final browser probes ran against these distributions. The local Web
job groups reconciled to **213 tests, zero failures, errors or skips**: 80 shared
and nine Web per target, 18 resource cases and 17 separate IndexedDB checks. The
report reader rejected the pre-fix failures, an absent group and a discovery-only
report with all cases skipped. All 124 Python checks and actionlint 1.7.12 passed
locally; optional ShellCheck integration was unavailable.

Chrome 159 on macOS arm64 exercised Tab/Enter, language and direction changes,
Light/Dark selection, resize from 360 × 780 to 1280 × 800, and real pointer input
on the simulated player. In 16 reviewed en/fa × light/dark captures at 360 × 860
and 1280 × 800 across both targets, the player remained paused at 5000/10000 ms,
with localized digits, shaped Persian, wrapped controls and an unmirrored `A -> B`.
The suite holds back the text catalog to check localized loading, then supplies an
incomplete bundle and requires safe recovery. Eight additional captures show the
local fallback and native bilingual alert after one or both fonts return 404. The
resource cases recorded no external requests or page exceptions.

Lighthouse 13.4.1 in Chromium 152 at 1000 × 700 passed `landmark-one-main` for
both targets. Accessibility scored **0.85** on each: Compose 1.13.0 still emits
`role="generic"` on the canvas and `aria-orientation="vertical"` on a scrolling
element without a matching role. `aria-roles` and `aria-allowed-attr` remain open.
The audit also reported missing description metadata; the separate audit server
logged favicon and robots.txt 404s. These are local observations, not OS screen
reader or hosted CI results. The existing Gradle and bundle-size warnings remain.

#### Offline language changes in both Web targets

The player tests disconnect Chrome **after** the local distribution has delivered
its resources and playback is paused. They require `navigator.onLine` to be false,
switch English → Persian → English and Light → Dark, and fail on any new request.
With a 404 for Vazirmatn, both starting locales must also switch offline after
Noto Sans Arabic loads. The translated notice and the enabled lab entry must agree.

An export of `fd78792` with the lab theme callback ran the Web command with one worker,
`'-Dorg.gradle.jvmargs=-Xmx3072m -Dfile.encoding=UTF-8'` and
`-Pkotlin.compiler.execution.strategy=in-process`. The first run **failed**: two
of 178 tests timed out in `JsHttpProbeTest` (CORS denial and synthetic cookie
cleanup). Both distributions built, with the six resource files identical to
their inputs. Running the new Playwright spec with the locked dependencies
(`npm ci` above with `--offline`) passed **18/18**. Review of all **24 captures**
confirmed the paused position, joined Persian, orientation marker and readable
fallback/recovery messages on JS and Wasm.

A separate incremental run used the same Gradle tasks with `--rerun` immediately
after `:shared:jsTest` and `-Xmx1536m`. It passed all 80 shared JS cases. The
other three browser suites were up-to-date. The five JUnit groups above then
reconciled to **196 cases** without failures, errors or skips. The distributions'
file lists and SHA-256s were unchanged. The original failed reports are retained
separately; this was not a second clean build.

#### Web startup before Compose mounts

The [startup SVG](../webApp/src/webMain/resources/index.html) now uses the
[system palette and motion preference](../webApp/src/webMain/resources/styles.css).
The arc is static unless `prefers-reduced-motion: no-preference` matches. The
browser test delays the renderer's `.wasm` download on both targets. An initial
test delayed the script instead, which also delayed the SVG animation and caught
only the missing dark background. With the document loaded, the old SVG showed
**six different angles in six frames** under reduced motion on both targets.
The new test requires one angle, then movement when enabled, then one angle again
when reduced motion is restored. It checks both palettes and releases the renderer
to verify that the controls replace the indicator.

The [one-worker Web build](#offline-language-changes-in-both-web-targets) ran
32 of 129 tasks. Both Web app suites ran (9/9 each); both shared suites were
up-to-date. Only HTML and CSS differed in the two production bundles. All **20
Playwright cases** passed. The paused-player check now requires three identical
frames before accepting a capture. JS and Wasm matched byte for byte for each
of the eight paused layouts, and the eight font fallback and recovery images
matched the earlier review. This measures the initial SVG separately from the
subsequent font-loading state.

#### Web font loading after Compose mounts

With the preferred font request held open and reduced motion enabled, the old
canvas spinner produced **seven distinct frames in seven screenshots** for each
JS/Wasm × en/fa combination. The accessibility snapshots contained only `main`.
The first four pending-font regression cases then failed on the SVG-fixed
bundles because none exposed a `status` inside the landmark.

The first implementation passed the 185 host cases but failed
`python3 -B .github/scripts/ui_resource_coverage.py jvm`: the default composable
loading lambda left one branch unexecuted in `VideoLabApp.kt` (494/495 shared
outcomes). A single optional platform surface now handles both pending and failed
fonts. The native path keeps the labeled progress indicator and system fallback.
The JVM and Android tests hold the loader open, then fail both fonts and check
that the platform message replaces loading in the selected language.

The first corrected [host run](#keyboard-focus-and-large-text) passed all 185
tests. The shared JVM report reached 781/781 lines and 493/493 outcomes; the
resource check passed at 425/425 and 216/216. The [one-worker browser build](#offline-language-changes-in-both-web-targets)
executed 47 of 129 tasks and all four browser suites. The five JUnit groups
passed **202/202**: 80 shared and nine app cases per target plus 24 Playwright
tests. All 24 previous captures matched byte for byte. The eight new loading
captures matched across JS and Wasm for each language and system theme.

#### Font recovery with larger browser text

The initial HTML view was 160 px high. With `html { font-size: 200% }` at
360 × 780, both languages needed 237 px. Tab and End scrolled the final 77 px
into view, despite ample space below. All **four** JS/Wasm × en/fa recovery
tests failed the new fit assertion on those bundles. The platform surface now
gets the space inside the lab's safe padding. Its native text uses the same
Light/Dark foregrounds as Compose, with an inset focus outline and safe centering
so overflow starts at the first line.

The [host command](#keyboard-focus-and-large-text) executed 22 of 101 tasks and
passed all **72 Android host, 102 shared JVM and 11 Desktop cases**. The iOS
simulator test sources compiled. The shared JVM report measured **780/780 lines
and 495/495 outcomes** (744 handwritten lines), including `VideoLabApp.kt` at
94/94 and 80/80. The JVM resource check passed at **424/424 and 218/218**.
All 135 Python checks passed.

The [one-worker Web build](#offline-language-changes-in-both-web-targets)
executed 49 of 129 tasks in 6m 35s. All four browser suites ran and both
production distributions rebuilt. Their HTML, CSS and six resource files matched
the inputs. The five JUnit groups passed **202/202**, including all 24 Playwright
cases. Of 40 captures, the 20 unaffected images matched the previous review.
JS and Wasm produced identical PNGs for each of the ten loading and recovery
states. Both languages fit at 200% text at 360 × 780. At 320 × 180, Tab focused
the alert, End exposed the final instruction and Home returned to the first
line without horizontal overflow. The rendered text/background pairs measured
**13.589:1** in Light and **13.526:1** in Dark.

A separate Chrome check used `page.emulateMedia({ forcedColors: 'active',
colorScheme })` with both fonts returning 404. All four target/locale cases
fit in both schemes. Although the computed background was transparent, Chrome
painted a black or white plate behind the text. The eight captures showed
**21:1** foreground-to-plate contrast and matched across targets. This is
browser emulation, not an OS high-contrast or screen-reader test.

#### Language changes on an attached HTML video

The [browser suite](../.github/probes/web-resources/catalog.spec.cjs) intercepts
one sample request locally and holds it while the player prepares. Switching to
Persian updates `lang` and `aria-label` on the same `<video>` while preserving
`dir="ltr"`. Invalid media then removes the element, shows the Persian error and
enables Retry. Switching back translates the error. Any other external request
fails the test, including a second request for the sample.

The [Playwright command](#web-landmark-and-production-bundle-regression) passed
**26/26** cases. All 16 JS and 14 Wasm distribution files matched the
[reviewed builds](#font-recovery-with-larger-browser-text) by SHA-256 before
and after execution. The 40 captures matched the prior review. The JUnit reader
confirmed **204 passes**: 26 from this run and 178 from the retained browser
suites for those builds, with no errors, failures or skips. This tests DOM
localization and recovery, not successful media decoding.

### Desktop packaged resources and application coverage

On 2026-12-25 a local Compose semantics driver opened `MainKt.main` from the
macOS arm64 development JAR built in the `8e6224e` clean export. Its SHA-256 was
`da39a8d0e66a24a2ce05fcb9fecd487e5fbde6b01c0ebf8e75ca4ce0ecf6bbd9`. All 16
Desktop and 95 shared JVM class files matched the corresponding JAR entries byte
for byte. The driver ran outside the JAR on Java 21 with a real display.

- Eight captures at 430 × 832 and 1000 × 832 covered English/Persian and Light/Dark.
  The simulation stayed paused at 5000/10000 ms through language, theme and size
  changes. Review showed joined Persian, localized digits, wrapped controls and
  an unmirrored `A -> B`. Two more states in the Desktop lab showed the localized
  invalid-HTTPS message with Retry disabled in English/light and Persian/dark.
- Two separate classpath fixtures shadowed the preferred TTF, then both TTFs, with
  three corrupt bytes each. The driver verified the resource origins before launch.
  Eight 430 × 832 captures showed a readable localized fallback notice and enabled
  lab entry for both languages and themes. These runs were outside the coverage
  sessions. They did not alter the packaged fonts.

JaCoCo 0.8.14 combined the nine passing `DesktopVideoPlayerTest` cases and the
ten-state displayed run against the same application classes. The initial inventory
check rejected `Effects.kt`. `javap -v` traced it to Compose's inlined
`DisposableEffectScope.onDispose` at `DesktopVideoPlayerLab.kt:40`; the reconciled
XML retained the zero-counter entry and was byte-identical to the first XML. Of 16
compiled classes, 15 have report entries and `JavaFxVideoEngine$WhenMappings` is
a verified synthetic enum table. No handwritten code was filtered.

| Desktop application source | Lines | Branch outcomes |
| --- | ---: | ---: |
| `main.kt` | 13/13 | 1/2 |
| `DesktopVideoPlayer.kt` | 122/125 | 71/80 |
| `DesktopVideoPlayerLab.kt` | 33/37 | 8/14 |
| `JavaFxVideoEngine.kt` | 3/72 | 1/44 |
| **Application only** | **171/247** | **81/140** |

The simulation and invalid URL did not start a native decoder. Exact Java commands,
driver sources, screenshots, execution data and the reconciled XML/HTML are retained
locally under `build/reports/sw026a-desktop/`. This run does not verify installed
packages, OS screen readers, other Desktop platforms or real video playback.

#### Repeatable Desktop host checks on 2026-12-27

The [Desktop Compose tests](../desktopApp/src/test/kotlin/ir/hfathi/setwise/video/DesktopVideoResourcesTest.kt)
exercise the real lab and player owner. They check translated invalid-source errors,
media descriptions, Retry availability, release and fresh reopening. A failing
engine factory also verifies both localized decoder failures, no automatic retry
on language change and no raw exception detail. The first run failed both new
cases: simulated mouse releases ran outside the Swing event thread. The tests now
invoke the visible, enabled controls' semantic click actions on the UI thread.

With the two public HTTP fixture variables above, the original host CI command was:

```sh
./gradlew :shared:testAndroidHostTest :shared:jvmTest :desktopApp:test \
  :shared:clientContractsJvmReport :desktopApp:jacocoTestReport \
  -Psetwise.clientContractCoverage=true \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  --continue --no-build-cache --max-workers=2 --stacktrace
```

A fresh 319-file export based on `e5524e5` with these Desktop and CI changes
executed all 96 tasks on macOS arm64 without input changes. The JUnit reader
confirmed **184 passing tests** (72 Android host, 101 shared JVM, 11 Desktop),
zero failures, errors or skips. The shared report retained **771/771 lines and
493/493 branch outcomes**. The 124 Python checks and actionlint 1.7.12 passed
locally; optional ShellCheck integration was disabled.

The separate `desktopApp/build/reports/jacoco/test/jacocoTestReport.xml` and
adjacent HTML cover the four application sources, including the unexecuted entry
point and JavaFX engine: **157/247 lines, 80/140 branch outcomes**. The JAR hash
matched the displayed build above and all 16 Desktop class files matched its
entries. Reprocessing the 11-test execution data with the earlier display session
using JaCoCo 0.8.14 yielded **173/247 lines and 82/140 branch outcomes**. The player
now measures 124/125 lines and 71/80 outcomes; the lab measures 33/37 and 9/14.
No prior unit session was added. CI retains the host-only XML; the combined report
and the initial two failures are separate local evidence.

#### Offline Desktop regression

The updated lab built from `fd78792` plus the system-bar changes produced macOS
arm64 JAR `4e70ab4055d4d5739fcd109e2f8e62af68b62eeeb4b4562dc5a1f85eed84c182`.
All 16 Desktop and 95 shared class files matched the JAR entries, as did the six
catalog, font and license inputs. Each displayed Java 21 run above was repeated
with outbound IP connections denied to the process using this macOS prefix:

```sh
sandbox-exec -p '(version 1)(allow default)(deny network-outbound (remote ip "*:*"))' \
  java -Xmx512m -Duser.language=en -Duser.country=US -cp "$DRIVER:$JAR" DesktopResources "$OUTPUT"
```

The driver and output locations refer to the local display harness described
above. A control connected to a listening loopback socket outside the sandbox and
received `EPERM` inside it. All **18 captures** (ten normal and four per corrupt
font fixture) matched the earlier PNGs byte for byte. Review confirmed the paused
position, direction marker, translated errors and readable fallback notices.
JaCoCo combined only this build's normal displayed run and 11 host tests, again
measuring **173/247 lines and 82/140 branch outcomes** in the Desktop application.

#### Desktop accessibility and network failure with the font-status build

The initial font-status JAR and the [large-text revision](#font-recovery-with-larger-browser-text)
each matched all 16 Desktop and 95 shared compiler classes and all six resource
inputs. The latter JAR's SHA-256 was
`be360529b9ae2e16c16cf4cb37d8773bc2d968f4c2164c4356df43f1174dab7c`.
All 18 offline captures matched the keyboard-focus build byte for byte. The host
tests measured 157/247 application lines and 80/140 outcomes, rising to 173/247
and 82/140 with the normal display session.

An additional displayed run under the same network denial used Java 21's
`AccessibleContext` tree and `AccessibleAction.doAccessibleAction(0)` on enabled
push buttons. It opened the Desktop lab, triggered **Test network error**, changed
language and appearance, invoked Retry in Persian and returned to the launcher.
Five 1000 × 832 captures included the four en/fa × Light/Dark states and the
Persian retry. Each exposed the localized failure and media description, enabled
Retry and disabled midpoint seek. The accessibility tree had 17 nodes on entry
and return and 33 in each error state. This exercises the Java accessibility
bridge, not a VoiceOver session or successful media playback.

The initial driver path was incorrect. Later, a run on the revised JAR failed
because the driver checked Retry while the new request was still preparing.
The corrected run required the Persian preparation status, disappearance of
the previous failure and disabled Retry before checking for a new failure with
Retry enabled. All five error-state captures and accessibility dumps matched the
earlier build byte for byte.

Replaying only the passing host and two display sessions for the revised JAR
measured **232/247 lines and 98/140 outcomes**. The Desktop lab reached 37/37 and
11/14, the player 125/125 and 71/80, the entry point 13/13 and 1/2, and JavaFX
57/72 and 15/44. The JavaFX unnamed-module warning remains. These local sessions
are separate from the host-only CI report.

#### Repeatable Desktop accessibility check

The [display test](../desktopApp/src/displayTest/kotlin/ir/hfathi/setwise/video/DesktopAccessibilityTest.kt)
opens a `ComposeWindow` on the Swing event thread. It invokes accessible button
actions, checks disabled and enabled controls, and seeks to the midpoint and end.
Switching to Persian and changing appearance preserve the attached panel and
position. The test checks both the Swing accessible name and the enclosing
Compose media description. A replacement host without an accessibility context
still exposes the localized Compose description. Replacing the owner and leaving
the lab each release the corresponding engine once. The test doubles the decoder
and preparation deadline, so it needs no network or JavaFX startup.

On a graphical desktop with Java 21, run:

```sh
SKIKO_RENDER_API=SOFTWARE_COMPAT ./gradlew :desktopApp:test --rerun \
  -Psetwise.desktopDisplay=true :desktopApp:jacocoTestReport \
  -Psetwise.clientContractCoverage=true --continue --configuration-cache \
  --no-build-cache --max-workers=1 --console=plain \
  '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8' \
  -Pkotlin.compiler.execution.strategy=in-process
```

A fresh macOS arm64 export ran all 21 tasks, passing **12/12** tests. The
Desktop application report measured **161/247 lines and 84/140 outcomes**.
`DesktopVideoPlayerLab.kt` reached 37/37 and 12/14, including both outcomes
of the optional Swing name update. Two outcomes at `remember(owner)` remain
uncovered. Replaying the test execution independently reproduced the XML.
All 16 Desktop and 95 shared class files matched the [reviewed JAR](#desktop-accessibility-and-network-failure-with-the-font-status-build).
Combining this suite with that JAR's two passing display sessions measured
**232/247 and 100/140**. Neither the initial single-test draft nor any earlier
host session was added to this measurement.

With `JAVA_TOOL_OPTIONS=-Djava.awt.headless=true` in place of `SKIKO_RENDER_API`,
the same command failed only the display case with `Desktop accessibility
requires a display`. The JUnit summary rejected that run. Omitting
`-Psetwise.desktopDisplay=true` in the same headless export passed the 11
ordinary tests and produced no display-test XML. The [CI host job](../.github/workflows/ci.yml)
requires that file as well as the full suite summary.

The macOS host validation used the display directly, with the two public fixture
variables above. The first export check stopped before Gradle on the Windows
wrapper's LF/CRLF difference. The next export matched `gradlew.bat` against
its Git blob and checked all other files byte for byte. It ran:

```sh
SKIKO_RENDER_API=SOFTWARE_COMPAT ./gradlew :shared:testAndroidHostTest \
  :shared:jvmTest :desktopApp:test :shared:clientContractsJvmReport \
  :desktopApp:jacocoTestReport -Psetwise.clientContractCoverage=true \
  -Psetwise.desktopDisplay=true :androidApp:assembleDebug \
  :desktopApp:packageUberJarForCurrentOS --continue --no-build-cache \
  --max-workers=1 --stacktrace '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8' \
  -Pkotlin.compiler.execution.strategy=in-process
python3 -B .github/scripts/ui_resource_coverage.py jvm
```

All 96 tasks executed in 2m 30s. All 324 inputs were unchanged. The summary
confirmed **186 passes** (72 Android host, 102 shared JVM, 12 Desktop), including
the required display XML. Shared JVM coverage was 780/780 lines and 495/495
outcomes; resource selection was 424/424 and 218/218. Desktop coverage matched
the 12-test report above. The JAR matched the reviewed hash and both packages
contained the six original assets. The APK's archive hash differed, but all 177
entry payloads and all 107 Android compiler classes matched the prior ordinary
build. All 135 Python tests and actionlint with `-shellcheck=` passed locally.
Hosted Ubuntu/Xvfb and OS screen-reader behavior remain unverified.

#### Desktop owner replacement on the first frame

The [regression test](../desktopApp/src/test/kotlin/ir/hfathi/setwise/video/DesktopVideoResourcesTest.kt)
pauses the Compose clock after an invalid URL, replaces the player owner and
advances one frame. Both the draft and the final test against `5be6208`'s lab
found the old Persian error after the old player had been disposed. Waiting for
the replacement flow to emit hid the defect. The [lab](../desktopApp/src/main/kotlin/ir/hfathi/setwise/video/DesktopVideoPlayerLab.kt)
now keys the controls and Swing surface together by owner. The first frame shows
the idle message with midpoint seek disabled. Language and appearance changes
keep the same owner. `VideoPlayerScreen` already releases the player on disposal,
so the lab no longer registers a second effect.

```sh
SKIKO_RENDER_API=SOFTWARE_COMPAT ./gradlew :desktopApp:test --rerun \
  -Psetwise.desktopDisplay=true :desktopApp:packageUberJarForCurrentOS \
  :desktopApp:jacocoTestReport -Psetwise.clientContractCoverage=true \
  --continue --configuration-cache --no-build-cache --max-workers=1 --console=plain \
  '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8' \
  -Pkotlin.compiler.execution.strategy=in-process
```

The first corrected run was interrupted after `flattenJars`. A fresh macOS arm64
export executed all 23 tasks in 28 seconds without changing its 324 inputs. All
**13 Desktop tests passed**. The JAR (SHA-256
`d58f321b309dcd48ab51d7d2d9f01b861e88b592595da9ccfca816f1f4707c58`)
matched all 15 Desktop classes, 95 shared classes and six resource inputs. Under
[outbound network denial](#offline-desktop-regression), the ten normal captures,
five network-failure captures and eight Java accessibility dumps were byte-identical
to the [previous review](#desktop-accessibility-and-network-failure-with-the-font-status-build).

Independent JaCoCo replay reproduced the host XML (apart from the report name):
**160/246 lines and 80/134 branch outcomes**, including **36/36 and 8/8** in the
lab. Removing the redundant effect removed its inlined `Effects.kt` entry from
the compiler output. Only this build's host and two displayed sessions were
combined: **231/246 and 96/134**. Misses remain in the player (125/125 and
72/80), JavaFX (57/72 and 15/44) and entry point (13/13 and 1/2).

### Android packaged resources and device checks

On 2026-12-27 a fresh 320-file export based on `3ab74c3` with the Android decoder,
device tests and Compose test dependency executed 121 tasks without input changes:

```sh
./gradlew :shared:assembleAndroidDeviceTest :androidApp:assembleDebug \
  :androidApp:assembleDebugAndroidTest --continue --no-build-cache \
  --no-configuration-cache --max-workers=1 --console=plain \
  '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8' \
  -Pkotlin.compiler.execution.strategy=in-process
```

Both APKs carrying resources (debug app and shared instrumentation) contained the
original two catalogs, two fonts and both licenses byte for byte. The installed
debug APK matched SHA-256 `a848bb0f3e7e4752a8ce176076a0c06b15d6d0f25fe3a8d3e382a3bb19c20aa5`.
The tests ran on an Android 17 arm64 emulator reporting SDK 37.2.

- The [font regression](../shared/src/androidDeviceTest/kotlin/ir/hfathi/setwise/resources/AndroidUiFontTest.kt)
  passed the existing packaged JSON asset to Android's native decoder. Before the
  fix, the preferred font was reported as loaded. After the fix, the same input
  selected the bundled fallback, then SansSerif when both reads returned non-font
  bytes. Compose resolved two distinct non-default typefaces. Both contained the
  tested Latin, Persian and digit glyphs; joined pehs had a shorter RTL advance
  than the two isolated pehs separated by a zero-width non-joiner.
- The [Compose tests](../androidApp/src/androidTest/kotlin/ir/hfathi/setwise/resources/AndroidVideoResourcesTest.kt)
  exercised the installed activity, paused position through language and appearance
  changes, localized failure and retry, native surface descriptions, release and a
  fresh player on reopening. These cases do not request remote video.

Earlier runs are separate failures: a locked Genymotion API 35 device reported
zero tests. The first SDK 37.2 run passed 22 shared cases but timed out after 550 s
with an empty app XML; a direct app attempt also timed out after 245 s. With only
the temporary emulator running and installation separate from compilation,
`adb shell am instrument -w -r -e package ir.hfathi.setwise.resources` with the
`androidx.test.runner.AndroidJUnitRunner` component in each test package passed
23 shared and two app cases on the corrected APKs.

The Gradle connected run then passed the same 25 cases on SDK 37.2. It executed
four of 123 actionable tasks, with the other 119 up-to-date. Both JUnit groups
had zero failures, errors or skips. The connected command, with the same cache,
worker, logging and memory flags as the assembly above, was:

```sh
./gradlew :shared:connectedAndroidDeviceTest :androidApp:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.package=ir.hfathi.setwise.resources \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
```

#### Resolved theme and system bars

Offline inspection on SDK 37.2 exposed black status icons on the dark `#202A35`
background when the OS was in Light mode. The clock area of each dark capture
contained 218–270 black pixels and no white pixels. The initial compact run did
not satisfy the final network-state check; only its pixels are used for diagnosis.
The wide run confirmed airplane mode, Wi-Fi and mobile data disabled, and no
default network before and after the captures.

After binding both bars to the resolved theme, a fresh 320-file export based on
`fd78792` executed **168 Gradle tasks** with no input changes. It used the assembly
command above with `:shared:testAndroidHostTest :shared:jvmTest :desktopApp:test
:shared:clientContractsJvmReport :desktopApp:jacocoTestReport
-Psetwise.clientContractCoverage=true :desktopApp:packageUberJarForCurrentOS
:shared:compileTestKotlinIosSimulatorArm64` and the two public fixture variables.
All **184 host tests** passed with zero failures, errors or skips (72 Android host,
101 shared JVM, 11 Desktop). The full shared JVM report measures **773/773 lines
and 497/497 branch outcomes**, including `VideoLabApp.kt` at 88/88 and 76/76.
Desktop host-only totals remain 157/247 and 80/140. iOS test sources compiled.
The next SDK 37.2 installation timed out after 115 s during a system server
failure, before any new device tests ran.

The disposable Android 15/API 35 arm64 AOSP emulator passed 23 shared and two
application cases with the same Gradle command. With the first system-bar change,
dispatching a configuration event after selecting Dark set light-status-bar
appearance back to `true`; the new regression failed at that assertion. AndroidX
retains the original detector for a window, so its callback now reads the most
recent resolved theme. The same regression then passed for both explicit themes.

The emulator's three-button taskbar kept its OS icon tint even when the app set
the opposite navigation flags. On the resulting mismatched backgrounds, the
measured contrasts were **1.681:1** (OS Light/app Dark) and **1.684:1** (OS Dark/app
Light). Trying AndroidX's default scrim improved the former to 7.801:1, but the
latter remained 2.071:1. The final opaque navigation surface matches the OS icon
appearance, while the top clock continues to match the app background.

The final [application suite](../androidApp/src/androidTest/kotlin/ir/hfathi/setwise/resources/AndroidVideoResourcesTest.kt)
passed all three cases in each OS appearance on API 35 with zero failures, errors
or skips. The app-only connected command executed 11 of 91 actionable tasks in OS
Light and two in OS Dark. The installed APK matched SHA-256
`8ba682b12b59954a8f99a668143390431861e68dba1b8266e778b68d0b5d9c8c`;
all six bundled resources still matched the source bytes. On the compact device
with each OS appearance, captures covered System → Light → Dark → System:

| Measured region | Foreground | Background | Contrast |
| --- | --- | --- | ---: |
| Clock, app Light | `#616362` | `#F3F7F5` | 5.602:1 |
| Clock, app Dark | `#FFFFFF` | `#202A35` | 14.543:1 |
| Navigation buttons, OS Light | `#44464F` | `#FFFFFF` | 9.397:1 |
| Navigation buttons, OS Dark | `#C5C6D0` | `#000000` | 12.363:1 |

An earlier post-reboot offline attempt timed out at `am start -W` before taking
screenshots. A new run on the verified APK passed and was visually reviewed at
720×1560 and 1760×1560 pixels (320 dpi, 1.0 font scale). All **16 offline captures**
passed the 4.5:1 clock and 3:1 navigation checks. Both sizes preserved the paused
5000/10000 ms position through the four language/theme combinations, with joined
Persian, the unmirrored `A -> B` marker, translated errors and retry. Airplane mode,
disabled Wi-Fi and mobile data, and no active default network were confirmed before
and after each matrix using `adb shell cmd connectivity airplane-mode`,
`settings get global` and `dumpsys connectivity`. These are lab screenshots and
three-button pixel checks on one emulator, not evidence for other device types
or OS accessibility services.

#### Player ownership during recreation

Bytecode review found two handwritten conditions that the previous JaCoCo totals
did not measure. Kotlin inlined both `onDispose` lambdas into `Effects.kt` with
zero counters. The shared screen now registers a disposal effect only for a
screen-owned player. Android checks `isChangingConfigurations` in a regular
function at detach time. `javap -p -c -l` shows the decisions in
`VideoPlayerScreen.kt:45` and `AndroidVideoPlayerLab.kt:91`, with no conditional
left inside either generated `dispose()` method.

The new Android regression selects Dark and Persian and retains the native player
and its localized invalid-source error across a real `ActivityScenario.recreate()`.
Replacing the content view without finishing the Activity then releases the
player. All four application resource cases passed on API 35. The existing JVM
ownership tests exercise replacing players, changing owners and removing the
screen. The host command above passed **72 Android host, 101 shared JVM and 11
Desktop tests** after the change; iOS simulator test sources also compiled.
JaCoCo now reports **774/774 lines and 491/491 outcomes** on shared JVM, including
`VideoPlayerScreen.kt` at 59/59 and 34/34. Only line 45 changed the branch total:
the old two-key effect had eight reported outcomes on that line; the ownership
condition now has two. No source or branch exclusions were added.

An isolated Android coverage run used the connected command above via
`:androidDeviceCoverageReport -Psetwise.androidDeviceCoverage=true` with the same
resource package filter. All **23 shared and four application cases** passed.
Replaying the two execution files against the original compiler output reproduced
the combined XML counters (635/1023 lines, 269/639 outcomes) and both decisions
had two covered outcomes. The 94 shared and 13 app class files matched the
ordinary build byte for byte before instrumentation. With the additional runner
argument `-Pandroid.testInstrumentationRunnerArguments.notClass=ir.hfathi.setwise.resources.AndroidVideoResourcesTest#activityRecreationKeepsTheLocalizedNativePlayerUntilItsCompositionIsRemoved`,
the other 26 cases still passed and line 91 remained executed, but its second
outcome was missed. These filtered runs establish the lifecycle measurement,
not full Android coverage.

The rebuilt Desktop JAR (SHA-256
`3ec7f0b6eeac0ae6dea73d8a44adbacec454ae15c5d543a00438bac19aab0fa1`) passed
the offline driver above. All 18 captures matched their previously reviewed PNGs
byte for byte, including both font-failure fixtures. The displayed and host runs
again measured 173/247 Desktop lines and 82/140 outcomes.

### Android device coverage

With one selected emulator and the public HTTPS probe base configured, run:

```sh
./gradlew :androidDeviceCoverageReport -Psetwise.androidDeviceCoverage=true \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  --continue --no-build-cache --max-workers=1 --console=plain \
  '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8' \
  -Pkotlin.compiler.execution.strategy=in-process
```

The opt-in task instruments the KMP device target and the debug app. It combines
the connected suites' `.ec` files against both Kotlin compiler outputs **before**
Android instrumentation and dexing. This counts shared code exercised by the app
without adding percentages or counting common sources twice. JaCoCo 0.8.14 writes
`build/reports/android-device/report.xml` and an adjacent `html/` tree. The
[storage process probe](native-storage.md#commands-and-process-evidence) uses the
installed test APK separately. The [tooling fixtures](../.github/probes/coverage/README.md)
require their own invocation.

The following controls used an isolated export based on `95476cb` with the
coverage and test changes. They used the worker and JVM settings above with
`--configuration-cache`:

- `:androidDeviceCoverageReport --dry-run` without the opt-in failed with task
  not found. With it, both connected tasks preceded the data check and report.
  Adding `-Psetwise.coverageProof=true` failed configuration. The separate
  `:shared:coverageProofAndroidReport -Psetwise.coverageProof=true --dry-run`
  still selected the shared device suite.
- In the export only, the report command with `-x :shared:connectedAndroidDeviceTest
  -x :androidApp:connectedDebugAndroidTest` tested missing and zero-byte execution
  data for each suite. The app checks supplied a real shared execution file so
  only the app input was invalid. All four runs failed with the expected suite
  name; the last three reused the configuration cache. All control files were
  removed before device execution.

The first prototype build timed out during assembly. An early integrated dry
run also timed out and exposed a Gradle DSL receiver error. With the `debug`
configuration inside `buildTypes`, the connected run reached both suites. Its
ten app cases passed, but one of 24 shared cases failed: the new inventory test
passed a directory to `Res.getUri`, which opens **files** on Android. Gradle
correctly failed before producing a combined report. The [corrected test](../shared/src/androidDeviceTest/kotlin/ir/hfathi/setwise/resources/AndroidUiFontTest.kt)
resolves a packaged font and JSON file, then lists each parent directory through
`AssetManager`. It checks the generated resource inventory as well as the physical
catalogs, fonts and license files.

The [Compose selection tests](../androidApp/src/androidTest/kotlin/ir/hfathi/setwise/resources/AndroidResourceSelectionTest.kt)
exercise Persian and unsupported locales, layout direction, recomposition with new
startup inputs, malformed catalogs, unavailable fonts and the localized recovery
surface. They check the LTR position inside Persian UI, pausing and releasing the
right player after replacement, and removing and restoring the native lab.

The corrected API 35 arm64 run used the command above with `--configuration-cache`
and `-Pandroid.testInstrumentationRunnerArguments.package=ir.hfathi.setwise.resources`.
All **24 shared and 11 app cases** passed, with no skips. It reused the configuration
cache and executed 13 of 129 tasks. Replaying the two `.ec` files independently
against all 107 original compiler classes reproduced the Gradle XML, including
session IDs and per-line counters. The six files in the shared resources package
and the three consumers below had no misses in this run or the shared JVM run:

| Resource selection and rendering | Android lines / outcomes | Shared JVM lines / outcomes |
| --- | --- | --- |
| Catalogs, keys, fonts and typography (including each target's decoder) | 223/223 · 98/98 | 222/222 · 94/94 |
| `VideoLabApp.kt` | 88/88 · 76/76 | 88/88 · 76/76 |
| `VideoPlayerLabels.kt` | 49/49 · 10/10 | 49/49 · 10/10 |
| `VideoPlayerScreen.kt` | 59/59 · 34/34 | 59/59 · 34/34 |

The full Android report for this filtered run measured **686/1023 lines and
301/639 outcomes**. All 29 handwritten paths were present (650/987 lines and
301/639 outcomes). `Platform.kt` contains declarations only; `AndroidVideoSample.kt`
has inlined constants. The other 36 lines belong to the generated `Res.kt`,
`ActualResourceCollectors.kt`, `Font0.commonMain.kt` and `Drawable0.commonMain.kt`.
`Effects.kt` has zero counters. `javap -v` confirmed the 11 compiler classes without
JaCoCo class entries are synthetic: seven enum tables and four method references
for play, pause, retry and dispose. The report retains unexecuted product code.

#### Unfiltered suites and ordinary build

On the same API 35 emulator, `adb shell cmd uimode night yes` and `adb shell wm
size 1760x1560` selected Dark landscape (880 × 780 dp). Running the report command
with `--configuration-cache` and **no package filter** reused the cache and ran
five of 129 tasks. All **86 shared and 20 app cases** passed with no skips.
Both execution files reproduced the Gradle counters in the independent replay.
After `adb shell wm size reset` and `adb shell cmd uimode night no`, the separate
storage probe passed its two cases against the installed shared test APK, using
distinct writer and reader processes with SQLite 3.44.3.

| API 35 device measurement | All lines | Handwritten lines | Branch outcomes |
| --- | ---: | ---: | ---: |
| Unfiltered, wide/Dark | 1001/1023 | 965/987 | 607/639 |
| Local replay including the compact/Light resource run | 1003/1023 | 967/987 | 610/639 |

The second row loads all four distinct execution sessions into JaCoCo once. Both
runs had identical source, APK and compiler class hashes. This covers both OS
navigation-bar choices in `MainActivity.kt` (18/18 lines, 2/2 outcomes) and both
surface layouts. Misses remain in the native player lab (62/68, 22/26), player
(134/135, 87/96), framework engine (22/28, 4/20) and sample greeting/platform
helpers (0/7, no measured branches). CI reports only its own connected execution.

Repeating the [ordinary assembly](#android-packaged-resources-and-device-checks)
without coverage executed 15 of 122 tasks. The 94 shared and 13 app compiler
classes were byte-identical to the report inputs. The ordinary APKs' DEX files
contained neither `$jacocoData` nor `org/jacoco/agent`. Both resource-bearing
APKs again contained the six original files exactly once. The installed debug
app matched SHA-256 `13a04ddef68e48171420f05a6f3f9a9f69fb93fa1a38ebb82b2aa2ec4b87ea30`.

### Keyboard focus and large text

The previous keyboard indication tinted the entire button. On API 35 the change
at its boundary was below the [3:1 target](design/visual-spec.md#semantic-token-candidates),
and Light text fell below 4.5:1. The lab now uses Material 3's inset focus ring
in the existing action and on-action colors. The ring stays inside the button
when keyboard traversal scrolls it flush with the bottom of the viewport.

The unfiltered [device command](#android-device-coverage) with `--configuration-cache`
passed **86 shared and 20 app tests** on the compact Light emulator. Independent
replay of the two sessions matched the new report: **1007/1028 lines, 607/639
outcomes** overall, including **971/992 handwritten lines**. The six resource
files still measured 223/223 lines and 98/98 outcomes. The three shared UI consumers
measured 201/201 and 120/120, including `VideoLabApp.kt` at 93/93 and 76/76.
The earlier wide run uses different classes and is not combined with this one.

The [ordinary assembly](#android-packaged-resources-and-device-checks) reproduced
all 107 compiler classes and the six packaged assets. The installed debug APK
matched SHA-256 `bb15a01ed2dd7e8e17697bcf9159231e39462a88fa3a717243f1ccd9ba074f53`.
On the disposable 720 × 1560 emulator at 320 dpi, `adb shell settings put system
font_scale 2.0` and `adb shell input keyevent KEYCODE_TAB` / `KEYCODE_ENTER`
exercised the language, appearance and simulated player controls. The original
1.0 scale was restored. An initial pre-fix driver assertion looked for an offscreen
label; the corrected check scrolls it into view before comparing the paused state.

| API 35, 200% text | Boundary change before → after | Focused text contrast before → after |
| --- | ---: | ---: |
| Light, English language and Persian appearance buttons | 1.216:1 → 5.427:1 | 4.463:1 → 5.427:1 |
| Dark, Persian open button | 1.179:1 → 7.139:1 | 6.053:1 → 7.139:1 |

For each unchanged button rectangle from `uiautomator dump`, `adb exec-out screencap -p`
provided the before/after pixels. Comparing the dominant color across the central
40 pixels of each row found four rows above 3:1 at **each** edge after the fix,
zero before. Text contrast uses the two most frequent colors inside the label
bounds, excluding the ring. Review of 18 captures confirmed Persian wrapping, the
LTR marker and the same paused 0/10000 ms position after switching back to English.

The [JVM Compose regression](../shared/src/jvmTest/kotlin/ir/hfathi/setwise/resources/VideoLabResourcesTest.kt)
first reproduced the defect on the old UI: the strongest change at the top center
was only 1.043:1. The final test requires **two rows per edge** with at least 3:1
change across the middle third of the button. It uses Tab and Enter in both
languages and both explicit themes. The host run used the Gradle invocation from
[the system-bar checks](#resolved-theme-and-system-bars) with only the shared
device test APK selected for Android assembly. All **185 tests** passed (72 Android
host, 102 shared JVM, 11 Desktop). The full shared JVM report measured **779/779
lines and 491/491 outcomes**, including all 743 handwritten lines. The iOS simulator
test sources compiled. Desktop host-only coverage measured 157/247 and 80/140.

The macOS arm64 JAR (`b503814f82f4a65b9d1fccfca0123507de83976cfc3ba8b240d659f791c15516`)
matched all 16 Desktop and 95 shared compiler classes and the six resource inputs.
All 18 [offline Desktop captures](#offline-desktop-regression) matched the prior
review byte for byte, including both corrupt-font fixtures. Combining only this
build's host and normal displayed runs measured 173/247 lines and 82/140 outcomes
in the application.

An earlier [Web run](#web-landmark-and-production-bundle-regression) timed out at
970 seconds after three shared JS HTTPS probe failures. The shared Wasm suite had
passed 80/80. A separate incremental build with the focus change used the same
[one-worker settings](#offline-language-changes-in-both-web-targets). Gradle
finished in 378 seconds (47 tasks executed, 82 up-to-date). All four browser
suites executed, both distributions rebuilt, and the five JUnit groups passed
**196/196** including 18 Playwright tests. Each bundle contained the original
HTML, CSS, catalogs, fonts and licenses. No exported input changed.

Of 24 reviewed Web captures, 20 matched the previous review byte for byte. The
four compact differences were confined to recently clicked buttons and their
antialiased edges. Repeating the 360 px pointer sequence with nine consecutive
captures per paused state showed the transient feedback fading. The last two
frames matched in every state, and JS and Wasm settled on identical PNGs for
all four language/theme pairs.

In a separate Chrome check at 360 × 780 CSS pixels and device scale 2, the
browser went offline after initial load. Tab entered the canvas and focused the
English language button; Enter switched to Persian. Tab then focused appearance
and Enter selected Light. Comparing the same button bounds before and after Tab
under both system themes gave **5.427:1** in Light and **7.139:1** in Dark across
the middle third of at least two device-pixel rows on each edge, in all eight
JS/Wasm captures. No further requests or page exceptions occurred.

### Resource coverage checks in CI

The [two resource checks](ci.md#reports-without-issue-spam) passed against the
unfiltered reports from the keyboard-focus builds. Source hashes matched the
measured inputs. Across the six resource sources and three shared UI consumers,
JVM measured **423/423 lines and 214/214 outcomes**, Android **424/424 and
218/218**. The original inventory missed `UiFont.skia.kt`; it now includes
`shared/src/skiaMain/kotlin` on JVM, JS and Wasm and `shared/src/webMain/kotlin`
on both browser targets.

On each target, the check rejected a missing report, a missing session, an
absent `UiCatalog.kt` mapping and a missed `VideoLabApp.kt` branch. Removing
two outcomes from both the line and file totals initially passed. Reconciling
those totals with the class counters now rejects that copy of each report too.
All 135 Python tests and `actionlint -shellcheck= .github/workflows/ci.yml`
passed locally. These checks cover the selected sources; the full reports keep
the adapter and entry-point misses.

#### Android font status without network access

The initial platform surface passed the [filtered device command](#android-device-coverage)
with `--configuration-cache` and `-Pandroid.testInstrumentationRunnerArguments.package=ir.hfathi.setwise.resources`.
Each of compact/Light and wide/Dark passed 24 shared and 11 app cases. Both
reported 426/426 lines and 220/220 outcomes in the resource selection. The
four matching execution sessions together measured 694/1030 and 306/641 in
the full inventory. These runs predate the larger browser text adjustment.

For the [revised viewport](#font-recovery-with-larger-browser-text), the API 35
arm64 emulator used `adb shell svc data disable`, `adb shell svc wifi disable`
and `adb shell cmd connectivity airplane-mode enable`. Before and after each
filtered run the default network was absent, airplane mode enabled and both
radios off. The [wide/Dark overrides](#unfiltered-suites-and-ordinary-build)
were then reset. After disabling airplane mode and enabling data and Wi-Fi, the
unfiltered run required an active default network.

| Device run | Passed (shared + app) | Full lines | Full branch outcomes |
| --- | ---: | ---: | ---: |
| Offline resources, 720 × 1560 Light | 24 + 11 | 692/1029 | 305/643 |
| Offline resources, 1760 × 1560 Dark | 24 + 11 | 691/1029 | 305/643 |
| Online unfiltered, 720 × 1560 Light | 86 + 20 | 1008/1029 | 611/643 |

Each run passed the Android resource check at **425/425 lines and 222/222
outcomes**, including `VideoLabApp.kt` at 94/94 and 80/80. Independent replay
matched each Gradle report. All three runs had identical Android inputs, APKs
and compiler classes. Replaying the four offline sessions together gave
693/1029 and 308/643. All six sessions together measured **1009/1029 and
614/643**, including 973/993 handwritten lines. The native lab, player, framework
engine and sample helpers still have the [previous misses](#unfiltered-suites-and-ordinary-build).

Ordinary assembly executed 15 of 122 tasks and reproduced all 107 compiler
classes and six assets in each resource-bearing APK. The 34 DEX files across
the three APKs contained no JaCoCo data or agent markers. The installed debug
APK matched SHA-256 `2802a5805e2df0277ba759e0eefccf837ccfd09a3593514337c17aefd4e93560`.
Display, font scale, theme and network settings were restored before shutdown.

#### Android language switch during native playback

The [online UI test](../androidApp/src/androidTest/kotlin/ir/hfathi/setwise/video/AndroidPlaybackLanguageTest.kt)
plays the public HTTPS sample in the installed activity. After the first frame,
switching to Persian must translate the frame notice and keep the same playing
engine. The test uses the Persian pause, midpoint and end controls. A missing
sample must clear the notice, disable midpoint seek and expose Retry. Switching
back must show the English failure. This network test is outside the offline
resource package.

On API 35 arm64, 720 × 1560 Light, the [device report command](#android-device-coverage)
with `--configuration-cache` and no test filter executed 23 of 129 tasks in
4m 52s. All **86 shared and 21 app cases passed** without skips. The Android
resource check passed at **425/425 lines and 222/222 outcomes**. Independent
replay reproduced the full report: **1015/1029 and 615/643**.

The app test APK changed. All 107 production classes, the instrumented app APK
and the shared test APK matched the [two offline runs](#android-font-status-without-network-access).
Combining those four offline sessions with this run's two sessions measured
**1016/1029 and 618/643**. The native lab reached 67/68 and 24/26; the texture
resize callback, empty ViewModel cleanup and missing Activity paths remain
uncovered. The ordinary debug APK was restored and its installed hash verified.

## Scoped review

**SW-026A passed local [card review](testing-strategy.md#card-acceptance-and-release)**
for the video labs. Its original 63-key [catalog](#catalog-and-api) and existing error
resources support exactly en/fa. [Input checks](../.github/tests/test_ui_catalog.py)
and [runtime tests](#verification) cover key parity, typed interpolation, integer
plurals, code mappings, missing translations, unknown keys and safe recovery.
The [bundled fonts](#bundled-fonts-and-offline-loading) and mixed-script labels
were exercised on [Android](#android-font-status-without-network-access),
[macOS](#offline-desktop-regression) and [Chrome JS and Wasm](#offline-language-changes-in-both-web-targets).
On Web, offline switching starts after the local resources have loaded.

For the production changes in `git diff -U0 cb9fdbf...1608c45`, the source
hashes matched the tested inputs. On JVM and Android the review matched each
changed Kotlin file by package and filename, reconciled JaCoCo line entries with
file counters and counted outcomes on the new side of each hunk. It also checked
the surrounding files for misses. The 17 distinct Kotlin files overlap across targets.

| Report | Changed files | Changed executable lines hit | Changed branch outcomes hit |
| --- | ---: | ---: | ---: |
| [Shared JVM](#font-recovery-with-larger-browser-text) | 10 | 330/330 | 166/166 |
| [Desktop app](#desktop-owner-replacement-on-the-first-frame) | 1 | 11/11 | None mapped to the changed lines; 8/8 in the file |
| [Android device, shared and app](#android-language-switch-during-native-playback) | 12 | 352/352 | 180/180 |
| [Web JS](#language-changes-on-an-attached-html-video) | 13 | Blocked | Blocked |
| [Web Wasm](#language-changes-on-an-attached-html-video) | 13 | Blocked | Blocked |

The full [resource selection](#resource-coverage-checks-in-ci) measured 424/424
lines and 218/218 outcomes on JVM, 425/425 and 222/222 on Android. The only
reported misses in changed files were in `AndroidVideoPlayerLab.kt`: empty
ViewModel cleanup, missing Activity and the no-op texture resize callback
(lines 46, 51 and 110, unchanged from base lines 44, 49 and 108). None selects
resources. Both [detach outcomes](#player-ownership-during-recreation) and the
localized frame notice were exercised.

### SW-026B language verification

**SW-026B passed local [card review](testing-strategy.md#card-acceptance-and-release)**
for the [R1-13](product-v1.md#r1-13--english-and-persian) language preference in
the current Android, Desktop and Web labs. The final unfiltered Android run
passed all 116 tests, including real HTTPS playback. Merge still requires the
[hosted checks](ci.md#trigger-and-checks).

The [controller tests](../shared/src/commonTest/kotlin/ir/hfathi/setwise/resources/AppLanguageTest.kt)
cover locale syntax, absent, invalid and denied reads, overrides, restart, concurrent
restore, ordered writes, stale failures and cancellation. The [Compose tests](../shared/src/jvmTest/kotlin/ir/hfathi/setwise/resources/LanguageSelectionTest.kt)
hold back a stored Persian choice and check the first observed language. A test-only
editor retains the exact draft `A تمرین ۰۱۲٫` through a system change, appearance
change, failed language write and retry. Its launch effect records one request.
Real sign-in, workout and outbox flows do not exist in this lab.

The local runs used the [public fixture variables](#verification), installed Chrome
and the following commands, one Gradle invocation at a time. `--offline` selects
cached build dependencies; the existing HTTPS tests still use the network.

```sh
build() {
  ./gradlew --offline --no-configuration-cache --continue --no-build-cache \
    --max-workers=1 --console=plain "$@" \
    '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8' \
    -Pkotlin.compiler.execution.strategy=in-process
}
SKIKO_RENDER_API=SOFTWARE_COMPAT build :shared:testAndroidHostTest :shared:jvmTest \
  :desktopApp:test :shared:clientContractsJvmReport :desktopApp:jacocoTestReport \
  -Psetwise.clientContractCoverage=true -Psetwise.desktopDisplay=true \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS
python3 -B .github/scripts/ui_resource_coverage.py jvm
python3 -B -m unittest discover -s .github/tests -p 'test_*.py'
build :shared:jsTest :shared:wasmJsTest :webApp:jsTest :webApp:wasmJsTest \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution
.github/probes/browser-storage/node_modules/.bin/playwright test \
  --config=.github/probes/web-resources/playwright.config.cjs
build :androidApp:assembleDebug
ANDROID_SERIAL=emulator-5582 build :androidDeviceCoverageReport \
  -Psetwise.androidDeviceCoverage=true \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
# Only after a successful device run with a fresh report:
python3 -B .github/scripts/ui_resource_coverage.py android
```

Use the [locked Playwright installation](browser-storage.md#reproducible-experiment)
and replace the example serial with that of the selected test emulator.

**Host and Desktop.** All 78 Android host, 110 shared JVM, 15 Desktop and 136
Python cases passed locally. Shared JVM JaCoCo measured **841/841 lines, 533/533
outcomes** including generated resources. The [resource check](#resource-coverage-checks-in-ci)
measured **485/485 and 256/256**. Of these, `AppLanguage.kt` covered 44/44 and
30/30. The [Desktop tests](../desktopApp/src/test/kotlin/ir/hfathi/setwise/DesktopLanguageStoreTest.kt)
exercise actual files, failed atomic replacement, cleanup and retry.

The macOS arm64 JAR (`fb2e00d6e00cb779d0251c6a43199beb8eea75ba36bc9a8ce7a051ae5330f553`)
matched all 18 Desktop and 102 shared compiler classes. With a fresh temporary
home and outbound connections denied, three separate JVMs ran the packaged entry
point. The first exercised the [display matrix](#offline-desktop-regression) at
430 and 1000 px and ended in Persian. The second opened in Persian with an English
JVM default and chose English. The third opened in English with a Persian default.
The host-only Desktop report measured 177/270 and 80/134. Adding those three
matching processes measured 200/270 and 82/134.

Two more offline JVMs used the same JAR and a separate temporary home. A
[network denial](#offline-desktop-regression) made JavaFX playback fail. Replacing
the language file with a directory also made saving Persian fail. After removing
the directory, the driver invoked the two Persian actions through Swing's
accessibility tree. **Retry** restarted preparation, left the language warning
visible and wrote no file. **Retry saving language** wrote `fa` and cleared only
that warning. The media error and Dark choice remained. A new English-default JVM
opened in Persian. The separate appearance file was unchanged.

JaCoCo replay of these six matching Desktop sessions measured **255/270 lines
and 96/134 outcomes**. The misses are in the existing JavaFX engine, player and
window close handler. These runs tested network failure, not successful decoding.

Compared with `23670b4`, changed executable lines and branch outcomes in the
shared JVM report were **65/65 and 46/46**. Desktop covered **25/25** changed
lines; JaCoCo mapped no branch to those lines. The full store covered 18/18
lines, including the exception paths. The entry point covered 19/19 lines and
one of two outcomes; the miss is the unchanged `onCloseRequest` line.

**Web.** An initial JS case caught `fa-Arab-IR` falling back to English. Anchoring
the full pattern prevents a shorter match from winning. That run also had four
HTTP timeouts across JS and Wasm. An early browser test removed `indexedDB`
entirely on recovery; restoring access to the real database fixed the test.
Those runs are separate from the following results.

ChromeHeadless passed 84 shared JS, 86 shared Wasm and nine Web app
tests per target. The build was interrupted during distribution assembly after
the four suites executed. The successful build reused their byte-identical JUnit
reports with the same inputs. These count once. The [production browser suite](../.github/probes/web-resources/catalog.spec.cjs)
passed **40/40**, including seven preference cases per target. They check initial
language and direction, cross-target reloads, invalid values, denied access,
schema rollback, abort after a successful request, timeout and retry. This
exercises the [F09](planning/sw016-reestimate.md#follow-up-work-and-exit-criteria)
IndexedDB bindings for this preference on Chrome.

One case per target combines an aborted language write with an HTML video error.
Only an explicit load or playback retry permits a single locally intercepted
media request. Retrying playback leaves the Persian warning visible and the
language key absent. Retrying the save commits `fa` without reloading the video
or clearing its error. All 30 distribution files and 40 screenshots matched
the previous 38-case run byte for byte. The offline playback captures at 360
and 1280 px show 5000/10000 ms in both languages and both themes.

Three separate Chrome processes shared one temporary profile and loopback origin.
JS started in Persian (`fa-Arab-IR`) and saved English. Wasm started in English
despite `fa-AF` and saved Persian. JS then started in Persian despite `de-DE`.
The first observed status or control used the expected language on each launch.
Aborting the first write in each direction left the previous value intact; the
localized retry committed the selection. No external page requests were observed.
Both distributions contained all seven original resource files byte for byte.
The source and tested distribution hashes matched for both targets. Original
Kotlin lines and branches for the five changed files on each target remain
[unmeasurable](#remaining-acceptance-gates).

**Android.** On an Android 15 / API 35 AOSP emulator, two runs reproduced a
route reset on switching to `fa-IR`. The system dispatched `0x2104` and relaunched
the Activity. Handling `screenLayout` alongside `locale` and `layoutDirection`
fixed it. The [device regression](../androidApp/src/androidTest/kotlin/ir/hfathi/setwise/AndroidLanguageStoreTest.kt)
uses `LocaleManager` to change to `fa-IR` then `de-DE` while playing. It checks
RTL then LTR, the same Activity, 5000/10000 ms and no saved override. A separate
test causes a real file replacement failure, retries in Persian and checks the
saved value and playback state.

The ordinary debug APK (`55d101536c73ad481bb680ff80dcdb69ef6d8f259cf321443c56bc6b7036fb4c`)
contained all seven packaged resources and no JaCoCo probes. Four distinct
processes exercised the installed app. Changing framework locales kept the lab
open. Switching appearance left the preference file intact. Subsequent launches
restored first Persian and then English. The eleven captures include both
languages in Light and Dark and the return to System on restart.

The [offline procedure](#android-font-status-without-network-access) used the
device command above with the additional argument
`'-Pandroid.testInstrumentationRunnerArguments.tests_regex=ir[.]hfathi[.]setwise[.][rA]'`.
The XML inventory matched the shared and app `resources` tests plus
`AndroidLanguageStoreTest` exactly: **30 shared and 14 app tests passed** in each
of compact/Light and wide/Dark. Both runs had airplane mode enabled, Wi-Fi and
mobile data off and no default network. They measured **486/486 lines, 260/260
outcomes** in resource selection and **95/95, 48/48** on the changed lines across
five Android and shared Kotlin files. The full reports retained all compiler
outputs: 782/1119 lines and 345/683 outcomes in Light, 781/1119 and 345/683 in
Dark. Replaying each pair of execution files reproduced its Gradle report. The
four sessions had identical inputs, 121 compiler classes and three APK hashes.
Together they covered **783/1119 lines and 348/683 outcomes**, including all 19
lines and both outcomes in `MainActivity.kt`. Display and connectivity settings
were restored afterwards.

Four unfiltered runs failed before producing a combined report. The first had
two shared HTTP failures; the next three passed all 92 shared tests. Each run
passed 21 of 24 app tests. All three failures involved the
[public video](android-video.md#licensed-public-sample): the frame and language
check, replacement after retry, and seek/replay. Player logs showed byte-range
requests during preparation before the 20-second deadline expired. After
reconnection the unmodified [frame and language test](#android-language-switch-during-native-playback)
passed once independently on the same emulator without coverage.

A separate diagnostic split the same 116 cases into five AndroidJUnitRunner
invocations on the installed APKs: the shared suite, the other 21 app tests and
one invocation per failing media test. `adb shell am instrument -w -r` used
`-e coverage true -e coverageFile <unique-file>` with `-e sw014BaseUrl https://httpbingo.org/`
for shared and `-e class <class#method,...>` for app selections. Matching the
start and finish events to the original XML inventory gave 112 passes, no skips
and four failures: the three media tests and one shared HTTP timeout. Three
successive device range reads of the video took 18.5 seconds in total. A separate
HTTP probe took 20.6 seconds. No diagnostic or failed run contributed to the
passing coverage counts.

After transfer times improved, the **unfiltered** command above ran against
`b5dcac5` on the same API 35 emulator in 2m 50s. All **92 shared and 24 app
tests passed** with no skips. The case names matched the original 116, including
the real frame/language switch, retry with a replacement source and seek/replay.
The sample, assertions and preparation deadline were unchanged. The resource
check passed at **486/486 lines and 260/260 outcomes**. Independent replay of
the two fresh execution files reproduced the full report: **1105/1119 lines
and 655/683 outcomes**.

The online run matched both offline runs by input, compiler output and all
three installed APK hashes. Replaying just those six successful sessions gave
**1106/1119 lines and 658/683 outcomes**, including 1070/1083 handwritten lines.
All 31 handwritten source paths were present. All five changed files had zero
misses. The remaining misses are in six files identical to `23670b4`: the
framework video engine, Android player and lab, `Greeting.kt`, `GreetingUtil.kt`
and `Platform.android.kt`.

Rebuilding and reinstalling the ordinary debug APK restored the saved English
choice. Its ZIP entry order differed from the earlier smoke build; all 179
entries had identical contents. After the successful online run, the installed
ordinary APK again matched that restart build byte for byte.

## Remaining acceptance gates

**Merge** requires the [hosted checks](ci.md#trigger-and-checks), including
Ubuntu/Xvfb and the iOS simulator. Local runs do not establish a hosted result.

**Release** remains blocked:

- **Native clients:** The [SW-026B runs](#sw-026b-language-verification) missed
  13 lines and 25 outcomes on Android, 15 and 38 on Desktop. Keep these misses
  in the [F01 inventory](planning/sw016-reestimate.md#follow-up-work-and-exit-criteria).
- **Web:** The [measurement probe](../.github/probes/coverage/README.md#javascript)
  mapped eight JS outcomes for ten Kotlin outcomes and no Kotlin line entries
  in its fixture. Wasm function ranges do not establish Kotlin line or branch totals.
  [F02 and F03](planning/sw016-reestimate.md#follow-up-work-and-exit-criteria)
  describe the separate tooling investigations. Passing browser tests cannot
  supply these missing measurements. The earlier clean-export Wasm HTTPS timeout
  is retained separately from subsequent passing runs.
- **Presentation:** The [Web ARIA findings](#web-landmark-and-production-bundle-regression),
  OS screen-reader checks and [full presentation matrix](testing-strategy.md#presentation-matrix-and-state-invariants)
  remain open.
