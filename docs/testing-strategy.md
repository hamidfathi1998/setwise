# Measurable testing and full-coverage gates

SW-006 defines policy, not implemented instrumentation or a release approval.
The [baseline](baseline.md) and [CI guide](ci.md) describe actual scaffold evidence;
passing example tests does not establish product coverage. SW-015 must prove tools
and source mapping, and SW-016 must record the feasibility Go/No-Go. No coverage
percentage, hosted CI success or deployed environment is claimed by this document.

The [SW-016 checkpoint](feasibility-checkpoint.md) records the subsequent evidence
review. JaCoCo now measures bounded JVM/Android fixtures, while the complete product
inventories and JS/Wasm original-source metrics remain blocked. The policy below
continues to apply to all required release sources.

Follow the [R1 acceptance catalogue](product-v1.md), [domain model](domain-model.md),
[security boundaries](security-model.md), [phone authentication contract](authentication.md),
[visual specification](design/visual-spec.md) and [localization contract](design/localization.md).
Success, denial, empty/loading and network/recovery behavior all need evidence.

## Coverage contract

For every required release target, require **100% first-party line AND branch
coverage** of the actual release sources. Both metrics must pass independently:

- **Lines:** covered executable source lines / total executable source lines.
- **Branches:** covered source decision outcomes / total source decision outcomes.
  Record the tool's exact branch model, including how it treats short-circuit
  conditions, `when`, null/default paths, exceptions, coroutines and Compose output.
  Test error/cancellation paths even when a tool does not count them as branches.
- Compare integer counters: covered equals total and missed equals zero for both
  metrics. Rounded displays such as 99.995% -> 100% cannot pass. Function, statement
  or instruction coverage cannot substitute for either required metric.
- Missing, stale, malformed, unmapped or unsupported metrics are **BLOCKED**, not
  zero misses. An empty source inventory cannot pass. A branch-free file can have
  zero branches only when the proven tool and reviewed source inventory establish
  that it genuinely has no decisions; record that fact, not a fictional 100% ratio.
- Gate each target separately. A JVM report cannot prove Android device or browser
  execution, and a JS report cannot prove Wasm. Do not average targets or union
  executions across targets to conceal a target-specific gap. Within one target,
  merge compatible runs only for identical source/build hashes and instrumentation,
  recording their provenance and deduplicating counters.

Inventory all first-party release source paths, source sets and platform entry
points before reading percentages. Include unexecuted files with zero hits; a
report containing only loaded classes/scripts is incomplete. Map each report file
back to the inventory; reject unknown, missing or duplicate mappings. Tests, test
fixtures and tooling are reported separately, never added to the product numerator.

### Scope and exclusions

| Scope | Required inclusion / treatment |
| --- | --- |
| Shared product | Domain, validation/parsers/formatters, serialization, state, routes, repositories, locale/theme controllers and handwritten Compose UI/rendering in `shared/src/*Main/` |
| Android | Shared code compiled for Android, `androidApp/src/main/` entry/UI logic, platform storage/network/media/lifecycle adapters; host tests do not replace device/UI evidence |
| Desktop | Shared JVM code, `desktopApp/src/` release entry points and platform adapters; approved OS-specific bridges require their real host runners |
| Web JS | Shared JS code, `webApp/src/` release entry points, browser persistence/network/player adapters and handwritten bootstrap/rendering code |
| Web Wasm | Shared Wasm and Web release code; wrapper JavaScript coverage alone is not Kotlin/Wasm source coverage |
| Backend | All first-party code in `backend/src/main/` and domain/contract release sources, including routes, services, authorization, persistence, executable migrations and provider/storage adapters as they are added |
| Engineering support | Handwritten CI/reporting/validation scripts need meaningful unit success/failure tests. Static documents, YAML, resources and assets need appropriate integrity/lint/review without invented executable coverage |

The backend JVM gate measures Kotlin and Java. The [PostgreSQL job](postgres.md)
exercises Flyway migrations and rollback separately. JaCoCo cannot measure SQL
lines or decisions. Those tests establish database behavior only.

