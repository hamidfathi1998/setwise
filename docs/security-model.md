# Authorization and data-protection contract

SW-004 is a threat/access specification, not implemented security controls or a
legal compliance certification. The [project brief](project-brief.md) and
[baseline](baseline.md) describe authority and actual implementation. Apply the
SW-003 domain/version rules without rewriting historical snapshots. Future security
tests must prove these controls against real routes/database/media boundaries.

## Assets, actors and trust boundaries

Protect credentials, invitations, private identity/relationships, workout
prescriptions/results, consent records, private media, backups and operator access.
Actors are visitor, authenticated role-less account, coach, athlete and separately
authorized content operator. No public admin/coach self-enrollment is implied.
Pilot role membership is server-assigned through an explicitly approved operator
process; client claims, profile edits and invitation query parameters cannot grant
a role. Operator privilege is not permission to browse athlete workout history.

Untrusted clients/browser storage -> HTTPS API -> authorization/domain transaction
-> private PostgreSQL/private S3 are separate boundaries. The database and storage
credentials never reach clients; UI guards are not authorization. Staging and
production have separate credentials, databases and buckets. Never use real users
or production databases as security fixtures.

## Deny-by-default role/resource/action matrix

**Unlisted actor/resource/action combinations are denied.** Every allow condition
is checked server-side on each request, including all nested/foreign IDs. A valid
identifier, signed URL, cached role or old relationship is not sufficient authority.

| Rule | Actor | Resource/action | Allow only when | Planned verification |
| --- | --- | --- | --- | --- |
| AC-01 | Visitor | Public landing/read | General truthful marketing/help content; no private profiles or workout data | SW-045A, SW-045B |
| AC-02 | Visitor | Registration/login | Valid bounded request; server controls roles; non-enumerating response and rate limits | SW-034, SW-036, SW-037, SW-040 |
| AC-03 | Authenticated account | Own profile/session/read or revoke | Actor identity comes from verified session; another account/session cannot be selected | SW-038, SW-039, SW-045 |
| AC-04 | Role-less account | Private dashboard/workout actions | Denied until server grants the required role; safe role-less route only | SW-039, SW-045 |
| AC-05 | Coach | Draft/version/create, read, edit, publish | Own Program and every referenced child; revisions match; published snapshots never edited | SW-058, SW-060, SW-066 |
| AC-06 | Coach | Invitations/create, list, revoke | Own invitations; list never returns stored raw tokens; expiry and revocation enforced | SW-046, SW-047 |
| AC-07 | Athlete | Invitation/accept | Own authenticated account, compatible role, different coach identity, valid unconsumed hashed token | SW-046, SW-048, SW-050 |
| AC-08 | Coach | Roster/assignment/read or deliver | Own coach ID, own published version and active link to exact athlete; no foreign draft/version/link | SW-039, SW-047, SW-067 |
| AC-09 | Athlete | Assignment/read and Session/start | Own assignment, active assignment and active relationship; requested Day belongs to delivered version | SW-067, SW-071 |
| AC-10 | Athlete | Active SetLog/create, correct, undo, complete | Own Session and snapshot prescription; active link/assignment; allowed state/revision and stable clientSetId | SW-070, SW-072, SW-073, SW-074 |
| AC-11 | Coach | Athlete Session/report/read | Own active relationship to exact athlete; report Session belongs to that athlete; minimal necessary fields only | SW-039, SW-080 |
| AC-12 | Athlete | Own historical workout/read | Own account, even after coach link ends; no former coach access and no right to edit a closed Session | SW-004, SW-039, SW-080 |
| AC-13 | Authenticated eligible user | Exercise/media/read | Catalog eligibility and current object-level authorization; signed URL authorized and short-lived | SW-052, SW-053, SW-057 |
| AC-14 | Content operator | Catalog/upload/finalize | Separate operator grant, approved rights, validated MIME/size/key ownership; no arbitrary client object key | SW-051, SW-054 |

