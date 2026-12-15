# Modular Ktor/JVM backend

The backend is a standalone JVM application using the existing Ktor **3.6.2**,
Kotlin **2.4.21** and Java **21** toolchain. It is one process with explicit Gradle
boundaries, without a UI dependency or microservices.

| Gradle project | Responsibility | Dependencies and boundary |
| --- | --- | --- |
| `:backend` | Composition, Ktor module, environment configuration, health routes, v1 HTTP handling and executable distribution | Depends on domain, contract and Ktor. Maps future transport values to domain explicitly |
| `:backend:domain` | Future canonical business values and rules | Kotlin/JVM only; no transport, persistence, contract, UI, locale or theme dependency |
| `:backend:contract` | [API errors and pagination](api-v1.md) and [workout DTOs](openapi/README.md) | Pure Kotlin/JVM, independent of domain implementation, UI and Ktor |

Existing clients do not depend on either library. The client controls locale,
direction, translation selection and theme. Business values stay canonical under the
[domain contract](domain-model.md). A shared multiplatform wire API is a later
contract decision, not a new dependency on the current UI module.

## Run independently

The application plugin uses the standalone `ir.hfathi.setwise.backend.BackendEntrypoint` entry
point. Configuration is externalized through environment variables; no configuration
resource containing a secret or credential is committed.

```sh
SETWISE_BACKEND_HOST=127.0.0.1 SETWISE_BACKEND_PORT=8080 ./gradlew :backend:run
```

`SETWISE_BACKEND_HOST` and `SETWISE_BACKEND_PORT` are mandatory; there is no implicit
host/port fallback. `SETWISE_BACKEND_READINESS_TIMEOUT_MS` is optional and defaults
to 1000 ms, bounded to 1–5000 ms. Use a valid bind address and TCP port; `0` requests
an ephemeral port for tests. Invalid or missing values fail before the listener
starts, and validation errors identify only the variable name and expected shape.
No database, storage, SMS or authentication credentials are required by this
skeleton. Keep future secrets and real environment files outside Git; the command
above contains only non-secret loopback development settings.

The machine-stable health routes are deliberately not localized:

| Route | Healthy | Failure |
| --- | --- | --- |
| `GET /health/live` | `200 {"status":"live"}` | N/A while the process is serving |
| `GET /health/ready` | `200 {"status":"ready"}` | `503 {"status":"not_ready"}` when startup has not completed, a dependency check fails/times out, or shutdown begins |

Both responses use `Cache-Control: no-store`. Dependency failures are fail-closed;
exception details and credential values never enter the response.

For a distribution that runs without Gradle or any client process:

```sh
./gradlew :backend:installDist
SETWISE_BACKEND_HOST=127.0.0.1 SETWISE_BACKEND_PORT=8080 \
  backend/build/install/backend/bin/backend
```

The distribution needs a Java 21 runtime (`JAVA_HOME` may select it). The standalone
entrypoint starts Ktor on a dedicated server thread; startup failures still exit the
process unsuccessfully. Ctrl+C/SIGTERM uses Ktor's shutdown hook to stop the listener.
Use environment variables for secrets rather than command-line values. PostgreSQL,
migrations, authentication, logging and staging configuration remain outside SW-018.

## Behavior checks

Run the coverage check and build the standalone distribution with Python 3 and
the project JDK available. This command also runs `:backend:test` and generates
the JaCoCo report. `:backend:check` additionally requires Docker for integration
tests.

```sh
./gradlew :backend:jacocoTestCoverageVerification :backend:installDist \
  --no-build-cache --no-configuration-cache --max-workers=2 --console=plain --stacktrace
```

The tests construct typed configuration from synthetic external values, start the
real CIO listener on an ephemeral loopback port, assert lifecycle events and exact
health responses, then prove shutdown released the socket by rebinding it. Separate
child JVMs invoke the real main class with missing or malformed configuration and
must exit unsuccessfully, identify the invalid key and keep an unrelated synthetic
environment value out of output. Readiness tests cover unavailable, throwing,
slow, cancelled and shutdown races. The forked successful-start probe allows 30 seconds
for a cold JVM and includes child output if startup fails.

