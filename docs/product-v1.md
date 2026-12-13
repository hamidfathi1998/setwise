# Release one: scope and acceptance contract

SW-002 defines the planned R1 boundary, ending at **SW-083**. It does not implement
or approve a release. The repository still contains a sample application; see the
[baseline](baseline.md) for actual evidence. The [project brief](project-brief.md),
[development guide](session-guide.md) and [design/localization authority](design/README.md)
remain authoritative. Live card dates are estimates, not completion claims.

## Release boundary

R1 delivers one real loop: a coach registers/signs in, links an athlete through a
single-use invitation, builds and publishes a program, assigns that exact version,
and reviews the athlete's recorded session. The athlete signs in, accepts the
invitation, receives the program, performs an **online** session, records/corrects
sets, uses the rest timer and confirms completion.

- Release clients: **Android, Desktop and Web**. Preserve the iOS scaffold; a public
  iOS release is not part of this contract. Approved OS/browser versions and native
  player/packaging prerequisites must be evidenced, not inferred from one host.
- Required from R1: exactly **English/en/LTR** and **Persian/fa/RTL**, independently
  persisted **Light/Dark/System** appearance, responsive navigation, a small licensed
  bilingual exercise/video library and an honest public Web landing page.
- Backend authorization, immutable delivered versions, safe online retry, real
  tests and staging/restore/rollback evidence are release requirements, not polish.

### Outside R1

**R2**, ending SW-121, owns complete offline program caching, durable local-first
logging/process-death recovery, atomic outbox/full offline synchronization, advanced
progress charts, bounded video downloads, score/ledger features and **sandbox-only**
purchases. R1 online retry safety does not promise any of those capabilities.

**R3**, ending SW-160, owns separately approved **real payments**, provider/market
integration, paid access/offline policy, public coach discovery, moderation,
production privacy/export/deletion policy and approved public release artifacts.
R1 still requires private-data protection and consent; later policy work is not
permission to expose workout data now.

Reference screenshots do not add messaging, live presence, ratings,
interactive 3D anatomy, subscriptions, trials or fabricated people/statistics.
The approved SW-005C amendment specifies a single sign-in-or-create-account flow
using a mobile number and an SMS code. There is no email/password form. The
[authentication contract](authentication.md) requires separate approval for the
provider, supported countries and costs. No automatic translation of user content,
third application language, new calendar product or public iOS release is implied.
No paid services, real invitations, public release or deployment occurs without
the relevant explicit authorization.

## Actors and trust boundary

| Actor | Permitted R1 outcome | Denied boundary |
| --- | --- | --- |
| Visitor | Read truthful public content; open sign-in/registration | No private roster, program, session or media access |
| Authenticated account without an eligible role | See a safe explanation/exit route | No dashboard privileges from cached or submitted role fields |
| Coach | Own drafts/publications/invitations; assign to actively linked athletes; read authorized reports | No other coach's data or unlinked/inactive athlete's private history |
| Athlete | Accept a compatible invitation; read own delivered versions; record/correct own active session | No coach authoring, foreign assignments, sessions or reports |
| Authorized content operator | Restricted, licensed catalog/media ingestion | No self-enrollment through public registration or arbitrary storage-key access |

The server checks authentication, role, resource ownership and active relationship
on every private operation, including referenced IDs and media. Hiding a button is
not authorization. Locale/theme/client role claims cannot grant access. Role
enrollment and relationship compatibility rules must be approved in SW-003/SW-004
before implementation; registration must not invent a privileged self-assignment.
Clients use HTTPS to the backend, never database/permanent storage credentials.

## Acceptance traceability

These are planned implementation owners, **not completed cards**. Suffix cards run
after their parent and before the next number. Every R1 card is mapped below;
engineering enablers map to R1-16 rather than silently becoming extra features.

