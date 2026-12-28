# Browser storage feasibility (SW-012)

This spike evaluates native IndexedDB using a dedicated local test page and
synthetic program/session records. The [storage decision](adr/002-browser-storage.md)
chooses IndexedDB with versioned transactions and an explicit online-only/unavailable
fallback. It does not install a production repository, offline workout feature,
authentication mechanism or preference UI in the current Compose application.

## Reproducible experiment

The [driver](../.github/scripts/browser_storage_probe.cjs) serves only the checked-in
[fixture](../.github/probes/browser-storage/fixture.html) and its
[IndexedDB operations](../.github/probes/browser-storage/indexeddb.js) through a fresh
127.0.0.1 port. It launches sandboxed installed Chrome with a new external profile;
the test origin, database names and profile belong only to this probe. Existing
application/Daymark origins, browser profiles and user data are never selected.

The test-only [package manifest](../.github/probes/browser-storage/package.json)
pins Apache-2.0 Playwright 1.65.2. Install with scripts disabled; use the installed
browser rather than downloading a browser or disabling its sandbox. Require Node 20+.
No Kotlin, Compose, production NPM or platform dependency is upgraded.

```sh
npm ci --prefix .github/probes/browser-storage --ignore-scripts --no-audit --no-fund
export CHROME_BIN="/path/to/installed/google-chrome"
export SW012_OUTPUT="/absolute/path/outside/repository/new-probe-run"
node .github/scripts/browser_storage_probe.cjs "$SW012_OUTPUT"
```

The output directory must be new and outside the repository, preserving old runs.
An already installed compatible Playwright module may be selected explicitly with
`SW_STORAGE_PLAYWRIGHT_MODULE`; no machine-specific module path is checked into code.
The process records input hashes, browser version, exact observations, failures,
timestamps, JSON and JUnit results, then closes its own contexts and HTTP listeners.
Browser profiles and synthetic test data stay in that external output directory.

## Assertions and interpretation

| Scenario | Observable criterion |
| --- | --- |
| Storage capability | Actual secure loopback context, IndexedDB access, estimated quota and real persist()/persisted() result |
| Migration | Version 1 records retain authored text/canonical values when version 2 adds stores/indexes/markers |
| Reload and tab close | Independently reopen and compare all committed rows |
| Browser restart | Close the normal browser, restart the same fresh profile/origin and compare rows |
| Transaction failure | A real duplicate-key ConstraintError rolls back companion writes in another store |
| Upgrade failure | Abort the actual versionchange transaction; original schema/data remain; explicit retry succeeds |
| Blocked upgrade | Another tab really receives blocked; closing the old connection permits migration |
| Older client | Native VersionError prevents downgrade without resetting data |
| Account separation | Identical record IDs in two accounts remain distinct and account-index reads return only that partition |
| Preferences | en/fa and light/dark/system writes survive reload while program/session rows remain identical |
| Denied storage | A real sandboxed opaque-origin iframe throws SecurityError; no replaced IndexedDB API |
| Quota | A bounded Chromium quota-service limit rejects a real transaction; previous committed data survives |
| Account removal | Delete one account across stores while preserving the other's rows |
| Data removal | Clear only the probe origin's IndexedDB via the browser storage service and observe empty stores |
| Private lifetime | Private-context reload retains records; closing that entire private context and opening a new one loses them |

The quota test changes only the isolated origin's browser quota through DevTools.
It is a real browser storage-service rejection, not a mocked JavaScript error;
it does **not** fill the host disk or prove natural storage-pressure/LRU eviction.
Origin clearing is explicit browser data removal, not a claim of eviction behavior.
Normal restart is not abrupt power-loss recovery. Private contexts are known test
contexts, not evidence that the application can reliably detect private browsing.

The fixture's account identifiers and payloads are synthetic. Data partitioning is
not server authorization. The later [application language store](ui-resources.md#language-preferences)
uses its own database and a device-local choice shared by JS and Wasm on the same
origin. The probe never reads or changes that choice. Neither semantic DOM nodes
nor browser storage assertions certify actual production UI/accessibility.

## Evidence and release boundaries

Commands, browser profiles, raw JSON/JUnit, input hashes and unsuccessful attempts
are retained outside Git under
`SetWise-task-artifacts/SW-012/20261207T191425Z/`. Consult the card's attached validation
report for final executed results; a partial run is never a passing complete run.

The final local probe on 2026-12-07 completed at 19:26:50 UTC with **17 passing
checks**, no uncaught page errors and exit 0 (6.55 seconds including browser startup).
Host: macOS arm64, Chrome 158.0.8127.108, Node 23.11.0, Playwright 1.65.2.
Normal-profile reload, tab close and normal process restart preserved the committed
records. Schema/transaction rollback, account isolation, independent preference
writes, native SecurityError and VersionError, blocked-upgrade recovery, explicit
data clearing and private-context lifetime were observed, rather than mocked.

The normal-page StorageManager estimate was 10,737,418,240 bytes with zero initial
usage; persist() returned false and persisted() stayed false. The DevTools quota
service separately reported 296,630,877,388 bytes before the dedicated quota cap.
These different API estimates are observations, not guaranteed capacity. Under the
1,048,576-byte test cap, a 2,097,152-byte ArrayBuffer write produced an actual
QuotaExceededError and both companion writes rolled back; committed usage was
6,030 bytes. The private context reported 10,737,491,968 estimated quota bytes,
73,728 usage bytes and persist() false; its records vanished after that context closed.

Retained unsuccessful attempts: the first run's already-used origin/Blob write did
not produce the intended quota error; it is not quota-denial evidence. A second run
was interrupted at the harness's 180-second limit before the quota scenario
completed. The final runner uses a fresh quota origin before the first database
connection, an inline ArrayBuffer, bounded stage diagnostics and explicit closure
of its own HTTP connections. Earlier partial results remain failed/incomplete.

CI runs this same probe in the existing Web job, requires its JUnit cases through
the report reader and uploads JSON/XML without browser profiles. The hosted Ubuntu
run was not dispatched or observed locally; its configuration is not a claim of
additional OS/browser support.

The probe is native-browser test infrastructure outside the JS/Wasm release source
sets. Existing Android/Desktop/Web/iOS application inputs and supplied artwork are
preserved. No test count is labelled 100% product line/branch coverage. Production
Kotlin adapter/UI/instrumentation, other browser engines/OSes and release support
remain separate evidence; no handwritten release source is excluded by this spike.

Browser behavior and persistence policies are distinct from browser availability:
[MDN IndexedDB](https://developer.mozilla.org/en-US/docs/Web/API/IndexedDB_API),
[persistent-storage requests](https://developer.mozilla.org/en-US/docs/Web/API/StorageManager/persist),
[quotas and eviction](https://developer.mozilla.org/en-US/docs/Web/API/Storage_API/Storage_quotas_and_eviction_criteria).
The runtime observations, rather than documentation alone, support the bounded
decision. Always handle failed/denied storage and preserve unsynchronized work;
LocalStorage is not silently substituted for a workout database.
