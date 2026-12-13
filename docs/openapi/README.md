# Workout API v1 (SW-022)

[OpenAPI 3.1](v1.json) describes the first transport contracts under `/api/v1`.
The standalone [backend](../backend.md) currently serves health checks and the
[v1 error boundary](../api-v1.md). All three business operations carry
`x-status: planned`. Their examples use synthetic data.

| Planned operation | Success body | Implementation owner |
| --- | --- | --- |
| `GET /exercises` | `ExercisePage` with ordered items and an explicit `nextCursor` | SW-052, including search and filter rules |
| `GET /exercises/{id}` | One authorized `Exercise` with bilingual content | SW-052, with private media access handled separately |
| `PUT /sessions/{id}/sets/{clientSetId}` | `SetLog` for a new or identically retried write | SW-072, with correction and undo in SW-073 |

The security schemes describe proposed native and Web bindings. The
[authentication](../authentication.md) and [access](../security-model.md) contracts
govern implementation. Each operation must check the current caller's access.
The temporary HTTP test route exercises serialization only.

## Ownership and compatibility

The [DTOs](../../backend/contract/src/main/kotlin/ir/hfathi/setwise/contract/WorkoutDtos.kt)
are explicit projections of the [domain](../domain-model.md). The
[JSON adapters](../../backend/src/main/kotlin/ir/hfathi/setwise/backend/WorkoutJson.kt)
list each output field. Database columns, ownership, draft state, media keys and
server exceptions stay private. A change to a domain record cannot automatically
extend a response.

- `Exercise` includes stable exercise and category IDs. `name`, `instructions` and
  `categoryLabel` each require exactly two nonblank, reviewed strings, `en` and `fa`.
  The client selects one using the [localization policy](../design/localization.md).
- `ProgramVersionSummary` is a reusable projection of an immutable publication.
  Preserve the author's title and notes verbatim, including whitespace, line breaks
  and mixed scripts. Return `notes: null` when absent. `publishedAt` is UTC.
- IDs are opaque, nonblank strings. Preserve case, leading zeros, digits, whitespace
  and Unicode composition. Encode an ID once as a UTF-8 path segment. A request ID
  identifies a single HTTP response and changes on retry.
