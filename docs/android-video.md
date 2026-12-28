# Android video playback feasibility (SW-009)

## Scope and entry point

Android's entry point offers **Open real playback lab** beside the existing shared
fake lab. The real lab implements the [SW-008 port](video-player.md) with the Android
framework `MediaPlayer` and a `TextureView`. Native code remains in `androidApp`;
shared domain/state code has no Android/player-library dependency. Desktop, Web and the iOS scaffold
retain their previous behavior. This is a development feasibility screen, not the
authorized exercise catalogue or a production media repository.

The Android lab uses the shared localized play/pause/seek/retry/release/back controls
and injected theme colors. Additional English/Persian buttons load the public HTTPS
sample, seek to its midpoint/end or request a deliberately missing sample. Native
transport controls are disabled so they cannot introduce a separate untranslated UI.
The video surface is LTR, unscaled by RTL transforms, and labelled semantically;
the surrounding controls follow the selected language. Captions/content are not
automatically translated. The font and all supplied PNG artwork are preserved.
The landscape media width is bounded so the scrollable lab controls remain reachable.

## Ownership and lifecycle

- Commands, state publication, polling and native callbacks are confined to the main
  thread. Consumers receive immutable snapshots through a read-only `StateFlow`.
- Prepare validates the HTTPS source, releases the previous native player and starts
  a fresh generation with no play intent. Invalid input opens no network source.
  A callback belonging to a replaced/released generation cannot mutate current state.
- Initial preparation stays Preparing until native readiness and a positive finite
  duration. Buffering after readiness retains explicit playback intent. A background
  event cancels that intent, including while buffering; returning never autoplays.
- Seek clamps to zero/duration. Seeking to the end pauses and exposes Ended; play
  from Ended restarts from zero. The UI polls real position only while Playing.
- Failure releases the native player and exposes a stable `Unavailable` or
  `UnsupportedMedia` code. Raw native messages and opaque URLs are absent from port
  state and UI. Retry is explicit, creates a fresh player and never autoplays. The
  adapter bounds initial preparation to 20 seconds and performs no automatic retry.
  Platform-internal network behavior is not a new app-level retry policy.
