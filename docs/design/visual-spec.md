# Reference-led visual specification

SW-005A records the two actual user-provided boards, not a reconstructed screenshot
or implemented design system. Both originals were opened and compared with the
inventory below. Their fingerprints and copying restrictions are in
[the reference index](references/index.json). Originals are untouched. Redistribution
rights for the boards/embedded imagery are not established, so no JPEG copies are
committed; permission is needed before adding reusable reference binaries. Their
structure may guide this authorized design work, not license production imagery.

The [project brief](../project-brief.md) and live SW-005A contract are authoritative.
Keep the provided PNG mark/light/dark assets and lime accent byte-for-byte; reference
wordmarks do not replace them. No new logo, messaging, presence,
ratings, interactive 3D engine or payment/trial scope is authorized by an image.
The user's SW-005C amendment now selects a mobile-number-first auth card and separate
SMS-code step; see the [authentication contract](../authentication.md). No email or
password form remains. The provider, countries and real delivery/cost need approval.

## Board-to-screen comparison

| Source | Visible anatomy | Preserve/refine; do not ship literally |
| --- | --- | --- |
| Web 01 Landing | Dark frame, teal illumination, header/hero, two CTAs, layered device preview, three feature tiles | Emerald primary action and readable hero; replace "Start Free" with truthful auth action; demo CTA only for approved working demo |
| Web 02 Login & sign up | Centered translucent account card over teal/charcoal, phone input, illustration | Keep focused card and user-approved mobile-number-only first step; verify code on a separate step; license illustration or omit |
| Web 03 Trainer dashboard | Start-side rail, greeting, two exercise cards, client list, avatars/online dots | Responsive coach workspace/roster; no copied names/online presence; licensed posters, not assumed 3D implementation |
| Web 04 User dashboard | Rail, delivered-workout card, stars/percentage, checklist, large ring with 00:45 and controls | Prioritize real assigned version, actual set state and precise timer; remove fake ratings/progress/messages; correct "Pouse" typo |
| Mobile 01 Splash & login | Mark, account card, phone input, Continue, decorative illustration | Keep actual supplied PNG and mobile-number-first sign-in/sign-up; separate code, resend and recovery states; no claim that SMS is already implemented |
| Mobile 02 User home | Greeting, assigned-workout card, ring, checklist, compact bottom bar | Keep reachable workout/timer; collapse secondary content, no invented percentages/stars |
| Mobile 03 Exercise details | Poster/figure hero, exercise instruction/card, secondary example card, timer strip | Licensed media/instructions and contextual timer; do not commit to a new anatomy renderer |
| Mobile 04 Workouts library | Search, category chips, two-column thumbnail grid, bottom navigation | Responsive grid with readable long titles, reviewed bilingual categories, honest empty/error/paging |
| Mobile 05 Trainer dashboard | Repeated client panels and exercise grid | Consolidate duplicated roster panels, improve hierarchy; no live-presence or fictional athletes |
| Mobile 06 Workout builder | Name field, add controls, compact exercise/set/repetition rows, Save & Assign | Separate save/publish/delivery truth; explicit units/revisions, keyboard-accessible reordering and error recovery |
| Mobile 07 Progress & analytics | Area chart, weekly metrics, bars, bottom bar | R2-only future pattern; real axes/units and no fabricated numbers; not an R1 navigation promise |

Mockup typos (including "Strenghts", duplicated/garbled labels and timer control)
must be replaced by reviewed English/Persian resources, not faithfully reproduced.
Device/status chrome is illustrative, not an iOS release or fixed safe-area value.

## Semantic token candidates

[tokens.json](tokens.json) contains proposed semantic values, not exact pixel samples
from the JPEGs. The original charcoal #202A35, surface #34424C, deep teal #0B5E52
and emerald #00C887 remain the direction. Dark is flagship; light uses pale neutrals
and darker emerald actions with the same identity. The supplied mark's lime accent
is separate and must not be recolored to match UI tokens.

Text-bearing cards/fields use opaque semantic surfaces. Decorative gradients are
bounded charcoal-to-deep-teal; bright glow does not sit behind text. Blur is optional,
not required for hierarchy. Transparent variants must recheck contrast on the actual
composited background; solid-token ratios are not proof for arbitrary glass/glow.

