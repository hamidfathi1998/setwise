# Mobile-number sign-in and sign-up

**SW-005C is the user's explicit scope amendment:** replace email/password auth
with one **mobile number -> SMS verification code -> existing or new account**
flow. This supersedes the old restriction in SW-001/SW-005A and earlier documents.
The same flow serves Android, Desktop and Web, in en/fa and both resolved themes.
This is a specification and static worksheet amendment, not implemented backend or
client authentication. The application still has its original sample screen.

## One entry, two steps

1. **Mobile number only.** Show one mobile-number field with explicit country
   context and a Send verification code action. No email, password, password
   confirmation, name, role selector or separate registration form is required here.
   Country context can be an international calling code in the entered number;
   national-format input requires an explicit supported-country choice. Never infer
   `+98` or any country from language, device locale, IP or a mockup.
2. **Verification code.** After a server-accepted challenge request, show the code
   field on a separate step, an isolated/masked destination, verify, resend and
   change-number actions. A provider accepting a request is not proof of delivery.
   Do not say "SMS delivered" without evidence or echo the generated secret in
   challenge responses/debug UI. The user-entered code may be visible in its field.
3. **One server decision after verification.** A verified existing number signs in
   to its existing account. A newly verified number creates exactly one minimal
   account atomically, then establishes a session. No account/session is created
   merely by requesting a code. Optional profile information belongs after auth.

Verification proves phone possession, not a coach/athlete/operator role, invitation
acceptance, ownership of someone else's records or consent to a pilot/marketing.
Keep server-owned role enrollment and the safe role-less route. A verified number
must not overwrite an existing user's identity, history or profile. `userId` remains
the stable account identity; the phone number is a private verified sign-in handle.

## Phone and code parsing are separate from workout numbers

- Use a reviewed phone-number library/metadata and an explicitly approved country/
  provider allowlist. The server authoritatively validates mobile eligibility and
  canonical **E.164** identity: ASCII `+` plus digits, at most 15 digits. A regex or
  a successful SMS enqueue alone does not establish a valid supported mobile number.
- Phone fields accept Latin, Persian and Arabic-Indic digits through a dedicated
  phone parser. Recognized presentation separators may be removed by that parser;
  do not guess missing country context, truncate numbers or blindly strip every
  non-digit character. Ambiguous/unsupported input gets a localized field error.
- Equivalent accepted formats resolve to one verified number and a database unique
  constraint. Unverified input is not an account identifier or authorization proof.
- Codes are **strings**, not integers. A dedicated bounded code parser maps the
  three digit alphabets to ASCII and preserves leading zeros exactly. Trim only
  surrounding ASCII space/tab; reject embedded separators, signs, decimal notation,
  control characters, other digit alphabets and a length different from the current
  server policy. Never pass a code through a workout/decimal formatter.
- Challenge IDs, invitation/refresh tokens and opaque IDs remain exact. Display
  isolation, masking and localized digits must never change their wire values.
  Keep phone/code controls LTR within Persian RTL layout, with localized labels and
  accessible descriptions. Use `tel` and `one-time-code` autofill hints appropriately.

The [review examples](authentication-cases.json) use a reserved fictional UK mobile
range and synthetic codes only; they do not approve a country, provider, code length
or deliverability. No example is sent to a gateway.

## Challenge and session security

- Issue only bounded, expiring single-use challenges; the code is never a reusable
  password or an authorization role.
- Generate codes with a cryptographically secure generator. Bind each challenge to
  the canonical phone, authentication purpose and current auth-flow identity. Keep
  only a keyed verifier (for example reviewed HMAC with a server secret) and bounded
  expiry/attempt state, not reusable plaintext codes or password hashes. A short code
  must not be protected merely by an unkeyed hash vulnerable to offline enumeration.
- Require explicit policy values before implementation: code length/TTL, attempts,
  resend cooldown, phone/IP/global rate limits, provider spend cap and country
  allowlist. Values in mockups/tests are not production policy. Use server time and
  atomic counters; resetting UI, changing locale or opening another tab cannot
  bypass limits. Avoid indefinite account lockout and attacker-controlled denial.
- Rate-limit initial sends, resends and verification, not only refresh/login. Enforce
  a global provider budget/circuit breaker to limit SMS pumping. Trusted-proxy rules
  prevent spoofed IP counters. Never charge/send just because the UI rerenders.
- Resend creates a new challenge revision and atomically supersedes older codes
  **within that auth flow**; another device must not freely invalidate a legitimate
  challenge. Enforce phone-wide abuse budgets across flows. Change-number cancels
  the old flow; late responses for a different number/revision cannot update it.