| Criterion | R1 outcome | Planned cards |
| --- | --- | --- |
| R1-01 | Phone-only accounts, authentication and server-owned roles | SW-005C, SW-034, SW-035, SW-036, SW-037, SW-038, SW-039, SW-040, SW-041, SW-042, SW-043, SW-044, SW-045 |
| R1-02 | Invitations, joining and coach roster | SW-046, SW-047, SW-048, SW-049, SW-050 |
| R1-03 | Licensed bilingual exercise catalog and private video | SW-008, SW-009, SW-010, SW-011, SW-051, SW-051A, SW-052, SW-053, SW-054, SW-055, SW-056, SW-057 |
| R1-04 | Coach program/day/exercise/set drafts | SW-058, SW-059, SW-060, SW-061, SW-062, SW-063, SW-064, SW-065 |
| R1-05 | Immutable publication | SW-066 |
| R1-06 | Authorized assignment and receipt | SW-067, SW-068 |
| R1-07 | Online session start, retrieval and progression | SW-069, SW-070, SW-071, SW-075, SW-076 |
| R1-08 | Performed-set logging, correction and undo | SW-072, SW-073, SW-078 |
| R1-09 | Reliable rest timer | SW-077 |
| R1-10 | Safe completion and authoritative summary | SW-074, SW-079 |
| R1-11 | Simple coach reports | SW-080, SW-081 |
| R1-12 | Responsive role navigation and async states | SW-025, SW-028, SW-028B |
| R1-13 | English/Persian and independent language settings | SW-005B, SW-026A, SW-026B, SW-026C, SW-028A |
| R1-14 | Reference-led appearance and accessibility | SW-005, SW-005A, SW-027, SW-027A, SW-027B |
| R1-15 | Truthful bilingual public Web landing | SW-045A, SW-045B |
| R1-16 | Feasibility, security, infrastructure and release evidence | SW-001, SW-002, SW-003, SW-004, SW-006, SW-007, SW-012, SW-013, SW-014, SW-015, SW-016, SW-017, SW-018, SW-019, SW-020, SW-021, SW-022, SW-023, SW-024, SW-026, SW-029, SW-030, SW-031, SW-032, SW-033, SW-082, SW-083 |

## Observable acceptance catalogue

All criteria below apply on the relevant release clients. Use isolated coach A,
coach B, athlete A (linked to A) and athlete B fixtures, never real user data.
Inspect backend/database effects as well as visible UI. A timeout is an unknown
outcome, not proof of failure or success. Reconcile authoritative state before
resubmission; never blindly retry a non-idempotent operation.

### R1-01 — Accounts and authentication

- **Success:** One mobile-number/code flow verifies phone possession, signs in an
  existing account or atomically creates one minimal account for a new verified
  E.164 number. No email/password or separate registration form. No account/session
  is created merely by requesting a code; bootstrap selects server-owned roles. Refresh
  rotates credentials; logout revokes them and clears private navigation/history.
- **Denied/invalid:** Invalid/unsupported numbers, wrong/expired/consumed codes, resend
  races, parallel account creation, role injection, SMS abuse, expired/replayed
  refresh and cross-account session revocation leave no partial
  account or privilege. Rate limits expire predictably with non-enumerating errors.
  Web uses the approved HttpOnly-cookie/CSRF/CORS model, not LocalStorage tokens;
  native secure-store unavailability has no plaintext fallback.
- **Empty/loading:** The first step asks only for mobile number with explicit country
  context; the second asks for a code, preserving leading zeros. Empty fields,
  delivery failure, resend cooldown and attempt exhaustion have localizable states;
  a role-less account has a safe route. Block duplicate sends/verifications.
- **Network/recovery:** Timeout/401/refresh failure has a safe retry/sign-in path;
  concurrent 401s trigger one refresh. A late response cannot undo logout. Never
  log or echo phone/code credentials. Number edits reject late old-flow responses;
  preference switches do not resend SMS or verify. Lost verification responses are
  reconciled without replaying consumed challenges. Provider access/cost and recovery
  policies require approval before real delivery/users.

### R1-02 — Invitations and roster

- **Success:** A coach creates/copies/revokes an expiring single-use link. After
  login, the intended athlete accepts it and one active relationship appears in
  that coach's paginated roster; a pending invitation survives the login redirect.
- **Denied/invalid:** Expired, revoked, incompatible or consumed tokens and foreign
  coach/athlete IDs cannot create links or reveal private rosters. Concurrent
  acceptance is atomic; failed transactions do not consume a token without a link.
  Persist hashes, not raw tokens; lists/logs do not disclose invitation secrets.
