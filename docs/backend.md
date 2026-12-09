# Modular Ktor/JVM skeleton (SW-017)

The backend is a standalone JVM application using the existing Ktor **3.6.2**,
Kotlin **2.4.21** and Java **21** toolchain. It is one process with explicit Gradle
boundaries, without a UI dependency or microservices.

| Gradle project | Responsibility | Dependencies and boundary |
| --- | --- | --- |
| `:backend` | Composition, Ktor module, configuration resource and executable distribution | Depends on domain, contract and Ktor; maps future transport values to domain explicitly |
| `:backend:domain` | Future canonical business values and rules | Kotlin/JVM only; no transport, persistence, contract, UI, locale or theme dependency |
| `:backend:contract` | Future wire values and API contracts | Kotlin/JVM only; independent of domain implementation and UI; no DTOs introduced yet |

The two libraries deliberately contain no invented business classes. Existing
clients do not depend on them. Locale, direction, translated copy and theme belong
to client presentation; future business values remain canonical under the
[domain contract](domain-model.md). A shared multiplatform wire API is a later
contract decision, not a new dependency on the current UI module.

## Run independently

The application plugin uses Ktor's official `io.ktor.server.cio.EngineMain` entry
point. The [production configuration](../backend/src/main/resources/application.conf)
loads `ir.hfathi.setwise.backend.ApplicationKt.module`. It installs an empty routing
tree: every request, including `/health`, returns Ktor's default **404**.

```sh
SETWISE_BACKEND_HOST=127.0.0.1 SETWISE_BACKEND_PORT=8080 ./gradlew :backend:run
```

Both variables are mandatory; there is no implicit host/port fallback in the
configuration resource. Use a valid bind address and TCP port; `0` requests an
ephemeral port for tests. Missing variables fail configuration resolution before
the server starts. No database, storage, SMS or authentication credentials are
required by this skeleton. Keep future secrets and real environment files outside
Git; the command above contains only non-secret loopback development settings.

For a distribution that runs without Gradle or any client process:

```sh
./gradlew :backend:installDist
SETWISE_BACKEND_HOST=127.0.0.1 SETWISE_BACKEND_PORT=8080 \
  backend/build/install/backend/bin/backend
```

The distribution needs a Java 21 runtime (`JAVA_HOME` may select it). Ctrl+C/SIGTERM
uses Ktor's shutdown hook; the configured grace period is 1 second and shutdown
timeout is 5 seconds. Ktor's optional `-config=/absolute/path/server.conf` argument
can replace the resource with a complete external configuration. Use environment
variables for secrets rather than command-line values. Environment profiles and
health/readiness behavior remain SW-018 work.

## Behavior checks

```sh
./gradlew :backend:test :backend:jacocoTestReport :backend:installDist \
  --no-build-cache --no-configuration-cache --max-workers=2 --console=plain --stacktrace
```

The tests resolve the actual configuration resource against synthetic external
values, use `EngineMain.createServer` to start the real CIO listener on an ephemeral
loopback port, assert lifecycle events and default 404 responses, then prove shutdown
released the socket by rebinding it. Separate child JVMs invoke the real main class
with each required variable missing and must exit unsuccessfully, identify the
missing key and keep an unrelated synthetic environment value out of output.

JaCoCo **0.8.14**, already pinned in the catalog, reports every handwritten backend
production class without source exclusions. XML and HTML are under
`backend/build/reports/jacoco/test/`; JUnit reports are under
`backend/build/test-results/test/`. The domain and contract libraries contain no
executable sources and therefore have no coverage percentage. Ktor's third-party
entry point is outside the first-party denominator. Backend-wide gate controls and
future source/integration inventories remain SW-024; client coverage blockers remain
in the [feasibility checkpoint](feasibility-checkpoint.md).

CI runs these backend tasks, requires nonempty successful JUnit reports and retains
test/coverage artifacts alongside the existing client jobs. See the
[CI guide](ci.md) and [testing policy](testing-strategy.md). A build or local listener
is not deployment, installed-client smoke or release readiness.

## Local verification: 2026-12-09

Validated on macOS arm64 with Azul Java **21.0.11**, Gradle **9.9.3** and Chrome
**158.0.8127.108**, starting from SW-016 merge `0799802`. Reports describe this
task's source inputs; they are not reruns of the historical feasibility evidence.

- The backend command above passed **4 tests**, zero failures/errors/skips, and
  built the standalone distribution; **10 tasks executed** with output caching
  disabled. The final lifecycle test also asserts that the configured routing
  module loaded, rather than treating an arbitrary listening server as sufficient.
- JaCoCo reports **2/2 executable lines**, zero missed lines, across the only
  production source, `backend/src/main/kotlin/ir/hfathi/setwise/backend/Application.kt`.
  There are no conditional decisions: source review and `javap -c -p` show no
  conditional jumps. JaCoCo consequently emits no `BRANCH` counter; this is a
  branch-free module, not a claimed percentage or a missing browser metric.
- The installed distribution started from a directory outside the checkout with
  Java 21 and the two non-secret environment variables, without Gradle or a UI.
  A bounded HTTP probe observed **404**; SIGTERM exited **143**, then the probe
  successfully rebound the released port. The JVM lifecycle suite separately
  observes Ktor's started/stopped events.
- A fresh **229-file source export**, without Git metadata, local SDK/environment
  files, caches or build output, passed the final **4-test** backend suite and
  distribution build with **10 tasks executed**. Only the host SDK/toolchains and
  normal dependency caches were configured externally. The command was
  `ANDROID_HOME=/path/to/android-sdk ./gradlew :backend:test :backend:jacocoTestReport :backend:installDist --continue --no-build-cache --max-workers=2 --console=plain --stacktrace`.
  All exported inputs stayed unchanged during the build; final code/build/test/config
  inputs still matched the export when reviewed. This verification prose was
  finalized afterward.
- `python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v` passed
  **101 tests**. New guide links/text hygiene, `git diff --check`, ignore rules and
  a review for common credential signatures also passed. Actionlint **1.7.12**
  passed with `-shellcheck=''`; ShellCheck is unavailable locally, while hosted
  actionlint retains its normal configuration.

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

Non-fatal Gradle deprecation and Webpack size warnings remain. The backend currently
has only the SLF4J API, so its standalone launch warns that no logging provider is
installed and uses NOP logging; structured/redacted logging belongs to SW-023.
This host has no connected Android device and only Apple command-line tools, so
Android device and iOS Simulator executions require the hosted CI runners. No
client UI, packaged playback, deployment or staging smoke is claimed here.

## Scope boundary

No health/readiness endpoint, environment profiles, PostgreSQL, migration,
authentication, API DTOs, error/pagination policy, structured logging, container or
staging configuration is implemented here. These stay with SW-018 and later cards.
No existing dependency version is upgraded.
