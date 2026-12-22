# Shared UI resource catalogs (SW-026A, catalog foundation)

This is the catalog/validation slice of SW-026A, not completion of its UI and font
acceptance. The current video labs still use their existing copy bundles. Connecting
all shared/platform UI usages, guarding against inline prose, integrating tested
offline font fallbacks and reviewing actual shaped text remain the next slices of
this same task. No production screen, authentication or workout feature is added.

## Catalog and API

The [bundled catalog](../shared/src/commonMain/composeResources/files/ui-strings.json)
contains 63 English/Persian keys inventoried from the existing shared, Android,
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

`UiLanguage` has exactly English/en and Persian/fa. Callers supply the selected value;
system-locale resolution, preference restoration and persistence remain SW-026B.
Appearance is not an input and cannot alter resource selection.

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

## Verification

`UiCatalogContractTest` exercises the actual asset bytes on JVM and browsers, source
asset bytes on Android host, and packaged assets when the Android device runner is
available. Its malformed fixtures mutate those same assets; there is no duplicate
hand-maintained translation fixture. Cases cover missing/blank/unknown translations,
arguments/types, plural categories, 0/1/2 and maximum integer counts, mixed-script/literal
arguments, every error/path/reason, unknown server input, invalid UTF-8, I/O failure,
cancellation and fatal errors. These assertions do not prove visual shaping.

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
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  :shared:compileTestKotlinIosSimulatorArm64 :shared:compileAndroidDeviceTest \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain

python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
python3 .github/scripts/test_summary.py --label 'Resource catalog regression' \
  shared/build/test-results/testAndroidHostTest shared/build/test-results/jvmTest \
  shared/build/test-results/jsBrowserTest shared/build/test-results/wasmJsBrowserTest
```

### Local observations on 2026-12-23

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

No Android device was connected and this host has only Xcode Command Line Tools;
device/simulator execution is not claimed. UI integration, native/browser font failure
fallbacks, offline shaping and the actual en/fa × light/dark rendering matrix are
still open. SW-026A remains incomplete; this foundation does not advance SW-026B.