Handwritten UI, adapters and difficult branches cannot be excluded. Do not exclude
an entire package, platform, `actual` implementation, composable, exception path or
entry point, or use ignore annotations to hide missed behavior. Test doubles do
not establish execution of the real adapter they replace.

Only documented generated and third-party sources may be excluded. Maintain a
reviewed exclusion ledger with exact paths/symbols, category, generator/version or
third-party origin/license, reason, source-map effect and reviewer/evidence. Broad
directory globs are not acceptable. No new exclusions are approved here. Exclude
compiler-generated machinery only after proving that its mapping does not remove
handwritten Kotlin/Compose decisions. An inseparable generated/handwritten metric
is a tooling blocker, not permission to drop UI from the denominator.

## Card acceptance and release

Review a card against its stated outcome. Record the following with the PR:

1. **Behavior.** Map each criterion to success and failure tests on the affected
   targets. Include the relevant presentation states and packaged or staging
   checks. A regression, skipped required test or unavailable runner for a required
   behavior keeps the card open.
2. **Measured changes.** Compare the merge base with the tested inputs. Require
   zero missed executable lines and branch outcomes in new or changed code on
   each measurable target. Review affected paths beyond the diff, including
   callers, state, UI and adapters. A missed affected path or a missing report
   from a supported tool blocks acceptance. Retain the full reports and identify
   any unrelated misses against the base source; they still block release.
3. **Unsupported metrics.** For an established tooling gap, record the target,
   missing metric, proof result, actual behavior tests and a linked follow-up
   with an exit criterion. The metric stays **BLOCKED**. A feature can pass its
   scoped review with this gap; a card specifically requiring that target's
   measurement proof cannot. A new unmapped source or a broken check is not an
   established tooling gap.