JaCoCo **0.8.14** counts executable lines and the outcomes of compiled conditional
jumps and switches. Exception handling needs separate behavior tests. The check
requires zero missed lines and zero missed branches across `:backend`,
`:backend:contract` and `:backend:domain`. The domain module has no production
sources yet. The [report reader](../.github/scripts/backend_coverage.py) matches
each production source and compiled class to the report, verifies the test input
hashes and session times, and checks line hits against file and project totals.

JaCoCo omits the branch counter for `BackendEntrypoint.java`, `Main.kt` and
`ApiError.kt`. They contain no explicit decisions. The reader accepts a missing
counter only for their reviewed SHA-256 hashes. Review any new branch-free file
or edit before updating `BRANCH_FREE`. All three files still contribute lines.

JUnit XML is under `backend/build/test-results/test/`. JaCoCo XML and local HTML
are under `backend/build/reports/jacoco/test/`. For source hashes, classes,
per-line hits and the exclusion list, see
`backend/build/reports/backend-coverage/coverage.json`.

CI runs these backend tasks, requires nonempty successful JUnit reports and retains
test/coverage artifacts alongside the existing client jobs. See the
[CI guide](ci.md) and [testing policy](testing-strategy.md). A build or local listener
is not deployment, installed-client smoke or release readiness.

## Local verification: 2026-12-12 (SW-018)

Validated on macOS arm64 with Azul Java **21.0.11**, Gradle **9.9.3** and Chrome
**158.0.8127.108**, starting from the SW-017 merge `f8b508f`. Reports describe this
task's source inputs; they are not reruns of the historical feasibility evidence.

- The backend test and report command passed **19 tests**, zero failures/errors/skips.
  The standalone distribution command is run separately below because Gradle
  mutations are not run concurrently.
- JaCoCo reports **0 missed lines/instructions/branches** for the exercised
  first-party backend classes: 66/66 lines and 46/46 branches. Child JVM execution
  data for the standalone entrypoint is merged into the report; no source exclusion
  is used. This earlier task-local result did not yet gate the full source inventory;
  see the separate SW-024 verification below.
- The health suite verifies exact `live`/`ready` status bodies and codes across
  English/Persian and theme headers, dependency failure/recovery, exception
  redaction and shutdown. The lifecycle suite verifies startup, stopped events and
  port release. No real database is used; PostgreSQL integration belongs to SW-019.
- The installed distribution was launched outside Gradle with Java 21 and only the
  non-secret host/port environment values. An HTTP probe received `200` for both
  `/health/live` and `/health/ready`; SIGTERM stopped the process with exit `143`.
- `python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v` passed
  **101 tests**. New guide links/text hygiene, `git diff --check`, ignore rules and
  a review for common credential signatures also passed. Actionlint is unavailable
  locally; hosted CI retains the pinned actionlint validation.

The full client regression command was:

```sh
export ANDROID_HOME=/path/to/android-sdk
export CHROME_BIN=/path/to/chrome
export SETWISE_HTTP_PROBE_BASE=https://httpbingo.org/
export SETWISE_HTTP_PROBE_CORS_DENIED=https://example.com/
./gradlew :shared:testAndroidHostTest :shared:jvmTest :desktopApp:test \
  :shared:jsTest :shared:wasmJsTest :webApp:jsTest :webApp:wasmJsTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --rerun-tasks --max-workers=2 --console=plain --stacktrace
```

It passed, **217 tasks executed**, with these actual JUnit counts:

