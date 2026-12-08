# Native local-storage feasibility (SW-013)

This bounded spike evaluates real SQLite storage through an Android framework
adapter and a Desktop/JVM JDBC adapter. The small shared SQL boundary, schema and
assertions live in test source sets. No production domain type imports Android,
JDBC or a platform file handle; no workout repository or offline feature is shipped.
See the [browser storage decision](adr/002-browser-storage.md) for the separate Web
boundary and the [native decision](adr/003-native-storage.md).

## Drivers, schema and ownership

- Android uses `android.database.sqlite.SQLiteDatabase` provided by the actual
  device OS, without a bundled native library or Android dependency upgrade.
- Desktop/JVM uses test-only `org.xerial:sqlite-jdbc:3.51.1.0`, with its actual native
  SQLite library loaded on the host. The upstream wrapper is Apache-2.0; SQLite is
  public domain. It is not added to the packaged production Desktop application.
- `NativeProbeSql` is a small synchronous test boundary for prepared statements,
  queries, transactions, close and safe error categories. Its actual adapters stay
  in `jvmTest` and `androidDeviceTest`; the common fixture has no platform imports.
- Production operations must run away from UI threads, own bounded connections and
  cancellation, map safe failures to reviewed en/fa resources and apply the approved
  account/synchronization rules. The test boundary is not that production repository.

The shared fixture uses compound account keys, stable program-version/session/set
IDs, a foreign key from sessions to their account's program version, integer-only
nonnegative repetitions, canonical decimal text and UTC recording text. Persian/
English authored titles, including quote characters, travel through bound values.
Version 1 creates program/session tables; version 2 atomically adds session revision
and independent en/fa + light/dark/system preferences. Migration failure rolls back
DDL/data/version; a stale client cannot silently downgrade or destroy the database.
This is a small fixture schema, not the complete [production domain](domain-model.md).

Foreign keys are explicitly enabled per connection. Actual duplicate-key, CHECK and
foreign-key failures must classify as constraints, readonly writes as readonly,
and operations after close as closed. A missing readonly file must fail at the real
driver boundary without creating a database. Failed work preserves committed rows.
Account partitioning is not server authorization; no credentials or real user data
belong to the probe. Both accounts can use the same record IDs without collision.

## Commands and process evidence

Configure the existing host tools externally and target the intended device:
The full shared test suites also run the [HTTP probes](http-client.md); configure
their public fixture URLs when reproducing the complete command below.

```sh
export ANDROID_HOME="/path/to/android/sdk"
export ANDROID_SERIAL="selected-emulator-serial"
export CHROME_BIN="/path/to/installed/google-chrome"
export SETWISE_HTTP_PROBE_BASE="https://httpbingo.org/"
export SETWISE_HTTP_PROBE_CORS_DENIED="https://example.com/"

./gradlew :shared:testAndroidHostTest :shared:jvmTest \
  :shared:jsTest :shared:wasmJsTest :shared:connectedAndroidDeviceTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  --continue --no-build-cache --no-configuration-cache --max-workers=2 --console=plain
```

Common native assertions execute on each actual native driver. Other target suites
compile the shared test helper without adding a native driver to JS/Wasm/iOS.
The JVM suite starts two independent Java processes with the actual test runtime
classpath: one writes/commits/closes; the other opens the same file and verifies
schema and payload. Distinct process IDs are asserted and the native SQLite version
is recorded. Reopening a connection alone is not labelled process-restart proof.

The connected Android suite also exercises ordinary close/reopen. For separate
instrumentation processes after its dedicated shared-module test APK is installed:

```sh
python3 -B .github/scripts/android_storage_process_probe.py \
  --adb "$ANDROID_HOME/platform-tools/adb" --serial "$ANDROID_SERIAL" \
  --output "/absolute/path/outside/repository/new-native-process-run"
```

The [process driver](../.github/scripts/android_storage_process_probe.py) discovers
exactly one instrumentation whose package and target are the dedicated shared test
namespace, and refuses the product app/other packages. It runs a write test and read
test as separate instrumentation invocations, stopping only that test package
between them while retaining its synthetic database. The reader checks a different
PID and the exact committed values. Logs use a probe-only tag. No app data is cleared,
no user database is opened, and no other emulator or application is selected.

The probes show normal stop/restart behavior; abrupt power loss, storage corruption,
concurrent writer policy, production account switching, outbox/idempotency and final
schema evolution require their own implementation and tests.

## Evidence and support boundary

Commands, actual JUnit reports, device metadata, SQLite versions, process IDs,
driver artifacts/input hashes and retained unsuccessful attempts are kept outside
Git under `SetWise-task-artifacts/SW-013/20261207T193425Z/` and
`SetWise-task-artifacts/SW-013/resume-20261207T202135Z/`. The attached card report
indexes the exact commit, source hashes and final results.

On 2026-12-07, the final targeted Gradle run passed 23 JVM cases (nine native-driver
cases plus 14 existing cases) and 22 connected Android cases (nine native-driver
cases plus 13 existing cases), with no failures/errors/skips. Desktop used native
SQLite 3.51.1; Android used SQLite 3.44.3. The JVM process test observed distinct
writer/reader PIDs 29744/29748; the separate Android process driver passed its two
write/read checks with PIDs 5238/5274 and verified the committed schema and payload.
These are normal process exits/restarts, not crash or power-loss tests.

The unchanged Android-host, JS and Wasm suites each passed 14 cases in the first
validation; source-hash comparison confirms their executable inputs stayed intact.
The final report reader, 89 documentation/report-reader tests and actionlint passed.
The initial JDBC DDL execution bug and unavailable-device attempt are retained as
failures; two interrupted commands have no passing result. They are not included
as successful runs. The hosted CI workflow has not been dispatched.

Available targets are macOS arm64 JVM and the explicitly selected Genymotion
Android 15/API 35 arm64 emulator. Other Android API/device versions, Windows/Linux,
other Desktop architectures, installed packages and iOS driver behavior are not
implied. Kotlin/Compose/platform versions and the iOS scaffold are preserved.
This adds test infrastructure and documentation, without changing production UI or
excluding handwritten production sources. No product coverage percentage is claimed.