All [required PR checks](ci.md#trigger-and-checks) must pass before merge.
Missing infrastructure, licenses or provider decisions block the work that
depends on them. Never weaken assertions or widen exclusions to move a card.

Before release, require the [full coverage contract](#coverage-contract) on
every release target, the complete presentation matrix and applicable installed,
staging, security and restore checks. A sequence of accepted cards cannot replace
a full run against the release inputs.

## Required target measurement proof

SW-015 added an [opt-in coverage proof](../.github/probes/coverage/README.md).
Its fixture results and unresolved product metrics are recorded at the
[SW-016 checkpoint](feasibility-checkpoint.md). The procedure below remains the
required proof for complete product instrumentation. Resolve compatible versions
without incidental dependency upgrades. Use an isolated checkout and synthetic
fixtures, no production services or secrets.

| Required target | Candidate to investigate, not approved proof | Current measurement status |
| --- | --- | --- |
| Android host + device | JaCoCo 0.8.14; [combined shared and app device report](ui-resources.md#android-device-coverage) | BLOCKED: entry point, adapters and Compose UI are measured with misses; host execution is separate and the full product gate is still open |
| Desktop JVM | JaCoCo 0.8.14; [shared and Desktop reports](ui-resources.md#desktop-packaged-resources-and-application-coverage) | BLOCKED: the macOS arm64 application report includes the entry point and adapters but still has misses; each approved OS needs evidence |
| Web JS browser | Istanbul 6.0.3 and Kotlin source maps | BLOCKED: remapped fixture has no line entries and only 8 outcomes against the 10-outcome Kotlin contract |
| Web Wasm browser | Real module loading and V8 profiling investigated | BLOCKED: tested path supplies no validated original Kotlin line/branch denominator |
| Backend JVM | JaCoCo 0.8.14 with [SW-024 source and class checks](backend.md#behavior-checks) | GATED: every current backend and contract JVM source must have zero missed lines and branches. New domain and adapter code enters the same inventory. |

Preserve the iOS scaffold and existing simulator checks. Public iOS release is not
authorized; Kotlin/Native coverage must be independently proven if it later enters
release scope. Likewise, do not infer a supported Desktop OS/browser list from one
macOS/Chrome run. SW-007/SW-016 must declare actual tested and approved boundaries.
Until a JS/Wasm pilot choice is evidenced and explicitly accepted, both configured
Web targets remain in the measurement proof; do not silently drop the harder one.

### Reproducible proof procedure

| Step | Required action and evidence |
| --- | --- |
| PROOF-01 | Record base commit, prerequisite patches/application order and SHA-256s for uncommitted inputs; inventory release sources and exclusions, host/OS/SDK/browser/JDK and exact dependency/tool versions. A dirty tree needs an input manifest, not just a commit ID. |
| PROOF-02 | Add a small versioned handwritten probe to the real source sets: independent line, true/false decision, short-circuit operands, null/default and enum alternatives, thrown/recovered failure, coroutine cancellation and a UI state/render branch. Keep manually counted expected lines/outcomes and actual compiler mappings. |
| PROOF-03 | Start from fresh isolated build/report directories. Save exact install/test/instrument/report/gate commands, environment names (no secret values), exit statuses and raw machine-readable reports plus human-readable/source-mapping views. Disable output caches or force execution; do not reuse an earlier green report. |
| PROOF-04 | Positive control: exercise every known probe outcome on the actual target. Assert behavior independently and reconcile exact line/branch totals with the handwritten inventory, including UI and real adapter execution. Attach source-map inspection showing original Kotlin, not generated JS/bytecode alone. |
| PROOF-05 | Negative branch control: omit one outcome on a line that still executes. Line coverage may stay full, but branch missed must increase and the gate must fail. Restore the test and rerun to recover only through actual execution. |
| PROOF-06 | Negative inventory control: add an uncalled executable file/entry point. It must appear as uncovered and fail the gate; removing its report row must fail inventory validation, not improve the percentage. |
| PROOF-07 | Negative report controls: remove a target/report or a line/branch field; corrupt a report/map; supply a different build hash; simulate runner failure, cancellation and skipped tests. Every case must fail closed with a named blocker, not a successful empty report. |
| PROOF-08 | Reproduce the positive and negative runs from a fresh checkout of the declared inputs. Retain commands, raw counters, source/report hashes and results per target. Review compatibility, unsupported metrics and exclusion ledger at SW-016 before declaring a tool usable. |

The opt-in proof supplies **runnable** client fixture commands and report paths.
Ordinary CI runs the backend JVM gate independently of those probes.
If line/branch instrumentation, original-source mapping or a required runner
cannot be proven, record the exact target and metric and block release.
Resolution requires tooling/runners or an explicit user decision changing scope/policy;
a waiver must be visible, not reported as 100%.

### Gate counterexamples to retain

| Case | Expected verdict | Reason |
| --- | --- | --- |
| Exact full line + branch counters, complete manifest and passing behavior tests on every required target | PASS | Measurement and behavior evidence are both present; other release gates still apply |
| Every line hit but one false outcome missed | FAIL | Full lines are not full branches |
| Display rounded to 100% with nonzero missed counters | FAIL | Integer counters govern |
| Missing Wasm branch metric or original Kotlin mapping | BLOCKED | JS wrapper hits cannot stand in for Wasm |
| Newly added source absent from reports | FAIL | Denominator incomplete even if displayed coverage is full |
| Stale report from another commit/patch/build | FAIL | Not evidence for the release inputs |
| Required runner unavailable, report missing or tests skipped | BLOCKED | Absence of execution is not success |
| Handwritten adapter or composable excluded | FAIL | Exclusion violates first-party scope |

## Behavior and evidence layers

Coverage measures execution, not correctness. Use independent expected results and
observable state/side effects, not copies of implementation logic or empty asserts.
Keep deterministic fake clocks, IDs, random sources and scheduled interleavings;
record property-test seeds/shrunk failures. Never replace a race test with sleeps or
a probabilistic rerun-until-green. Quarantine or flakiness is not release evidence.

| Layer | Required success and failure evidence | Boundary / traceability |
| --- | --- | --- |
| Unit/property | Valid and invalid quantities, zero/bounds, serialization round trips, timer deadlines/clock/lifecycle, immutable versions; generated digit/order/idempotency cases | Shared domain/state plus each platform implementation; R1-04 through R1-10 |
| API/contract | Canonical IDs/UTC/decimals/enums, version compatibility, error-code mapping, invalid payloads, cancellation and safe retry after unknown outcomes | Client/server serialization and transport, not raw backend prose; R1-01 through R1-11 |
| Database/integration | Real isolated PostgreSQL (e.g. Testcontainers), migrations/constraints, transaction rollback, parallel uniqueness/verification, publication snapshots, idempotency and inactive relationships | Inspect persisted results after duplicate/conflicting requests and restart; never a personal or production DB; R1-01 through R1-11/R1-16 |
| Adapter/media | Approved real platform stores/player/browser storage/HTTP and private S3-compatible test service; expiry, quota/denied storage, CORS/range/codec/network failure and repeated disposal | Fakes cover deterministic orchestration, integration covers actual adapter boundaries; licensed bounded samples only; R1-03/R1-13/R1-16 |
| Security/privacy | Deny-by-default role/ownership/link and cross-account IDs, invitation/refresh replay, CSRF/CORS, log redaction on success and exceptions | Coach A/B and athlete A/B synthetic fixtures; UI guards are not backend authorization; R1-01/R1-02/R1-16 |
| Phone authentication | New/existing verified number, no account/session on send, unique atomic create/verify, wrong/expired/consumed/exhausted code, resend/number-edit races, late callbacks and lost verify response | Mobile number -> separate SMS code -> sign in or create account; dedicated E.164/code parsers preserve leading zeros; no email/password fallback; R1-01 |
| UI/semantics | Loading/empty/error/success, field validation, duplicate-submit prevention, focus/back/insets, logout/late responses, dirty form/workout/request preservation during preference changes | Execute handwritten render/state branches, not only view models; R1-01 through R1-15 |
| Accessibility | Keyboard traversal/activation/escape, screen-reader semantics and meaningful timer announcements, type scaling, contrast on actual layered surfaces, non-color status | Real Persian shaping/bidi, touch targets, reduced motion and solid/no-blur fallbacks; R1-12 through R1-15 |
| Visual | Reviewed narrow/wide en/fa x light/dark captures of real states; readable emerald CTA, charcoal/teal identity, supplied PNG unchanged | Reference boards guide, not runtime baselines; never blindly regenerate to hide clipping/contrast/font failures; R1-14/R1-15 |
| E2E/operational | Invite -> verify -> link -> publish/assign -> online start/log/correct/timer/complete -> coach report; denial, partition/retry, stale response and rollback variants | SW-082/SW-083 on isolated approved staging, real backend/DB/media and each release client; installed artifacts, restore/RPO/RTO and rollback are separate evidence |

Authentication tests use a fake SMS delivery adapter and synthetic numbers/codes
until provider, countries, policies, budget and real-send approval exist. No test
may silently send a real SMS, expose OTPs/tokens/phone numbers in artifacts or accept
any code as a production bypass. Test equal non-enumerating responses, server rate
limits and no resend/verify on language/theme changes. Code fixtures are strings,
not integers. Language never grants roles or changes canonical phone identity.

R1 is online with safe retries, not full offline synchronization. R2 adds process
death/restart, atomic outbox, transactional idempotency, conflicts/revisions/tombstones,
quota/eviction and network-partition recovery without lost/duplicate sets or scores.
Sandbox entitlement/payment tests move no real money. Real payment/webhook/replay/
reconciliation and retention/deletion gates belong to separately approved R3 work;
neither sandbox success nor documentation authorizes public or financial actions.

## Presentation matrix and state invariants

These are required executions, **not completed runtime reviews**. Run the matrix
for each affected screen/state on each approved OS/browser, not only one screenshot.

| Client | en/light | en/dark | fa/light | fa/dark |
| --- | --- | --- | --- | --- |
| Android | Required, pending evidence | Required, pending evidence | Required, pending evidence | Required, pending evidence |
| Desktop | Required, pending evidence | Required, pending evidence | Required, pending evidence | Required, pending evidence |
| Web | Required, pending evidence | Required, pending evidence | Required, pending evidence | Required, pending evidence |

In addition, verify Light/Dark/System resolution before meaningful first content,
OS appearance changes only in System, independent language/theme persistence after
restart and corrupt/denied storage fallback. System Persian resolves to fa/RTL;
unsupported languages to en/LTR. Check compact/intermediate/wide resize, long text,
larger fonts, keyboard/screen readers, font/network failure and no-blur/reduced-motion.

Switch language and appearance during a dirty builder, active workout/timer/video,
pending phone challenge/verification and failed/retrying operation. Assert identical
route, form values, session/snapshot IDs, timer deadline, challenge revision/cooldown,
request count and queued operations (when implemented). No sign-out, resend SMS,
duplicate write or reset. Keep user-authored text unchanged; never automatically
translate it. Keep logos/media, numeric timer order, URLs, IDs and chart chronology
unmirrored; isolate mixed-direction phone/code/IDs LTR inside Persian labels.
Latin/Persian/Arabic-Indic workout digits map to the same canonical quantities;
phone/code use dedicated parsers, and tokens/opaque IDs remain exact. Check missing
resource keys, plural/placeholder parity and stable API error mapping in both
languages. Exceptional marked English catalog fallback is not missing-seed acceptance.

## Running checks and retaining evidence

Use the [contributing commands](../CONTRIBUTING.md) and the selected card's tests.
Use the wrapper and declared toolchains; configure SDK/Chrome outside Git. Do not
run concurrent Gradle mutations in a checkout. A baseline reproduction command is:

```sh
./gradlew :shared:testAndroidHostTest :shared:jvmTest \
  :shared:jsTest :shared:wasmJsTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --rerun-tasks --max-workers=2 --console=plain
```

With actual available runners, execute `:shared:connectedAndroidDeviceTest` and
the preserved `:shared:iosSimulatorArm64Test` separately. An APK/JAR/bundle or test
APK build is not installed/device/UI playback evidence. The [CI guide](ci.md)
lists JUnit paths, report-reader invocations and backend JVM coverage checks.
Missing, empty, malformed, failed or skipped test groups
must not pass. Hosted execution and branch protection require their own evidence.

For each run retain an evidence manifest outside source control containing:

- Task/criterion IDs, actual UTC timestamp, base commit, ordered prerequisite patch
  hashes/input manifest, source/build hashes and explicit target/OS/browser scope.
- Exact commands, tool versions, non-secret configuration names, exit statuses and
  actual test counts/failures/errors/skips. Keep failed runs as failed evidence.
- Raw test/coverage reports and SHA-256s, source inventory/exclusion ledger, exact
  line/branch totals/misses, proof-control verdicts and missing metric/runner details.
- Behavioral/UI/accessibility/visual/installed/staging evidence with reviewer and
  limitations. Synthetic fixtures only; redact sensitive content before retention.

CI currently retains test reports for 14 days; archive required release evidence
before expiry in an approved private location. Do not publish artifacts, upload
private payloads, deploy, invite users or incur costs without explicit authorization.

For documentation/configuration-only cards, run appropriate structure/link/text,
resource/schema, ignore-rule or syntax checks and manual semantic review. Build/smoke
when build inputs or runnable examples change. Do not assign executable line/branch
percentages to prose, JSON fixtures, static worksheets, images or YAML. This exception
does not exempt handwritten runtime logic embedded in an adapter/UI/configuration.

## Validate this policy

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_testing_strategy.py' -v
python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
git diff --check
```

These checks validate document structure, target/matrix completeness, proof controls,
links and text hygiene. Review the substance against SW-006 and its authorities too;
keyword/structure checks cannot certify test quality, implemented behavior, source
mapping, runtime accessibility or product coverage. This card installs no new tool,
changes no production source and does not complete SW-007, SW-015 or SW-016.
