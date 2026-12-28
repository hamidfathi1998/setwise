# Desktop video playback feasibility (SW-010)

## Scope and entry point

Desktop offers **Open real playback lab** beside the shared deterministic fake.
The Desktop-only adapter uses OpenJFX `MediaPlayer` and the existing shared port,
state, failure labels and transport controls. The [player ADR](adr/001-desktop-video.md)
records dependency, native packaging, license and OS limitations. This development
lab does not provide a production exercise catalogue or private-media authorization.

English/Persian controls inherit the shared theme tokens and bundled Vazirmatn
font. The media scene and containing surface remain LTR, with no RTL scale or
mirror transform. Localized time/status and logical control layout are preserved.
Language and System/Light/Dark changes retain the active player and position.
Desktop restores the [saved language](ui-resources.md#language-preferences) from
`${user.home}/.setwise/language` at startup. Appearance remains a session choice.
The original PNG artwork and existing Android/Web/iOS sources are preserved.

## Build and automated validation

Configure the existing Java 21/Android SDK host environment outside Git, then run:

```sh
./gradlew :desktopApp:test :shared:jvmTest \
  :desktopApp:packageUberJarForCurrentOS :desktopApp:createDistributable \
  --continue --no-build-cache --no-configuration-cache \
  --max-workers=2 --console=plain
python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
git diff --check
```

The Desktop suite uses independent expected port states and a double only at the
native boundary. It checks invalid sources/redaction, readiness, seek/end/replay,
background pause, stale native callbacks/deadlines, error/retry without autoplay,
invalid duration, missing native runtime, repeated cleanup, fresh ownership and
thread confinement. It does not load JavaFX or pretend to test a real decoder.
The shared JVM suite checks the common source/contract/localized bundles.

The existing CI host job now runs `:desktopApp:test`, requires its JUnit reports
and retains its XML/HTML evidence with the shared reports. Native displayed smoke
and the macOS app image are local checks; no hosted CI run is implied.

`packageUberJarForCurrentOS` produces the development JAR;
`createDistributable` produces the host app image with a bundled runtime. On macOS:

```sh
desktopApp/build/compose/binaries/main/app/ir.hfathi.setwise.app/Contents/MacOS/ir.hfathi.setwise
```

Use the actual app image when checking runtime requirements. A development `java
-jar` run with a full system JDK is separate evidence. On the real lab, exercise
invalid URL, unsupported Ogg, missing HTTPS media, retry, healthy HTTPS sample,
play/pause, midpoint/end/replay, language/theme, compact resizing, minimize/restore,
release, navigation/reopening and closing the window with a prepared player.

## Evidence and acceptance boundary

The resumed source export is based on commit
`740d0b39ec51e553664da461ec9a8ebd9ae8625f`. Input hashes, exact commands,
timestamps, JUnit reports, native dependency inspection and failed smoke attempts
are retained outside Git under
`SetWise-task-artifacts/SW-010/resume-20261207T172040Z/`.
The export excludes local SDK configuration, real environment files and existing
generated output, and reuses the configured host toolchains/dependency caches.

The first app-image run exposed a null Swing `AccessibleContext` during media
surface attachment, causing a UI-thread exception and early process exit. The
optional accessible-name update now tolerates null, while the shared Compose
surface retains its semantic label. That failed artifact/run remains separate.
JavaFX's unnamed-module warning and existing Gradle/locale API warnings remain
visible; they are not suppressed or turned into passing assertions.

### Verified local result: 2026-12-07 UTC

Host: macOS 27.2.1 (26B131), arm64. The app image ran its own Azul Java **21.0.11**
runtime, confirmed by `java.home` inside the bundle. Its declared native JavaFX JARs,
packaged legal notices and font are recorded with artifact hashes. The fresh export
built successfully with all 31 actionable tasks executed. After the accessibility
fix, the build succeeded again: 9 tasks executed and 22 up-to-date. Shared code/build
inputs are unchanged; its earlier JVM reports are reused, not counted twice.

| Runner | Tests | Failures/errors/skipped |
| --- | ---: | ---: |
| Desktop adapter / native boundary double | 9 | 0 |
| Shared JVM contract/scaffold | 14 | 0 |
| Total test executions | 23 | 0 |

The existing 89 documentation/report-reader tests passed. The changed workflow
passed actionlint 1.7.12 locally, with its downloaded archive checksum verified.
Optional ShellCheck integration was unavailable for that local lint invocation;
no hosted job was dispatched.

The actual app-image launcher passed **22 recorded smoke checks**, then exited
normally after its window-close action with prepared media. An external Java agent
observed the unchanged launcher, invoked public Compose UI semantics and captured
the composed controls and JavaFX scene on the real display. It did not replace
the player, network, callbacks or media. This is an app-image/runtime smoke, not
OS keyboard, screen-reader or installed-DMG evidence. The driver and agent remain
outside the repository and are absent from the packaged application.

The checks cover opening/closing, rejected URL with disabled retry, unsupported
Ogg, missing HTTPS sample/retry, healthy preparation without autoplay, actual
advancing H.264/AAC playback, pause, midpoint seek, English/Persian with light/dark,
System selection, compact resizing, minimize/restore without autoplay, end/replay,
navigation cleanup, fresh reopening and terminal disposal. Screenshots were reviewed:
Persian is shaped, controls wrap at 480px, enabled labels remain legible, and the
native picture retains its orientation across language/theme/layout changes.

The sample is H.264 High profile, 854 x 480, yuv420p, with AAC-LC audio according to
the retained sample's ffprobe inspection. That identifies the tested fixture; it
does not certify every H.264 profile or audibility on all devices. CoreMedia warns
about low-timescale seek rounding (0.104/0.209 seconds in this run). Native position
acknowledgement uses a one-second seek tolerance; this is not frame-exact editing.

An earlier visual check rejected a nearly uniform frame around five seconds; the
final check waits for a detailed shot after twelve seconds and also verifies the
midpoint image. A later run passed 21 checks before the driver attempted reopening
before the home screen rendered. The corrected driver waits for that screen and
for resized capture dimensions. All failed attempts remain failed evidence beside
the final successful `packaged-attempt-4/`; no further product change was needed
after the accessibility fix.

Windows/Linux, macOS x86_64, installer distribution/signing, OS screen readers,
production preference persistence and untested codec/profile combinations are not
certified by a macOS arm64 result. An app-image launch is not a DMG installation or
public release. The public Sintel sample uses the attribution/license described in
the ADR; no media file is committed.

### Task-branch integration: 2026-12-08 UTC

SW-010 was brought onto main after the SW-009 PR merged. The Desktop implementation,
tests, pinned dependencies and packaged legal notices match the original reviewed
payload; only integration documentation was reconciled with the current main.
The branch preserves focused commits for runtime/licenses, adapter/tests, the
screen/lifecycle connection and CI/reporting.

The validation command above was repeated with `--rerun-tasks`: all 31 actionable
tasks executed successfully, including the development JAR and macOS app image.
The nine Desktop adapter tests and fourteen shared JVM tests passed with no
failures/errors/skips. All 89 Python documentation/reporting checks passed, and
actionlint 1.7.12 passed with the unavailable optional ShellCheck integration
disabled. All ten bundled OpenJFX legal files matched the source bytes inside the
development JAR. These results do not establish Linux/Windows playback or coverage.

The new app-image smoke run opened the packaged application with its bundled
Java 21.0.11 runtime and passed the first five checks, then failed while preparing
the healthy public HTTPS sample with `Unavailable`. That run is retained separately
under `SetWise-task-artifacts/SW-010/integration-20261208/`; it does not replace the
successful December 7 playback evidence. Its transport cause remains unresolved.
The remaining integration work was limited to Git, the pull request and CI.
There was no further local playback run after that failure.

### Accepted scope and remaining measurement work

On December 7 the project owner accepted the SW-010 Desktop feasibility work
with the disclosed limits, including unmeasured line/branch coverage and
unverified playback on Windows and Linux. This acceptance applies only to SW-010.
The required instrumenter/source-mapping proof for handwritten adapter, FX bridge
and UI remains SW-015 work. The checks are still unperformed; functional tests and
screenshots are not a 100% coverage report, and no handwritten source is excluded
to manufacture one. The general project coverage policy remains in force.
