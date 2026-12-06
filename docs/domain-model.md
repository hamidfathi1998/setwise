# Workout domain and versioning contract

SW-003 defines vocabulary and invariants for the planned coach-to-athlete workflow.
These are logical records, **not implemented Kotlin models, database tables or API
DTOs**. The repository still contains the sample app. Follow the
[project brief](project-brief.md), [baseline](baseline.md) and
[design/localization contract index](design/README.md). The R1 scope is recorded in
SW-002 (`docs/product-v1.md`); offline synchronization and real payments remain
outside R1. Field names below establish meaning, not an already available API.

## Entity glossary and ownership

All IDs are opaque, stable and locale-independent. An ID is not an authorization
capability. The server derives the actor from the authenticated session and checks
role, ownership and the applicable active coach-athlete relationship for every
private operation and referenced record. Never trust submitted owner/role fields.

### User

An account identified by `userId`, with a user-authored display name and server-owned
role memberships. Coach and athlete are roles of users, not independent identities
whose records can be swapped by a client. Authentication sessions are distinct from
workout `Session` records. Locale and appearance preferences grant no role/access;
credentials never belong in workout records, preferences or logs. Role enrollment
and sensitive profile/access policy are owned by SW-004/SW-034, not inferred from UI.

SW-005C selects one private verified E.164 mobile handle per account for unified
sign-in/sign-up, with a uniqueness constraint. Requesting an SMS code creates no
account; only successful server verification can create a minimal account or sign
in to the existing one. Phone possession never grants a role. `userId` remains stable;
number change/recovery cannot silently transfer identity. No email/password identity
is required. See the [authentication contract](authentication.md).

### CoachAthleteLink

A relationship identified by `linkId`, connecting `coachId` and `athleteId`, both
referencing Users with appropriate server-owned roles. There is at most one active
link for a coach/athlete pair; self-links are invalid. This does not impose a new
one-coach-per-athlete product restriction. Acceptance of a valid single-use invitation
creates the link atomically; an invitation/token is not itself a link or a User.

Inactive/revoked links do not authorize new assignments or session starts, nor coach
reads of relationship-gated athlete reports. Current authorization is checked again
for workout mutations; historical IDs cannot bypass it. Deactivation changes access,
not historical prescriptions or logs. Retention, self-history access and any special
active-session grace policy require explicit SW-004/SW-067 decisions; absent such a
policy, relationship-gated access fails closed. Do not erase records or silently
relink old assignments when a new relationship is established.

### Exercise

A system catalog entry with stable `exerciseId`, reviewed `name` and `instructions`
for exactly `en` and `fa`, stable category identifiers and bilingual system category
labels. It references licensed media metadata, not permanent client credentials.
Only authorized content management can change the system catalog; coaches selecting
an exercise do not become its owner. Archived/unavailable catalog entries cannot be
silently substituted for another ID. New authoring must select an allowed entry;
historical snapshots retain their reference/content even if current media is denied.

The supplied seed must be complete in both languages. An exceptional missing translation
may use the reviewed English field as an explicitly identified fallback, never a
resource key or invented translation; missing required seed/UI keys fail validation.
User-authored program/day names and notes remain unchanged in either language.

### Program

A coach-owned program identity `programId` with one mutable draft, user-authored
title/notes and a `draftRevision` concurrency token. Draft changes require the
expected revision; stale changes fail rather than overwrite silently. The draft
may be incomplete while authoring. Published versions belong to this Program but
are separate immutable values; `draftRevision` is not a published version number.
Deleting/archiving a draft must not cascade into a delivered version or session.

### Day

An ordered training-day definition, identified within its draft or published
version, with a user-authored label and ordered exercise occurrences. It is not a
calendar date or a promise about a weekly schedule. Repeated selections of the same
Exercise have distinct `occurrenceId` values; `exerciseId` alone cannot identify a
slot. Each occurrence has its own ordered SetPrescriptions. Explicit order is
preserved in RTL; visual mirroring cannot reverse the workout sequence. Snapshot
child references are scoped by version, not looked up in the latest draft.

### SetPrescription

