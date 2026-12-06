# Core screen and interaction wireflows

SW-005 specifies interaction structure, not implemented screens or approved visual
baselines. Use the [project brief](../project-brief.md) and
[design/localization authority](README.md). SW-005A fixes the visual contract;
SW-005B owns the final reviewed resource glossary. These wireflows follow the live
contracts without claiming either future implementation is complete. The
[machine-readable inventory](wireflows.json) versions route IDs and review cases,
not production routes/API endpoints. Preserve the existing sample and PNG assets.

## Main flows

Each arrow below represents a user action or confirmed server result, not a promise
that a request always succeeds. Errors remain on the originating screen with the
recovery rules below. UI route guards never replace backend authorization.

```mermaid
flowchart TD
    landing[Landing] --> auth[Mobile number only: sign in or create account]
    auth --> code[Separate SMS-code verification step]
    code --> verified[Verified phone: existing account or atomic new account]
    verified --> gate{Verified server roles and pending invitation}
    gate --> coach[Coach dashboard]
    gate --> athlete[Athlete dashboard]
    gate --> join[Review and accept invitation]
    join --> athlete
    gate --> safe[Role-less or denied: safe explanation and sign out]
    coach --> roster[Roster and invitations]
    coach --> builder[Owned program draft]
    builder --> library[Exercise library]
    library --> detail[Exercise details and video]
    detail --> library
    library --> builder
    builder --> publish[Validate and publish immutable version]
    publish --> assign[Assign exact version to linked athlete]
    roster --> assign
    assign --> coach
    athlete --> day[Delivered program and day preview]
    day --> session[Start or retrieve online Session]
    session --> log[Record or correct actual set]
    log --> timer[Rest timer pane]
    timer --> session
    session --> confirm[Confirm completion]
    confirm --> summary[Server-confirmed summary]
    summary --> athlete
    coach --> reports[Linked-athlete report]
```

Settings are reachable from public/authenticated shells and return to their origin
without replacing navigation history. Logout clears private history and cached
account-specific views. A pending invitation uses safe secret handling through
login; raw tokens must not be copied into general URLs, logs or screenshots.

## Screen anatomy and state meaning

The JSON inventory defines inputs, exits, empty and failure behavior per screen.
Every screen uses these distinct states:

- **Loading:** label the pending action, retain safe known content and prevent
  duplicate submits. Skeletons are not zero counts, saved sets or false progress.
- **Empty:** explain an actual absence with an authorized next action, not mock data.
- **Error:** distinguish validation, unauthenticated, forbidden, conflict, timeout
  and unavailable media; map stable codes to reviewed resources. Retry only when safe.
- **Ready:** show actual authorized data. Dirty input and active Session/timer state
  survive network errors, window resize and language/theme switches.

| Screen/pane | Hierarchy and primary action | Special state/exit contract |
| --- | --- | --- |
| Landing | Existing mark, concise truthful hero, sign-in/register; approved demo only | Font/media failure preserves usable CTA; no trial/payment/count promises |
| Authentication | One mobile-number field and send action; separate code/verify/resend/change-number step | Unified sign-in/sign-up per SW-005C; no email/password; preserve phone/pending invitation, string code leading zeros and server cooldown; no false delivery/session claim |
| Role gate/join | Explain role/recipient; review invitation before explicit accept | Expired/replayed/revoked/foreign link is not successful membership; role-less account gets safe exit |
| Coach dashboard | Own program/athlete/report entry points; meaningful next action | Empty roster/programs differs from load failure; no fake online/usage tiles |
| Roster/assignment | Linked athlete identity, invitation controls, exact delivered version | Clipboard/paging errors recover; publish/assign timeout reconciles before resubmission |
| Builder | Program/day structure, ordered exercises, set/repetition/rest fields, save/publish | Dirty back offers save/discard/cancel; 409 retains input and shows conflict, never silently overwrites |
| Library | Search/filter, responsive licensed thumbnails, clear selection versus browse | Debounce/stale-result protection; selection returns to original occurrence in builder |
| Exercise details | Reviewed instruction, licensed poster/video and readable controls | Close/back disposes player; expired URL gets bounded authorized refresh, not endless retry |
| Athlete dashboard/day | Received version, prescribed day/set information, clear Start/Resume | No program/revoked access cannot start; double tap or timeout cannot create another Session |
| Session execution | Current exercise/set, prescribed versus performed values, one Record action | Pending is not saved; same clientSetId for retries, revision-aware correction/undo; late response cannot change another session |
| Rest timer pane | Precise time text, supplementary emerald ring, pause/resume/skip | Deadline-based; inactive/paused/elapsed distinct; pane closes without losing the Session; no every-frame announcements |
| Completion/summary | Confirm or cancel, then authoritative metrics and return | Pending/timeout remains unconfirmed; only confirmed completion opens final summary; no invented zeros/rewards |
| Coach report | Athlete/date filter, completed/incomplete status and prescribed-versus-performed | No-set/no-results differs from outage; foreign/inactive athlete denied; no advanced R1 chart |
| Settings | Exactly English/Persian and Light/Dark/System, independent selections | Persistence failure is explicit; return to unchanged form/workout route; no credential settings storage |
| Progress (R2 only) | Future trend/filter drill-down using real recorded results | Hidden from R1 navigation; future no-data/error/return path designed, no fabricated R1 chart or score |