- **Empty/loading:** No invitations/athletes shows an honest empty state and an
  authorized next action. Pending acceptance/revocation and final pages are explicit.
- **Network/recovery:** Clipboard/link-opening failures and timeout are actionable;
  retry/reconciliation cannot duplicate a link. RTL does not reverse token URLs.
  Copying a test link does not authorize sending invitations to real people.

### R1-03 — Exercise library and video

- **Success:** A small licensed seed is repeatable without duplicates. English and
  Persian search/filter/paging open the same stable exercise ID, reviewed instructions
  and authorized user-initiated video with play/pause/seek/end behavior. An authorized
  operator validates upload type/size/ownership and finalizes content safely.
- **Denied/invalid:** Unknown IDs, injection/cursor input, foreign storage keys,
  unauthorized ingestion and expired media URLs reveal no private object/credential.
  Unauthorized uploads, interrupted uploads and repeated finalize are safe.
- **Empty/loading:** No search results, no more pages, preparing and unavailable
  video are distinct states. Missing licensed assets block production acceptance,
  not a reason to ship fabricated content; exceptional translation fallback is bounded.
- **Network/recovery:** Stale searches cannot overwrite newer results. Storage/CORS/
  range/codec failures and URL expiry have bounded retry; leaving disposes playback.
  Verify real Android/Desktop/browser playback, lifecycle and resource release.

### R1-04 — Program drafts

- **Success:** A coach creates/renames/deletes an owned draft, adds/renames/reorders
  days, chooses catalog exercises and edits ordered set/repetition/weight/rest
  prescriptions with explicit units. Dirty navigation requires a deliberate choice.
- **Denied/invalid:** Foreign IDs, invalid catalog references, empty/invalid set
  collections, negative values and stale revisions cause field errors or explicit
  conflicts, never partial writes. Approved bounds/order/deletion rules are enforced.
- **Empty/loading:** No programs/days/sets has an authoring next action, not sample
  data. Saving and deletion confirmation are distinct; cancel is non-destructive.
- **Network/recovery:** Failed saves preserve valid input and dirty state. Duplicate
  submit cannot create accidental drafts; conflicting edits cannot silently overwrite.
  Persian layout or digit entry never reverses stored order or changes quantities.

### R1-05 — Immutable publication

- **Success:** Publishing a valid owned draft transactionally produces an identifiable
  immutable version. Later draft edits cannot alter delivered versions or sessions.
- **Denied/invalid:** Empty/invalid or foreign programs cannot publish; parallel or
  repeated publish follows the approved idempotency/version contract, not extra versions.
- **Empty/loading:** An unpublishable draft explains missing fields; pending publication
  cannot be mistaken for a published version and double submission is prevented.
- **Network/recovery:** After an uncertain response, retrieve the publication result
  before retry. Rollback leaves neither a partial snapshot nor a false success label.

### R1-06 — Assignment and receipt

- **Success:** A coach assigns a published version to an actively linked athlete;
  the delivery result and athlete inbox show that exact version and delivery date.
- **Denied/invalid:** Foreign athletes/programs, drafts and inactive links cannot be
  assigned. Duplicate/revoked assignments have explicit, consistent access behavior.
- **Empty/loading:** No linked athletes or received programs has a truthful explanation;
  loading is not zero progress and revocation is not silently shown as empty success.
- **Network/recovery:** Failed/uncertain delivery is reconciled without duplicate
  assignment. Account switching clears private cached views; stale results cannot leak.

### R1-07 — Online session start and progression

- **Success:** The athlete previews the delivered day's prescriptions, starts or
  retrieves the intended active online session and progresses through its valid
  state transitions using the immutable program snapshot and stable client IDs.
- **Denied/invalid:** Foreign/revoked assignments, invalid transitions, no-set sessions
  and concurrent starts follow approved rules without unintended duplicate sessions.
  Program edits cannot rewrite an already started session's history.
- **Empty/loading:** No usable assigned day has a clear explanation; starting/retrieving
  and active/completed/abandoned states are distinguishable, with no fake progress.
- **Network/recovery:** Double taps, cancellation and late responses cannot start or
  affect another session. Reopening online retrieves server-confirmed state; full
  offline/process-death recovery is not promised by R1.

