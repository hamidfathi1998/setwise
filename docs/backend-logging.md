# Structured backend logs (SW-023)

Use the [v1 response](api-v1.md#responses) `X-Request-ID` to find the corresponding
`http.response` event on standard output. Each line is a UTF-8 JSON object. The
server generates a new UUID v4 for every application call, including retries.
The ID also appears in v1 error bodies. Calls outside v1 keep their ID internal.

For example, a request to an unknown v1 route produces a record like this.

```json
{"timestamp":"2026-01-01T12:00:00Z","level":"WARN","event":"http.response","requestId":"588fd3a4-a308-443a-ae72-92a6fb52e5de","route":"unmatched","durationMs":3,"status":404,"errorCode":"NOT_FOUND"}
```

## Events and levels

| Event | Level | Meaning |
| --- | --- | --- |
| `http.response` | `INFO` below 400, `WARN` for 4xx, `ERROR` for 5xx | Ktor sent a response. `status` is the final HTTP status. `errorCode` is the v1 envelope code or JSON null for responses without that envelope. |
| `http.cancelled` | `WARN` | The call was cancelled. Cancellation still propagates. Ktor can also send a response with the same request ID. |
| `http.failure_after_commit` | `ERROR` | A failure occurred after the response headers were committed. A previously sent response keeps its status and ID. |
| `server.startup_failed` | `ERROR` | The standalone entrypoint failed and exits unsuccessfully. Configuration errors identify the setting and its expected shape. Other startup errors have only the event, level and timestamp. |

`timestamp` is UTC. HTTP events include elapsed whole milliseconds from a
monotonic clock. `route` comes from the matched Ktor route definition, so a
parameter such as `{clientSetId}` stays a placeholder. Requests rejected before
route selection use `unmatched`. Transport failures before an application call
exists can produce no event. A response event describes server processing and
does not establish receipt by the client.

## Privacy boundary

The [request logger](../backend/src/main/kotlin/ir/hfathi/setwise/backend/RequestLogging.kt)
constructs records from the [allowed operational fields](security-model.md#logs-traces-and-failure-disclosure).
It reads no request or response body. It omits headers, cookies, caller-provided
IDs, raw URLs, query parameters, language and theme hints, phone numbers, codes,
challenge bindings, signed links and workout data. No exception message, cause,
suppressed exception or stack trace is passed to the logger.

The [Logback configuration](../backend/src/main/resources/logback.xml) enables
only `setwise.events`. Ktor's default diagnostics can include the request target
and exception chain, so the root logger is off. Emit new events through the same
field allowlist. Keep route definitions static and use placeholders for user
values. Proxy logs, client crash reports and restricted audit records have their
own collection and retention boundaries.

## Verification

With the [backend toolchain](backend.md#run-independently), run the following
from the repository root.

```sh
./gradlew :backend:test :backend:jacocoTestReport :backend:installDist \
  --no-build-cache --rerun-tasks --max-workers=2 --console=plain
python3 -B .github/scripts/test_summary.py --label 'Backend JVM' backend/build/test-results/test
```

The [HTTP tests](../backend/src/test/kotlin/ir/hfathi/setwise/backend/ApiV1Test.kt)
capture both application and root log events. They compare the response headers,
error codes and status to the records for synthetic en/fa requests across Light,
Dark and System, validation failures, malformed input, denied and unknown routes,
nested exceptions, cancellation and late failures. The [process tests](../backend/src/test/kotlin/ir/hfathi/setwise/backend/BackendLifecycleTest.kt)
parse the combined output of separate JVMs on success, missing or invalid
configuration and an occupied port. They check that synthetic private values are
absent and that the expected events actually appear.

### Local verification on 2026-12-14

On macOS arm64 with Azul Java 21, all 36 backend tests passed. The JaCoCo XML
matched all 11 Kotlin and Java production files in the backend and contract
modules. It reported **338/338 lines and 164/164 branches**. A clean source export
with a Persian JVM locale produced the same counts. The final default-locale run
also checked the logging context on the request thread.

```sh
JAVA_TOOL_OPTIONS='-Duser.language=fa -Duser.country=IR -Duser.timezone=Asia/Tehran' \
  ./gradlew :backend:test :backend:jacocoTestReport :backend:installDist \
  --no-build-cache --no-configuration-cache --rerun-tasks --max-workers=2 --console=plain
```

The [installed distribution](backend.md#run-independently) ran on loopback with
the same locale and time zone. Eight workers sent 60 requests across both health
routes, unknown paths and malformed v1 paths. All 60 response records had unique
IDs. The 24 v1 records matched the response IDs and error codes. Standard error
was empty and no synthetic private value appeared in the JSON. SIGTERM stopped
the process. An occupied port and invalid configuration each produced one startup
failure record and a nonzero exit.

Additional checks used the [client test environment](backend.md#local-verification-2026-12-12-sw-018).

```sh
python3 -B -m unittest discover -s .github/tests -p 'test_*.py'
./gradlew :backend:integrationTest --tests '*TestInputsTest' --tests '*FixtureConfigurationTest' \
  --no-build-cache --rerun-tasks --max-workers=2 --console=plain
./gradlew :shared:testAndroidHostTest :shared:jvmTest :desktopApp:test \
  :shared:jsTest :shared:wasmJsTest :webApp:jsTest :webApp:wasmJsTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --rerun-tasks --max-workers=2 --console=plain
```

All 105 Python checks, four Docker-independent fixture tests and 132 client
tests passed. The Android debug APK, Desktop JAR and JS/Wasm distributions built.
Docker was unavailable, so the six [PostgreSQL tests](backend-integration-tests.md)
need a Docker runner. Staging, proxy logs, device runs and [client coverage](feasibility-checkpoint.md)
remain outside this local evidence.
