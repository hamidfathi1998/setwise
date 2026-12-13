# ADR 005: Continue development with explicit feasibility and release gates

Date: 2026-12-09. Status: accepted for the SW-016 evidence checkpoint;
release decision: **NO-GO** under the existing quality policy.

## Context

SW-007 through SW-015 have been integrated into main. The reviewed base is
`363acc4`, the merge of [SW-015 PR #8](https://github.com/hamidfathi1998/setwise/pull/8).
Merging a feasibility experiment does not certify a production capability.
The [checkpoint](../feasibility-checkpoint.md) reconciles earlier reports,
retained failed attempts, source hashes and the actual hosted checks.

The experiments demonstrate shared UI and platform adapters on specific hosts.
They do not establish a supported OS/browser matrix, durable product repositories,
private media authorization or complete product line/branch measurement.

## Decision

1. Continue bounded development using the existing Kotlin/Compose stack and the
   platform-neutral port boundaries. The next planned implementation is SW-017,
   after this task's PR passes CI and merges. This decision starts no later card.
2. Keep Android, Desktop and Web as the intended release clients, exactly en/fa,
   and Light/Dark/System. Preserve iOS scaffolding and simulator regression checks;
   neither adds a public iOS release.
3. Keep **both JS and Wasm** configured and tested. Chrome feasibility is evidence
   for that experiment, not approval to drop a target or support every browser.
4. Retain Android framework MediaPlayer, Desktop OpenJFX and browser HTML video as
   the current lab implementations. Production selection remains conditional on
   authorized-media, lifecycle, packaging and supported-host evidence.
5. Carry forward IndexedDB and native SQLite as demonstrated storage directions.
   The probes do not select a production repository framework. Do not substitute
   LocalStorage, volatile memory or a destructive migration for durable workout data.
6. Carry forward Ktor's demonstrated Android/CIO/Fetch direction. Production client
   ownership, credentials, response bounds, CSRF/origin controls and safe retries
   remain their own implementation tasks.
7. Keep the existing **100% first-party line AND branch** requirement. Fixture
   counters, generated JavaScript branches, V8 ranges and ordinary green CI cannot
   replace complete original Kotlin product measurements. No handwritten adapter,
   entry point or Compose UI is excluded.
8. Record the [remaining-work estimate](../planning/sw016-reestimate.md) as ranges
   grounded in these experiments. Preserve card IDs and scheduled fields; replan
   oversized cards into bounded sessions before implementation.

## Go/No-Go boundaries

| Decision | Verdict | Exit evidence |
| --- | --- | --- |
| Continue bounded development | GO | Existing experiments and required PR checks support the architecture within the recorded boundaries |
| Claim cross-platform product coverage | NO-GO | Complete source inventory and exact original-source line/branch counters per target, including negative controls |
| Claim JS/Wasm release quality | NO-GO | Resolve JS source mapping and Wasm metrics; validate actual product UI, media and persistence on the agreed browser matrix |
| Claim all Desktop OSes or Android APIs supported | NO-GO | Real player, secure-store, lifecycle, packaging and installed-artifact evidence on each selected host/API |
| Claim R1 or a public release ready | NO-GO | Product, security, backend, staging, recovery, language/theme and coverage release gates all pass |

The current instrumentation candidates are **partially proven**: JaCoCo measures
the JVM/Android fixtures; the product denominator is incomplete. Istanbul's Kotlin
mapping is incomplete, and the tested Wasm profiling path supplies no validated
original Kotlin line/branch metrics. This is not a proof that every possible tool
is incapable; it is a No-Go for the paths tested so far.

## Alternatives and consequences

Dropping Wasm, treating JS-wrapper hits as Kotlin coverage, excluding handwritten
UI, switching frameworks, narrowing release platforms or waiving quality policy
would change an approved boundary. None is selected here. If a timeboxed tooling
investigation cannot establish the required metrics, present its evidence and
options for an explicit user decision before changing scope or policy.

Development can produce reviewable increments while release remains blocked.
Completion of this documentation checkpoint means the results and estimates are
recorded, including clear No-Go outcomes. It does not close the underlying runtime
gaps or retroactively label an unsuccessful experiment as passed.

The forecast includes planned implementation, review, relevant failure tests and
presentation checks; it is not measured developer effort. Tooling research has a
bounded investigation budget and an unknown resolution date. Runner, provider,
domain, budget, signing and approval waits remain outside effort totals.

No stack upgrade, operating-system/browser support approval, quality waiver,
purchase, provider selection, deployment or public release is made by this ADR.
The separate approval for SW-016 covered its branch, commits, push and PR only.