- Consume successful verification once. Account lookup/create, uniqueness and session
  establishment must be transactionally safe. Concurrent verification/new-number
  requests cannot create duplicate accounts or multiple unintended session effects.
  Reject wrong-phone, expired, exhausted, superseded and consumed challenges.
- A verification timeout is an unknown outcome. Reconcile an established secure
  session through the approved restoration path or request a new code; never reuse
  a consumed challenge as a reusable credential or blindly create another account.
  Request deduplication must not turn replay into a new login. A delivery callback
  is not proof of code possession and can never authenticate a user.
- Keep existing rotating hashed refresh sessions, logout revocation and late-response
  protections. Browser sessions use Secure/HttpOnly/SameSite cookies plus CSRF and
  credentialed CORS checks, including challenge/verify routes. Native clients use
  approved secure stores. Do not persist OTPs in preferences, LocalStorage, crash
  state or logs; discard them when the flow ends. No insecure credential fallback.

For syntactically valid supported numbers, challenge-request status/body and bounded
timing must not reveal whether an account already exists. Wrong/expired/consumed
code responses use safe equivalent copy. Syntax errors, cooldown and delivery
unavailability may be actionable without disclosing account existence. Never return
`isRegistered`, account IDs, raw codes or private profile data before verification.

## Failure/recovery and preferences

Loading, awaiting code, wrong/expired code, too many attempts, resend cooldown,
delivery failure and unknown verification outcome are distinct UI states. Retain
the phone and pending invitation safely, prevent duplicate submissions and allow
editing the number. Do not require re-entering the phone just to resend. A resend
countdown is derived from server policy/time, not restarted by language/theme changes.

Preserve the route, phone, challenge identity/revision, cooldown deadline, pending
invitation and request identity while changing language/appearance. Do not recreate
challenges, resend SMS or verify automatically on a preference switch. Clear the
entered code when the challenge is superseded, cancelled or consumed; retain no
durable plaintext code. Resuming a process follows current server challenge policy,
not a claim that an expired challenge can be restored from local preferences.

Public copy uses **Sign in or create account / ورود یا ساخت حساب**. Critical labels
and errors are in the [bilingual glossary](design/glossary.json). The
[static worksheet](design/review-sheet.html) shows separate phone/code steps with
no network handlers, not a functional SMS service or an accepted production baseline.

## Private data and unresolved provider gates

Phone numbers, codes, challenge bindings, invitation/refresh tokens and provider
credentials stay out of general logs, analytics, public profiles and screenshots.
Use masked destinations only where appropriate; a mask is still personal data.
The approved gateway necessarily receives destination/code content for delivery;
document that processor, encrypted transport, bounded retention and failure queues.
Do not make the false promise that no external processor ever sees a phone/code.
Transactional auth SMS does not opt the person into marketing or pilot consent.

Before real delivery, approve the SMS provider, supported countries, sender/template,
credentials, pricing/spend limits and privacy/telecom requirements. A fake delivery
adapter is for isolated tests only and is never an unverified production-login
bypass. Missing provider access is a blocker, not permission to accept any code.
No real SMS, purchase, account migration or deployment is authorized by this change.

SMS-only authentication has SIM-swap, interception and recycled-number risks. Record
those limits rather than calling it phishing-resistant/MFA. Phone changes, account
recovery, recycled-number disputes and loss of SIM require an explicitly approved
policy before real users; neither changing a profile field nor an operator's guess
may silently transfer an existing account. No email/password recovery path is added.

## Planned implementation owners and validation

| Owner | Revised bounded outcome |
| --- | --- |
| SW-034 | Verified E.164 account handle, unique constraint, challenge/session identity and server-owned roles |
| SW-035 | Secure challenge/code verifier service with fake clock/random and explicit policy validation |
| SW-036 | Bounded challenge request/resend API and approved-provider adapter boundary; no premature account |
| SW-037 | Atomic verify-and-sign-in-or-create API plus rotating refresh sessions |
| SW-040 | Phone/IP/global send/verify abuse controls and SMS cost ceilings |
| SW-041–043 | Browser/native session security and shared phone/challenge/verification/restoration state |
| SW-044–045 | One shared two-step auth UI, optional post-auth profile and server-role bootstrap |

The original schedule is not silently shifted. Provider feasibility and expanded
auth tests need re-estimation/splitting before implementation, not an assertion that
each old two-hour estimate remains proven. This amendment completes no runtime card.

Review new/existing-number success; invalid input; expiry/attempt boundaries; replay,
resend/change-number races; provider failure; duplicate verification and account
creation; lost response; logout races; CSRF/CORS; redaction and equivalent en/fa
behavior. Require actual first-party line AND branch coverage for future services,
adapters, parsers and UI. Document/example tests establish no product coverage.

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_phone_auth_contract.py' -v
python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
```
