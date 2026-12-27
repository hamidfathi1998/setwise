# Development workflow

Work on one task at a time, in dependency order. Check the implementation and
test results before treating a planned feature as available.

## 1. Confirm the scope

1. Read the [project brief](project-brief.md), [baseline record](baseline.md) and
   [design/localization reference index](design/README.md). For first-release work,
   trace the selected outcome to the [R1 acceptance contract](product-v1.md).
2. Check the selected card in the local Daymark workspace. `SW-001` defines the
   product plan and `SW-005A` covers design and localization.
3. Check the actual predecessor and current status. Preserve stable IDs and execute
   suffix cards between their parent and the next numbered card.
   Consult the [feasibility checkpoint](feasibility-checkpoint.md) and
   [SW-016 forecast](planning/sw016-reestimate.md) for unresolved release gates,
   evidence limits and revised effort before splitting the selected card.
4. Record approved changes to scope and estimates. External actions require
   separate approval.
5. Follow the [task branch workflow](../CONTRIBUTING.md#a-pull-request-from-start-to-finish).
   Start each task from updated `origin/main`. Related suffix cards may share
   a branch. Wait for the PR to pass CI and merge before branching for the next task.

Daymark tracks planned dates and card status. Git and the test reports show
what has been implemented and verified. If the board is unavailable, use the
versioned brief, report missing criteria and leave the card open.

## 2. Inspect before editing

```sh
git status --short --branch
git log -5 --oneline
git diff
git diff --cached
```

Preserve existing changes. Review the relevant code, contracts and tests against
the expected outcome, acceptance criteria and failure paths. Record missing
runners, credentials, decisions or infrastructure as blockers. Mark only the
selected card as in progress. Keep planned dates separate from actual work logs.

## 3. Implement one coherent outcome

- Keep related code, meaningful tests and necessary documentation together.
- Preserve stable IDs, UTC/canonical values, immutable program snapshots and
  server-side role/ownership rules.
- Production UI has complete English/Persian resources, proper RTL/LTR and both
  resolved themes; preference changes preserve active state and queued operations.
- Keep the reference palette and PNG artwork. Improve usability and hierarchy
  without copying fake data or implying unapproved features.
- Split oversized cards into independently testable changes before implementation.

## 4. Validate the actual result

Use README commands and the card's unit/contract/integration/UI/E2E/failure checks.
Do not launch concurrent Gradle mutations against one checkout. Configure the
Android SDK and `CHROME_BIN` outside Git.

- Follow [card acceptance and release](testing-strategy.md#card-acceptance-and-release).
  Match the diff and affected paths to source-level reports. Record unrelated
  misses and unsupported metrics with their release follow-ups.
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

Use small Conventional Commits with the configured Git identity and actual
timestamps. Keep tests with the behavior they verify. Preserve authorship and
commit history at merge. Obtain approval before pushing.

## 6. Record the result

Inspect the resulting commit and working tree. Record the commit hash, validation
results and limitations. Close the selected card only when it meets its acceptance
criteria. For a blocked card, document what remains open. Confirm the approved
scope and dependencies before starting the next task.

The [project brief](project-brief.md#capacity-and-honest-scheduling) describes
weekly capacity and the time reserved for review, integration and defects.
