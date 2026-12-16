# Contributing to SetWise

I'm building SetWise independently, and focused contributions are welcome. Start
with a small, verifiable outcome rather than a large rewrite. For significant
changes, discuss the scope before implementation.

## A pull request, from start to finish

1. Fetch `origin` and create one branch per task from the updated `origin/main`,
   such as `review/sw009`. Related suffix tasks, such as SW-005A/B/C, may share
   their parent's branch with separate commits. Keep the original local work safe
   when bringing an existing task onto the new base.
2. Keep the branch focused. Preserve unrelated work, supplied artwork and existing
   dependency versions unless the change specifically requires otherwise.
3. Add meaningful tests alongside the behavior. For a bug, reproduce it with a
   failing regression test before applying the fix where practical.
4. Run the relevant local checks and review the full diff. Make small, coherent
   Conventional Commits for meaningful parts of the task, keeping tests with the
   behavior they verify. Do not add empty or artificial commits to increase the count.
   Keep credentials, personal data, local SDK files and build output out of Git.
5. Push the feature branch and open a PR with **`main` as the base**. Use the PR
   template to describe the outcome, actual commands/results and any unverified
   platforms. A clear Conventional Commit-style title helps explain the change.
6. Read every required check. If a test fails, use the named failure, workflow log
   and report artifact, fix the cause and push another commit to the same branch.
   Don't suppress the test or rerun a consistently failing build until it looks green.
7. Merge only after all required checks for the current PR head pass and the diff
   has been reviewed. Use a merge commit to preserve the task's focused commits.
8. For an authorized sequence of tasks, finish that merge, fetch the resulting
   `origin/main`, then create the next task branch and bring its changes onto that
   base. Do not stack the next task on an unmerged task branch. Each task receives
   its own PR and CI result.

The local Daymark board is a Trello-like planning tool on my own computer. A task
ID can provide context in a PR, but private local links are not useful to contributors.

## What a useful test looks like

- Assert observable behavior rather than reproducing the implementation in a test.
- Cover relevant success, validation, authorization and failure/recovery paths.
- Use independent fixtures and fake clocks/IDs where needed. Avoid arbitrary sleeps,
  live production services, real user data and real financial operations.
- Include retry/idempotency and state recovery checks when those behaviors change.
- For UI, check the affected English/Persian and light/dark combinations, real RTL,
  accessibility and state preservation. Screenshots supplement behavioral checks.
- Don't disable tests, weaken assertions or exclude handwritten code to make CI pass.

The release target is real **100% first-party line and branch coverage**. CI checks
the full JVM source and class inventory for the backend, contract and domain modules.
Client measurement gaps still block a product-wide coverage claim.
The [shared client contracts](docs/client-contracts.md) document stable error codes,
cancellation behavior and clock/ID injection.

The [testing strategy](docs/testing-strategy.md) defines the exact coverage scope,
per-target counters, allowed exclusions, positive/negative tooling proof and
behavioral/presentation release gates. Unsupported targets or missing metrics are
blockers, not passing coverage. Documentation checks do not establish runtime coverage.

## Run the relevant checks locally

Use the Gradle wrapper, the declared Azul Java 21 toolchain and Android SDK 37.1.
Set `CHROME_BIN` if Chrome/Chromium is not discovered automatically. Gradle may
download uncached dependencies. Do not run parallel Gradle mutations in one checkout.
The real [HTTP feasibility tests](docs/http-client.md) need public fixture
configuration. Missing configuration fails explicitly; never supply credentials or
workout data to the public echo service.

```sh
export SETWISE_HTTP_PROBE_BASE="https://httpbingo.org/"
export SETWISE_HTTP_PROBE_CORS_DENIED="https://example.com/"

./gradlew :shared:testAndroidHostTest :shared:jvmTest \
  :shared:jsTest :shared:wasmJsTest :webApp:jsTest :webApp:wasmJsTest --continue

./gradlew :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution

./gradlew :backend:jacocoTestCoverageVerification :backend:installDist

python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
git diff --check
```

With a connected Android device or running emulator:

```sh
./gradlew :shared:connectedAndroidDeviceTest
```

With full Xcode, an available iOS Simulator and an Apple Silicon Mac:

```sh
./gradlew :shared:iosSimulatorArm64Test
```

Lacking a runner is a limitation to report, not a passed test. Never label a built
APK/JAR, a compiled iOS library or a Web bundle as an installed-app smoke test.
The [backend guide](docs/backend.md) explains its required external configuration,
standalone distribution and bounded lifecycle/failure tests.
The [PostgreSQL guide](docs/postgres.md) covers Docker Compose, private credential
files and the isolated migration/permissions smoke suite required by CI.
The [backend integration guide](docs/backend-integration-tests.md) explains
`:backend:integrationTest`, which requires Docker and creates a fresh disposable
database for each fixture. `:backend:check` includes those integration tests.

## Where failures belong

For a PR-specific failure, keep investigation in the PR and its **Checks / Actions**
run. Logs identify the build step, annotations identify failed test cases, and
JUnit XML/HTML artifacts retain the detailed report for 14 days when available.
Missing, empty, invalid or skipped test reports fail the reporting check too.

Issues are not only for end users: they are appropriate for reproducible product
bugs, flaky tests and recurring infrastructure problems that need separate work.
This project deliberately does **not** create an issue for every failed CI run;
that usually produces duplicates and notification noise.

## Before this becomes an enforced gate

The workflow must first be pushed and run on GitHub. Then configure a `main` branch
rule requiring **`Required checks`**, a PR and an up-to-date branch. A YAML file
cannot configure those repository rules by itself. See the
[CI setup guide](docs/ci.md) for the exact setup and security boundaries.

For solo maintenance, do not require an approval that only the PR author could
provide: GitHub does not count self-approval. If independent reviews are required,
arrange an eligible reviewer instead of bypassing the rule.

Please update the concise [README](README.md) when a feature actually changes the
experience. Keep engineering documentation English, the developer voice singular,
the application bilingual and completion claims tied to real evidence.
