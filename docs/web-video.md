# Browser playback feasibility (SW-011)

The Web entry point offers a real HTML video lab beside the shared simulation.
`WebVideoPlayer` implements `VideoPlayerPort` on the browser event loop. Both Kotlin
JS and Wasm use the same DOM adapter and Compose controls; the existing Android,
Desktop and iOS entry points are preserved. This is a bounded media feasibility lab,
not an authenticated exercise catalogue or a production media service.

The user accepted this bounded implementation delivery on 2026-12-07 after the
disclosed limitations and explicitly directed its transfer to `finish` and work on
the successor. It is applied as `6561328f25ff95446b08af2b5ad7b12561e9ed2a`; patch and
report were attached and verified. The unperformed release checks below remain
unperformed. This acceptance does not invent coverage, expiry or lifecycle results.

## Browser boundary

- Only structurally valid HTTPS sources pass the shared source policy. Signed path
  and query bytes are preserved. No URL, browser exception prose or response body is
  published in player state. The lab's source buttons select public test fixtures;
  no private URL entry/history is added. Do not put signed URLs in screenshots or logs.
- A new `HTMLVideoElement` is allocated per source. Generation and play-attempt
  guards discard stale events, preparation timeouts and rejected play promises.
  Metadata must describe a finite, positive duration; live/unbounded streams are
  outside this spike. Preparation has a 20-second deadline.
- Preparation and retry never autoplay. `play()` calls `HTMLMediaElement.play()`
  synchronously from the control handler. The real `playing` event establishes
  Playing. A current rejected play promise maps to localized `PlaybackDenied` when
  no media error exists. Retry prepares again; the user must press Play again.
- `crossOrigin=anonymous` requires an appropriate CORS response and omits
  cross-origin credentials. The document uses `Referrer-Policy: no-referrer` via its
  meta policy. Authorized signed URLs must not depend on third-party cookies.
- HTML media errors are opaque: a CORS denial, HTTP 403/404, expired URL or unsupported
  response can all produce code 4. Do not claim that the player can identify expiry
  from this event. Codes 3/4 map to `UnsupportedMedia`, other media errors to
  `Unavailable`. No raw server text reaches the localized UI.
- Seek clamps to duration. Pending seeks reject old time updates/end events;
  completed playback replays from zero. The DOM adapter accounts for the browser's
  pause event preceding its natural ended event. Hidden/pagehide pauses without
  resuming automatically. Release removes listeners, pauses, removes `src`, calls
  `load()` to abort media work, removes the node and cancels the deadline. Navigation
  away and repeated release are idempotent; reopening owns a fresh player.

## Media and UI