AC-12 distinguishes self-history ownership from relationship-gated coach access;
it does not authorize access to licensed media after rights expire. Inactive links
deny new assignments/starts and relationship-gated active-session mutations with
no implicit grace period. Preserve the athlete's entered values on failure; never
delete/retarget history. A separately approved future grace policy must explicitly
change this contract and its tests. A new link does not reactivate old revoked
assignments. Role-less accounts and content operators get no workout bypass.

Use 401 for absent/invalid authentication; use stable 403/404 policies for denied
resource access without confirming whether another account's resource exists.
Lists, counts, pagination and error timing must not reveal foreign records. Locale,
theme, translated path names and alternate ID encodings cannot change a decision.
Invitation acceptance/link creation, publication, assignment and set mutations
check authorization in the transaction to close check/use races.

## Phone authentication, session, invitation and media security

- Follow the [user-approved mobile-number/OTP contract](authentication.md): no
  email/password authentication. Use bounded expiring single-use challenges and
  keyed code verifiers; rate-limit phone/IP/global sends, resends and verification
  with an approved provider spend cap. A request/delivery callback creates no user
  session. Atomically consume verification and find/create one unique verified-phone
  account; reject replay, wrong number, expired/superseded codes and duplicate effects.
  Refresh tokens are hashed, expiring and rotating; replay/revocation/logout races
  cannot restore a logged-out session. Use fake clocks for expiry tests.
- Browser refresh/session credentials use approved Secure/HttpOnly/SameSite cookies,
  CSRF validation and explicit credentialed CORS origin allowlists. Never put refresh
  tokens in LocalStorage, URLs, locale/theme settings or analytics. Native clients
  require secure platform stores; unavailable stores fail explicitly, not plaintext.
- Invitation tokens are high-entropy, expiring, hashed at rest and single-use.
  Atomic consume/link creation rejects replay, concurrent reuse, wrong-role/self
  acceptance and rollback failures. Token-bearing links must not enter referrers,
  screenshots, logs or third-party scripts; safe handling must preserve pending
  acceptance through login without leaking the token into ordinary navigation.
- Keep buckets private. Authorize object ownership/rights before signing bounded
  short-lived GET/upload URLs. A presigned URL is a temporary bearer capability:
  ordinary S3 URLs may remain usable until expiry after a link is revoked. Do not
  promise immediate recall; use short expiry and an approved revocation/proxy design
  if immediate revocation is required. New URLs are denied after access ends.
- Validate object keys, traversal, MIME/size and finalization. Never publish uploaded
  source files or retain permanent keys/URLs in a ProgramVersion; preserve stable
  references and descriptive snapshots separately from current media authorization.

## Public versus private data

R1 has **no public coach/athlete directory**. Public coach discovery is separately
approved R3 work. A display name/avatar in a mockup does not make profile data public.

| Class | Examples | Disclosure boundary |
| --- | --- | --- |
| Public | Approved landing/help copy, provided brand assets, licensed public demo | Reviewed en/fa content; no real user examples or private screenshots |
| Account-private | Verified mobile number, session/device metadata, settings, consent/withdrawal record | Own account and minimal authorized support processing; never public profile/API list fields |
| Relationship-private | Linked roster and necessary display name, delivered program, workout results/report | Exact active coach-athlete authorization; self-history exception AC-12; no broad user search |
| Secret/operator-only | Hashes, tokens, cookies, storage keys, backup keys, unpublished ingestion metadata | Server/approved operator processes only; no client DTO, logs or public profile fields |

Future opt-in public profiles need a separate explicit allowlist and consent, not a
serializer that exposes the private User record. Coach notes, athlete identity and
workout payloads never become public merely because a program/media URL is shared.

## Logs, traces and failure disclosure

Allowlist operational fields: request ID, route **template**, stable error code,
status, coarse service timing and approved non-identifying security event category.
Do not log bodies/query strings, raw path/account/session IDs, phone numbers, OTPs, cookies,
Authorization headers, challenge bindings, invitation/refresh tokens, signed URLs or sensitive
prescription/performed-set payloads. Error traces, nested exceptions, client crash
reports, proxy access logs and uploaded reports follow the same rule. Rate-limit
inputs and audit records need a separate restricted purpose/retention policy; they
are not permission to add private bodies to general logs. No third-party tracking
or unapproved font/CDN script may collect token-bearing URLs or workout data.

