# Isolated backend integration fixtures (SW-020)

The backend has a separate `integrationTest` source set and Gradle task, with
PostgreSQL **17.9**, Testcontainers **2.0.5**, PostgreSQL JDBC **42.7.15** and
Flyway **13.14.0**. These dependencies and fixture sources are test-only; none is
included in the standalone backend distribution. This infrastructure implements
the isolation/rollback requirements of [R1-16](product-v1.md#r1-16--release-evidence-and-operational-boundary).

SW-020 is bounded into fixture/inputs, behavioral isolation checks, and CI/report
integration on one task branch. It does not introduce a production database adapter,
business table or connection pool. Future feature tests should reuse the fixture's
ownership and injected inputs, and supply their own synthetic domain data.

## Run the suites

Docker Engine must be available to the Java process. A normal local Docker runtime
or the standard GitHub-hosted Ubuntu runner works; external personal/production
PostgreSQL settings are never accepted. Keep Testcontainers' Ryuk cleanup enabled.

```sh
# Backend unit/lifecycle tests remain usable without Docker.
./gradlew :backend:test :backend:jacocoTestReport :backend:installDist \
  --no-build-cache --max-workers=2 --console=plain

# Requires Docker and executes the actual PostgreSQL cases; no skip fallback.
./gradlew :backend:integrationTest --no-build-cache --rerun-tasks \
  --max-workers=2 --console=plain

python3 -B .github/scripts/test_summary.py --label 'Backend JVM' \
  backend/build/test-results/test backend/build/test-results/integrationTest
```

`:backend:check` includes `integrationTest`. Unit and integration tasks keep separate
JUnit/HTML reports; `--rerun-tasks` prevents reused outputs from being presented as a
fresh database execution. CI runs the tasks sequentially in **Backend JVM**, requires
both nonempty successful JUnit groups and uploads both reports for 14 days. Missing
Docker, failed startup/cleanup or skipped cases fail the gate.

## Per-test ownership

`IsolatedPostgres.open()` constructs a new, non-reusable PostgreSQL container with
three random ephemeral passwords and no supplied JDBC URL. It copies only the
tracked SW-019 bootstrap shell scripts into that container, initializes restricted
roles, and applies the actual versioned SQL resources through Flyway. Resource
copying includes only `*.sh` and `migrations/*.sql`; local `.env`, password files
and development data are not inputs. The pinned image matches the
[development Compose stack](postgres.md).

The fixture uses tmpfs for PostgreSQL data and private password copies, with no host
data directory or development volume. JDBC uses a random host port bound to
`127.0.0.1`; this is a test-process connection, separate from the development Compose
stack's network with no published port. Remote Docker setups whose loopback is not
reachable from the test JVM are unsupported by this fixture.

Every test owns its fixture with Kotlin `use`, which closes it even when an assertion
throws. Initialization failure also attempts removal before rethrowing the original
failure. `close()` verifies the specific container no longer exists rather than
trusting Testcontainers' best-effort removal logs. Repeated close is safe. Ryuk adds
process-death cleanup; graceful cleanup checks are not proof of host power-loss
behavior. No global Docker prune, shared reusable database, external credential,
pre-existing container or production network is used.

The migration role owns schemas and creates test-only `setwise.fixture_records`.
Connections supplied to behavior tests use `setwise_runtime`; the schema connection
is explicit. Runtime tests must retain the real permission boundaries. The probe
table is not a production migration or an invented workout domain model.

## Transaction and deterministic inputs

`rollback { connection -> ... }` supplies a new runtime connection with autocommit
disabled. Its `finally` always rolls back, including assertion and SQL errors, and
`use` closes the connection. This helper is for operations that share that connection;
future adapters that open/commit their own connections still need their own isolated
fixture. Committed fixture data is removed when the container is destroyed.

Each `TestInputs` instance owns a fixed UTC `Clock` and a thread-safe sequential UUID
source. Separate fixtures deliberately repeat the same time/IDs: duplicate IDs must
not collide across databases. A caller can inject another `Clock` or UUID supplier
without changing global system time or shared mutable state. Tests use JDBC UUID,
`OffsetDateTime` and `BigDecimal` values rather than localized string conversion.

The entire integration task runs under `fa_IR` and `Asia/Tehran`, while the database
uses UTF-8/`C.UTF-8`/UTC. Mixed Persian/English text is round-tripped byte-for-byte as
authored; no automatic translation or workout-number normalization occurs.
Every runtime/schema connection executes `SET TIME ZONE 'UTC'` after connecting;
Flyway uses the same initialization SQL. PostgreSQL JDBC sends the JVM timezone
during startup, so server defaults and startup options alone do not establish UTC.
Timestamp values retain their exact instant without changing global JVM settings.

## Behavioral evidence

The cases verify:

- Actual migration version/history, runtime permissions, UTF-8/UTC and loopback-only
  binding with tmpfs data.
- Rollback after successful writes, assertion failure and duplicate-key transaction
  failure, followed by a usable new connection.
- Two fixtures alive concurrently, committing the same canonical UUID with distinct
  Persian/English content, reading only their own row, then disappearing on close.
- Cleanup after committed data plus a thrown failure, safe repeated close and a
  fresh repeat starting empty with the same deterministic ID.
- Injected time/IDs/decimal/Unicode persistence under a non-English JVM locale,
  plus repeatable independent inputs and concurrent UUID uniqueness.
- Container-factory image pinning before startup, without requiring Docker, to
  prevent an inherited Testcontainers constant from selecting `postgres:latest`.

Only synthetic records are used. Do not add container-log consumers, print passwords
or place credentials in JDBC URLs. Existing first-party backend JaCoCo instrumentation
continues to cover production sources without exclusions; fixture/test source is
test support, not a new production coverage denominator. Complete backend coverage
gate work remains SW-024, and client measurement blockers remain in the
[feasibility checkpoint](feasibility-checkpoint.md).

## Local verification: 2026-12-13

On macOS arm64, `:backend:integrationTest --tests '*TestInputsTest'` compiled the
complete integration source set and passed **3 deterministic-input cases**.
`:backend:test :backend:jacocoTestReport :backend:installDist` passed **19 backend
cases** with zero failures/errors/skips. JaCoCo retained **66/66 lines and 46/46
branches**, with no production-source exclusions. The installed distribution has
no Testcontainers, JDBC, Flyway or docker-java library. Python regression checks
passed **105 cases**; actionlint and changed-document links/text checks passed.

This Mac has no Docker runtime. Executing the actual PostgreSQL test failed with
`Could not find a valid Docker environment` rather than skipping or using a fallback
database. That failure is negative-path evidence only. The PR must execute all
**10 integration cases**, including the 6 real database cases, on Docker before the
card is accepted. Native/ARM64 database execution, deployed database behavior and
host power-loss recovery are not established by this local run.

The first hosted run failed all six database cases before PostgreSQL startup:
Kotlin resolved the anonymous container's inherited `IMAGE` constant as `postgres`
instead of the fixture pin. The corrected factory uses a distinct constant and a
`repository@sha256` name; Testcontainers 2.0.5 does not parse an additional tag with
the digest as a compatible PostgreSQL repository. The image regression is part of
the filtered local suite and the full hosted task. The failed run is retained as
failure evidence, not a passing integration result.

The second hosted run passed 9/10 integration cases and isolated the remaining
failure to session timezone: JDBC still selected `Asia/Tehran`. Session initialization
now selects UTC explicitly, and the existing test requires UTC on both runtime and
schema connections. Successful rollback/concurrent-isolation cases in that failed
run do not substitute for an all-passing current-head suite.