### R1-08 — Logging, correction and undo

- **Success:** One clear action records performed repetitions/weight separately from
  prescribed values using a stable clientSetId. The athlete corrects/undoes an active
  log with revisions; the authoritative result appears once.
- **Denied/invalid:** Negative/out-of-bound inputs, foreign session IDs, closed sessions,
  conflicting duplicate payloads and stale corrections do not mutate data. Test
  identical duplicate, conflicting retry, repeated undo and transaction rollback.
- **Empty/loading:** Unlogged and saved sets are distinct from pending/unconfirmed
  writes; partial numeric input has field feedback, not an invented zero/saved state.
- **Network/recovery:** Retry uses the same stable ID and cannot duplicate a set.
  Timeout/error preserves entered values for reconciliation and correction. No
  durable queue, automatic offline sync or hidden background success is implied.

### R1-09 — Rest timer

- **Success:** A deadline-based timer supports pause/resume/skip with precise readable
  time, supplementary emerald ring and localized accessible controls. Background/
  foreground follows documented lifecycle/clock rules rather than counting UI ticks.
- **Denied/invalid:** Zero boundaries, clock changes and repeated completion/disposal
  cannot produce negative time, drift-driven completion or duplicate completion events.
- **Empty/loading:** No running timer is distinct from paused, running and elapsed;
  screen readers receive meaningful state changes, not announcements on every frame.
- **Network/recovery:** An already running timer is not driven by HTTP/video success.
  Connectivity or preference changes do not reset it; disposal releases resources.

### R1-10 — Completion and summary

- **Success:** Confirmation completes a session transactionally and displays
  server-confirmed duration, set count and volume with defined units/rounding; cancel
  leaves it active. A completed session cannot be silently edited.
- **Denied/invalid:** Foreign IDs, stale revisions and invalid transitions are rejected.
  The approved incomplete/no-set policy and races with logging are enforced; repeated
  completion cannot duplicate summaries/reports or introduce R2 rewards.
- **Empty/loading:** Confirmation, pending completion, failure and final summary are
  distinct. An incomplete session is labeled honestly; absent metrics are not invented.
- **Network/recovery:** Timeout retry/retrieval finds the same outcome, not another
  session/report. Safe back/history navigation never claims unconfirmed completion.

### R1-11 — Coach reports

- **Success:** An authorized coach reads paginated linked-athlete sessions and a simple
  prescribed-versus-performed report with completed/incomplete status, discrepancies
  and explicit date-range rules. Aggregation uses canonical values/UTC boundaries.
- **Denied/invalid:** Coach B, unlinked/inactive relationships, foreign session IDs and
  invalid date/cursor inputs expose no history. Locale cannot alter authorization or
  aggregate results; advanced progress charts are outside R1.
- **Empty/loading:** No sessions and no-set/incomplete sessions are distinct from failed
  loading. Unknown counts are not rendered as zero activity or mockup statistics.
- **Network/recovery:** Report/filter failure has an explicit retry; stale pages cannot
  overwrite a new athlete/filter or show another account's data after logout.

### R1-12 — Responsive navigation and state

- **Success:** Auth/coach/athlete routes have predictable back behavior, compact bottom
  navigation and deliberate wide side navigation/content grids. Resize and preference
  switches preserve the route, dirty form, current workout and operation identity.
- **Denied/invalid:** Unknown/private routes, absent roles and expired sessions go to
  safe states; backend checks still deny unauthorized actions independently of UI guards.
- **Empty/loading:** Loading, empty, validation, forbidden, unauthenticated and unknown
  failures are distinguishable and resource-based; long text/keyboard insets hide no action.
- **Network/recovery:** Timeout/cancellation and out-of-order responses do not reset
  navigation or swallow cancellation. Logout clears private history; safe retry does
  not duplicate mutations or resurrect a previous account's screen.

### R1-13 — English and Persian

- **Success:** Exactly en/LTR and fa/RTL have complete reviewed production resources,
  plurals, errors, accessibility and system catalog content. System Persian selects
  fa; unsupported locales fall back to en. Explicit choice restores before meaningful
  first content and survives restart independently of appearance and authentication.
