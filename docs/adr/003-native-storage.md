# ADR 003: SQLite native driver feasibility boundary

Date: 2026-12-07. Status: validated for the available macOS arm64 JVM and Android
15/API 35 arm64 emulator; executed evidence is indexed in the card's report.

## Decision and scope

Evaluate Android's framework SQLite and pinned Xerial SQLite JDBC **3.51.1.0** on
the available Desktop/JVM host behind one platform-neutral test boundary. Reuse a
shared schema/migration fixture and identical assertions. Keep all drivers and the
small SQL boundary in test source sets for this spike; production domain code and
application dependencies remain unchanged. No new production storage module or
Room/SQLDelight selection is implied by this driver-level feasibility check.

The common fixture owns account keys, stable IDs, constraints, canonical values,
version guards and transaction-level migration intent. Platform adapters own native
connections, prepared bindings, rows, commit/rollback, close and error classification.
Android's OS SQLite version and Desktop's bundled driver SQLite version can differ;
record the actual versions instead of assuming identical native engines.

The observed versions were Android SQLite 3.44.3 and JDBC SQLite 3.51.1. Both real
drivers passed the shared migration, rollback, reopen, invalid-data, account/
preference separation and error checks. Distinct writer/reader processes preserved
the committed schema and exact Persian/English text, decimal and UTC values on
each host. This validates the native-driver direction within the tested boundary;
it does not select a production repository framework.

## Required behavior

Committed program/session records must survive normal process exit and reopening
from a different process. Migration must preserve authored Persian/English text,
canonical decimal strings and UTC timestamps. A failed upgrade rolls back schema,
data and user_version together. Explicit older-schema requests fail without a
destructive fallback. Foreign keys and valid numeric constraints are per-connection
requirements; failed writes cannot silently leave companion changes committed.

Accounts use compound keys; language/theme writes have their own table and cannot
overwrite workout records. These local partitions do not authorize access to server
resources. The actual domain, logout/retention, cache invalidation and synchronization
contracts remain necessary for production repository implementation.

Read-only, missing-file and disposed-connection failures must be observable and
bounded. Do not recreate or delete a user's database on an arbitrary driver error.
Future production errors use safe machine codes and reviewed English/Persian copy,
never a raw native exception containing SQL, file paths or workout payloads.

## Dependencies, licensing and release limits

Android introduces no additional driver dependency. The JDBC artifact is a test-only
evaluation dependency pinned in the existing catalog. Xerial's wrapper uses
[Apache-2.0](https://github.com/xerial/sqlite-jdbc/blob/3.51.1.0/LICENSE); SQLite has its
[public-domain dedication](https://www.sqlite.org/copyright.html). Evaluate and retain
actual bundled/native notices before choosing a production packaging strategy.
No JDBC binaries, credentials, native libraries or test database enter Git.

This decision does not certify every OS/API, install a production repository,
implement background/coroutine behavior or prove power-loss safety. Other target
hosts, actual production migration/backup policy and original-source product
line/branch coverage remain distinct release evidence. See the
[native probe guide](../native-storage.md) for reproducible commands and boundaries.
