# API errors and pagination (SW-021)

The [backend](backend.md) installs the v1 error boundary before routing so a
malformed path cannot echo a private URI in Ktor's default error text. It applies
to `/api/v1` and its descendants. Health endpoints retain their own status bodies.
The standalone application currently has no business routes. The tests attach
temporary handlers to the same boundary and make real HTTP requests over loopback.
SW-022 carries these conventions into the [OpenAPI document](openapi/v1.json)
and defines [versioning and workout payloads](openapi/README.md).

## Responses

Every v1 response carries a fresh server-generated UUID v4 in `X-Request-ID`.
The server ignores incoming request IDs, language and theme hints. Clients can
use the ID for support. Retries receive a new ID and retain their original
operation identity where applicable.

Errors return `application/json` with `Cache-Control: no-store`. A validation
failure for `?limit=101` returns HTTP 422 with this shape.

```json
{
  "error": {
    "code": "VALIDATION_FAILED",
    "requestId": "588fd3a4-a308-443a-ae72-92a6fb52e5de",
    "fields": [{"path": "query.limit", "code": "OUT_OF_RANGE"}]
  }
}
```

`fields` is always an array and is empty for errors without field feedback.
Only [declared wire codes and paths](../backend/contract/src/main/kotlin/ir/hfathi/setwise/contract/ApiError.kt)
can enter the envelope. The server omits exception text, stack traces, submitted
keys, rejected values, headers and raw URLs. The response hook also replaces
plain-text error bodies. It cannot replace a response already sent to the client.
Transport failures before an HTTP call exists can end without a response.

| HTTP | `error.code` | Meaning |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Invalid request syntax or parameter decoding |
| 400 | `MALFORMED_JSON` | JSON cannot be decoded into the expected body type |
| 400 | `INVALID_CURSOR` | Invalid, unknown, expired or out-of-scope continuation |
| 401 | `UNAUTHENTICATED` | Authentication required |
| 403 | `FORBIDDEN` | Action denied |
| 404 | `NOT_FOUND` | Missing route or unavailable resource, including concealed resources |
| 405 | `METHOD_NOT_ALLOWED` | Operation unsupported on this route |
| 409 | `REVISION_CONFLICT` | Review the current revision before resubmission |
| 413 | `PAYLOAD_TOO_LARGE` | Request exceeds an endpoint's size limit |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | Cannot accept this request format |
| 422 | `VALIDATION_FAILED` | One or more input fields need attention |
| 429 | `RATE_LIMITED` | Attempt limit reached |
| 500 | `INTERNAL_ERROR` | Unexpected exception or unrecognized failure status |
| 503 | `SERVICE_UNAVAILABLE` | Temporarily unavailable dependency or service |

Use `ApiFailure` for a specific business or field error. A bare 400 maps to
`INVALID_REQUEST`. Known HTTP statuses have stable default codes. Defining a
code here supplies vocabulary for a future endpoint. Authentication, rate limits,
storage and per-endpoint size limits need their own implementations and tests.