Normal text/CTA labels target at least 4.5:1; controls/focus boundaries at least 3:1.
The token tests calculate WCAG relative-luminance ratios, including rejection of
white text on #00C887. Dark CTA uses dark text; light CTA uses a darker emerald fill
with white text. Disabled/error/selected states retain labels/icons, never green
alone. Charts/timer/video/dialog/menu surfaces must follow semantic tokens later.

Candidate spacing: 4/8/12/16/24/32/48/64 logical units. Card radii 12/16/24; use
restrained borders/shadows rather than glow everywhere. Minimum primary interaction
target 48 logical units; allow larger text, multiline hints/errors and safe insets.
Typography uses a clear heading/body/label hierarchy; timer is precise and stable,
not the sole screen-reader time signal. Bundle a licensed Persian-capable font and
Latin fallback in the production font task; no external font/CDN dependency is implied.

## Responsive anatomy

- Candidate compact range: below 600 logical units. Single primary column, role
  bottom navigation, optional/dismissible media and reachable Record/timer controls.
- Intermediate 600–1023: collapse auxiliary panels first, keep field widths/type
  comfortable. Do not convert a tablet into a squeezed desktop screenshot.
- Wide 1024+: logical-start rail and deliberate grids; builder/library/report may
  use adjacent panes. Content reading width remains bounded; resize preserves route,
  form values and request/session/timer identity. Breakpoints are candidates until
  tested with actual text scaling and platform insets.
- Auth stays a bounded centered card. Workout execution puts exercise/current set,
  Record and exact timer ahead of decoration. A ring complements numeric time.
  Keyboard/safe-area overlap must not hide controls; blur/reduced-motion fallback
  retains all information. Rebuild real components later, never use a flat board as UI.

## Four-way layout review worksheet

The [static review sheet](review-sheet.html) exercises English/Persian x light/dark
with separate phone/code auth cards and timer/prescription, using no external assets/scripts.
It is an original token/layout worksheet with synthetic examples, not working auth,
a running timer, native UI or a production screenshot baseline. Browser host font
fallback is visible; it does not prove a licensed bundled font or all-target shaping.
The timer ring scales with its text and available width instead of clipping larger
digits inside a fixed-size circle. Input placeholders use opaque secondary text
tokens rather than browser-default low-opacity colors.

| Combination | Layout/content invariants to inspect |
| --- | --- |
| en/light | LTR labels/focus, dark-green action/white label, logical start alignment, precise LTR time |
| en/dark | LTR structure, dark foreground on bright emerald, readable opaque field/card/focus |
| fa/light | Real shaped RTL text, wrapping labels, isolated phone/code and numeric time, unchanged canonical 12.5 kg/12 reps |
| fa/dark | Same RTL/value invariants; no mirrored media/mark/timer or loss of contrast on charcoal/teal |

Long translations wrap; email/URL/ID/time are direction-isolated. Exercise order
and chart chronology are canonical, not reversed in RTL. Language and appearance
are independent persisted choices; changing them must preserve work and not duplicate
IO. System changes only affect appearance in System mode. These are UI implementation
requirements, not functions delivered by a static worksheet.

## Provenance, review and acceptance boundary

References contain illustrative people, names, stats and anatomy artwork. Their
copyright/likeness/media rights are not production permissions. Record original
filenames (including the mobile ellipsis), SHA-256, dimensions and optional future
licensed-copy path; never invent author/license. Use appropriately licensed posters,
icons/fonts and user-approved actual mark. No large videos or real credentials in Git.

Inspect the worksheet at narrow/wide widths, long text and keyboard focus; record
actual observations externally with task artifacts. Do not accept/regenerate a
production baseline from this worksheet or from the original JPEGs. Production
en/fa x light/dark on Android/Desktop/Web, System persistence, accessibility, real
font failure, contrast over effects and runtime performance remain later gates.
Screenshot review supplements, not replaces, behavioral tests or real first-party
line AND branch coverage. No production baseline is accepted by this document.

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_visual_spec.py' -v
git diff --check
```