## Pilot consent and retention

This document authorizes **no real pilot or data collection**. Before inviting the
planned 2 coaches/5–10 athletes, require explicit owner approval, informed voluntary
consent and a completed pilot data-policy record. No minors or sensitive medical
history are assumed in this pilot; those would require a separate scope/legal decision.

The policy record must name the operator/contact, purpose, collected fields, hosting
region, approved retention-end UTC date, backup-expiry UTC date, withdrawal/deletion
procedure and notice version. All are mandatory before collection; there is no
"forever" default or fabricated universal legal retention period. Approval requires
human/legal review appropriate to the actual jurisdiction, not this document alone.

| Data | Retention/deletion rule |
| --- | --- |
| Pilot account, links, programs and workout records | Keep only for the disclosed pilot purpose until the approved deadline; delete/anonymize then through the reviewed procedure, not indefinite retention |
| Active credentials/invitations | Enforce expiry and revoke immediately on logout/withdrawal as applicable; no reusable raw credential archive |
| Withdrawn participation | Stop new pilot processing/access, revoke coach links/active grants; retain only explicitly justified records pending the disclosed deletion process; never claim instant deletion everywhere |
| Encrypted backups | Restricted access, approved finite backup expiry; deletion ledger must be reapplied before a restored backup serves users; do not falsely promise immediate erasure of immutable backups |
| Logs/security audit | Minimal approved fields, separately bounded retention; no sensitive workout payloads even during incident investigation |

The bilingual [privacy-facing draft](privacy-copy.json) has matching meaning and
interpolation arguments. Before real use, replace placeholders from the approved
policy and review both versions. Consent is a separate, initially unchecked opt-in;
declining/withdrawing is supported, not bundled into a theme/language preference.
Record notice version, consent time and chosen language without logging the private
form. A language switch never creates consent, grants access or resets withdrawal.
No production export/deletion UI or legal approval is claimed by this task.

## Threat-to-test traceability

| Threat | Required success/failure observation | Planned tests |
| --- | --- | --- |
| TH-01 IDOR | Coach A reads linked A; Coach B/unlinked/inactive IDs cannot read roster/report or enumerate counts | SW-039, SW-047, SW-067, SW-080, SW-082 |
| TH-02 Privilege escalation | Submitted role/owner fields, cached role, operator and role-less accounts cannot gain coach/athlete rights | SW-034, SW-036, SW-039, SW-045 |
| TH-03 Invitation replay | One valid accept creates one link; replay, expiry, revocation, races and rollback cannot create/consume partial links | SW-046, SW-048, SW-050 |
| TH-04 Data disclosure | Sentinel credentials/workout fields absent from normal/error/proxy logs, DTOs, public profiles, attachments and URLs | SW-021, SW-023, SW-041, SW-053, SW-057 |
| TH-05 Session/CSRF abuse | Browser origin/CSRF and native secure-store failures denied; refresh replay/logout races cannot restore access | SW-037, SW-038, SW-040, SW-041, SW-042, SW-043 |
| TH-06 Private media | Valid authorized playback works; foreign key/traversal/expired URL/upload type or size denied; bounded revocation window documented | SW-053, SW-054, SW-057 |
| TH-07 Retention/consent | Unapproved/incomplete policy or unchecked consent blocks real pilot; withdrawal and restored-backup deletion ledger honored | SW-004, SW-033, SW-121 |
| TH-08 Presentation bypass | Same authorization/consent state in en/fa x light/dark, System switches and mixed-direction IDs; unknown routes denied | SW-026B, SW-027A, SW-028, SW-039, SW-082 |
| TH-09 OTP/SMS abuse | Wrong/expired/consumed codes, resend/number-edit races, enumeration and SMS pumping cannot grant access or exceed approved send/attempt/spend policy | SW-034, SW-035, SW-036, SW-037, SW-040, SW-044 |

Check allowed and denied operations with independent accounts and real DB
transactions. Verify before/after records, response fields, logs and media, not only
UI visibility. Full first-party line AND branch coverage remains a real future gate;
documentation validation is not security testing or an executable coverage result.

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_security_contract.py' -v
git diff --check
```