| Runner | Tests | Failures / errors / skipped |
| --- | ---: | --- |
| Shared Android host | 22 | 0 / 0 / 0 |
| Shared JVM | 33 | 0 / 0 / 0 |
| Desktop adapter JVM | 9 | 0 / 0 / 0 |
| Shared JS / ChromeHeadless | 26 | 0 / 0 / 0 |
| Shared Wasm / ChromeHeadless | 26 | 0 / 0 / 0 |
| Web app JS / ChromeHeadless | 8 | 0 / 0 / 0 |
| Web app Wasm / ChromeHeadless | 8 | 0 / 0 / 0 |
| **Client total** | **132** | **0 / 0 / 0** |

The debug APK, current-host Desktop JAR and both production Web distributions
were built. The existing report reader accepted all seven client groups and the
backend group with missing/empty/skipped report checks intact.

Non-fatal Gradle deprecation and Webpack size warnings remained in this run. At
SW-018 the standalone launch used SLF4J's no-provider fallback. SW-023 adds
[structured request logging](backend-logging.md).
This host has no connected Android device and only Apple command-line tools, so
Android device and iOS Simulator executions require the hosted CI runners. No
client UI, packaged playback, deployment or staging smoke is claimed here.

## Scope boundary

The standalone server still requires only the host and port settings. Business
routes, authentication and deployment remain later work.

SW-019 adds an independent [local PostgreSQL/Flyway stack](postgres.md) and its
required Compose smoke job. The Ktor module still has no database connection or
production schema; these health checks do not claim a live PostgreSQL dependency.
SW-020 adds test-only [PostgreSQL integration fixtures](backend-integration-tests.md)
with deterministic inputs, transaction rollback, concurrent isolation and a required
`:backend:integrationTest` task; production runtime dependencies remain unchanged.
SW-021 adds the [v1 error and page contracts](api-v1.md), Ktor content negotiation
and JSON conversion. The standalone server responds to unknown `/api/v1` paths
with a machine-readable error. The list and validation endpoints used to exercise
the contract run only in the test server. SW-022 adds the [OpenAPI document](openapi/v1.json)
and JSON adapters. The backend tests use the document as a test resource and
attach a temporary `PUT` route to exercise the set contract over HTTP.
SW-023 records [HTTP outcomes and startup failures](backend-logging.md) as JSON.
The v1 response and log entry share the server-generated request ID.

## SW-024 verification on 2026-12-15

On macOS arm64 with Java 21, all **36** backend tests passed without skips. The
report matched **11** production files and **35** class files with no exclusions.
JaCoCo counted **338/338 lines** and **166/166 branch outcomes**. The explicit
path filter lambda in `ApiV1.kt` makes both empty and nonempty segments visible
in the report. The earlier method reference compiled to a filtered synthetic class.

```sh
./gradlew :backend:jacocoTestCoverageVerification :backend:installDist \
  --continue --no-build-cache --max-workers=2 --console=plain --offline
python3 -B .github/scripts/test_summary.py --label 'Backend JVM' backend/build/test-results/test
python3 -B -m unittest discover -s .github/tests -p 'test_*.py'
```

An isolated source export used `./gradlew :backend:jacocoTestCoverageVerification
--offline --no-build-cache --rerun-tasks --max-workers=2 --console=plain` after
each cumulative change.

| Temporary control | Lines | Branches | Build |
| --- | --- | --- | --- |
| In `ServerConfiguration`, map `coverage.invalid` to loopback with a one-line `if` and leave the true outcome untested | 339/339 | 167/168 | Failed on the missed branch |
| Add a test asserting that the reserved host resolves to `127.0.0.1` | 339/339 | 168/168 | Passed |
| Add an uncalled one-line conditional function to `:backend:domain` | 339/340 | 168/170 | Failed on the new source |

All **114** Python tests passed, including controls for missing sources, stale
sessions, skipped tests and inconsistent counters. Actionlint 1.7.12 passed.
Inspection of the XML and JSON coverage artifacts found no test output, local
paths or credential signatures. Docker was unavailable locally. The hosted jobs
run the PostgreSQL integration tests and migration checks.
