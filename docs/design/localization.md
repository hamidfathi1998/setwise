# English and Persian localization contract

SW-005B defines terminology and presentation rules for exactly **English/en/LTR**
and **Persian/fa/RTL**. Follow the [project brief](../project-brief.md) and
[design authority](README.md). SW-005A owns the reference-led visual specification;
the charcoal/emerald/teal identity and supplied PNG artwork remain unchanged.

The [glossary](glossary.json) received an author-level bilingual terminology and
meaning review against the workout/privacy contracts. It is not a complete runtime
resource bundle, independent human translation approval, legal advice or evidence
that localization is implemented. Production resource inventory/adapters/formatters
belong to SW-026A/B/C; their actual screens and catalog need further contextual review.
Purchase terminology does not add purchases to R1, approve prices or authorize charges.
The user's SW-005C [authentication amendment](../authentication.md) selects one
mobile-number/SMS-code sign-in-or-create-account flow. The first step has no email
or password. Auth phone/code parsing is an explicit exception to workout-only numeric
normalization, with a separate parser and string-preserving code rules below.

## Locale and independent preference resolution

1. A valid explicit language override is exactly `en` or `fa`; persist that stable
   value, not its display label. It takes precedence over the system language.
2. Without an override, inspect the platform's primary system locale. The platform
   adapter converts its locale representation to a BCP-47 language tag (including
   legacy underscore separators). A well-formed tag with primary language `fa`,
   case-insensitively, resolves to `fa`; **all other languages resolve to `en`**.
   `fa-IR`, `fa-AF` and `fa_IR` therefore resolve to Persian; `ar`, `de-DE`, missing
   and malformed tags resolve to English. Do not use a substring such as `contains fa`.
3. Persisted regional tags/unknown values are invalid overrides, not a third
   language. On corrupt/unreadable storage, use system resolution for this launch,
   expose a localized settings warning and do not claim persistence succeeded or
   overwrite a possibly valid stored choice automatically. Validate tags with the
   platform adapter; the [review cases](localization-cases.json) are not a parser.
4. Resolve preferences before meaningful first content. First-launch defaults need
   no network. Follow later system language changes only without an explicit
   override; an in-app language selection is explicit and survives restart.

Language and appearance are separate device-local preferences. Appearance values
are `light`, `dark`, `system`; language never selects an appearance. Observe OS/theme
changes only in System mode. Retain non-secret presentation choices on logout;
clear private account state separately. A failed preference write is visible and
retryable, never described as saved. No credential belongs in preference storage.

Changing language/appearance preserves the route, back stack, dirty form/raw numeric
input, canonical values, user-authored text, workout/session/timer deadline, stable
request/clientSetId identities and queued work. R1 does not gain a durable outbox.
Do not sign out, restart playback/workouts or repeat network mutations. Reformat a
dirty numeric field only on an explicit successful parse/commit, not on locale change.

## Resource and plural contract

- Production UI, navigation, hints, validation, loading/empty/error/retry, timer/video
  controls, accessibility, help/privacy/purchase copy and system catalog content
  require reviewed resources in both languages. Never render a resource ID or raw
  server prose. The later resource task must derive a required-key manifest from
  actual first-party usages, including platform adapters; a small glossary is not it.
- Required-key absence, blank values, placeholder/type mismatches and missing plural
  categories **fail validation in either language**. No silent whole-UI English
  fallback. A packaged-resource defect shows a safe supported-language failure
  surface; it does not display keys or fabricate text. Keep previous valid resources
  when a future remote catalog update is rejected.
- Use named, typed arguments and complete phrases rather than sentence fragments.
  Interpolate as escaped text, not markup. Format/isolate quantities before insertion;
  placeholder names and auth/domain machine codes remain canonical. Never put a
  code/token or raw backend response into a translated message.
- Use pinned CLDR cardinal rules, not `count == 1` globally. English `one` applies
  when integer part is 1 with no visible fractional digits; otherwise `other`.
  Persian `one` applies when integer part is 0 or numeric value is 1; otherwise
  `other`. Thus integer counts 0/1/2 select en `other/one/other` and fa
  `one/one/other`. The glossary's count messages accept nonnegative **integer** set
  counts, not fractional repetition input. Both Persian forms may have identical
  wording, but both category keys must exist. Ordinals/new languages are not implied.

## Reviewed terminology and meaning boundaries

