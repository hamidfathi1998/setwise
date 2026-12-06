# SW-001 baseline record

## Starting state

- Existing repository: `84c0816` (`chore: initialize setwise  project`) on `main`.
  Its history was preserved; no repository reinitialization or rewritten commits.
- The original tracked baseline contains 86 files. When this session resumed,
  tracked files were unchanged and `kotlin-js-store/yarn.lock` was untracked,
  generated during the previous session's JavaScript dependency installation.
- `shared/` contains the sample Compose screen, Greeting/Platform helpers and
  arithmetic example tests. No workout domain, backend, production localization,
  appearance preferences or coverage instrumentation exists yet.
- Gradle projects are `shared`, `androidApp`, `desktopApp` and `webApp`; `iosApp/`
  is a preserved Xcode integration with shared iOS targets.

## Existing assets and toolchains

- Android light/dark launcher and round icons exist at mdpi/hdpi/xhdpi/xxhdpi/
  xxxhdpi, with corresponding PNG-backed adaptive icon resources.
- iOS has the supplied 1024px light/dark PNG app icons and asset-catalog entries.
- Supplied icons and existing application source are preserved, not redrawn.
- All 32 tracked PNG files were checked for valid PNG headers, square dimensions
  and byte-for-byte equality with the starting commit. Android launchers are
  48/72/96/144/192px; adaptive PNG layers are 108/162/216/324/432px; iOS icons 1024px.
- Versions are defined in `gradle/libs.versions.toml`: Kotlin 2.4.21, Compose
  Multiplatform 1.13.0, AGP 9.3.1, Android compile SDK 37.1/min SDK 24/target SDK 37.
  The wrapper is Gradle 9.9.3; daemon criteria select Azul Java 21.

## Clean-source validation: 2026-12-06

An isolated 93-file source export contained the tracked baseline plus this task's
documentation and JavaScript/Wasm lockfiles. No `.git`, `local.properties`, real
environment files, build output or project caches were copied. The wrapper retained
its executable permission. Android SDK and Chrome were configured through host
environment variables; normal downloaded dependency/toolchain caches were reused.

The following command completed successfully on macOS arm64, with Gradle build and
configuration caches disabled: **191 tasks executed, exit code 0**. No exported
input file, including either lockfile, was modified by the build.

The same task list was then invoked with the normal cache settings (without the
cache-disabling or `--continue` switches). It also succeeded: 30 tasks executed,
161 up-to-date, and configuration cache stored. That incremental run is not
counted as eight additional executed tests.

```sh
./gradlew :shared:testAndroidHostTest :shared:jvmTest \
  :shared:jsTest :shared:wasmJsTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --no-build-cache --no-configuration-cache --continue \
  --max-workers=2 --console=plain
```

| Existing test runner | Tests | Failures/errors | Skipped |
| --- | ---: | ---: | ---: |
| Android host | 2 | 0 | 0 |
| Desktop JVM | 2 | 0 | 0 |
| JavaScript / ChromeHeadless | 2 | 0 | 0 |
| Wasm / ChromeHeadless | 2 | 0 | 0 |
| **Total** | **8** | **0** | **0** |

Results were read from each runner's actual JUnit XML reports. Generated artifacts:

- `androidApp/build/outputs/apk/debug/androidApp-debug.apk`
- `desktopApp/build/compose/jars/ir.hfathi.setwise-macos-arm64-1.0.0.jar`
- `webApp/build/dist/js/productionExecutable/`
- `webApp/build/dist/wasmJs/productionExecutable/`

Both reviewed lockfiles under `kotlin-js-store/` are versioned build inputs. No
dependency versions or application code were changed. README and verification prose
were finalized after the clean build; build inputs remain identical to that export.

## Repository and document checks

- `git diff --check` and `git diff --cached --check`: passed.
- `git ls-files -ci --exclude-standard`: no tracked ignored files.
- `git check-ignore --no-index --stdin`: 30 local/config/secret/generated path cases
  were ignored; 15 source/doc/example/lockfile cases remained eligible for tracking.
  Paths were hypothetical; no real credential fixture was created.
- Relative Markdown links, final newlines and trailing whitespace were validated
  across all six Markdown files.
- The complete staged diff was reviewed. All new lockfile lines were checked for
  lock structure and public pinned resolutions; staged text was checked for common
  private-key, access-token and credential-bearing URL signatures. This limited
  signature scan is not a guarantee that arbitrary secrets can never be committed.
- All original source/assets remain unchanged. Only the selected task's explicit
  documentation, ignore rules and dependency lockfiles are included.

## Earlier failure and remaining warnings

The previous session's combined build failed because the Wasm Yarn lock input was
missing. A subsequent Wasm installation/test/distribution run succeeded, generated
the Wasm lockfile, and was followed by the successful clean-source verification
above. The earlier failure is not counted as passing evidence. Its Python XML
summary also failed because of that local interpreter's expat linkage; final
results were parsed with the working system Python, not fabricated.

Non-fatal baseline warnings remain: dependency resolution at configuration time,
deprecated Gradle features incompatible with a future Gradle 10, and Webpack
bundle/asset-size warnings. They were not hidden or addressed through incidental
dependency upgrades. Performance/toolchain follow-up belongs to the relevant cards.

## Limits and future gates

Example tests establish neither workout behavior nor 100% line/branch coverage.
Coverage policy/tooling proof is planned in SW-006/SW-015. Broader platform/runtime
feasibility and installed-artifact validation belong to the relevant later cards.
An Android APK, desktop JAR or Web bundle is not evidence of a device/installed
package smoke, deployment, bilingual UI or theme support.

No public push, deployment, paid infrastructure, real user invitations or financial
operations are part of this task. Apple/native installer tests require their actual
toolchains/runners and are not implied by Android/Desktop/Web compilation.