One planned set within one exercise occurrence, with `prescriptionId`, order,
`targetReps`, optional `targetWeightKg` and `restSeconds`. It is a prescription, not
evidence that the athlete performed anything. A published Day must have at least
one exercise occurrence and every occurrence at least one valid prescription.
Empty authoring drafts are allowed; publishing/starting a zero-set day is not.
The unit/validation rules below apply equally to draft saves and publication where
fields are present. Invalid multi-field edits commit no partial changes.

### ProgramVersion

The supporting immutable publication, identified by `programVersionId`, `programId`,
owning `coachId`, increasing `versionNumber` and UTC `publishedAt`. It snapshots the
user-authored title/notes, ordered days/occurrences/prescriptions, canonical units,
stable exercise/category IDs and both reviewed catalog-language fields needed to
explain the prescription. It is not a set of mutable references to draft children.
A publication contains at least one valid Day; an empty Program cannot publish.

Published child IDs may retain their logical identity across versions; references
must include the version context. Never identify a historical prescription solely
by array index or a child ID in the live draft. Publication numbers are ordered per
Program, not timestamps or UI language, and need not be gap-free. Once published,
the content cannot be edited in place, even to "fix" an assigned workout.

### Assignment

The coach's delivery of exactly one published `programVersionId` to `athleteId`,
identified by `assignmentId`, with `coachId`, `linkId`, UTC delivery time and an
explicit active/revoked state. Program and link must belong to that coach and the
link must target that athlete and be active. Drafts and foreign-coach versions
cannot be assigned. Only this athlete can start its authorized session.

A new publication never upgrades an existing Assignment. Delivering a newer version
requires a new explicit assignment; do not retarget the old ID or rewrite its
sessions. Revocation controls access, not snapshot content. Duplicate delivery and
revocation policies must be explicit in SW-067; a timeout is not proof of delivery.

### Session

One athlete's workout execution, identified by `sessionId`, `athleteId`,
`assignmentId`, `programVersionId` and the selected Day snapshot. At start, validate
assignment ownership/state and current relationship, then pin the immutable version
and Day. A database may reference truly immutable rows instead of duplicating them;
the observable result must be the same as a deep snapshot, never a live-draft join.

Workout state uses stable codes `created`, `active`, `completed`, `abandoned`, not
translated labels. Start/transition/complete are server-validated. An active session
permits authorized logging/correction; completed/abandoned sessions reject ordinary
set edits. No-set/incomplete completion and repeat-start/concurrency policies must
be specified by SW-069/SW-071/SW-074; never fill missing logs with prescribed values.
Session snapshot retention is not permission to bypass revoked access or media rights.

### SetLog

An athlete-owned performed-set record under a Session, with stable `clientSetId`,
snapshot-scoped `prescriptionId`, `performedReps`, `performedWeightKg`, UTC recording
time and a revision for correction/undo. Its athlete is the Session's athlete; its
prescription belongs to that Session's selected Day snapshot, not another day,
version, exercise occurrence or user. The coach reviews authorized results but does
not become their author or overwrite them as prescription edits.

The `(sessionId, clientSetId)` key identifies one logical set across retries.
Identical retries cannot add another row; a different payload for an existing ID
is a conflict unless it is an explicit authorized correction at the expected
revision. Undo cannot make an old retry recreate the log; preserve the operation's
identity/revision information. Repeated undo is safe, stale revisions fail, and
correction never changes the original snapshot. Transactional implementation and
race tests belong to SW-070/SW-072/SW-073; this is not an R2 offline outbox.

## Units and canonical values

R1 describes repetition-based strength sets. It does not add timed/distance sets,
imperial-unit switching, body-mass estimation or exercise substitutions.