The [client resource](../shared/src/commonMain/composeResources/files/api-errors.json)
maps `errors[code]`, `fields[code]` and `paths[path]` directly to `en` and `fa`.
Clients select the current language locally and resolve unknown errors through
`fallback` (`INTERNAL_ERROR`, the glossary's `errors.unexpected`). Ignore unknown
field paths and use the general message for unknown reasons. Never display raw
keys or backend prose. Field paths cover `body`, `query.limit`, `query.cursor`
and the four [set request fields](openapi/README.md#recording-a-set). Extend
these allowlists and both translations together when introducing new inputs.
See the [localization contract](design/localization.md) and [R1-13](product-v1.md#r1-13--english-and-persian).

## List requests

Use `call.pageRequest` and [PageRequest](../backend/contract/src/main/kotlin/ir/hfathi/setwise/contract/Pagination.kt)
for the [roster](product-v1.md#r1-02--invitations-and-roster),
[catalog](product-v1.md#r1-03--exercise-library-and-video) and
[report](product-v1.md#r1-11--coach-reports) endpoints as they are added.

1. Omit `limit` for 20 items. A supplied limit must be one canonical ASCII
   integer from 1 through 100. Empty, signed, padded, duplicate and non-ASCII
   values fail. Values of up to three digits outside the range produce
   `OUT_OF_RANGE`. Invalid syntax produces `INVALID_VALUE`.
2. Omit `cursor` on the first page. Send one exact `nextCursor` on continuation.
   The server checks its `v1.` prefix and canonical lowercase UUID v4 syntax
   before lookup. Clients treat the entire value as opaque. Never normalize,
   translate, log or derive ordering from it.
3. Each endpoint supplies `resolve` and `remember` for the **same authorized
   caller, collection, filters and order**. Recheck access on every request.
   Resolve a live handle to its last visible sort key, or return null for a
   missing, expired or out-of-scope entry. All rejected handles receive the same
   `INVALID_CURSOR` error. The contract defines no global store or database
   schema. Endpoint owners must bound retention and scope the lookup before use.
4. Query strictly after that key with a stable unique tiebreaker. Fetch up to
   `limit + 1` authorized rows. `page` hides the lookahead row and stores a fresh
   random handle for the last **returned** row only when another row exists.
   Supply a wire encoder to `page.toJson` so only approved item fields leave the
   server. Keep `nextCursor` explicitly null on full or partial final pages.

An empty result is a successful HTTP 200 page.

```json
{"items": [], "nextCursor": null}
```

## Verification

```sh
./gradlew :backend:test :backend:jacocoTestReport :backend:installDist \
  --no-build-cache --rerun-tasks --max-workers=2 --console=plain
python3 -B .github/scripts/test_summary.py --label 'Backend JVM' backend/build/test-results/test
python3 -B -m unittest discover -s .github/tests -p 'test_*.py'
```

The backend tests start CIO on loopback, send malformed and valid JSON, exercise
field and cursor failures, compare exact responses across language hints and
verify request IDs, exception handling and page boundaries. They also compare
the actual shared resource keys with every declared code and path. JaCoCo reads
both `:backend` and `:backend:contract` production sources, including child JVM
execution for the standalone entry point. The separate [database suite](backend-integration-tests.md)
requires a working Docker engine.

### SW-021 local verification on 2026-12-13

On macOS arm64 with Azul Java 21, the commands above passed **28 backend tests**
and **105 Python checks**. The JaCoCo XML source paths matched all eight production
Kotlin/Java files across the backend and contract projects. The report counted
**179/179 lines and 106/106 branches** with no exclusions. These counters cover
the JVM backend only. The broader [measurement blockers](feasibility-checkpoint.md)
still apply to the clients.

The first HTTP run classified a wrapped JSON decoding error as `INVALID_REQUEST`.
The packaged smoke also exposed a malformed request target in a default 400 body
before routing. The final tests cover both regressions. Launching
`backend/build/install/backend/bin/backend` with a loopback host and free port
confirmed both health checks, four v1 JSON errors including the malformed path,
and a separate empty 404 for `/api/v10/missing`. SIGTERM stopped the process.

```sh
./gradlew :backend:integrationTest --tests '*TestInputsTest' --tests '*FixtureConfigurationTest' \
  --no-build-cache --rerun-tasks --max-workers=2 --console=plain

export ANDROID_HOME="$HOME/Library/Android/sdk"
export CHROME_BIN='/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
export SETWISE_HTTP_PROBE_BASE=https://httpbingo.org/
export SETWISE_HTTP_PROBE_CORS_DENIED=https://example.com/
./gradlew :shared:testAndroidHostTest :shared:jvmTest :desktopApp:test \
  :shared:jsTest :shared:wasmJsTest :webApp:jsTest :webApp:wasmJsTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --max-workers=2 --console=plain --quiet
```

The filtered task passed four Docker-independent fixture tests. The local Docker
engine was unavailable, so the six PostgreSQL cases still require the full CI job.
The seven client groups passed 132 tests with no failures, errors or skips. The
Android debug APK, macOS JAR and JS/Wasm production bundles each contained one
byte-identical copy of `api-errors.json`. These checks establish packaging and
resource parity. Rendered error screens, device smoke and staging remain unverified.