Publication and completion are stateful confirmation steps within builder/session,
not extra top-level tabs. A modal traps focus while open and returns focus to its
trigger on cancel/close. Escape/back cannot silently discard input or complete work.

## Compact, intermediate and wide shells

- Compact: bottom navigation for the current role, not squeezed desktop columns.
  Coach destinations: dashboard, programs (builder entry), roster and reports;
  athlete destinations: dashboard/workouts and library. Settings is always reachable
  through the shell menu. No R1 progress, messages, presence or payment tab.
- Wide Desktop/Web: logical-start side navigation with the same destinations and
  route identity; dashboard/cards and builder/library/report panels use deliberate
  multi-column composition. Tablet/intermediate widths collapse secondary panes
  before clipping critical controls. Width changes never restart a request/session.
- Session uses a focused execution layout; navigation away requires a safe explicit
  decision while the active Session remains retrievable. Keep Record and timer
  reachable above safe-area/keyboard insets; compact video is optional/dismissible.
- Keep charcoal/graphite foundations, emerald actions, deep teal illumination,
  rounded layered cards and restrained translucency. Dark is reference-led; light
  keeps the same identity. Solid/no-blur fallback preserves hierarchy and contrast.
  Use semantic foregrounds on bright green, text/icons for status, not color alone.

## English/Persian, keyboard and recovery review

These are contract-level walkthroughs, **not runtime/screenshot acceptance**. Repeat
on Android/Desktop/Web, en/LTR and fa/RTL, resolved light/dark, compact/wide. Test
System resolution/persistence and intermediate layouts separately when implemented.

| Review case | Expected outcome in all combinations |
| --- | --- |
| WF-01 Full coach-to-athlete loop | Auth -> invitation/link -> owned draft/library -> publish/assign -> received day -> log/correct/timer -> confirmed summary -> authorized coach report; exact version remains pinned |
| WF-02 Keyboard-only and back | Logical focus sequence reaches every field/action/nav; no drag-only reorder; modal Escape/cancel restores focus; dirty editor cannot disappear without choice |
| WF-03 Long Persian/English and scaling | Real shaping, wrapping labels/errors, logical start/end; no clipped critical instructions/actions or horizontal overflow; email/IDs isolated |
| WF-04 Resize and preference switches | Preserve route/form/canonical quantity/session/clientSetId/request identity/timer deadline; RTL does not reverse workout order or precise time/media/logo |
| WF-05 Failed mutation or timeout | Input remains; unconfirmed result is explicit; reconcile before retry; same operation identity prevents duplicate draft/link/assignment/session/set/completion |
| WF-06 Unauthorized/expired/revoked route | Safe resource-based error/sign-in/role gate; no private data leak or user enumeration; changing locale/theme cannot bypass server checks |
| WF-07 Empty, font/media failure and reduced motion | Honest no-data next action, licensed fallback/poster only; controls remain legible in solid light/dark surfaces; no constant animation/announcement |
| WF-08 Completion and network race | Cancel keeps active workout; log/complete conflict stays explicit; late response cannot create final summary or update a different session |

Persian text is not merely right-aligned English. Mirror meaningful navigation
direction, not video, PNG mark, email/token/URL, precise timer, stored exercise order
or chart chronology. Accept supported digits in numeric fields only; preserve
partially entered text/caret on locale change rather than silently changing values.
Settings never sign out or duplicate requests. Status/error/accessibility labels in
both languages are mandatory before production UI acceptance; glossary/copy review
is not replaced by these English engineering screen names.

## Validation and later implementation gates

The graph checker verifies explicit inputs/exits, no dangling routes, reachability,
review-matrix completeness, mutation guards and the R2-only progress boundary.
It cannot prove keyboard operation, Persian shaping, performance or visual contrast
on actual screens. Tokens/source-board comparison belong to SW-005A; production UI,
fonts/controllers/components and actual screenshots/behavior tests belong to their
later cards. All handwritten UI/adapters remain in real line AND branch coverage;
these documentation checks do not establish an executable coverage percentage.

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_wireflows.py' -v
git diff --check
```
