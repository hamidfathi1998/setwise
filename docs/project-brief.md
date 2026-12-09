# SetWise: product and session-start brief

Source: the English master brief in Daymark `SW-001`, with visual/localization
authority in `SW-005A`. This is a versioned requirements reference, not evidence
that the planned capabilities exist. Read the current card and actual Git state
at the beginning of every session. See the [session guide](session-guide.md),
[baseline record](baseline.md) and [design reference index](design/README.md).

## Authority and current scope

- Release clients are Android, Desktop and Web. Preserve the existing iOS scaffold
  without silently adding a public iOS release.
- Engineering descriptions/documentation are English; existing card titles are
  Persian. The application supports exactly English and Persian.
- User-approved SW-005C replaces email/password auth with one mobile-number/SMS-code
  sign-in-or-create-account flow. The [authentication contract](authentication.md)
  supersedes older auth wording; real SMS/provider/country/cost approval is separate.
- The user allocates 40 hours/week. Dark mode is required; Light and System
  appearance remain supported.
- The uploaded charcoal/emerald/teal designs establish the visual direction.
  Aesthetic, usability and accessibility improvements within that identity are
  authorized. Preserve the supplied PNG mark and its light/dark assets.
- The original inspection found a Compose Multiplatform sample without Git.
  When implementation resumed, an existing repository and initial commit were
  present. Preserve that history; never reconstruct fictional authorship or dates.

## Product and architecture

SetWise connects coaches and athletes. A coach creates a versioned workout program,
assigns it to a linked athlete, the athlete performs sessions and records actual
sets, and the coach reviews real results. Prefer a reliable end-to-end workflow
over superficial feature breadth.

Android/Desktop execute on the user's device. Web code executes in a browser and
is served from hosting. Trusted business operations run in a backend; all clients
use HTTPS to that backend, which accesses PostgreSQL and private media storage.
Clients never receive database credentials or permanent storage credentials.

Proposed stack, subject to feasibility checks:

| Concern | Direction |
| --- | --- |
| Shared UI | Kotlin + Compose Multiplatform |
| Client networking | Ktor Client |
| Backend | Modular-monolith Ktor/JVM |
| Server database | PostgreSQL |
| Video/images | Private S3-compatible storage |
| Initial deployment | Docker Compose on an approved VPS |
| HTTPS/reverse proxy | Caddy |
| CI/CD | GitHub Actions |

No microservices, Kubernetes or heavy VPS video transcoding. Do not upgrade current
dependencies without need. A 2-core/4GB VPS is only a low-user pilot hypothesis;
budget, location/data residency, load and separate video traffic costs determine
the actual choice. Domains, external accounts, credentials and paid infrastructure
are not assumed available. Purchases and public actions require approval.

## Three release boundaries

The [R1 scope and acceptance contract](product-v1.md) maps the first release's
features to observable success, denial, empty-state and network-recovery criteria.
It defines planned outcomes, not implemented capability or release approval.

### R1: real coach-to-athlete workflow, ending at SW-083

- Mobile-number/SMS-code sign-in or account creation; server-owned coach/athlete roles.
- Single-use invitations and authorized coach-athlete relationships.
- A small licensed bilingual exercise/video catalog.
- Program/day/set/repetition/rest authoring, immutable publication and assignment.
- Online workout execution, correction, reliable rest timer and simple coach reports.
- Reference-led responsive navigation and a bilingual public Web landing experience.
- English/Persian resources, RTL/LTR and Light/Dark/System preferences from R1.

Full offline synchronization and real payments are not R1 claims.

### R2: reliable beta, ending at SW-121

- Complete assigned-program caching, durable local-first set logging and recovery
  after process death.
- Atomic outbox, transactional server idempotency and explicit conflicts,
  revisions and tombstones.
- Optional bounded video downloads and meaningful progress charts.
- Safe deterministic score rules/ledger; sandbox-only purchases and entitlements.
- Observability, security/load/restore checks, controlled pilot and complete
  localization/theme regression gates.

### R3: approved public release, ending at SW-160

- Approved real provider/market; server-side amount/currency/receipt verification,
  authenticated webhooks, reconciliation, refunds and chargebacks.
- Paid-program access with an approved offline policy.
- Opt-in public coach profiles/search and safe reporting/moderation.
- Privacy, retention, export, deletion, support and isolated production.
- Artifacts for approved operating systems and Web, final gates, monitored rollout
  and maintenance runbooks.

Seek feedback before every final feature exists. Sandbox is not real payment;
diagrams are not deployed infrastructure; screenshots are not implemented UI;
mockup names/statistics are not real product data.

## Visual direction and reference authority

`SW-005A` owns the complete design contract and the Web/mobile reference-board
locations. Its dedicated implementation task will preserve appropriately licensed
copies under `docs/design/references/`; do not move or overwrite originals or
assume another developer has the same Downloads directory.

Keep charcoal/graphite foundations, emerald actions, deep teal illumination,
rounded layered cards, restrained translucency, clear type and prominent workout/
timer hierarchy. Dark is the flagship reference appearance; light retains that
identity on light neutral surfaces. Improve spacing, alignment, adaptive grids,
motion and accessibility without replacing the palette or redrawing the PNG mark.

