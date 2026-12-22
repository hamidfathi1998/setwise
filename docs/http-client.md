# Multiplatform HTTP feasibility (SW-014)

This bounded spike exercises Ktor through real Android, Desktop/JVM and browser
engines. The probe boundary, typed results, resource table and assertions are in
test source sets. It does not add a production API client, backend, sign-in screen,
session store or authenticated workout feature. SW-026 adds a separate
[shared API factory](api-client.md). See the
[HTTP decision](adr/004-http-client.md), [authentication contract](authentication.md)
and [security contract](security-model.md).

## Shared contract and engines

Ktor **3.6.2** is pinned in the existing version catalog with test-only client core,
MockEngine, CIO, Android and JS dependencies. Existing Kotlin/Compose/platform
versions are preserved. Common tests use `kotlinx-serialization-json` **1.10.0** for
actual JSON parsing and the existing-version coroutines test library. No serialization
compiler plugin or new production module is needed for this small explicit fixture.
Both reviewed Yarn lockfiles add Ktor's pinned `ws` 8.20.1 test transitive dependency;
existing resolutions are preserved.

`HttpProbe` accepts configured HTTPS URLs and returns `Ready(marker)` or
`Failed(stableKey)`. It rejects HTTP, user information, fragments and whitespace
before the engine. The environment base must end in `/` and contain no query.
The typed response requires exactly one string `args.sw014 = ["ok"]` in the public
fixture JSON; invalid JSON/shape/content yields `InvalidResponse`. Unknown fields
are ignored. This fixture payload is not a production DTO.

401, 403 and 429 map to separate safe keys; other statuses, including redirect and
unexpected no-content, map to a general HTTP failure. Clients disable redirects.
Request timeout has its own key. Caller cancellation propagates as cancellation,
never as a success or ordinary error. Other transport failures map to `Network`.
Browsers deliberately hide details such as CORS versus DNS/TLS, so the client does
not claim a precise cause from an opaque Fetch exception.

The result does not retain response error prose, exception messages, URLs, cookies
or sensitive payloads. A complete reviewed English/Persian **test** resource table
maps every failure key; raw backend English cannot become Persian error copy.
Production UI will need its normal reviewed resources and presentation tests when
that client is implemented. This spike does not alter or certify current UI.

The real engine choices are explicit:

| Target | Probe engine | Trust/credential boundary |
| --- | --- | --- |
| Desktop/JVM | CIO | Default JVM TLS trust; no permissive trust manager or token store |
| Android | Android framework/HttpURLConnection engine | Device TLS trust; INTERNET permission only in the dedicated test manifest |
| Kotlin JS | Js/real browser Fetch | CORS mode, no referrer, public `omit` and explicitly scoped fixture `include` clients |
| Kotlin Wasm | Js/real browser Fetch | Same behavior with the actual Wasm engine/configuration API |

The MockEngine contract suite also runs on available host/browser/device runners.
It uses actual Ktor pipelines to test status/schema/network/timeout error mapping,
rejected URL configuration, complete language resources and cancellation of pending
engine work. Mock results are not real-network/CORS evidence.

## Real browser credentials and CORS

The public fixture client omits cookies. A separate, explicitly configured fixture
client opts into credentials. It sets only a synthetic
`Secure; HttpOnly; SameSite=None` session cookie through the HTTPS
fixture response. The real browser must hide `Set-Cookie` from application headers,
send the synthetic cookie with `include` and omit it with `omit`. Cleanup expires
only that fixture cookie. There are no real accounts, tokens or private records.

The cookie also carries `Partitioned`, so it is scoped to the test's top-level
site without disabling third-party cookie restrictions. This tests that browser
mechanism rather than selecting a production session-cookie policy. The echo
service returns the cookie object nested under `cookies`; the assertion reads the
actual response shape and requires the exact synthetic value.

The fixture uses no real credential and the browser's normal cookie policy remains
enabled. It is not a production cookie-policy decision. The application never
reads an HttpOnly credential, manually adds a Cookie header, puts refresh material
in LocalStorage, or installs a browser cookie-jar plugin. A cross-origin HTTPS URL
that omits CORS permission must fail in the actual browser; native success alone
cannot establish this browser denial.

