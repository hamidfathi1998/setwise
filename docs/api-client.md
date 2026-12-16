# Shared API client (SW-026)

The shared [HTTP package](../shared/src/commonMain/kotlin/ir/hfathi/setwise/http)
adds a configured Ktor client for the v1 API. The existing
[HTTP feasibility probe](http-client.md) remains a separate test fixture. No screen
uses this client yet; backend business endpoints and authentication are still
planned.

## Configuration and ownership

At the application composition boundary, provide both public deployment bases to
`ApiEndpoints`, select `ApiEnvironment.Staging` or `Production` explicitly, and
construct `ApiClientConfig`. There are no deployed hosts or implicit environment
defaults in source. Both bases require HTTPS, an ASCII hostname and the exact
`/api/v1/` path. User information, query parameters, fragments, backslashes and
whitespace are rejected. Missing hosts are rejected before Ktor can substitute
the current browser origin. The two origins must differ after hostname case,
trailing-dot and default-port normalization.

`createApiClient(config)` owns its transport. Create one instance for the relevant
application scope and call `close()` when that scope ends. Do not recreate it for
a language/theme switch or for each request. The internal MockEngine factory
leaves the injected engine's ownership with the test caller.

| Target | Transport | Policy |
| --- | --- | --- |
| Android | Ktor Android / HttpURLConnection | Default platform TLS trust |
| Desktop JVM | CIO | Default JVM TLS trust; one connection attempt |
| JS and Wasm | Js / browser Fetch | CORS, omitted cookies, no referrer, rejected redirects |
| Preserved iOS scaffold | Darwin / NSURLSession | Default Apple TLS trust |

Request, connect and socket timeouts default to 10, 5 and 10 seconds respectively.
Each must be between 1 ms and 120 seconds. Browser Fetch does not expose separate
connect/socket timeouts; the whole-request deadline still applies. No permissive
TLS manager, cookie jar, automatic token refresh or HTTP logging plugin is installed.

## Requests and results

`ApiRequest` accepts GET, POST, PUT, PATCH or DELETE with a relative route such as
`exercises` or `workout-sessions/<id>/sets`. Each path segment consists of ASCII
letters, digits, `_` or `-`. Full URLs, leading slashes, traversal, percent-encoded
paths, queries and fragments are rejected before transport. Query parameters are
copied and URL encoded separately. JSON bodies are captured as immutable JSON
text; GET bodies are rejected. Arbitrary headers and streaming bodies are not
part of this boundary.

Pass a `DeserializationStrategy<T>` to `client.request(request, deserializer)`.
Success requires a JSON media type, valid UTF-8 and a body matching the supplied
serializer. Unknown JSON fields are allowed. The streaming read stops after
1 MiB plus one sentinel byte and rejects oversized responses. The statement scope
releases the response on success, decode failure and cancellation. Empty and
nullable JSON values remain successful data when the serializer permits them;
a bodyless response fails JSON decoding. This boundary currently serves JSON
endpoints only.