Use bottom navigation at compact widths and deliberate side navigation/multi-column
composition on wide clients. Build functioning shared/native components, never a
flattened board as an interface. Verify contrast on bright green and transparent
surfaces. Blur/glow are optional with solid and reduced-motion fallbacks.

The boards do not authorize fake online presence, ratings, charts or usage counts.
Messaging, interactive 3D anatomy and new business features need scope decisions.
SW-005C explicitly authorizes phone-only authentication, not a gateway/cost commitment.
Use licensed posters/thumbnails and correct mockup typos rather than copying them.

## Exactly English and Persian

- Application languages: English/en/LTR and Persian/fa/RTL only. Resolve a Persian
  system locale to fa; unsupported languages fall back to en.
- Persist explicit language choice on every release target and restore it before
  meaningful first content. Language and Light/Dark/System appearance are independent.
- Switching either preference must not sign out, reset routes/forms/workouts,
  duplicate requests/outbox mutations or change canonical data.
- Review both-language resources for all production UI, navigation, hints,
  validation/errors, loading/empty states, timer/video controls, accessibility,
  help/privacy/purchase copy and system-owned exercises/categories. Missing required
  keys fail tests. Translate stable API error codes, not raw backend prose.
- Use real Persian shaping, a licensed bundled font/fallback, logical start/end,
  direction-aware focus/layout and mixed-direction isolation. Do not blindly mirror
  logos, media, numeric timers, URLs/emails/IDs, exercise order or chart chronology.
- Accept Persian, Arabic-Indic and Latin digits only in relevant numeric fields.
  Phone/code fields use dedicated parsers; codes preserve leading zeros. Never run
  workout-number normalization over codes, tokens or opaque identifiers.
- Store/send UTC/ISO dates, canonical decimals, stable enums/IDs and minor-unit
  money. Localize display, plurals and units without changing values. Persian UI
  does not implicitly authorize a new calendar feature.
- User-authored names, notes and programs remain as authored; no unapproved
  automatic translation. System catalog seeds are complete in both languages with
  stable IDs and a documented exceptional fallback policy.
- Public landing/help/privacy content and metadata describe only implemented
  capabilities in the chosen language.

## Appearance

Offer Light, Dark and System. Persist overrides, observe system changes only in
System mode, and restore before first content to avoid wrong-theme flashing.
Theme charts, video controls, dialogs, menus, settings and marketing surfaces as
well as backgrounds. Preserve active forms, workouts, navigation and queued work.
Support type scaling, safe-area/keyboard insets, reduced motion and no-blur
fallbacks. Timer text is precise; a ring is supplementary, not the sole time signal.

## Feasibility and implementation gates

Follow product definition, technical spikes, infrastructure/first staging, coach
workflow, athlete execution, durable offline/sync/versioning, sandbox/feedback,
then production hardening and real payment.

Resolve CMP Web compatibility, Desktop player/codecs/packaging, browser persistence/
quota and real coverage-tool support early. Validate Persian font/shaping,
responsive layouts, theme resolution and preference storage in the same matrix.
`SW-016` is a Go/No-Go and re-estimation checkpoint. One OS/browser success is not
cross-platform proof.

The [SW-016 checkpoint](feasibility-checkpoint.md) records GO for bounded development
and NO-GO for release under the current gates. Its
[remaining-backlog forecast](planning/sw016-reestimate.md) supersedes the original
uniform effort assumption for planning, with explicit follow-up investigation
budgets. Existing planned dates are not recalculated by that review.

Check module/API proposals against the actual repository. Prefer the smallest
compatible implementation. Missing runners, infrastructure, certificates,
provider decisions or metric support are explicit blockers, never false green gates.

## Data, authorization and security

- Stable `clientSetId`/`eventId` and immutable program-version snapshots are
  foundational. Retries cannot duplicate sets, scores or financial effects.
- Keep prescribed/performed values separate; validate weight/repetitions/rest and
  enforce relational/transactional constraints.
- Every private backend operation checks authentication, role, ownership and the
  active coach-athlete relationship. UI route guards are not security. Deny by
  default and test cross-account IDs. Locale/theme cannot alter authorization.
- Use expiring single-use hashed invitations, bounded keyed phone-code verifiers and
  hashed rotating refresh sessions. No email/password auth. Web follows the approved
  HttpOnly-cookie/CSRF/CORS
  design, not refresh tokens in LocalStorage. Native credentials require secure
  platform stores, not a hidden plaintext fallback.
- Keep secrets, local SDK configuration, signing material and real environment
  files out of Git. Keep the database off the public internet. Redact phone numbers, OTPs,
  cookies, tokens and sensitive workout payloads from logs/traces/exports.
- S3 keys/credentials stay server-side. Signed URLs are authorized and short-lived;
  uploads are bounded by type, size and owner.
- Payment return pages and client payloads are not proof. Verify provider identity,
  receipt/order/owner, amount/currency, unique events and replays on the server.
  Sandbox moves no real money.
