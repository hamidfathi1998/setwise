# Three-platform baseline and rendering feasibility

SW-007 verifies the existing scaffold, not a workout feature, production UI,
deployment or release approval. See the [original baseline](baseline.md),
[testing strategy](testing-strategy.md), [visual contract](design/visual-spec.md)
and [R1 acceptance catalogue](product-v1.md). Preserve the iOS scaffold; public iOS
release is not part of this spike.

## Inputs and host

- Base commit: `2a270840939264563df90a93f633c7cdea069894`.
- Apply the delivered SW-006 patch first, then this card's patch. SW-006 SHA-256:
  `f560ebce2ae43b7cac24ea941fd731667d43ab50013c8f6b010bca7c693e0114`.
  The patches and execution evidence are external Daymark attachments/task artifacts,
  not source files. Neither card is committed by this run.
- Source was cloned locally into an isolated checkout; local SDK configuration,
  environment files, signing material and generated outputs were not copied.
  Normal dependency/toolchain caches and explicitly configured host tools are reused.
- Host: macOS 26.0.1 (25A362), Darwin 25.0.0, arm64.
- Android runner: user-started Genymotion, Android 15 / API 35, arm64-v8a,
  manufacturer Genymobile, model Phone, boot completed. Selected explicitly with
  `ANDROID_SERIAL=127.0.0.1:6555`; no other devices are targeted.
- Physical Android viewport: 570 x 1230 pixels at 220 dpi. This is one emulator,
  not evidence for physical devices or every supported Android API level.
- Host Chrome: 158.0.8127.108. An in-app Chromium version, if used for visual smoke,
  is recorded separately; it is not silently counted as the same browser runner.

The earlier missing-Android-runner observation remains historical evidence. The
user subsequently started Genymotion; `adb devices -l` now reports one ready device.
No emulator installation or SDK/dependency upgrade was necessary.

### Pinned project versions

| Component | Checked-in version / constraint |
| --- | --- |
| Gradle wrapper | 9.9.3; wrapper distribution SHA-256 remains unchanged |
| Kotlin / Compose compiler plugin | 2.4.21 / 2.4.21 |
| Compose Multiplatform / Material3 | 1.13.0 / 1.13.0 |
| Android Gradle Plugin | 9.3.1 |
| Android compile / minimum / target SDK | 37.1 / 24 / 37 |
| Gradle daemon toolchain | Azul Java 21, selected by `gradle/gradle-daemon-jvm.properties` |
| Host Java launcher | Android Studio JBR OpenJDK 21.0.9; distinct from daemon selection |
| Preserved Apple targets | `iosArm64`, `iosSimulatorArm64`; public iOS release not authorized |

Versions come from [the catalog](../gradle/libs.versions.toml),
[wrapper](../gradle/wrapper/gradle-wrapper.properties) and
[daemon criteria](../gradle/gradle-daemon-jvm.properties), not an incidental upgrade.

## Clean-checkout test and build command

Run inside the isolated checkout after applying the declared prerequisite patches.
Configure SDK/Chrome outside Git; never copy `local.properties` or real environment
files. Do not run concurrent Gradle mutations in one checkout.

```sh
export ANDROID_HOME="$HOME/Library/Android/sdk"
export ANDROID_SERIAL=127.0.0.1:6555
export CHROME_BIN="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"

./gradlew :shared:testAndroidHostTest :shared:jvmTest \
  :shared:jsTest :shared:wasmJsTest :shared:connectedAndroidDeviceTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --no-configuration-cache --rerun-tasks \
  --max-workers=2 --console=plain
```

This command succeeded on 2026-12-06 UTC (2026-12-07 in Asia/Tehran): **222 actionable
tasks, all 222 executed**, exit 0, 5m 27s reported by Gradle. No cached test result
is counted as a new execution. The existing report reader accepted all five actual
JUnit groups with no failures, errors or skips:

| Runner | Tests | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| Android host | 2 | 0 | 0 | 0 |
| Desktop JVM | 2 | 0 | 0 | 0 |
| Web JS / ChromeHeadless | 2 | 0 | 0 | 0 |
| Web Wasm / ChromeHeadless | 2 | 0 | 0 | 0 |
| Android device / Genymotion API 35 | 1 | 0 | 0 | 0 |

These **9 scaffold arithmetic tests** establish runner operation, not workout
correctness, rendering coverage or 100% product coverage. Raw XML copies and the
reader output are retained externally in `reports/`, `test-counts.json` and
`junit-summary.txt`. Existing warnings remain: configuration-time resolution,
Gradle deprecations for a future Gradle 10 and Webpack bundle/asset-size warnings.
None was suppressed through an upgrade or broad exclusion.

### Actual original-scaffold runtime observations