| Value | Canonical meaning | Required boundary |
| --- | --- | --- |
| `targetReps` | Integer count for a prescribed set | At least 1; zero, negative and fractional prescriptions are invalid |
| `performedReps` | Integer count explicitly recorded by the athlete | At least 0; 0 means an explicitly logged zero-repetition attempt, never "unlogged" |
| `targetWeightKg` | Optional exact base-10 kilograms of total external load for the set | Nonnegative when present; null means no prescribed load; 0 means explicitly no added load, not athlete body mass |
| `performedWeightKg` | Exact base-10 kilograms of total external load actually recorded | Required for a log, nonnegative; 0 is valid; never infer it from target load or double a per-hand value |
| `restSeconds` | Integer seconds prescribed after a set | Nonnegative; 0 means no rest, negative/fractional values are invalid |
| `elapsedMs` | Nonnegative integer milliseconds of elapsed duration | Timer ticks/locale-formatted text are not the source of truth; wall-clock changes cannot produce negative elapsed time |
| Instants | UTC ISO-8601 timestamps, e.g. `2026-01-01T12:00:00Z` | Local timezone/calendar formatting is display only; never persist a localized date as identity/order |
| IDs, order and state | Opaque IDs, explicit integer order and stable machine codes | Not translated, digit-normalized, reversed in RTL or derived from display labels |

Decimal transport examples use ASCII strings such as `"12.5"`, never `"۱۲٫۵"`,
`"12,5 kg"`, NaN/infinity or binary floating-point approximations as authoritative
weights. Database/domain arithmetic must be exact base-10. SW-022/SW-059/SW-070 must
declare compatible precision, scale and finite upper bounds before implementing
validators/schema; reject overflow/unsupported precision instead of silently rounding.
This contract fixes units and lower bounds, not invented physiological maxima.

Convert display input to canonical numbers **only in numeric workout fields**.
Latin `12`, Persian `۱۲` and Arabic-Indic `١٢` denote the same repetition count;
Persian decimal separator `٫` in `۱۲٫۵` denotes `12.5` kg. The formatter/parser task
must define separator/ambiguous-input rules and reject invalid input. Phone/code
entry uses dedicated parsers, preserving code leading zeros. Invitation tokens,
challenge IDs, URLs and opaque IDs must never pass through workout normalization.

No SetLog means unrecorded, not zero repetitions or completed. A report compares
the immutable prescription with the actual log: target 12 versus performed 10 is a
discrepancy, not a reason to rewrite either. For known external load, per-set volume
is `performedWeightKg * performedReps` in kg-repetitions; do not substitute target
values, count undone/missing logs or invent body-weight volume. Aggregation/rounding,
session duration and incomplete-session reporting receive explicit rules in
SW-074/SW-080. Human display can round with a documented policy without changing data.

## Snapshot lifecycle and referential rules

1. Coach edits only the owned draft at its current revision. Empty drafts may exist.
2. Validate all days/occurrences/prescriptions and current catalog eligibility;
   publish a complete immutable ProgramVersion in one transaction. If publishing
   races with editing, snapshot one verified revision or reject the stale request;
   never publish a mix of revisions. Define repeat/parallel publication in SW-066.
3. Assign that version only through the matching active link. Assignment pins it.
4. Start a Session for an allowed assigned Day; it pins that version and ordered
   snapshot. Stable IDs distinguish repeated exercises and each performed set.
5. Further draft edits, publication of v2, catalog text changes or preference switches
   cannot change v1, the old Assignment, Session prescriptions or existing SetLogs.
6. Completion makes ordinary log edits invalid. New versions/new assignments affect
   future explicit starts, not historical sessions. Revocation/deletion changes
   authorization or availability; no destructive cascade through published history.

Never snapshot signed media URLs, credentials or a promise of permanent playback.
Keep stable authorized media references and reviewed descriptive content; renew
short-lived URLs through current authorization. If rights/access are lost, show
unavailability without changing the exercise's historical identity or prescription.
Translation corrections may update live catalog content, not rewrite a published
snapshot; a new version can capture the correction. Retention/deletion obligations
are decided explicitly in SW-004 and later policy work, not by incidental cascade.

## Language, theme and presentation independence

Exactly English/en/LTR and Persian/fa/RTL select reviewed resources/catalog fields.
Unsupported locales resolve to English; a Persian system locale resolves to fa.
User-authored title/name/notes are never automatically translated. Error codes and
field paths are stable; clients render reviewed messages, not raw backend prose.

