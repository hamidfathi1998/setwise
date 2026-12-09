# Remaining backlog forecast after SW-016

Estimate date: 2026-12-09. Basis: main `363acc4`, the live 175-card planning snapshot,
the [feasibility review](../feasibility-checkpoint.md) and
[ADR 005](../adr/005-feasibility-checkpoint.md). These are engineering estimates,
not time logs, commitments, accepted changes to release scope, or new due dates.

## What changed in the estimate

The original plan allocated about two hours to nearly every card, including tests,
review and three-client behavior. The experiments show why that is not a credible
default for full features: native rendering/surface fixes, failed transport runs,
browser lifecycle/input limitations, schema/rollback errors and incomplete coverage
mapping required distinct investigation and verification steps. The HTTP spike
also needed actual engine, CORS, cookie, cancellation and runner-deadline checks.

The [card worksheet](sw016-estimates.csv) covers **every remaining stable ID**:
SW-017 through SW-160 plus SW-026A/B/C, SW-027A/B, SW-028A/B, SW-045A/B,
SW-051A and SW-117A/B. That is **156 cards**: 77 R1, 40 R2 and 39 R3. Each row
retains its original two-hour estimate and states the reason for its new range.
The [source snapshot metadata](../evidence/sw016-review.json) records how coverage
of that list was reconciled with Daymark.

The ranges include implementation, relevant success/failure tests, review and
affected en/fa x light/dark presentation work. The low scenario assumes available
tools, approved prerequisites and a bounded first implementation. The high scenario
allows a substantial integration/rework cycle and wider regression evidence. It is
a planning scenario, not a measured confidence interval or a guaranteed upper bound.
There is insufficient consistent actual developer-effort tracking to calibrate a
velocity multiplier from build durations or chat timestamps.

Existing labs/probes reduce discovery cost; they are not production auth, storage,
resource, networking or synchronization implementations. Their test counts cannot
be deducted from implementation estimates as completed feature work. SW-029 reuses
the existing CI rather than charging for a new pipeline from nothing. SW-024 still
needs its backend-specific source inventory and actual instrumentation.

## Remaining effort by release

| Release increment | Remaining cards | Original hours | Revised low | Revised high |
| --- | ---: | ---: | ---: | ---: |
| R1 through SW-083 | 77 | 154 | 436 | 872 |
| R2, SW-084 through SW-121 and suffixes | 40 | 80 | 268 | 536 |
| R3, SW-122 through SW-160 | 39 | 78 | 260 | 520 |
| Existing card subtotal | 156 | 312 | 964 | 1928 |
| Feasibility follow-up budgets, separate from card scope | 9 | — | 60 | 120 |
| Planned work plus follow-up budgets | — | — | 1024 | 2048 |

These are **remaining**, not whole-project, hours. Completed documentation and
merged experiments are not billed again. SW-016 itself is not in the remaining
worksheet; completing it does not mark any successor as implemented.

| Work group | Cards | Low hours | High hours |
| --- | ---: | ---: | ---: |
| R1 foundations, resources, appearance and infrastructure | 24 | 124 | 248 |
| R1 identity, invitations and public landing | 19 | 116 | 232 |
| R1 exercise catalog and private media | 8 | 44 | 88 |
| R1 program builder and assignment | 11 | 62 | 124 |
| R1 execution, reporting and release validation | 15 | 90 | 180 |
| R2 durable local data and synchronization | 11 | 82 | 164 |
| R2 optional offline media | 4 | 26 | 52 |
| R2 progress and scoring | 6 | 32 | 64 |
| R2 sandbox purchases | 8 | 50 | 100 |
| R2 reliability, localization and beta review | 11 | 78 | 156 |
| R3 verified payments and paid access | 10 | 76 | 152 |
| R3 public discovery | 5 | 26 | 52 |
| R3 moderation, privacy and support | 9 | 56 | 112 |
| R3 production hardening and distribution | 15 | 102 | 204 |

## Follow-up work and exit criteria

The machine-readable [follow-up worksheet](sw016-followups.csv) totals **60–120
hours**. These entries add explicit prerequisite work uncovered by the experiments;
they are not newly created or completed Daymark cards. Split them into bounded
cards before implementation, keeping their relationships to the existing cards.