- **Denied/invalid:** Missing required keys fail tests, not display resource IDs.
  Unknown/corrupt/denied preference storage has an explicit safe fallback/error policy.
  Numeric workout input accepts Latin/Persian/Arabic-Indic digits only where appropriate;
  phone/code entry uses dedicated parsing with leading-zero-preserving code strings;
  tokens/opaque IDs never pass through numeric normalization. No automatic user-content translation.
- **Empty/loading:** Hints, empty/loading/error/retry and timer/video controls have
  equivalent meaning in both languages. Use bundled licensed Persian-capable fonts,
  shaping, logical start/end and mixed-script isolation; preserve media/logo/timer
  orientation, stored exercise order and chart chronology.
- **Network/recovery:** Fonts have a tested offline/failure fallback; API machine codes
  map to resources, not raw backend prose. Locale switches preserve routes/input/
  sessions and cannot repeat requests. UTC/ISO dates, decimals, units, stable IDs and
  any future minor-unit money stay canonical regardless of displayed digits.

### R1-14 — Appearance and accessibility

- **Success:** Light, Dark and System are independent of language; restore before first
  visible content. System observes OS/browser changes, explicit modes do not. Both
  resolved themes cover dialogs, menus, forms, charts if present, player/timer and Web.
  Preserve charcoal/emerald/teal, layered rounded cards and the supplied PNG mark.
- **Denied/invalid:** Corrupt/denied preference storage and font/effect failure have
  tested fallbacks. No redrawn logo, low-contrast bright-green/white CTA, color-only
  status, unsupported mockup feature or blindly accepted visual regression.
- **Empty/loading:** All interaction and async states remain readable/focusable with
  long Persian/English text, type scaling, keyboard/screen readers and safe-area insets.
  Verify actual contrast backgrounds, reduced motion and solid/no-blur alternatives.
- **Network/recovery:** Switching appearance mid-form/workout/video/network operation
  preserves state, language and operation count. Missing remote media cannot make
  controls unreadable or cause wrong-theme flashing; blur is never required to act.

### R1-15 — Public Web landing

- **Success:** Responsive localized header, hero, feature/how-it-works sections,
  title/description and language/theme controls link to real sign-in/registration
  routes, reuse the approved identity and describe only verified capabilities.
- **Denied/invalid:** No fabricated ratings, athletes, online counts, payment/trial
  claims or unsupported promises. A video CTA requires an approved working demo;
  imagery/fonts require permission and links must be safe.
- **Empty/loading:** Absent demo/media has a graceful honest fallback; long text,
  narrow/wide layouts and keyboard focus have no clipped essential CTA or overflow.
- **Network/recovery:** Font/media/network failure leaves usable content/auth links;
  locale/direction/metadata and appearance selection remain consistent across routes.

### R1-16 — Release evidence and operational boundary

- **Success:** Compatible platform/player/storage/network/font/coverage spikes have
  recorded evidence or explicit Go/No-Go decisions. Versioned contracts/migrations,
  private PostgreSQL/S3, least-privilege CI and staging configuration support the
  complete real workflow. Encrypted offsite backup is restored independently with
  queryable records and measured RPO/RTO; staging health/rollback is demonstrated.
- **Denied/invalid:** Missing configuration fails without disclosure; readiness fails
  for required dependency outages. Test cross-account/role denial, CSRF/CORS, replay,
  concurrency, migration rollback, corruption/wrong backup keys and failed deployment.
  Redact credentials, invitation secrets and sensitive workout payloads in normal
  and exception logs. Never test against a personal/production database.
- **Empty/loading:** Missing runners, domains, credentials, media rights or reports
  are visible release blockers, not skipped successes. No deployment or approved
  release is inferred from a build, diagram or this document.
- **Network/recovery:** Exercise safe retry, unavailable database/storage/backup
  destinations and rollback with isolated fixtures; prove recovery rather than only
  producing files. All external infrastructure, invitations and releases need approval.

## Language and appearance review matrix

Contract review covers all four combinations below; **runtime status is pending**
until implemented and evidenced per target. The same behavior is required on Android,
Desktop and Web, not just one screenshot. Engineering prose stays English; reviewed
production resources/glossary belong to SW-005B/SW-026A, not this document.

