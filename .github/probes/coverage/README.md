# Coverage instrumentation proof

The SW-015 fixtures in this directory are an opt-in feasibility probe. Ordinary
Gradle tasks do not compile those fixtures. SW-025's separate
`client-contracts.gradle` generates a full shared JVM report without adding fixture
sources; see the [client contract guide](../../../docs/client-contracts.md#verification).
Neither report establishes cross-platform product coverage.

## JVM and Android

JaCoCo `0.8.14` instruments the real JVM test process and the real connected
Android device when `-Psetwise.coverageProof=true` is supplied. The fixture has
four executable source lines and ten independently counted decision outcomes:

```sh
./gradlew :shared:coverageProofJvmReport :shared:coverageProofAndroidReport \
  -Psetwise.coverageProof=true -Psetwise.coveragePhase=negative \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain

./gradlew :shared:coverageProofJvmReport :shared:coverageProofAndroidReport \
  -Psetwise.coverageProof=true -Psetwise.coveragePhase=positive \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain
```

The negative run leaves one branch uncovered and fails both fixture gates at
4/4 lines and 9/10 branches. The positive run executes the omitted outcome and
passes the fixture gates at 4/4 lines and 10/10 branches. The Compose fixture
also passes its separate English/Persian and light/dark render contract at 5/5
lines and 4/4 branches. These are tooling fixtures only; the product gates
remain blocked when unmeasured app entry points, adapters or UI files are
required.

## JavaScript

The opt-in Karma hook instruments the emitted first-party Kotlin modules with
Istanbul `6.0.3` and retains the Kotlin source maps. Run the negative and
positive browser controls with `SETWISE_COVERAGE_OUTPUT` pointing outside the
repository, then inspect the result:

```sh
SETWISE_COVERAGE_PROOF=true \
SETWISE_COVERAGE_REPO="$PWD" \
SETWISE_COVERAGE_OUTPUT="$EVIDENCE/js-negative" \
SETWISE_COVERAGE_PROOF_PHASE=negative \
./gradlew :shared:jsTest -Psetwise.coverageProof=true \
  -Psetwise.coveragePhase=negative --rerun-tasks --no-build-cache \
  --no-configuration-cache --max-workers=2 --console=plain

node .github/probes/coverage/remap-js.cjs "$EVIDENCE/js-negative"
```

The real negative and positive browser runs both exit successfully. Istanbul
maps the four fixture decisions to Kotlin, but its JavaScript branch model
reports 8 outcomes (and no statement/line entries) where the independent Kotlin
contract requires 10 outcomes and four executable lines. `remap-js.cjs`
therefore reports `BLOCKED`; it does not convert the partial mapping to 100%.

## Wasm

The browser capability probe loads the real production Wasm distribution with
Chrome sandboxing and TLS verification enabled:

```sh
CHROME_BIN="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" \
node .github/probes/coverage/browser-capabilities.cjs \
  webApp/build/dist/wasmJs/productionExecutable "$EVIDENCE/wasm-capability"
```

The real module loads without page errors and Chrome reports WebAssembly
scripts, including the application binary's source-map URL. V8 precise
coverage still supplies function/block ranges, not a validated original Kotlin
line/branch denominator. The result is explicitly `measurementStatus:
BLOCKED`; it is not Wasm coverage evidence.

## Current decision

JVM/Android fixture instrumentation is proven, JS source mapping is partial,
and Wasm original-source line/branch measurement is unsupported by the tested
browser profiler path. Missing target metrics remain release blockers. No
product coverage percentage or cross-target 100% claim is made.

[SW-016's evidence checkpoint](../../../docs/feasibility-checkpoint.md) records the
development/release decision, complete source-inventory gaps and planned follow-up
budgets. Ordinary green CI does not run this opt-in proof or waive those gaps.