The sample is MDN's [Flower MP4](https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4),
from the [CC0 video directory](https://github.com/mdn/interactive-examples/tree/main/live-examples/media/cc0-videos)
under the repository's [CC0 1.0 dedication](https://github.com/mdn/interactive-examples/blob/main/LICENSE).
The inspected file is 1,128,375 bytes, H.264/AAC, 5.055 seconds; SHA-256
`0cd83d944a6ca7822b4a8306cecc60a36e859b041f6702c6a1ad9ead78924451`.
It is a public demonstration, not workout content. Media bytes remain outside Git.
The existing W3C Sintel source is unsuitable for this Web adapter: its inspected
206 response lacks `Access-Control-Allow-Origin`. Native success does not imply Web
permission. The lab does not work around that denial by disabling CORS.
Separate buttons exercise that denial, an HTTPS missing resource and a valid HTTP
response containing unsupported text. None of these public fixtures is a signed
authorization endpoint or substitutes for expiry evidence.

The real cross-origin browser range probe returned 206 and exactly 1,024 bytes for
`Range: bytes=0-1023`. Browser network diagnostics can see `Content-Range`, but
JavaScript cannot read that header on this sample (`null` without an expose-header
policy). A production endpoint must implement correct ranges/MIME types, allow the
approved application origin on success AND denial responses, and expose any headers
the application actually needs. HTML video itself can consume 206 without exposing
every response header to JavaScript. Browser fetch of the inspected W3C source was
rejected by CORS; native ability to download it does not override that boundary.

`HtmlElementView` places an ordinary HTML host over Compose's canvas. Compose owns
the host; each current engine owns its video child. The media region is explicitly
LTR with no transform. Localized shared buttons provide keyboard actions instead of
browser-native controls whose language/theme are browser-owned. Lab language and
System/Light/Dark settings preserve the player and position; durable production
preferences remain dedicated later work. The bundled licensed Persian font and
existing charcoal/emerald/light tokens are reused.

CMP 1.13.0's HTML interop overlays the canvas and intercepts pointer input inside
its bounds. Compose canvas overlays cannot be assumed to appear above it. Its
focus bridge and clipping/scroll behavior need actual browser checks; successful
compilation alone is insufficient. `kotlinx-browser` 0.5.0 is an explicit Web-only
dependency already used transitively by Compose. Wasm promise/timeout callbacks
return nullable JS values rather than Kotlin Unit. That version lacks
`Document.hidden`; a small shared JS expression reads `document.visibilityState`.
No dependency upgrade, external font downloader or media decoder library is added.

CMP accessibility nodes for buttons are semantic divs, not native DOM focus targets.
Calling DOM `focus()` on one does not focus the corresponding canvas control; tests
must use real Tab/Shift+Tab and Enter/Space input. In the inspected runtime, disabling
the focused Play/Pause action clears canvas focus, so subsequent Tab navigation
starts at Language again. That focus-reset limitation is recorded rather than
mistaking a synthetic semantics focus for successful keyboard use.

## Validation and open gates

Run both browser suites and distributions:

```sh
./gradlew :webApp:jsTest :webApp:wasmJsTest :shared:jsTest :shared:wasmJsTest \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain
```

The app suites exercise preparation, native-event confirmation, stale callbacks,
play rejection/cancellation, bounded seek, natural end/replay, retries, timeouts,
invalid/unsupported sources, background and terminal cleanup. A real DOM-element
test checks its security configuration and listener cleanup. Doubles establish
controller behavior only; they do not establish decoding, HTTP or autoplay policy.
CI runs and retains both app suites alongside the shared browser suites.

The final local Web build on 2026-12-07 (macOS 27.2.1 arm64, Chrome 158.0.8127.108)
completed with exit 0 in 538.6 seconds, including eight passing adapter/DOM tests on
each target and both production distributions. The unchanged shared suites passed
14 tests per browser target. Related Android host/shared JVM/Desktop suites passed
14/14/9 tests; their APK/JAR builds are regression artifacts, not new installed-native
playback evidence. That is 81 per-target program test cases, including common cases
compiled on several targets, not 81 unique scenarios or a coverage percentage.
The final bundle build retained Gradle deprecation/configuration-time warnings and
Webpack size warnings (JS entry about 3.1 MiB, Wasm entry about 901 KiB plus Wasm
assets). The observed long production compilation is not a performance guarantee.

Real Chrome runs on both distributions observed decoded user-initiated playback,
paused preparation, bounded seeks, natural completion/replay, CORS denial, HTTPS
404 and a 206 range response. The permission checks genuinely ran without user
activation, displayed the localized denial, released the source and recovered only
after retry plus a real Play action. Four language/theme combinations exercised
real Tab/Enter navigation; reviewed compact Persian media stayed LTR and unmirrored.

The broad `runtime-7` runs still failed while waiting for later media requests;
their earlier observations are partial evidence, not two passing full runs.
Separate focused runs passed seven checks per target: a real text response rejected
as media, actual browser offline failure, retry without autoplay after network
restoration, recovered decoding, release of the exact observed decoder/source,
fresh reopening and disposal when navigating away. These runs stabilized pointer
bounds and started independent cases on fresh pages; no product code was changed.
The original driver failure's precise cause remains unresolved.

The headful lifecycle runs passed their four keyboard cases but failed the
hidden-tab assertion: the browser reported `visible` and kept playing. Earlier
minimization did not establish a pause either. Therefore actual tab hiding and
minimize/restore behavior remain unverified despite the implemented event handlers;
OS screen-reader behavior and durable preference restoration are also unverified.

Actual commands, timestamps, exit codes, original JUnit reports and real-browser
evidence are retained outside the repository under
`SetWise-task-artifacts/SW-011/20261207T180931Z/` and
`SetWise-task-artifacts/SW-011/20261207T185501Z/`. Consult the attached validation
report for the evidence index and remaining gates.

**Release checks remain open.** There is no proven original-source 100% first-party
line AND branch report for the affected shared UI, controller, DOM adapter or JS/Wasm
interop. No handwritten code is excluded. SW-015's planned tooling work is not
evidence or an exception for this card. The SW-010 user exception does not apply.

A controlled authorized HTTPS media endpoint with genuine expiring signatures is
also needed to verify unexpired playback, expiry before prepare, expiry during an
unbuffered seek/range request and authorized renewal. A short public clip can be
fully buffered before expiry; continuing buffered playback is not evidence of a
fresh authorization. Never weaken TLS, install an unapproved trust exception or
replace signed-expiry evidence with a mocked status. Browser security and TLS remain
enabled. Other browser engines and operating systems require their own real runs.
The user-directed acceptance above supersedes the earlier keep-in-prograssign
instruction for this bounded card. Its missing checks still need real evidence
for release. This implementation does not authorize deployment or publication.