Failure returns the existing [ClientError](client-contracts.md), without raw
response text, exception details or rejected input. Exact v1 error codes are
accepted only with their [declared HTTP status](api-v1.md#responses). Missing,
unknown, wrong-type or status-mismatched codes produce UNKNOWN. Invalid JSON,
UTF-8, media types and oversized bodies produce INVALID_RESPONSE. Connection,
socket and request deadlines map to TIMEOUT; transport I/O maps to NETWORK.
Unexpected Exceptions map to UNKNOWN and fatal Errors propagate. The pinned Ktor
JS/Wasm engine's specific `Error("Fail to fetch", cause)` wrapper is normalized
to NETWORK without presenting its hidden DNS/TLS/CORS cause.

All resulting errors already have reviewed English and Persian entries in
`api-errors.json`. Language and theme remain presentation choices and never alter
the request, retry policy or machine error. This task does not add error screens.

## Retry and credential boundaries

Only GET automatically retries, and only on transport I/O, deadlines or HTTP
502/503/504. Configuration permits zero through two retries, so an operation
makes at most three attempts. Before retry `n`, wait `retryDelayMillis * n`, with
a default base of 250 ms and a configurable range of 1–5,000 ms. All retries stay
within the selected base. Each attempt has its own deadline. The total duration
can therefore include three deadlines plus the two bounded delays.

POST, PUT, PATCH and DELETE always make one attempt. There is no assumption of
server idempotency and no automatic retry merely because a client generated an
ID. Validation, authentication, authorization, conflict and rate-limit responses
are never automatically retried. Server `Retry-After` cannot extend this policy.
An unknown result after a mutation requires endpoint-specific reconciliation;
the client cannot infer whether the server committed it.

Caller cancellation propagates before a request, during transport and during
backoff. Cancellation cannot become a retryable failure. A failing diagnostics
observer cannot change a completed request into a retry.

An optional access token is used only as an ephemeral Bearer header. It is not
stored, refreshed or added to URLs. Authentication composition and secure native
credential stores remain separate work. Browser cookies are deliberately omitted
until the [approved cookie/CSRF/origin contract](authentication.md) is implemented;
this factory does not claim authenticated browser sessions or put refresh material
in LocalStorage.

An optional observer receives only `ApiAttempt(environment, method, attempt,
status, error)`. Route IDs, URLs, query parameters, all headers, bodies, exception
messages and cookies are absent by construction. Do not add sensitive fields or
enable wire logging when integrating repositories.

## Verification

`ApiClientTest` uses MockEngine for environment isolation, headers, serialization,
timeouts, status/error mappings, invalid configuration, response bounds, retry
budgets, cancellation and diagnostics. `BrowserApiClientTest` substitutes Fetch
inside the actual Js engine to check credential/CORS/referrer/redirect settings,
rejected promises and abort signals on both JS and Wasm. These browser fixtures
send no network traffic and do not establish real backend CORS or CSRF behavior.

```sh
./gradlew :shared:jvmTest --tests '*ApiClientTest' \
  --no-build-cache --no-configuration-cache --max-workers=2 --console=plain

SETWISE_HTTP_PROBE_BASE=https://httpbingo.org/ \
SETWISE_HTTP_PROBE_CORS_DENIED=https://example.com/ \
  ./gradlew :shared:clientContractsJvmReport -Psetwise.clientContractCoverage=true \
  --no-build-cache --no-configuration-cache --max-workers=2 --console=plain
```

Run the existing full client CI matrix, including Android device and iOS simulator
tests, before merge. The shared JVM report receives the complete compiled shared
JVM class tree and source roots without configured exclusions. JaCoCo filters
the compiler's `ApiClient$WhenMappings` and `ApiEndpoints$WhenMappings` enum
dispatch arrays; bytecode inspection confirms they contain only generated ordinal
tables and `NoSuchFieldError` guards. The handwritten `when` decisions remain
mapped to their Kotlin source. Its HTTP-package counters
are only JVM evidence. The [complete client inventory and original Kotlin JS/Wasm
measurement blockers](feasibility-checkpoint.md#coverage-decision-in-exact-counters)
remain open. Mock tests, browser Fetch fixtures and a compiled iOS library do not
establish deployment, installed-app behavior or product-wide 100% coverage.

### Local verification on 2026-12-16

A clean 290-file source export, with no Git metadata, local SDK configuration or
previous build output, passed 54 Android-host, 65 JVM, 62 JavaScript-browser and
62 Wasm-browser shared tests. All groups had zero failures, errors or skips.
The 19 new common tests ran on each target; both browser targets additionally
ran four adapter/Fetch tests. Java 21, the Android SDK and ChromeHeadless were
provided by the host, with ordinary dependency/toolchain caches available.

The HTTP package's JVM XML maps all four relevant sources and counts **167/167
lines and 149/149 branch outcomes**. Its 16 compiled classes reconcile to 14 XML
class entries plus the two generated enum tables described above. This is
package-level line/branch evidence, not a product-wide percentage.

With `CHROME_BIN` and `ANDROID_HOME` configured externally, the complete local
validation command is:

```sh
SETWISE_HTTP_PROBE_BASE=https://httpbingo.org/ \
SETWISE_HTTP_PROBE_CORS_DENIED=https://example.com/ \
  ./gradlew :shared:testAndroidHostTest :shared:clientContractsJvmReport \
  -Psetwise.clientContractCoverage=true :shared:jsTest :shared:wasmJsTest \
  :shared:compileTestKotlinIosSimulatorArm64 :desktopApp:test \
  :webApp:jsTest :webApp:wasmJsTest :androidApp:assembleDebug \
  :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  :backend:jacocoTestCoverageVerification :backend:installDist \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain
```

The combined command passed with 244 tasks executed and one up-to-date task. It
built the Android debug APK, macOS JAR, both Web distributions and backend
distribution. Including nine Desktop adapter tests, eight tests on each Web app
target and 37 backend tests, JUnit reports contain **305 passing cases**. The
backend gate retained 338/338 lines and 166/166 branches. All 114 Python checks
also passed in the source export. Only this verification prose was finalized
after that build; executable sources, resources and build inputs are identical.

Earlier failing cases exposed hostname-case aliases, invalid UTF-8 classified as
NETWORK and malformed Content-Type classified as UNKNOWN. The final regression
cases require their corrected outcomes. Failed aggregate runs are not counted as
passing checks.

No Android device is connected and no SDK emulator, full Xcode or Docker engine
is available on this host. Android device execution, iOS simulator execution and
PostgreSQL integration/migration checks therefore remain pending on the CI runners.
The iOS main and test sources compile; that result is not simulator execution.