- `info.version` versions this contract independently of program publications and
  set revisions. Keep existing v1 requests valid. New paths can be added within v1.
  Keep the closed object shapes and existing field meanings, units, types, required
  keys, null handling and bounds stable. Use a new major path for incompatible
  changes. Clients use the [documented fallback](../api-v1.md#responses) for new
  error codes and ignore unfamiliar field paths.

## Recording a set

For `PUT /api/v1/sessions/session-a/sets/0012`, the body contains exactly these
four required fields.

```json
{
  "prescriptionId": "set-۰۰۱۲",
  "performedReps": 10,
  "performedWeightKg": "12.5",
  "recordedAt": "2026-01-01T12:01:00.025Z"
}
```

| Field | Wire value |
| --- | --- |
| `prescriptionId` | Opaque ID of a prescribed set in the selected session snapshot |
| `performedReps` | Unsigned decimal JSON integer token from 0 to 2147483647. Zero records an actual attempt. |
| `performedWeightKg` | Exact total external load in kg, represented as an ASCII decimal string from `"0"` through `"999999.999"`. Up to six integer digits and three fractional digits, with no redundant zeros, signs, exponents or units. |
| `recordedAt` | Real UTC calendar time in years 0001–9999, with uppercase `T` and `Z`, whole seconds or exactly three fractional digits. Reject local times, offsets, leap seconds and invalid dates. |

The bounds reflect the v1 transport types. Preserve decimal magnitude without
rounding. Normalize localized workout input in the client before encoding. JSON
Schema treats `1.0` and `1e0` as integers, so the Kotlin adapter also checks the
original token. Locale, timezone and appearance cannot change the payload.

The response adds `sessionId` and `clientSetId` from the path and a positive
server-owned `revision`. On timeout, retry the same path and values. The future
handler must check the active link, assignment, session owner and state, and
prescription. An identical retry must return the existing log. A different payload
for that identity requires a `409 REVISION_CONFLICT` response. Persistence, races
and authorization require separate integration tests in the owning tasks.

## Validation and localization

Malformed JSON receives `400 MALFORMED_JSON`. Invalid set fields receive
`422 VALIDATION_FAILED`. Resolve the envelope through `errors[code]`, the field
label through `paths[path]` and the reason through `fields[code]` in the
[English/Persian resource](../../shared/src/commonMain/composeResources/files/api-errors.json).
The four set paths use `body.` followed by the exact field name above. An unknown
key yields `body` with `INVALID_VALUE` and the server omits the submitted key.

| Field reason | Meaning |
| --- | --- |
| `REQUIRED` | A required property is missing. |
| `INVALID_VALUE` | Null, wrong JSON type, unknown property, blank ID or invalid representation, including weight precision or width. |
| `OUT_OF_RANGE` | A syntactically valid integer falls outside the repetition or pagination bounds. |

The [v1 response table](../api-v1.md#responses) documents every HTTP code. The
[paging rules](../api-v1.md#list-requests) apply to the exercise list, including
`query.limit`, `query.cursor` and explicit null on an empty or final page.

## Verification

From the repository root, use Python 3.12 and the [project toolchain](../../CONTRIBUTING.md).
The isolated Python environment only needs the test dependencies.

```sh
VENV=$(mktemp -d)/openapi
python3.12 -m venv "$VENV"
"$VENV/bin/python" -m pip install --only-binary=:all: -r .github/probes/openapi/requirements.txt
"$VENV/bin/python" -B .github/probes/openapi/test_v1.py -v
python3 -B -m unittest discover -s .github/tests -p 'test_*.py'
./gradlew :backend:test :backend:jacocoTestReport :backend:installDist \
  --no-build-cache --rerun-tasks --max-workers=2 --console=plain
python3 -B .github/scripts/test_summary.py --label 'SW-022 Backend JVM' backend/build/test-results/test
```

The [schema tests](../../.github/probes/openapi/test_v1.py) validate OpenAPI,
JSON Schema 2020-12 examples, earlier error and page shapes, projections of the
independent domain examples and invalid inputs. Kotlin tests load the same document,
compare the code and translation inventories, round-trip writes and check exact
outputs. The loopback server exercises en, fa-IR and an unsupported language with
light, dark and system hints. To repeat the API subset in a Persian JVM environment,
run this separately from the full coverage run.

```sh
JAVA_TOOL_OPTIONS='-Duser.language=fa -Duser.country=IR -Duser.timezone=Asia/Tehran' \
  ./gradlew :backend:test --tests '*WorkoutContractTest' --tests '*ApiV1Test' \
  --tests '*ApiErrorResourcesTest' --no-build-cache --rerun-tasks --max-workers=2 --console=plain
```

### Local evidence on 2026-12-13

On macOS arm64 with Azul Java 21, all 35 backend tests passed. The separate
Persian JVM run passed the 12 API tests. The tests first reproduced acceptance of
year `0000` and whitespace-only IDs, then passed after the UTC and text rules were
aligned. JaCoCo mapped all ten backend production files, with 285/285 lines and
162/162 branches covered. The installed distribution on loopback returned 200 for
both health checks and a v1 `404 NOT_FOUND` with a matching request ID for each
planned route. SIGTERM stopped the process.

Five OpenAPI checks passed, including 18 schemas and 26 examples. All 105 existing
Python checks and `actionlint .github/workflows/ci.yml` (1.7.12) passed. ShellCheck
was unavailable locally. With the [client environment variables](../api-v1.md#sw-021-local-verification-on-2026-12-13)
configured, these commands also passed.

```sh
./gradlew :backend:integrationTest --tests '*TestInputsTest' --tests '*FixtureConfigurationTest' \
  --no-build-cache --rerun-tasks --max-workers=2 --console=plain
./gradlew :shared:testAndroidHostTest :shared:jvmTest :desktopApp:test \
  :shared:jsTest :shared:wasmJsTest :webApp:jsTest :webApp:wasmJsTest \
  :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution \
  --continue --no-build-cache --max-workers=2 --console=plain
```

The four Docker-independent fixture tests and 132 client tests had no failures,
errors or skips. The Android debug APK, macOS JAR and JS/Wasm distributions each
contained one byte-identical copy of `api-errors.json`. Full PostgreSQL, Android
device and iOS Simulator tests require runners with Docker, a device or full Xcode
respectively. Staging and [product-wide coverage](../feasibility-checkpoint.md)
remain unverified.
