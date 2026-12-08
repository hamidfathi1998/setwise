# ADR 002: IndexedDB for browser metadata and session persistence

Date: 2026-12-07. Status: selected for the bounded SW-012 feasibility decision;
production adapter and release acceptance remain separate implementation work.

## Context and decision

Use the browser's native **IndexedDB** for structured program metadata and session
records. Use explicit schema versions, account-scoped keys/indexes and transactions
that acknowledge success only on transaction completion. This decision is supported
by the repeatable [real-browser probe](../browser-storage.md), not a promise of
unconditional retention or an already implemented workout repository.

Keep the eventual common storage port free of DOM types. JS and Wasm applications
share the browser's origin/database boundary; their Kotlin adapter must separately
prove the chosen bindings, coroutine cancellation and lifecycle. This API experiment
does not claim that the adapter or production preference restoration is shipped.
Preserve both configured Web targets and all current Kotlin/Compose versions.

No SQL/Wasm engine, virtual filesystem, worker/Cross-Origin-Isolation requirement
or additional production dependency is introduced by this selection. IndexedDB
already supplies asynchronous structured records, indexes and atomic transactions.
SQLite/OPFS and other engines were not independently benchmarked by this spike.

## Schema and migration contract

The synthetic probe demonstrates these capabilities; future product schema changes
must follow the [domain contract](../domain-model.md), not adopt fixture payloads
as complete domain models:

| Store | Fixture key | Capability exercised |
| --- | --- | --- |
| programMetadata | `[accountId, id]` | Authored Persian/English text and immutable program-version reference |
| sessionLogs | `[accountId, id]` | Stable record/set IDs, canonical decimal string and UTC timestamp |
| preferences | `accountId` | Independent `en/fa` and `light/dark/system` choices without workout writes |

Version 1 contains the first two stores. Version 2 atomically adds the preferences
store, `byAccount` indexes and a row schema-version marker while preserving payload
values. An aborted upgrade leaves version 1's schema and data intact; an older
client opening version 1 against version 2 must receive `VersionError`. Never erase
the database to make a downgrade or failed migration appear successful.

Other live connections must handle `versionchange` by closing. An upgrade blocked
by another tab is a bounded, visible retry/reload condition, not an endless spinner
or a forced deletion of records. The probe deliberately holds one old connection
to observe a real blocked event and resumption after closing it.

Account keys are partitioning, **not authorization**. Same-origin code can access
the whole database; enforce server authorization, prevent XSS and scope caches and
queued work to the authenticated account. Logout/account switching must cancel old
account work and apply the approved removal/retention policy. Deleting one account
must not delete another account's rows or accidentally retain its preferences.

## Durability, quota and explicit fallback

- Default storage is best-effort. Requesting `navigator.storage.persist()` may be
  denied; measure and report its boolean result. A denial does not make a successful
  transaction volatile within that browser session, but it gives no eviction exemption.
- `estimate()` is an approximate current-origin observation, not a guaranteed free
  disk capacity or a production sizing promise. Browser origin quotas are shared
  with other storage APIs. User clearing, private-context closure and browser policy
  can remove the entire database.
- Treat quota denial as a failed save, preserve previous committed records and
  avoid unbounded retries. Never delete unsynchronized session records automatically
  to make room for optional cache/media. Capacity recovery and synchronization need
  explicit product implementation and tests.
- If opening, migration or a read/write capability check fails, the fallback is
  **explicit online-only operation when an authorized backend is available**, or an
  honest unavailable state. Do not promise restart-safe/offline set logging without
  confirmed durable writes. An in-memory form can remain editable but must not be
  labelled saved. LocalStorage is **not** a fallback workout database.
- A future adapter maps safe machine results such as storage unavailable/full,
  migration blocked, schema too new and failed transaction to reviewed English and
  Persian UI copy. No raw database exception or workout payload belongs in UI/logs.
  Tokens and credential material belong to the approved authentication boundary,
  never IndexedDB or LocalStorage as a refresh-token workaround.

`normal close + restart` is distinct from abrupt process death, OS crash, disk
failure or power loss. Private-mode data can work across reload and then disappear
when its last private context closes. Do not infer a reliable private-mode detector
from quotas or `persist()`; no such detector is implemented or required here.

## Consequences and remaining release work

IndexedDB is feasible on the measured host for bounded metadata/session operations,
with explicit failure/recovery behavior. Other browsers/operating systems, final
Kotlin bindings, real data volumes, cross-tab application coordination, production
preference bootstrapping, crash recovery and original Kotlin line/branch coverage
need their own evidence. The test fixture has no production routes/UI/adapters;
it is not an exclusion of handwritten release code or proof of product coverage.

See the [evidence and reproduction guide](../browser-storage.md) for exact scope,
observations, runner configuration and retained failed attempts. No public deploy,
Git push, user-data migration or real account operation is authorized by this ADR.