| Client | en/light | en/dark | fa/light | fa/dark |
| --- | --- | --- | --- | --- |
| Android | Pending runtime evidence | Pending runtime evidence | Pending runtime evidence | Pending runtime evidence |
| Desktop | Pending runtime evidence | Pending runtime evidence | Pending runtime evidence | Pending runtime evidence |
| Web | Pending runtime evidence | Pending runtime evidence | Pending runtime evidence | Pending runtime evidence |

| Contract case | English review | Persian review | Both resolved themes |
| --- | --- | --- | --- |
| Phone verification/invitation denial | LTR phone/code, actionable resource-based errors | RTL labels, phone/code/token isolated LTR, leading zeros retained | Readable field/error/focus states; no color-only denial |
| Empty assigned programs/report | Honest no-data state, authorized next action | Equivalent no-data meaning; long shaped text fits | Empty, pending and failed states remain distinguishable |
| Set save timeout | Unconfirmed, input retained; no false saved label | Same meaning and retry behavior; mixed-script labels isolate values | Visible pending/error/retry/disabled controls |
| Numeric entry and timer | Latin 12 is canonical 12; precise time order | Persian ۱۲ and Arabic-Indic ١٢ are canonical 12; time is not reversed | Precision, contrast and supplementary ring remain readable |
| Preference switch during dirty form/workout | Route/input/session/operation count preserved | Same invariants while direction changes; user-authored text unchanged | Light-to-dark and dark-to-light preserve independent language choice |

Additionally test System on first launch, system changes, stored overrides, restart,
corrupt/denied storage and unavailable fonts. Unsupported system language resolves
to English, not a third language. Test narrow/wide resize, long mixed-script content,
screen readers, keyboard-only input, scaling, reduced motion and no-blur fallback.
Neither language nor theme may change canonical quantities or authorization results.

## R1 release gate and unresolved decisions

Before SW-083 can approve R1:

1. Execute R1-01 through R1-16, including the denied/invalid, empty/loading and
   network/recovery paths. SW-082 runs the complete invitation -> publish/assign ->
   athlete execution/correction/completion -> coach-report loop against real isolated
   backend/database/media boundaries on every supported client.
2. Attach target-specific tests, behavioral/visual/accessibility review and staging
   smoke for en/fa x light/dark, plus System resolution/persistence. Prove real player
   and lifecycle behavior and packaged/installed smoke where applicable; one host
   is not all Desktop OSes or browsers. Record exact commands and remaining limits.
3. Require real **100% first-party line and branch coverage**, including handwritten
   UI/rendering, domain, routes, repositories, controllers and adapters. Prove source
   mapping/instrumentation in SW-015; narrow documented generated/third-party exclusions
   only. Missing targets or metrics block release unless the project owner explicitly
   revises the policy. Sample tests, screenshots and documentation checks cannot
   establish product coverage.
4. Verify authorization, private media, safe logs, migrations, backup/restore,
   readiness, safe failed deployment/rollback and truthful bilingual public content.
   Missing approved staging infrastructure is a blocker, not a local-build substitute.
5. Obtain explicit approval for actual staging/public actions. Record real evidence,
   known blockers and scope changes; never pre-complete later cards or invent dates.

Do not invent unresolved numeric bounds/units, no-set/incomplete-session rules,
role enrollment, invitation compatibility, repeat-start/publication/assignment
semantics, report date boundaries, timer clock/lifecycle policy or supported
OS/browser matrix. Their owning cards must make those rules explicit and test
boundaries before implementation acceptance. Provider, budget, media-license,
secure-store and runner decisions require evidence and approval as applicable.
This is not permission to weaken the release gate or silently expand R1.

## Validate this document

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_product_v1.py' -v
python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
git diff --check
```

The documentation tests check feature/owner traceability, catalogue failure-path
structure, the explicit target/language/theme matrix and local links/text hygiene.
Review the actual prose against SW-002 and the master/design contracts as well:
structural checks cannot prove semantic completeness, reviewed translation quality,
implemented behavior, runtime accessibility or executable coverage. Application
build inputs and production code are unchanged by this documentation task.