The echo service reflects origins for testing. It **does not prove** server-side
origin allowlists, CSRF enforcement, secure real-session rotation or backend
authorization. Production authenticated requests must use the approved API origin,
Secure/HttpOnly/SameSite policy and server CSRF/origin checks from the security
contract. Never use this public service for credentials or workout data.

## Reproduction

Configure public test fixture URLs externally; no credentials belong in these
variables. The base must provide the httpbingo-compatible get/status/html/redirect/
delay/cookies/response-headers routes. `example.com` currently supplies the public
negative CORS case; an endpoint change must fail the probe rather than weaken CORS.

```sh
export SETWISE_HTTP_PROBE_BASE="https://httpbingo.org/"
export SETWISE_HTTP_PROBE_CORS_DENIED="https://example.com/"
export ANDROID_HOME="/path/to/android/sdk"
export ANDROID_SERIAL="selected-emulator-serial"
export CHROME_BIN="/path/to/installed/google-chrome"

./gradlew :shared:testAndroidHostTest :shared:jvmTest \
  :shared:jsTest :shared:wasmJsTest :shared:connectedAndroidDeviceTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain
```

JVM tests read the public base from their environment. Gradle passes it to the
dedicated Android test runner. The small Karma fragment passes only public fixture
configuration to JS/Wasm tests. Missing/invalid configuration fails explicitly;
tests do not silently skip the real-network requirement. CI uses configurable
repository variables with the same public defaults. Network/service availability
is a test dependency, not evidence of an application defect or a passing result.
Mocha permits 70 seconds per browser case; Kotlin bounds the longest case to 60
seconds and Ktor bounds each request to 10 seconds (200 ms in the deadline case).
The runner's original two-second default was too short for six real HTTPS requests.

The selected Android emulator must have a correct clock for ordinary TLS
certificate validation. This run found its date stuck in June while the current
fixture certificate began in November; the emulator clock was synchronized to
the real host time. No trust store, certificate check or application TLS policy
was changed. `android-clock-before.json` and `android-clock-sync.json` record the
observation and the targeted emulator-only adjustment outside Git.

## Evidence and limits

Exact commands, source hashes, raw JUnit and unsuccessful attempts are retained
outside Git under `SetWise-task-artifacts/SW-014/20261207T202830Z/` and
`SetWise-task-artifacts/SW-014/resume-20261207T215210Z/`. The card report
records actual executed results only.

On 2026-12-07 UTC (2026-12-08 in Asia/Tehran), all final suites passed with no
failures, errors or skips: 22 Android-host, 33 JVM, 32 connected Android, 26 JS and
26 Wasm cases. Each includes eight shared HTTP contract/resource/cancellation cases.
JVM and Android each add two real-engine cases; JS and Wasm each add four. Counts
also include existing video/storage/example tests; they are not distinct product
scenarios or a coverage percentage. Android used the explicitly selected Genymotion
15/API 35 arm64 emulator; the browser runner was Chrome 158.0.8127.108 on macOS arm64.

Retained failures include the initial lockfile/Wasm-interop build failures, the
Android request with a stale emulator clock and two-second Mocha deadline failures.
The independent cookie diagnostic observed successful storage/sending but exposed
an incorrect assertion about the service's nested response shape. Failed aggregate
results remain failed even when their other target suites passed. No browser
security policy, trust exception or permissive TLS configuration was used.

No production handwritten source is excluded and no product line/branch coverage
percentage is claimed. Other operating systems/browsers, iOS engines, real backend
credentials/origin/CSRF, offline retry/idempotency, response limits and production
resource ownership need their own implementation and release evidence. Public
GETs and a synthetic fixture cookie do not authorize deployment or publication.

## Primary references

- [Ktor engines](https://ktor.io/docs/client-engines.html)
- [Ktor request timeout and engine limits](https://ktor.io/docs/client-timeout.html)
- [Ktor MockEngine testing](https://ktor.io/docs/client-testing.html)
- [Pinned Ktor core module metadata](https://repo.maven.apache.org/maven2/io/ktor/ktor-client-core/3.6.2/ktor-client-core-3.6.2.module)
- [Pinned Ktor JS/Wasm module metadata](https://repo.maven.apache.org/maven2/io/ktor/ktor-client-js/3.6.2/ktor-client-js-3.6.2.module)
- [Ktor Apache-2.0 license](https://github.com/ktorio/ktor/blob/3.6.2/LICENSE)