| Review | English / Persian | Distinction retained |
| --- | --- | --- |
| LOC-01 | Program / برنامهٔ تمرینی; Session / جلسهٔ تمرین | A coach's plan is not an executed session or authentication session |
| LOC-02 | Prescribed set / ست تعیین‌شده; Recorded set / ست ثبت‌شده | Targets do not become actual performance; unrecorded is not zero repetitions |
| LOC-03 | Publish / انتشار; Assign program / تخصیص برنامه | Immutable publication is separate from delivery to an authorized athlete |
| LOC-04 | Pending confirmation / در انتظار تأیید; Saved / ذخیره شد | A timeout is not proof of a successful save; reconcile without duplication |
| LOC-05 | Sandbox payment / پرداخت آزمایشی; Verified payment / پرداخت تأییدشده | Sandbox moves no real money; client return is not server verification |
| LOC-06 | Refund / بازپرداخت; Access entitlement / حق دسترسی | Refund is not cancellation and payment/access are not inferred from UI language |
| LOC-07 | Consent / رضایت آگاهانه; Withdraw consent / پس‌گرفتن رضایت | An opt-in is voluntary and withdrawal is not instant erasure of every backup |
| LOC-08 | Data retention / نگه‌داری داده‌ها; Delete account / حذف حساب | Bounded approved retention/deletion is not a fabricated universal legal promise |

The glossary keeps coach/athlete, prescribed/performed, assignment/publication,
unrecorded/zero, paused/elapsed and authentication/workout sessions distinct. Review
both translations in their future UI context; automated key parity cannot establish
linguistic equivalence or legal/provider approval. No price, refund deadline, retention
date, public profile or automatic-translation promise is supplied by terminology.

## Numeric input: deliberately bounded normalization

Only numeric workout fields accept Latin `0–9`, Persian `۰–۹` and Arabic-Indic
`٠–٩`. Mixed digit scripts are accepted there. Trim only surrounding ASCII space/tab;
map these three digit alphabets to ASCII. Counts require one or more digits. Weights
require digits with at most one `.` or Arabic decimal separator `٫`, followed by
one or more digits. Both decimal separators are accepted in either UI language.

- Accept `۱۲`, `١٢`, `12`, `۱۲3`, `۱۲٫۵`, `١٢.٥` and `0012.500` as the exact
  values 12, 12, 12, 123, 12.5, 12.5 and 12.5 in the applicable fields.
- Reject signs (including negative zero), grouping separators/comma/`٬`, exponent
  notation, NaN/infinity, multiple separators, embedded whitespace, bidi controls,
  full-width/other digit alphabets, units and partial `12.` on commit. While editing,
  blank/partial input stays dirty with feedback, not a silently stored zero.
- Remove redundant leading/trailing zeros only from the canonical **numeric value**;
  preserve exact base-10 magnitude, not a binary float. Prescribed reps are at least
  1; performed reps and rest seconds at least 0; loads are nonnegative. An optional
  absent prescribed load stays null, not zero. Precision, scale and finite maxima
  must be approved in the owning schema/formatter tasks; reject overflow/unsupported
  precision rather than rounding. These lexical examples do not set those limits.
- Never run numeric, Unicode, whitespace, case or digit normalization over challenge
  IDs, invitation/refresh tokens or opaque IDs. URLs and user-authored names/notes
  do not pass through workout-number parsing. Preserve their original strings under
  their own explicit validation contracts. Example `id-۰۰۱۲` is not `id-12`.

Phone/code fields use dedicated phone/code parsers, not the numeric-workout parser.
Accept the same three digit alphabets there; verify explicit country context and
E.164 identity with approved metadata on the server. Never derive a country from
Persian/English. Verification codes stay strings: `۰۰۱۲۳۴` maps to `001234`, not
`1234`. Preserve leading zeros, reject disallowed characters/length, and never store
codes in language/theme preferences. Opaque challenge/token identities are unchanged.

## Display is not storage