- Maintain encrypted backups outside the VPS, test restore and record real RPO/RTO.
  Define migration/rollback compatibility rather than assuming destructive rollback.
- Deletion, exercise data, retained financial records and backups need an approved
  policy and truthful bilingual disclosures. Professional legal review is not
  assumed complete.
- Real payment, invitations, purchases, public pushes, store submissions and
  privileged external actions require appropriate approval.

## Environments and release flow

Separate Staging for review/sandbox from Production for real users/payments,
including databases, buckets and secrets. An approved budget-limited shared VPS
is not fully isolated infrastructure; document that risk.

PR -> tests/build/coverage/translation checks -> Staging -> behavioral/visual/E2E
smoke -> manual approval -> Production -> smoke/monitoring/rollback.

A green build alone proves neither installed artifacts, localized screens,
player behavior, data safety nor recoverability.

## Tests and real 100% coverage

Require 100% first-party **line and branch** coverage with reports tied to the real
commit and declared Android/Desktop/Web/Backend scope. Include handwritten domain,
routes, state, repositories, adapters, locale/theme controllers/formatters and UI/
rendering logic. Only narrow, documented generated/third-party exclusions are
allowed. No broad exclusions, ignored difficult branches, empty assertions or
fabricated reports.

Prove instrumentation and source mapping for JVM/Android/JS/Wasm in `SW-015`.
Missing targets/metrics block the gate pending resolution or an explicit user
decision. Manual smoke/screenshots supplement, never replace, coverage.

Use unit/property tests, serialization/API contracts, PostgreSQL/Testcontainers,
S3 integration, UI semantics/accessibility and critical-flow/failure E2E. Exercise
duplicates, replay, races, expiry, clock boundaries, restart, quota, rollback,
partitions and cross-account denial. Use independent fixtures and fake clocks/IDs/
random instead of sleeps or personal data.

Presentation matrix: fa/en x light/dark on Android, Desktop and Web; test System
resolution/persistence separately. Include long text, shaping, bidi, numeric entry,
charts/units, keyboard/screen readers, reduced motion, font/network failures,
no-blur fallback and changes during workouts/offline recovery.

Documentation/configuration receives meaningful validation, not fictional code
coverage. Coverage is not a zero-bug guarantee: security, capacity, restore and
installed-artifact evidence remain necessary.

## Capacity and honest scheduling

Plan 40 hours/week: up to 32 task hours Saturday-Tuesday and 8 Wednesday reserve
hours for actual defects, review, integration and uncertainty; Thursday/Friday off.
Normal windows are 09:00-13:00 and 14:00-18:00, Asia/Tehran. Lunch is not effort.
This is an adjustable planning assumption, not actual time logged.

Keep tasks sequential, non-overlapping and within one work block. Spare time is
available for review, not fictional completed work. Public holidays, leave and
external approval/provider/runner waits are not yet modeled. Use live planned
fields for calendar milestones, not copied dates in this document.

The original scheduled plan has 174 cards/348 task hours. Unscheduled SW-005C adds
one two-hour user-approved amendment without shifting existing dates: 175 cards/350
estimated task hours, R1 96 cards/192 hours, R2 40 cards/80 hours, R3 39 cards/78 hours.
Beta totals 272 estimated task hours, about 8.5 full 32-hour task weeks
plus the initial partial week and external blockers. Dates are estimates, not
promises. Preserve stable IDs and run suffix cards after their parent, e.g.
`SW-005 -> SW-005A -> SW-005B -> SW-005C -> SW-006`.

Initial estimates: SW-001 one hour, SW-002 three hours, other cards about two hours
including tests/review. Those historical totals and capacity conversions above are
not the current forecast. Use the [SW-016 worksheet](planning/sw016-reestimate.md)
for the revised remaining-work ranges. Re-estimate from real evidence; split
oversized work before coding. Never mark incomplete work done for appearance.

## Session and pilot discipline

Read the workspace summary, this brief, `SW-005A` and the selected card. Check its
actual predecessor and user changes. Implement one bounded outcome; confirm goals,
contracts, acceptance and failure tests first. Preserve existing work and canonical/
security boundaries. Escalate real commercial/legal/provider decisions.

Run applicable tests, coverage, regression and staging/packaged smoke when available;
record commands, actual results and blockers. Notes contains only the proposed
English Conventional Commit message. Use small, coherent commits with meaningful
tests alongside behavior and the configured identity and real dates. Each task has
its own branch and PR; related suffix cards may share their parent's branch. Preserve
the focused commits at merge. For an authorized sequence, start the next task from
main only after the preceding PR passes CI and merges. Do not push, publish or incur
costs without approval. Complete only a card whose criteria hold. Planning is not
implementation.

After safe beta and informed consent, invite 2 coaches and 5-10 athletes only with
approval. Prefer real feedback on the builder, execution, recovery and lost/duplicate
data in both languages/themes. Turn defects into small reproducible cards and use
the reserve for real fixes. Never invent participation, testimonials or metrics.
