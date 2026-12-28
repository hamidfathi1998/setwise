# Shared client state and errors (SW-025)

The common [client package](../shared/src/commonMain/kotlin/ir/hfathi/setwise/client)
defines repository outcomes independently of HTTP engines, presentation choices
and backend implementation. No client depends on the JVM-only backend contract
module. The [HTTP factory and transport classification](api-client.md) build on
these contracts without changing their machine values.

`ClientResult.Success<T>` preserves its value, including null or an empty list.
`ClientResult.Failure` contains only a `ClientError`. `LoadState` distinguishes
Idle, Loading, Ready and Failed; an empty collection is a Ready value. These are
value contracts, not a state controller, cache or persistence format.

## Stable errors and display

`ClientError.fromApiCode` accepts the exact versioned [v1 code](api-v1.md) strings.
Missing, unknown and malformed codes become UNKNOWN. This function does not infer
authentication from a message, turn a local network failure into a server denial
or retain untrusted input. Its category lets a future screen distinguish network,
authentication, authorization, validation, conflict, unavailable and unknown cases.

For display, look up `api-errors.json[error.resourceGroup][error.name][language]`
in the [bilingual resource](../shared/src/commonMain/composeResources/files/api-errors.json).
Server codes use `errors`; NETWORK, TIMEOUT, INVALID_RESPONSE and UNKNOWN use
`clientErrors`. The state holds the same code across language/theme changes.
The [UI catalog](ui-resources.md#catalog-and-api) maps that code to copy in the
[selected language](ui-resources.md#language-preferences) at display time.
Never persist translated text, raw backend messages, exception causes,
headers, URLs or response bodies in an error state.

NETWORK and TIMEOUT do not prove whether a mutation committed. The copy says the
action is unconfirmed. Reconcile according to the operation's idempotency contract;
do not blindly submit it again.

## Operation and dependency boundaries

`clientResult { ... }` invokes its operation once. A transport/storage adapter can
throw `ClientOperationException(error)` for a classified failure. Other Exceptions
produce UNKNOWN without retaining their details. Fatal Errors propagate. The
boundary rethrows `CancellationException` and checks the coroutine's active state
before invocation, after success and before returning either failure. Cancellation
therefore wins over an adapter that returns late or wraps a cancelled operation.

Repositories can take the existing standard `kotlin.time.Clock` as a constructor
dependency and call `clock.now()` for an `Instant`; use `Clock.System` at composition
time and a fixed clock in tests. No additional clock wrapper or formatted date is
needed. A wall clock is not a monotonic workout timer.

Inject `IdGenerator` for canonical operation identities. `RandomIdGenerator` uses
Kotlin's UUID v4 generator. Generate an ID once per logical mutation and keep it
for retries; do not generate one on a language change or normalize opaque IDs.
Client-generated IDs never grant authorization or serve as credential material.

## Verification

The common `ClientContractsTest` exercises all code/category mappings, success,
expected/unexpected failures, cancellation before/during/after work, fatal errors,
empty/loading states and injected clock/ID dependencies. The backend resource
suite verifies every server and client message in English and Persian.

```sh
./gradlew :shared:jvmTest --tests '*ClientContractsTest' \
  --no-build-cache --max-workers=2 --console=plain
./gradlew :backend:jacocoTestCoverageVerification :backend:installDist \
  --no-build-cache --max-workers=2 --console=plain
```

For the full shared JVM report, configure the public fixture URLs used by the
existing [HTTP tests](http-client.md#reproduction), then run:

```sh
SETWISE_HTTP_PROBE_BASE=https://httpbingo.org/ \
SETWISE_HTTP_PROBE_CORS_DENIED=https://example.com/ \
  ./gradlew :shared:clientContractsJvmReport -Psetwise.clientContractCoverage=true \
  --no-build-cache --no-configuration-cache --rerun-tasks --max-workers=2 --console=plain
```

This optional report supplies every compiled shared JVM class and its common/JVM
source roots to JaCoCo, without configured class or source exclusions. XML and HTML appear under
`shared/build/reports/client-contracts/jvm/`. Inspect the new client package's
counters separately from existing UI/lab code. A successful report task only
generates measurement; it cannot claim a fully covered application. Original-source
JS/Wasm measurement and complete client inventories retain their blockers from the
[feasibility checkpoint](feasibility-checkpoint.md#coverage-decision-in-exact-counters).

### Local verification on 2026-12-16

On macOS arm64 with Java 21 and ChromeHeadless, the 13 new common tests passed on
Android host, JVM, JavaScript and Wasm. The corresponding complete shared suites
passed 35, 46, 39 and 39 tests respectively. The backend resource check brought
its suite to 37 passing tests; backend coverage remained 338/338 lines and 166/166
branches. The Python suite passed all 114 tests.

The JVM report mapped all four new source files and all 16 new class files,
including interfaces and coroutine machinery. It counted **57/57 lines and 15/15
branch outcomes** for this package. Branch-free files retain their lines without
an invented branch ratio. A first measurement run omitted the required public
HTTP fixture configuration and failed two existing network tests. Supplying the
documented configuration produced the successful full JVM run.

On 2026-12-25, the full unfiltered shared JVM report reached **771/771 lines and
493/493 branch outcomes**, including the UI/lab code and generated Compose resource
accessors. The positive counters are tied to commit `8e6224e` and a clean
316-file source export; the reports and input manifest are retained locally under
the ignored `build/reports/sw026a-default-arguments/` directory. This closes the
measured shared JVM source inventory only. The separate [Desktop application
report](ui-resources.md#desktop-packaged-resources-and-application-coverage) includes
the entry point, player, JavaFX bridge and lab, with misses still visible. Android
device coverage and original Kotlin JS/Wasm line and branch measurements remain
blocked. Browser behavior tests do not supply those counters.