Language and Light/Dark/System are independently persisted presentation preferences,
not fields of a prescription, Assignment or SetLog. Changing either preserves
routes, dirty numeric input/value, operation IDs, sessions and queued operations;
it must not issue another start/publish/save or change authorization. Only display
digits, labels, direction and semantic colors change. Isolate mixed-direction IDs,
emails and names; do not mirror logos/media/timers or reorder stored exercises.
Preserve the existing PNG mark and charcoal/emerald/teal visual direction. No UI
change, final translation glossary or new product capability is delivered here.

## Independent review examples

The [review fixtures](domain-examples.json) contain a separately written v1, v2,
post-v2 draft and old Session Day snapshot. The session intentionally still targets
12 reps/12.5 kg/60 seconds after v2 changes to 10/15/90 and the draft to 8/20/120.
Its log records 10 reps, so actual performance differs from the v1 prescription.
Fixture IDs/names are synthetic, not seed data, people, usable tokens or public API
examples. These are selected projections for review, not complete publication/DTO
records: the full snapshot also includes the bilingual content and authored text
specified above. `contractExampleVersion` versions the fixture format, not a program.

The documentation checks compare those independent values, reference ownership,
the active/inactive/revoked/foreign-user start truth table, catalog key parity,
numeric/UTC examples and en/fa x light/dark canonical payloads.
They validate examples, **not implemented database immutability, parser behavior,
authorization or product coverage**.

| Review ID | Scenario | Required observable outcome | Implementation owners |
| --- | --- | --- | --- |
| DM-01 | Empty draft or zero sets at publication/start | Draft may remain incomplete; publication/start rejects without partial snapshot/session | SW-058, SW-059, SW-066, SW-069, SW-071 |
| DM-02 | Prescribed 0, negative or fractional reps | Reject with a stable field-path error; no stored change | SW-059, SW-065 |
| DM-03 | Negative rest versus zero rest | Negative/fractional seconds rejected; zero seconds accepted with no rest | SW-059, SW-065, SW-077 |
| DM-04 | Negative load, zero load or missing log | Negative rejected; explicit zero load valid; absent log never synthesized | SW-059, SW-070, SW-072, SW-080 |
| DM-05 | Edit draft and publish v2 after starting v1 | Old assignment/session/log still references v1 with identical prescription values/order | SW-058, SW-066, SW-067, SW-070 |
| DM-06 | Inactive link, revoked assignment or foreign referenced IDs | New assignment/start and unauthorized relationship-gated access denied; no rewrite/deletion of history | SW-004, SW-039, SW-067, SW-071, SW-072, SW-080 |
| DM-07 | Duplicate set retry, stale correction, repeated undo or closed session | At most one logical set; conflicts/invalid edits change nothing; undo cannot be replay-resurrected | SW-070, SW-072, SW-073, SW-074 |
| DM-08 | Switch en/fa and Light/Dark/System during editing/execution | IDs, quantities, user text, order, auth and operation count unchanged; only presentation changes | SW-026B, SW-026C, SW-027A, SW-076 |
| DM-09 | Missing translation, updated catalog or expired private media | Required seed keys fail validation; bounded exceptional fallback; immutable historical content and current media authorization remain separate | SW-051A, SW-053, SW-056, SW-066 |
| DM-10 | Publish/edit race, draft deletion or repeated exercise selection | One verified snapshot; no history cascade; occurrence IDs and version-scoped children remain unambiguous | SW-058, SW-062, SW-066, SW-070 |

Review all cases with isolated fixtures. Future real PostgreSQL/contract/UI tests
must inspect records before/after failures and enforce transaction/foreign-key/
ownership constraints, not only screen labels. Full first-party line AND branch
coverage, including adapters/UI, remains required with genuine instrumentation;
these documentation checks establish no executable coverage percentage.

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_domain_model.py' -v
python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
git diff --check
```

Open implementation decisions above have named owners and remain release gates:
numeric maxima/precision, role/security policy, session lifecycle/grace/completion,
repeated operations, aggregation and platform behavior. This document does not
start those cards or claim their behavior exists. Runtime en/fa x light/dark,
System/persistence, packaged and staging checks require their actual future runners.