- The Activity ViewModel owns the active lab player, without Activity/View context.
  Rotation retains that one player, paused at the same position. The old view detaches;
  the recreated LTR view binds to the retained player. Each view uses an opaque
  surface-owner token so the player does not retain a View or Activity. Detaching an
  older view cannot clear the replacement surface; each view releases its own Surface.
  Binding a new surface to a prepared player explicitly seeks to its current position
  to render a fresh frame without autoplay or a replacement media request. This avoids
  the stale green frame observed after rotation on the selected emulator.
  Compose saves the appearance and real-lab route across Activity recreation. A
  separate ViewModel owns the [language choice](ui-resources.md#language-preferences).
  The Activity handles locale, layout direction and accompanying screen layout
  changes together so a language switch keeps the current lab mounted.
- Navigation, non-configuration composition removal and ViewModel clearing release
  resources. Repeated release is harmless and terminal. Reopening owns a new Idle
  player. While the app is merely backgrounded, playback pauses and the lab retains
  its resources until exit/destruction; no service or background-playback claim exists.
- A committed language choice survives process death. Playback recovery and durable
  appearance do not. No signed private URL is placed in saved state or an Intent.

`VideoPlayerScreen(releaseOnDispose = false)` is used only where this platform owner
performs cleanup. Its default remains release-on-exit for the shared fake. Merely
switching language/theme does not replace the player or issue another media request.

## Player and transport decision

This bounded spike uses Android's built-in `MediaPlayer`. No new native runtime
library is downloaded or packaged, and existing Kotlin/Compose/AGP versions are
unchanged. Media3 was investigated first, but artifact retrieval returned HTTP 404
and Gradle could not resolve its cached artifacts in offline mode. Those failed
attempts and their unused sources are retained outside the repository. They are
not the implementation shipped by this patch.

The framework adapter follows the native prepare/listener/start/pause/seek/release
state model. API 26+ requests the nearest frame with long-position seeking; API 24/25 uses bounded
legacy integer seeking and needs its own runner evidence. Framework codec/network
behavior varies by device; this is a progressive-MP4 feasibility result, not an
adaptive-streaming/DRM/provider/player selection for all future clients.

The application explicitly requests Internet permission and disallows cleartext.
No trust-all certificate policy, custom CA, debug trust exception, local-file
access or globally disabled network check is added.
The source parser is structural validation, not server authorization or an SSRF policy.

## Licensed public sample

- **Sintel trailer**, © Blender Foundation | `durian.blender.org`.
- Creator's [sharing and attribution terms](https://durian.blender.org/sharing/):
  Creative Commons Attribution 3.0. The UI retains the creator/site/license credit.
- HTTPS mirror: `https://media.w3.org/2010/05/sintel/trailer.mp4`.
- The unmodified complete trailer, including its credits, is used without clipping.
  The retained verification copy is 4,372,373 bytes, outside the repository.
- Only public sample addresses are fixtures. The failure button requests a missing
  path on the same HTTPS origin; it does not change device connectivity or other apps.
- No film, poster, large media file or device recording is included in Git/the patch.
  The external evidence directory records the downloaded sample's SHA-256 and source.

## Tests and verification

`AndroidVideoPlayerTest` contains independent port-state tests against a strict native
boundary double, plus actual HTTPS playback/failure tests using the real MediaPlayer
on the selected emulator. Doubled native callbacks test invalid sources, initial
buffering, stale generations, end/replay, typed failures, retry, background pause,
unsupported duration and repeated terminal cleanup. Real-device-runner tests exercise
real network/media decoding and recovery after retry separately. Surface ownership
tests cover an old view detaching after its replacement has already bound and the
same-position frame refresh without autoplay. Visible
footage and Activity rotation need the installed-app smoke; neither a fake nor a
built APK is that evidence.

The existing CI Android-device job now runs both the shared device suite and
`:androidApp:connectedDebugAndroidTest`. Each report directory is required by the
report reader, and native-adapter XML/HTML reports are retained alongside the shared
ones even after failure. The HTTPS tests require the public fixture to be reachable;
a network failure fails the job. Hosted CI execution is separate from the local
emulator verification recorded below.

```sh
./gradlew :androidApp:assembleDebug :androidApp:connectedDebugAndroidTest \
  :shared:testAndroidHostTest :shared:jvmTest :shared:jsTest \
  :shared:wasmJsTest :shared:connectedAndroidDeviceTest \
  --continue --no-build-cache --no-configuration-cache \
  --max-workers=2 --console=plain
python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
git diff --check
```

Configure SDK/JDK/Chrome paths through the host environment, outside Git. Tests that
read the public sample require reachable HTTPS; an unavailable host/decoder is a
reported failure, not a skipped pass. The test boundary double makes no network request.
Raw reports, exact commands, input/build hashes, sample/license provenance, installed
captures and patch metadata are retained under `SetWise-task-artifacts/SW-009/`
outside the repository. Reports retain failed runs as well as the final verification.

The HTTPS runner must have a correct clock. The original emulator had automatic time
disabled and reported June 2026, before the sample host certificate's November 2026
validity start. Enabling Android's automatic time synchronized it to the actual
December 2026 network time. Neither certificate verification nor cleartext policy
was weakened. Failed HTTPS runs with that stale clock are not passing evidence.

### Verified build and automated tests (2026-12-07 UTC)

The Android APK and test APK were built from an isolated 151-file source export
based on `de688b7`, with hashes of the uncommitted inputs retained outside Git.
The export contains no local SDK configuration, environment files or existing build
outputs. The final Android build and device tests exited 0 on macOS arm64 with
the configured Java 21 toolchain, SDK 37.1 and Genymotion Android 15/API 35.

| Runner | Tests | Failures/errors/skipped |
| --- | ---: | ---: |
| Android native adapter / real MediaPlayer | 9 | 0 |
| Android shared host | 14 | 0 |
| Desktop JVM | 14 | 0 |
| Web JS / ChromeHeadless | 14 | 0 |
| Web Wasm / ChromeHeadless | 14 | 0 |
| Android shared device | 13 | 0 |
| Total test executions | 78 | 0 |

The final Android-adapter, host and JVM reports come from the resumed isolated export
under `SetWise-task-artifacts/SW-009/resume-20261207T160746Z/`. Browser/shared-device
reports come from the earlier SW-009 full matrix run; hashes confirm all 38 relevant
common/build inputs are unchanged by the final Android-only surface/test fixes.
These are test executions across runners, not 78 distinct new scenarios or a coverage
measurement. The existing 89 documentation checks passed separately. Font bytes and
the packaged OFL license were verified inside the final APK; its compiled manifest
requests Internet access and disables cleartext. Existing Gradle deprecation, locale
API and Webpack size warnings remain visible.

The resumed build ran `:androidApp:assembleDebug`,
`:androidApp:connectedDebugAndroidTest`, `:shared:testAndroidHostTest` and
`:shared:jvmTest` with the cache/worker flags above. Its first attempt was interrupted
by the command runner's 120-second limit; the subsequent invocation exited 0. Both
logs are retained, and the interrupted command is not reported as a successful build.

### Installed-app smoke and visual review

The final APK was installed on the selected emulator and passed 23 recorded state
checks. They cover real rendered HTTPS footage, play/pause, midpoint seeking,
English/Persian with light/dark, paused rotation and portrait return, rotation while
playing (which pauses without autoplay), actual Activity STOPPED/background return,
seek-to-end, replay, missing HTTPS media, retry, recovery with the healthy source,
terminal release with disabled actions, and reopening a fresh Idle player.
Rotation retained route, language, appearance and the paused position. The driver
restored the emulator's original rotation settings after each attempt.

Final screenshots were reviewed directly: Persian is shaped, enabled labels are
legible in both themes, footage is unmirrored, and the same-position surface refresh
removes the green/corrupt image after rotation and portrait return. These captures
are emulator smoke evidence, not physical-device or measured coverage evidence.

Earlier resumed smoke attempts exposed off-screen driver taps and a viewport lookup
error; the corrected driver checks visible label/button bounds within the scroll
viewport. Another attempt reached the valid sample's 20-second preparation deadline;
the precise transport cause was not established. Those failed runs and the final
successful run remain separate in the external evidence directory. A later pass
does not turn the earlier deadline failure into a pass.

### Task-branch integration (2026-12-08 UTC)

The existing SW-009 changes were brought onto main after the SW-008 PR merged.
They are organized into focused shared-ownership, Android adapter/tests, screen and
CI/documentation commits. The public sample constants now live in a separate
`AndroidVideoSample.kt` file so adapter tests do not depend on the lab screen file;
their addresses and behavior are unchanged.

A fresh local run forced Android-host/JVM tests, the debug APK and all nine Android
adapter tests. Both shared suites passed (14 tests each), and the APK built.
Seven adapter tests passed, but the two real playback/recovery cases failed while
the valid HTTPS sample was preparing with `Unavailable`. The host could reach the
sample and device DNS resolved it; the exact device transport cause was not
established. This run is failed evidence, separate from the successful December 7
run above. No timeout, assertion, TLS policy or required report was weakened.
The task PR runs the same required device tests on GitHub's emulator; its actual
result must be checked before merge.

**Measured first-party line and branch coverage remains an open acceptance gate.**
This task does not silently implement or waive SW-015's cross-target instrumentation
and original-source mapping proof. Functional success and visible playback cannot
be reported as 100% coverage. Keep SW-009 in Progress pending that gate; a local
implementation commit does not complete acceptance. No real-user release,
deployment, production media authorization, native Desktop/Web playback, iOS or
physical-device certification is claimed by this Android spike.