| Concern | Canonical representation | Display contract |
| --- | --- | --- |
| Counts/weight | Integer counts; exact base-10 kg strings such as `12.5` | en Latin digits; fa Persian digits and `٫`; localize unit labels without converting or doubling load |
| Timer/duration | Deadline/elapsed integer units, not formatted text | Stable isolated LTR `mm:ss` (hours when needed); keep `00:45` in both languages; localize accessible duration/controls |
| Instants | UTC ISO-8601, e.g. `2026-01-02T00:00:00Z` | Explicit Gregorian calendar, device time zone with zone/offset available; fa Gregorian dates use Persian digits and a Gregorian label, not an implicit Jalali conversion |
| Money (future) | Integer minor units plus explicit ISO currency code | Preserve amount/currency exactly; e.g. 1234 USD minor units = `12.34 USD` / `۱۲٫۳۴ USD`, not 1234 major units |
| Order/IDs/state | Stable IDs, explicit order, canonical enum/error codes | Translate labels only; never reverse exercise order/chart chronology or send localized state values |

Force Gregorian rather than inheriting a formatter's Persian-calendar default. A
locale change cannot change an instant, report's canonical filter/time-zone bounds
or stored date. Reporting aggregation/rounding belongs to its owning task. Currency
scale comes from approved currency metadata, not an assumed universal two decimals.
Do not silently convert IRR to toman, change currencies, or infer a price from locale.
R2 purchases remain sandbox-only; real payment/provider/legal copy needs R3 approval.

## RTL, shaping and accessibility

Use actual Persian shaping, licensed bundled Persian-capable fonts and tested offline
fallbacks in the implementation tasks; right-aligned English is not localization.
Use logical start/end and semantic navigation direction. Mirror back/forward where
appropriate, not logos, photos/video/anatomy, numeric time, IDs/email/URLs, stored
exercise sequence or chart chronology. Isolate dynamic user-authored runs with
auto direction, and machine runs with LTR isolation. Do not insert display isolation
controls into canonical data or blindly reverse strings. Phone/code controls are
isolated LTR; auth labels and safe errors are translated, not secret values.

Labels, errors and touch targets may wrap/grow. Test long translations, keyboard
order, screen-reader language/labels, text scaling, safe/keyboard insets, reduced
motion, solid/no-blur fallbacks and both resolved themes. Announce timer state changes,
not every animation frame. Font/network failures must leave controls usable.

## Errors, catalog and authored content

The glossary's `errorMap` proposes mappings for the full product. The current
[v1 contract](../api-v1.md) has a [shared bilingual resource](../../shared/src/commonMain/composeResources/files/api-errors.json)
for each implemented code, field reason and path. The backend suite checks this
resource against the wire vocabulary. Client transport failures are separate
from server denials. Unknown codes use `errors.unexpected` in the selected language,
never raw `message`, stack trace or resource ID. Map allowlisted field paths to field
labels. Bad credentials/invitations use non-enumerating copy; timeout is an unknown
outcome requiring reconciliation. No localized error may disclose foreign records.

System-owned exercise/category IDs remain stable and require complete reviewed en/fa
name/instruction/label fields in seeds and published snapshots. Missing required
catalog translations fail ingestion/seed validation, not generate fake translations.
Only an exceptional older/partial **runtime catalog** response missing its Persian
field may show the available reviewed English field with visible/accessibly marked
English fallback and `lang=en`/LTR isolation. Keep the rest of the app Persian. Missing
both fields shows localized unavailable content, not an ID. An English UI with no
English field has no third-language fallback. Record a non-sensitive missing-field
diagnostic, never an entire workout payload. Fallback does not rewrite a snapshot.

Coach-authored program/day names and notes, athlete names and other authored content
remain exactly as authored in either language; no automatic machine translation.
An author-supplied translation needs an explicit future model, not guessed catalog
ownership. Backend role/ownership checks, credentials, canonical enums, revisions,
request identities and data meaning never depend on language or appearance.

## Review and future executable gates

The glossary and fixture tests check bilingual keys, placeholders, error-map targets,
critical meaning checklists, locale/numeric/catalog examples, canonical formatting
and text/link hygiene. They do not test a production resolver/parser or prove
translation quality, secure preferences or 100% product coverage.

Execute the same future cases on Android, Desktop and Web in en/light, en/dark,
fa/light and fa/dark; test System resolution/restart/denied storage independently.
Include unknown locales/codes, missing UI/seed keys, marked runtime catalog fallback,
malformed numeric input, string-preserving code parsing and unchanged challenge/token/ID strings. Switch preferences
during a dirty form and active workout: routes, values, user text, authorization,
timer and operation count must remain unchanged. Real first-party line AND branch
coverage includes every handwritten resolver/formatter/adapter/UI branch; missing
measurement or runners are blockers, not successful documentation checks.

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_localization_contract.py' -v
git diff --check
```
