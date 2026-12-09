# Feasibility checkpoint (SW-016)

Reviewed on 2026-12-09 against `363acc4`, the main commit merging SW-015.
**Continue bounded development; release remains NO-GO.** The decision is in
[ADR 005](adr/005-feasibility-checkpoint.md); the
[backlog forecast](planning/sw016-reestimate.md) records the resulting effort ranges.

This is an evidence review, not a new playback, storage, rendering or coverage run.
The card permits cross-checking existing commands and artifacts. Existing JSON,
JUnit XML, fixture source hashes and GitHub checks were inspected; earlier results
are not counted as executions on this new commit. No local Gradle build or runtime
smoke was repeated for this documentation change.

## Evidence and integration

The checked-in [review manifest](evidence/sw016-review.json) identifies the retained
reports, SHA-256s, expected outcomes and reconciliation method. Raw local evidence
uses paths relative to the external `SetWise-task-artifacts/` directory; those
reports, browser profiles, databases and screenshots are not published in Git.
Their absence on another machine means local raw evidence is unavailable, not
that its hashes have been reverified there. Committed experiment guides provide
commands and limitations for reproduction.

SW-008 through SW-015 have separate merged PRs
[#1](https://github.com/hamidfathi1998/setwise/pull/1) through
[#8](https://github.com/hamidfathi1998/setwise/pull/8). Earlier original commit IDs
in experiment reports describe the inputs of those runs, not the later split
integration commits. Their chronology and failed observations are preserved.

For SW-015 head `0a1dad2c4265d99818907681b8394b289cc354df`, all six hosted checks
concluded `success` in
[Actions run 48174585114](https://github.com/hamidfathi1998/setwise/actions/runs/48174585114):
Workflow and reporting checks, Android host and Desktop JVM, JavaScript and Wasm
browsers, Android device tests, iOS simulator tests, and Required checks. This was
observed through the checks API on December 9. The workflow uses Ubuntu 24.04,
an API 35 x86_64 emulator and macOS 26 arm64 for iOS. The browser job locates the
runner's installed Chrome; its exact version is not established by the check name.

Those jobs run functional suites and builds. The opt-in coverage proof is **not**
enabled by the ordinary CI commands. The iOS job exercises Kotlin simulator tests,
not a released iOS app, signing or physical-device validation. Hosted Linux JVM
tests and a JAR build do not establish displayed Linux video decoding.

## Capability decisions

`GO within evidence` means the bounded experiment worked on its recorded host.
It never means the full production capability or release matrix is approved.

| Critical capability | Evidence and outcome | Decision and remaining gate |
| --- | --- | --- |
| CMP Web, JS and Wasm | [SW-007](platform-matrix.md) built and launched both distributions in Chrome 158; 8 rendering states per browser target passed | GO within evidence; keep both targets. Other engines, performance and production accessibility remain unverified |
| English/Persian, fonts and RTL | SW-007's bundled Vazirmatn fixture passed Android 4, Desktop 8, JS 8 and Wasm 8 states; [SW-008](video-player.md) exercised localized controls and unmirrored media | GO for the fixture/labs. Production resource parity, mixed text, numeric entry, large text and OS screen readers remain release work |
| Theme and preserved state | SW-007/SW-008 preserved edited/counter/player state across en/fa and light/dark; lab System choice exists | GO for observed in-memory lab behavior. First-content restoration, durable independent choices and real OS System changes remain NO-GO as product claims |
| Shared player port | SW-008's real target suites passed 14/14/14/14/13 host/JVM/JS/Wasm/device cases; 61 recorded lab checks passed | GO for deterministic ownership/state contract; a fake does not prove decoding or private-media authorization |
| Android player | [SW-009](android-video.md) recorded 9 adapter/device cases and 23 installed-emulator smoke states passing on Genymotion 15/API 35 arm64 | GO within that boundary; later local transport failure remains unresolved. API 24/25, physical devices and signed expiry need evidence |
| Desktop player | [SW-010](desktop-video.md) recorded 9 adapter tests and 22 actual macOS arm64 app-image checks passing | Conditional GO for the lab; December 8 smoke passed 5 checks then failed healthy HTTPS preparation. Other OSes, installers, JavaFX packaging and distribution notices remain gates |
| Browser player | [SW-011](web-video.md) recorded decoded playback, denied autoplay, ranges, CORS denial and seven focused recovery/cleanup checks per target | Conditional GO for Chrome labs; hidden-tab/minimize assertion failed, keyboard focus reset persists, signed expiry and other browsers remain unverified |
| Browser storage | [SW-012](browser-storage.md) passed 17 native IndexedDB checks including rollback, normal restart, account partitioning and real quota denial | GO for API direction; persist() was false. Production Kotlin adapters, crash recovery and storage-pressure eviction are not established |
| Android/Desktop storage | [SW-013](native-storage.md) passed 23 JVM and 22 connected Android cases; independent writer/reader processes retained schema/data | GO for SQLite driver feasibility; normal restart is not power-loss proof. Production async ownership, migrations, outbox and other OSes remain work |
| HTTP | [SW-014](http-client.md) passed 22 host, 33 JVM, 32 device, 26 JS and 26 Wasm cases; includes real HTTPS, status/deadline and browser credential/CORS cases | GO for Ktor engine direction; synthetic cookie/public echo behavior is not production authentication, CSRF or origin-allowlist proof |
| Original Kotlin product coverage | [SW-015 proof](../.github/probes/coverage/README.md) measures native fixtures; JS mapping and Wasm denominators remain incomplete | NO-GO for product measurement on every release target; retain the full source inventory and quality policy |

### Failures that still constrain the decision

- Android's initial stale emulator clock prevented ordinary TLS validation; clock
  synchronization resolved that historical case without weakening trust. The later
  SW-009 integration run still failed two healthy-sample playback/recovery tests
  with `Unavailable`; its cause is not established by the later hosted pass.
- Desktop's December 7 packaged run passed 22 checks. The December 8 packaged run
  failed after 5 checks with `Unavailable`. Retain both results; green boundary-double
  tests and Linux CI cannot replace a successful current packaged playback run.
- SW-011 broad runtime runs failed after partial observations. The separate focused
  runs passed seven checks per target. Headful lifecycle runs passed four keyboard
  cases, then failed to establish a hidden document: visibility stayed `visible`
  while playback continued. Neither those runs nor handler code proves background
  pause. Disabled-action focus reset and real screen-reader behavior still need work.
- Browser persistent-storage permission was denied. Explicit clearing/private
  closure and bounded quota failures were tested; natural eviction, abrupt crash
  and production recovery were not. No permanent browser-storage promise follows.

## Coverage decision in exact counters

JaCoCo **0.8.14** produced the following fixture results on both real JVM and
connected Android runners. These totals concern small isolated test fixtures:

| Control | Executed lines | Executed branch outcomes | Verdict |
| --- | ---: | ---: | --- |
| Omit one outcome while every line executes | 4/4 | 9/10 | FAIL, as required |
| Execute the omitted outcome | 4/4 | 10/10 | PASS for that fixture |
| Compose emitted-value language/theme fixture | 5/5 | 4/4 | PASS for that fixture |

The product gate is still **BLOCKED**: Android `MainActivity` and player/engine
sources, plus the Desktop entry point/player/engine, are absent from the respective
reports. Additional generated/report sources need reviewed provenance. Emitted
Compose values do not prove actual pixel rendering or coverage of the application.

Istanbul **6.0.3** records 7/8 generated JS branch outcomes in the negative run and
8/8 in the positive run. Remapping yields **zero original Kotlin line/statement
entries and 8 outcomes**, whereas the independent fixture contract has four lines
and **10 outcomes**. Both remapped runs stay BLOCKED. Wasm loads a real module in
Chrome without page errors, but the tested V8 profiling path produces **null original
Kotlin line and branch metrics**. Module loading, source-map presence and function
ranges cannot supply those missing denominators.

All 13 executable/configuration coverage-probe inputs listed in the retained native
positive-run manifest match the reviewed base byte for byte. This preserves the
relevance of the tooling experiment; it does not make historical reports fresh
measurements of the complete current product. The SW-013 and SW-014 raw JUnit case
counts were independently reconciled with their saved summaries, including zero
failures/errors/skips in the reported final groups.

## Required follow-up before release claims

The [forecast](planning/sw016-reestimate.md#follow-up-work-and-exit-criteria) gives
explicit effort budgets and exit criteria for each item. These are planning entries,
not newly completed Daymark cards or silently expanded earlier cards.

| Follow-up | Gate | Applies before |
| --- | --- | --- |
| F01 | Complete Android/Desktop product inventory and original-source coverage | Claiming native product coverage; SW-118/SW-157 |
| F02 | Investigate complete JS Kotlin mapping and fail/pass controls | Claiming Web measurement or release quality |
| F03 | Investigate Wasm Kotlin line/branch measurement; return a No-Go if unavailable | Claiming Web measurement or changing target/policy |
| F04 | Reconcile Android/Desktop current packaged HTTPS failures | Production player integration in SW-056/SW-057 |
| F05 | Establish real hidden-tab/minimize behavior and stable keyboard focus | Production Web player/accessibility acceptance |
| F06 | Validate real authorized signed media and expiry/range renewal | SW-053/SW-056/SW-057 |
| F07 | Establish Android API/device and browser support evidence | Declaring supported platforms; R1 validation |
| F08 | Validate Desktop displayed playback on the proposed OS/architecture set | Declaring Desktop OS support; SW-151/SW-152/SW-153 |
| F09 | Prove production Kotlin IndexedDB bindings on JS and Wasm | SW-026B/SW-027A/SW-084 onward |

Production resources, RTL/font integration, durable language/theme, contrast,
reduced-motion/solid fallbacks and OS accessibility are included in their existing
cards' revised ranges, not double-counted as separate completed experiments.

## Next implementation and approval boundary

SW-017 remains the next bounded task after this PR merges. Review its estimate and
split its startup, module and regression work into sessions before implementation.
Backend development does not require pretending Web measurement is solved; its
own acceptance still needs real JVM instrumentation and integration evidence.

The checkpoint does not choose a new stack, remove a platform, increase spending
or waive quality. Such changes require explicit user decisions. Likewise, runner
access, real SMS/provider/country, domains/VPS/storage, credentials, signing and
public release remain their separate gates. R1 stays online; R2 owns durable
offline synchronization; R3 owns approved real payments and public distribution.

Finishing SW-016 records an honest Go/No-Go and forecast. It does not finish the
runtime follow-ups, approve a release, or automatically merge this task's PR.
