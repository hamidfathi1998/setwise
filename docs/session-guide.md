# Session workflow

Keep one bounded task active at a time. A session may deliver several tasks in
dependency order under the user's authorization. An old chat, mockup or successful
build is not proof that a product capability exists.

## 1. Read the current authority

1. Read the [project brief](project-brief.md), [baseline record](baseline.md) and
   [design/localization reference index](design/README.md). For first-release work,
   trace the selected outcome to the [R1 acceptance contract](product-v1.md).
2. Open the [Daymark SetWise workspace](http://127.0.0.1:4317/projects/bfa84ff6-4e6a-4f15-942a-e4f6ad2fa801)
   and read the selected card. `SW-001` is the master planning source; `SW-005A`
   contains the full visual/bilingual contract.
3. Check the actual predecessor and current status. Preserve stable IDs and execute
   suffix cards between their parent and the next numbered card.
   Consult the [feasibility checkpoint](feasibility-checkpoint.md) and
   [SW-016 forecast](planning/sw016-reestimate.md) for unresolved release gates,
   evidence limits and revised effort before splitting the selected card.
4. Prefer current explicit user instructions over stale assumptions. Record genuine
   scope/estimate changes; do not infer authorization for external actions.
5. Follow the [task branch workflow](../CONTRIBUTING.md#a-pull-request-from-start-to-finish):
   one task branch from updated `origin/main`, or one shared branch for related suffix
   cards. In an explicitly authorized sequence, merge the passing task PR before
   starting the next branch from the resulting main.

Current completion/planned dates live in Daymark and actual progress in Git.
If Daymark is unavailable, use the versioned brief, report the limitation and do
not guess acceptance criteria or mark a card complete remotely.

## 2. Inspect before editing

```sh
git status --short --branch
git log -5 --oneline
git diff
git diff --cached
```

Preserve all user changes. Inspect relevant source/contracts and nearby tests.
Confirm the user outcome, acceptance criteria and failure paths. Missing runners,
credentials, decisions or infrastructure are blockers, not permission to reduce
the gate. Move only the selected card to the existing in-progress column.
Planned start/end values are not actual work logs or commit timestamps.

## 3. Implement one coherent outcome

- Keep related code, meaningful tests and necessary documentation together.
- Preserve stable IDs, UTC/canonical values, immutable program snapshots and
  server-side role/ownership rules.
- Production UI has complete English/Persian resources, proper RTL/LTR and both
  resolved themes; preference changes preserve active state and queued operations.
- Keep the reference palette and PNG artwork. Improve usability and hierarchy
  without copying fake data or implying unapproved features.
- Split oversized cards before implementation rather than hiding unfinished work
  or consuming the entire session context.

## 4. Validate the actual result

Use README commands and the card's unit/contract/integration/UI/E2E/failure checks.
Do not launch concurrent Gradle mutations against one checkout. Configure the
Android SDK and `CHROME_BIN` outside Git.

- Require real first-party line/branch coverage; tooling proof is dedicated work,
  not established by scaffold arithmetic tests.
- For docs/config, validate content/links, ignore behavior and clean-checkout builds;
  do not invent a coverage percentage.
- For UI, test fa/en x light/dark on affected targets, System resolution/persistence,
  keyboard/accessibility, shaping and relevant lifecycle/failure behavior.
- For a clean-checkout check, use an isolated tracked-file export or local clone.
  Exclude local SDK files, environment files, generated output and signing keys.
  Reuse only explicitly configured host toolchains and normal dependency caches.
- Record exact commands, results and limitations. Browser tests run in a browser;
  packaging, installed/native smoke and staging are separate evidence.

## 5. Review and commit

```sh
git diff --check
git status --short
git ls-files -ci --exclude-standard
git diff --cached --stat
git diff --cached
```

Stage explicit files only. Verify SDK/environment files, private/signing keys, IDE
metadata and generated output are absent from the index. Inspect ignore behavior
with `git check-ignore -v --no-index <path>`. Example config needs review for usable
credentials; ignore rules alone are not a secret scan. Dependency lockfiles are
reviewed build inputs, not disposable build output.

Use small Conventional Commits with the existing Git identity and real timestamps.
The card's unchanged Notes is the proposed task message; use descriptive messages
for distinct implementation, integration and documentation changes. Keep tests with
their behavior, avoid artificial commit splitting and preserve commits at merge.
Do not reset history, forge attribution or invent test evidence. Commit locally
when authorized; do not push without approval.

## 6. Finish truthfully

Inspect the resulting commit and remaining working tree. Record its hash, evidence
and limitations. Complete only the selected card after its actual criteria hold.
Keep Notes as the commit message, not a work log. If blocked, leave the card
incomplete and explain what is needed. Do not start later cards unless the user has
explicitly authorized that sequence; each still needs its own branch, PR and checks.

Capacity is 40 hours/week: up to 32 scheduled task hours and 8 reserve for real
review, integration and defects. Re-estimate when evidence changes scope; never
invent time entries or postpone required tests merely to meet a planned finish.
