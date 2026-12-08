# SetWise repository instructions

## Start each session

1. Read `docs/project-brief.md`, `docs/session-guide.md`, `docs/baseline.md` and the
   selected Daymark SetWise card. For visual work also read `SW-005A` in full.
2. Check its actual predecessor, Git status and existing user changes. Suffix cards
   follow their parent: `SW-005`, `SW-005A`, `SW-005B`, `SW-005C`, then `SW-006`.
3. Implement only one bounded card on its own task branch from updated `origin/main`.
   Related suffix cards may share their parent's branch with separate focused commits.
   Merge a task only after its PR checks pass; base the next task on the merged main.
   Split oversized work before coding. Preserve existing files, assets, history and
   unrelated or uncommitted user work.

## Product invariants

- Release clients: Android, Desktop and Web; preserve the existing iOS scaffold.
- Exactly English/en/LTR and Persian/fa/RTL. Use reviewed resources and canonical
  machine values; do not automatically translate user-authored content.
- Light/Dark/System appearance with independently persisted language/theme choices.
  Changing preferences must preserve routes, forms, workouts and queued operations.
- Preserve the uploaded charcoal/emerald/teal direction and supplied PNG mark.
  Improve usability and polish without inventing data, capabilities or a new brand.
- Credentials and authorization are server-owned. Secrets, signing material,
  sensitive workout payloads and tokens stay out of Git and logs.
- Authentication is one mobile-number/SMS-code sign-in-or-create-account flow;
  follow `docs/authentication.md`, not superseded email/password mockups/contracts.
  Provider, supported-country and real-SMS/cost approval remain separate gates.
- Follow the existing scaffold and proposed modular architecture. No incidental
  dependency upgrades, microservices or unrelated redesigns.

## Validation and completion

- Require real 100% first-party line AND branch coverage. Do not exclude handwritten
  UI/adapters or difficult branches to manufacture green gates.
- Missing instrumentation, runners or infrastructure are explicit blockers, not
  passing evidence. Sample tests do not establish product coverage.
- Documentation/configuration needs appropriate validation, not invented executable
  coverage percentages. Record exact commands, results and limitations.
- Use the README commands and the selected card's additional success/failure tests.
  Do not run concurrent Gradle mutations in the same checkout.
- Review explicit staged files, ignore behavior and the complete diff before commit.
- Use small, coherent Conventional Commits with the configured Git identity and real
  timestamps. Notes supplies the proposed task message; related implementation,
  integration and documentation changes may use distinct descriptive messages.
  Keep meaningful tests with their behavior; do not pad history with empty commits.
  Preserve these commits when merging the task PR. Never fabricate attribution,
  test outcomes or past progress.
- Do not push, publish, invite real users, incur costs or perform financial or
  destructive operations without appropriate explicit approval.
- Complete only the selected card after its acceptance criteria hold. Do not
  advance other cards or rewrite their schedules as incidental work.