| Target | Built artifact | Runtime observation |
| --- | --- | --- |
| Android | `androidApp/build/outputs/apk/debug/androidApp-debug.apk` | Installed and launched on Genymotion API 35; tapping Click me revealed `Compose: Hello, Android 35!`; UI hierarchy and screenshot retained |
| Desktop macOS arm64 | `desktopApp/build/compose/jars/ir.hfathi.setwise-macos-arm64-1.0.0.jar` | Real SetWise window opened through the JAR's entry point; screenshot retained; native input/accessibility permission was not granted or claimed |
| Web JS | `webApp/build/dist/js/productionExecutable/` | Served through loopback HTTP; canvas button revealed the Chrome greeting in Chrome 158.0.8127.108; no page errors or failed requests recorded |
| Web Wasm | `webApp/build/dist/wasmJs/productionExecutable/` | Served through loopback HTTP; canvas button revealed `Compose: Hello, Web with Kotlin/Wasm!` in Chrome 158.0.8127.108; no page errors or failed requests recorded |

Android reproduction uses the selected emulator, without clearing app/user data:

```sh
"$ANDROID_HOME/platform-tools/adb" -s "$ANDROID_SERIAL" install -r \
  androidApp/build/outputs/apk/debug/androidApp-debug.apk
"$ANDROID_HOME/platform-tools/adb" -s "$ANDROID_SERIAL" shell am start -W \
  -n ir.hfathi.setwise/.MainActivity
```

Tap the actual Click me button and inspect the greeting. Desktop reproduction is
`java -jar desktopApp/build/compose/jars/ir.hfathi.setwise-macos-arm64-1.0.0.jar`;
the captured run used external `DesktopSmoke.java` with that JAR on its classpath
to observe the real window and invoke the same `MainKt` entry point.

For Web, serve each distribution as the HTTP root in separate terminals:

```sh
python3 -m http.server 8047 --bind 127.0.0.1 \
  --directory webApp/build/dist/js/productionExecutable
python3 -m http.server 8048 --bind 127.0.0.1 \
  --directory webApp/build/dist/wasmJs/productionExecutable
```

Open the corresponding URL and activate Click me; inspect the actual greeting and
console. The automated browser smoke used installed Playwright with sandboxed Chrome
and real pointer coordinates from the controls' observed semantic bounds. Compose's
canvas handles the pointer, while its semantic DOM mirror supplies accessible text.
The first Wasm attempt failed Playwright's DOM hit-target check because the canvas
intercepts pointers; that failed run is retained. Sending the actual pointer to the
observed canvas-control bounds then passed the behavioral assertion. No application
handler, browser security setting or production code was changed to make it pass.

An earlier additional Web JS observation used in-app Chromium 152.0.7977.167 before
the tool server restarted. Its temporary capture was lost with that server; the
durable Chrome 158 smoke above supplies the retained evidence. The successful Gradle
build, all 9 tests and Android execution were preserved and were not repeated after
the restart. Local Daymark and the previously selected Genymotion device were
restarted to resume the remaining work.

## JS/Wasm pilot boundary

Both `js { browser() }` and `wasmJs { browser() }` remain configured in the existing
shared/Web modules, with the same `ComposeViewport` entry point. Neither is removed
to make a harder build, browser or coverage metric disappear.

Upstream [Compose 1.13.0 compatibility](https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-compatibility-and-versioning.html)
lists Web browsers with WasmGC. The [Kotlin/Wasm FAQ](https://kotlinlang.org/docs/wasm-faq.html)
also requires compatible garbage collection and exception handling; its listed
browser minimums are not this project's independently tested release matrix.
Serve actual distributions through HTTP, not `file://`, and test instantiated
applications rather than checking only whether `WebAssembly` exists.

Build/run success on this host cannot approve Windows/Linux, other browser engines,
native installers, video/codecs, persistent storage/quota, accessibility, bundled
Persian fonts or original-source line/branch instrumentation. Their spikes and
SW-016 must resolve these boundaries before a release choice. No browser security
flags, generated-source exclusions or JS-wrapper coverage substitute for that proof.

## Evidence and completion boundary

External artifacts for this attempt are under
`SetWise-task-artifacts/SW-007/resume-20261206T225112Z/` and are not added to Git.
They retain commands, real timestamps, exit statuses, raw reports, hashes, screenshots
and input/prerequisite manifests. Product values, phones, OTPs, tokens and sensitive
workout payloads must not enter logs or captures; this scaffold uses no real accounts.

The temporary rendering fixture is isolated test evidence, not a modification to
the shipped `App.kt`. A screenshot is not installed-app, persistence, accessibility
or executable coverage proof. Actual UI tests and real **100% first-party line AND
branch coverage** remain required for future runtime implementation. No percentage
is invented for this documentation-only deliverable or scaffold arithmetic tests.

Full Xcode/`simctl` is unavailable on this host. Existing iOS files/targets are
preserved unchanged; no iOS simulator run, signed build or public iOS release is
claimed. No purchase, real SMS, deployment, public action, commit or push is part
of this baseline spike.
