# Pull-request checks and reporting

The checked-in [CI workflow](../.github/workflows/ci.yml) defines PR validation;
it is not evidence that a hosted run has succeeded or a deployment exists.

## Trigger and checks

CI is configured for every PR targeting `main`, pushes to `main`, merge-queue
requests and manual runs. There are no documentation-only path filters that could
leave the required gate waiting forever. New commits cancel superseded runs.

| Job | Actual scope |
| --- | --- |
| Workflow and reporting checks | Change whitespace, tracked ignored files, report-reader and documentation tests, [OpenAPI compatibility](openapi/README.md#verification) and pinned actionlint validation. |
| PostgreSQL migrations | ShellCheck plus a real isolated Docker Compose database: migrations/retries/rollback, permissions, private networking, persistence and failure recovery; no backend database connection. |
| Backend JVM | Real CIO startup, shutdown and configuration tests, full line and branch coverage across all backend JVM modules, standalone distribution and `:backend:integrationTest` with isolated Testcontainers PostgreSQL. |
| Android host and Desktop JVM | `:shared:testAndroidHostTest`, `:shared:jvmTest`, `:desktopApp:test` including a displayed Swing accessibility check, separate shared JVM and Desktop application coverage reports, debug APK and current-OS desktop JAR builds on Ubuntu. |
| JavaScript and Wasm browsers | Shared and Web tests in ChromeHeadless, production JS/Wasm builds, bilingual resource and accessibility checks against both bundles, and the isolated native IndexedDB probe. |
| Android device tests | `:androidDeviceCoverageReport` runs `:shared:connectedAndroidDeviceTest` and `:androidApp:connectedDebugAndroidTest` on the hardware-accelerated API 35 x86_64 emulator. Separate storage write/read instrumentation processes follow; compile SDK remains 37.1. |
| iOS simulator tests | `:shared:iosSimulatorArm64Test` on the standard ARM64 `macos-26` runner with full Xcode. |
| **Required checks** | Fails unless every preceding job succeeds; failures, cancellations and skipped jobs do not become green. |

The workflow uses the checked-in Gradle wrapper, validates its JAR and installs
the declared Java/Android toolchains. Gradle dependency caches are used, but task
output caching is disabled for these test/build invocations. Read-only PR caches
cannot overwrite the main-branch cache.

The [build setup](../.github/actions/setup-build/action.yml) installs Azul Java 21
before Gradle starts. On GitHub Actions, [Gradle settings](../settings.gradle.kts)
use that JDK without downloading the Foojay resolver plugin. Local builds still
use the resolver. For both plugin and application dependencies, Gradle can check
[Central's second HTTPS hostname](https://central.sonatype.org/faq/ssl/) when
`repo.maven.apache.org` reports a missing module. The Plugin Portal redirects
many Central requests back to the first host. Both Central hosts can still fail.

Tests and report upload are separate steps. Gradle keeps its real failure exit
status; there is no `continue-on-error`. `--continue` lets independent Gradle
tasks finish so that one failed test doesn't hide every other report.

## Reports without issue spam

Each test job reads its expected JUnit XML groups. Missing groups, zero cases,
invalid reports, reported failures/errors and skipped tests fail the reporting
step. The reader writes a job-summary table and failure annotations containing
test names, not captured test payloads. Its own success/failure paths have unit tests.
Desktop adapter and Android native-adapter reports are required by their respective
jobs, alongside the shared reports. The host job uses `xvfb-run -a` and Skiko's
software renderer. `-Psetwise.desktopDisplay=true` adds the
[Desktop accessibility test](../desktopApp/src/displayTest/kotlin/ir/hfathi/setwise/video/DesktopAccessibilityTest.kt)
to the ordinary Desktop suite. Its JUnit file is required separately so a missing
display test cannot pass on the other host results alone. This exercises a real
Compose window with Swing components, without JavaFX startup or media playback.
With `-Psetwise.clientContractCoverage=true`, the host job runs both
`:shared:clientContractsJvmReport` and `:desktopApp:jacocoTestReport`. It requires
nonempty XML files and retains both in `android-host-and-jvm-reports`. The shared
report includes the [HTTP client](api-client.md). The [Desktop report](ui-resources.md#desktop-packaged-resources-and-application-coverage)
includes the application entry point and native adapter even when unexecuted.
Report presence does not establish full client line or branch coverage.

The device job sets `-Psetwise.androidDeviceCoverage=true`. The [combined Android
report](ui-resources.md#android-device-coverage) uses both connected test tasks'
execution files against the original Kotlin classes, so calls from the Activity
also count toward shared UI coverage. Missing or empty data from either suite fails
the build. CI requires `build/reports/android-device/report.xml` and retains it in
`android-device-reports` with the test results. This measures device execution;
the separate storage processes and Android host tests are not added to the counters.
Android's real MediaPlayer tests require the licensed public HTTPS sample to be
reachable; a network/decoder failure fails the job and is not silently skipped.

After successful builds the host and device jobs run the [UI resource check](../.github/scripts/ui_resource_coverage.py)
against their own unfiltered reports. To check a local build, run the matching
command after the [JVM host](ui-resources.md#repeatable-desktop-host-checks-on-2026-12-27)
or [Android device](ui-resources.md#android-device-coverage) command:

```sh
python3 -B .github/scripts/ui_resource_coverage.py jvm
python3 -B .github/scripts/ui_resource_coverage.py android
```

Each check inventories the shared `resources` package, including `AppLanguage`
and the target's font decoder, plus `VideoLabApp`, `VideoPlayerLabels` and `VideoPlayerScreen`.
It requires the expected sessions, unique source mappings and zero missed lines or
branch outcomes in the source and class counters. Per-line hits must reconcile
with the source totals. Class branch totals must match exactly; different classes
can contribute to the same Kotlin line. Only the
reviewed, hash-pinned `UiTypography.kt` mapping may lack a branch counter. A source
newer than its XML fails the check; run it in the same checkout as the build.
The check relies on CI's fresh checkout and successful test steps for provenance.
Full reports retain the remaining entry point and adapter misses. This check
does not certify the complete client or measure Kotlin JS/Wasm.

The [browser storage probe](browser-storage.md) installs its exact test-only NPM
lockfile with lifecycle scripts disabled and uses the runner's installed Chrome with
the sandbox enabled. Its external profile is not uploaded; JSON and JUnit results
are retained and the existing report reader requires the probe's executed cases.
Its native browser assertions are separate from Kotlin JS/Wasm source coverage.

The [Web resource suite](ui-resources.md#web-landmark-and-production-bundle-regression)
uses the same locked Playwright installation. It serves only the built distributions
on loopback. It exercises the [application language store](ui-resources.md#language-preferences)
across reloads, JS/Wasm switches, storage failures and retries. In the offline
cases, after the initial local load, it disconnects the browser context and
checks language changes with the preferred and fallback fonts without new requests.
The Web job requires its JUnit group even when another probe fails and
retains the XML and PNG captures in `web-browser-reports`. The images support manual
review; CI does not accept them as screenshot baselines.

The [native storage probe](native-storage.md) uses test-only JDBC on the JVM and
framework SQLite in Android's dedicated shared test package. The JVM test suite
forks two actual processes; the Android job separately runs the write/read process
driver while its emulator is alive. Its two extra JUnit cases are required and
retained. These normal restart checks do not certify power-loss/crash recovery.

The [Ktor probe](http-client.md) adds test-only common failure/cancellation contracts
and real Android/JVM/JS/Wasm HTTPS cases to those existing suites. Public fixture
URLs come from `SETWISE_HTTP_PROBE_BASE` and `SETWISE_HTTP_PROBE_CORS_DENIED`; CI
repository variables may override the public echo/negative-CORS defaults. Missing
configuration or failed real requests fail explicitly. The browser cases retain
CORS/TLS/cookie protections and use only a synthetic fixture cookie; they do not
certify production authentication or CSRF. No hosted execution is implied by this
workflow definition.

The [backend JVM check](backend.md#behavior-checks) runs
`:backend:jacocoTestCoverageVerification`. It requires successful JUnit results
under `backend/build/test-results/test`, fresh execution data from both test and
child JVMs, a complete source and class inventory, and zero missed lines and
branches. Missing or inconsistent evidence fails the job.

The `backend-jvm-coverage` artifact retains JaCoCo XML and `coverage.json` for
14 days, including runs that miss a line or branch. Only reconciled runs produce
the JSON inventory. The coverage archive omits rendered source HTML, execution
data and captured test output. The job summary shows exact integer counts.

The [PostgreSQL stack](postgres.md) has its own required job on Ubuntu. It uses
Docker/Compose already available on that runner, generates private ephemeral
credentials, and tests a random disposable project without a published database
port. Setup, test and cleanup failures remain failures; the shared reader requires
the safe JUnit report. Only case names/status are uploaded, never raw database or
migration logs. This is infrastructure smoke, separate from SW-020's backend
integration fixtures and from executable product coverage.

SW-020's [backend integration fixtures](backend-integration-tests.md) run in the
existing **Backend JVM** job after its unit/build command, with fresh disposable
Testcontainers PostgreSQL instances and no personal/production database URL. The
integration task forces actual execution, runs under Persian JVM locale/Tehran
timezone, and exercises independent/parallel data, transactional failure/recovery,
cleanup and deterministic time/IDs. JUnit/HTML groups remain separate; both unit
and integration reports are required and uploaded. Missing Docker fails explicitly.

JUnit XML and HTML reports are uploaded with `always()` and retained for **14 days**
when present, including after test failures. If several groups show `Missing JUnit
reports`, open the first failed step above the summary. A dependency resolution
or compilation failure can stop Gradle before any test tasks run. In the backend
job this also skips the subsequent PostgreSQL test command. All expected report
groups must pass on the next run.

For a failed PR, open **Checks -> failing job -> Details**. Read the named test or
build failure, then download that run's report artifact from Actions if needed.
Fix the change and push to the same PR. GitHub's check status and normal Actions
notifications report the failure; no custom issue or repeated bot comment is needed.

Open a separate issue for a reproducible product bug or persistent flaky/infrastructure
failure, not for every transient red run. The workflow has no issue-write permission.

## Make `main` reject failed checks

This setup step requires a repository administrator and is **not applied by the
workflow or by editing this document**:

1. Push the workflow and let GitHub register its checks on a real PR. Inspect that
   first run, particularly the emulator, simulator and declared SDK availability.
2. Open **Settings -> Rules -> Rulesets** and create an active branch ruleset
   targeting `main` (or use classic branch protection where available).
3. Enable **Require a pull request before merging**.
4. Enable **Require status checks to pass** and choose the emitted **`Required checks`**
   check from this CI workflow. Do not confuse this with only enabling Actions.
5. Require the branch to be up to date. Keep force pushes/deletion disallowed and
   avoid routine bypass access. The aggregate gate then includes every required job.
6. For a solo maintainer, require passing automation without requiring an impossible
   self-approval. Add independent approvals when another reviewer is available.
7. Verify enforcement with a deliberately failing check on a temporary PR before
   treating `main` as protected. Do not merge that failure into `main`.

Ruleset/branch-protection availability depends on repository visibility and plan.
If the setting is unavailable, document that limitation; a green or red check alone
does not enforce the merge policy.

## Security and operational boundaries

- Use `pull_request`, **not** `pull_request_target`, for contributed build code.
- The token has only `contents: read`; checkout does not persist credentials.
  No issue writes, check-writing bot token, deployment secrets or production access.
- External actions are pinned to reviewed full commit SHAs. The Gradle setup uses
  its basic cache provider; no build scans or external dependency submissions are published.
- Use standard hosted runners, never a trusted personal/self-hosted runner for
  untrusted PRs. Fork workflows may require the maintainer's approval to start.
- Standard runners can consume billable minutes for private repositories. Review
  the account's budget before running them; this change does not dispatch a run.
- Native installers, all Desktop OS variants, signed iOS apps, full product UI/E2E suites,
  production database adapters and complete product coverage gates are separate work. Add them
  to this gate as their implementation and runners become available; do not claim
  unimplemented UI or database tests already run.

## CI is not CD

PR validation does not deploy. Once staging/production infrastructure is actually
approved and implemented, delivery can build a specific verified commit, run staging
smoke checks, require explicit production approval, then monitor/roll back the release.
Those deployment steps, credentials and environments do not exist in this workflow.

The scoped client and browser checks do not establish 100% first-party line/branch
coverage or release readiness.
The [testing strategy](testing-strategy.md) defines that separate measurement proof,
the exact first-party denominator and fail-closed release gates; this workflow does
not yet implement them.

## Local verification of this setup: 2026-12-06

- **20 report-reader unit tests passed**, including success, missing/empty reports,
  failures/errors/skips, malformed XML, inconsistent counts and safe output escaping.
- The aggregate gate was exercised with success, failure, cancellation, skipped
  and timeout results. Only the all-success case exited successfully.
- Workflow syntax passed **actionlint 1.7.12**. Local ShellCheck was unavailable;
  this local lint run disabled that optional integration. The hosted validation
  step uses actionlint's normal checks.
- All **8 existing Android-host/JVM/JS/Wasm tests passed** with no failures/errors/
  skips, after forcing real task execution without Gradle build-output caching.
  The report reader also accepted their actual JUnit XML results.
- Android debug APK, desktop JAR, both Web distributions and the Android
  instrumentation-test APK built successfully: **221 tasks executed**.

Application validation command:

```sh
./gradlew :shared:testAndroidHostTest :shared:jvmTest \
  :shared:jsTest :shared:wasmJsTest :shared:assembleAndroidDeviceTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --rerun-tasks --max-workers=2 --console=plain
```

This machine has only Apple command-line tools, not full Xcode/`simctl`, and has
no Android Emulator installed. Therefore the actual iOS simulator and Android
device-test executions were **not verified locally**. No hosted workflow was
dispatched, branch rules changed, commit created or push performed for this setup.
The first hosted run is still required before claiming end-to-end CI success.