| ID | Budget hours | Scope and exit criterion |
| --- | ---: | --- |
| F01 | 8–16 | Integrate complete Android/Desktop coverage inventories, mappings and fail/pass controls. Exit with actual product evidence or a named blocker; fixtures alone are insufficient |
| F02 | 8–16 | Investigate JS original Kotlin lines and independent branch outcomes. Exit with a reproducible mapping/control proof or a documented No-Go |
| F03 | 8–16 | Investigate Wasm original Kotlin line/branch metrics. Exit with a working proof or an evidenced No-Go and decision options |
| F04 | 4–8 | Reproduce/classify the later native packaged HTTPS failures and verify the bounded correction or isolate the blocker without weakening TLS |
| F05 | 4–8 | Establish real hidden-tab/minimize pause and stable keyboard focus, or isolate a reproducible browser/driver issue with an explicit failed result |
| F06 | 4–8 | Supply an authorized synthetic signed-media fixture with real expiry, ranges and renewal so SW-053/SW-056/SW-057 can test their production logic |
| F07 | 8–16 | Run an initial bounded Android API/device and browser pilot matrix; record unsupported/unavailable cells before claiming support |
| F08 | 12–24 | Run displayed Desktop player experiments on the proposed macOS/Windows/Linux host set; record codecs, prerequisites and unavailable runners |
| F09 | 4–8 | Prove production-direction Kotlin IndexedDB bindings, cancellation and transaction failure behavior on JS and Wasm |

F02/F03 are **timeboxed investigations**, not promises that a missing metric can be
implemented within that budget. Expiry of the budget with no valid tool yields a
No-Go. Resolution may require more work or an explicit user-approved change to
stack, platform scope or quality policy; no such change is assumed here. The other
investigation/validation budgets likewise promise a recorded outcome, not a pass.

Avoid double-counting: F04 fixes the known lab integration failure, while SW-056
integrates authorized product media. F06 supplies the test fixture; SW-053/SW-057
implement/test authorization. F07/F08 establish an initial candidate support matrix;
SW-082/SW-117/SW-151–153 still validate actual product/release artifacts. F09 proves
bindings; SW-026B/SW-027A/SW-084 build real preference/workout repositories. F01–F03
prove instrumentation; per-feature tests and final release audits remain required.
Refine these boundaries after each investigation and remove duplicated scope
explicitly rather than charging both estimates for the same deliverable.

## Capacity and sequencing

Keep the approved **40 hours/week** capacity: up to **32 scheduled task hours** on
Saturday–Tuesday plus **8 Wednesday reserve hours** for real defects, integration
and uncertainty. Thursday/Friday remain off. The usual Asia/Tehran blocks are
09:00–13:00 and 14:00–18:00. Reserve is not automatically spent to compress the plan.

At 32 scheduled hours/week, cumulative arithmetic from this checkpoint is:

| Milestone | Existing remaining-card hours | Task-capacity weeks | Including all current follow-up budgets |
| --- | ---: | ---: | ---: |
| R1 | 436–872 | 13.625–27.25 | 15.5–31 weeks |
| R2 beta, including R1 | 704–1408 | 22–44 | 23.875–47.75 weeks |
| R3, including R1 and R2 | 964–1928 | 30.125–60.25 | 32–64 weeks |

The final column conservatively carries all current 60–120 follow-up hours before
each milestone; allocate their exact sequence after the investigations. These
figures are capacity conversions, **not calendar forecasts**. Tooling resolution,
runner access, provider/country decisions, SMS spending, domains/VPS/buckets,
certificates, consent/review, holidays and user approvals can add waits or work.
The unresolved Web coverage gate prevents a committed release date even if task
capacity is available. External costs and specialist legal review are not estimated.

Before coding any range exceeding a work block, split it into coherent sessions
of at most four hours. A shared branch may hold related suffix cards with focused
commits; otherwise keep one task branch and PR. Keep actual tests beside behavior.
Start SW-017 from the main that merges SW-016, then review evidence and estimates
at each feature group and at SW-083, SW-121 and the final release checkpoint.

This task preserves existing planned dates, priorities, dependencies and completion
flags on every other board card. Those old dates remain historical planning input,
not an achievable promise from the revised estimate. A later scheduling pass must
reconcile them with these ranges and open dependencies. No estimate was reduced to
fit a launch date, and no pilot participants, feedback, effort log or release result
has been invented.
