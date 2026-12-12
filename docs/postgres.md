# Local PostgreSQL and migrations (SW-019)

The development-only [Compose stack](../infra/postgres/compose.yml) uses PostgreSQL
**17.9 / Bookworm** and Flyway **13.14.0**, pinned by multi-platform image digests.
Docker Engine with Compose v2 is required. It creates a named data volume and an
internal database network, with **no published host port**. Pull images before
starting the stack; containers on that network do not need Internet access.

This is a migration bootstrap, independent of the Ktor process. The backend does
not yet connect to PostgreSQL; [backend integration fixtures](backend-integration-tests.md)
belong to SW-020 and create separate disposable databases. No
user, workout or authentication tables are invented by this task.

## Private local configuration

Generate three different passwords in files **outside this checkout**. The example
below refuses to overwrite an existing file. Keep this directory private and use
these credentials only for local development:

```sh
python3 - <<'PY'
from pathlib import Path
import secrets

directory = Path.home() / '.config/setwise/postgres'
directory.mkdir(parents=True, exist_ok=True, mode=0o700)
directory.chmod(0o700)
for role in ('admin', 'migrator', 'runtime'):
    with (directory / (role + '.password')).open('x', encoding='utf-8') as file:
        Path(file.name).chmod(0o600)
        file.write(secrets.token_hex(32) + '\n')
PY

export SETWISE_POSTGRES_ADMIN_PASSWORD_FILE="$HOME/.config/setwise/postgres/admin.password"
export SETWISE_POSTGRES_MIGRATOR_PASSWORD_FILE="$HOME/.config/setwise/postgres/migrator.password"
export SETWISE_POSTGRES_RUNTIME_PASSWORD_FILE="$HOME/.config/setwise/postgres/runtime.password"
```

Alternatively copy the credential-free
[environment example](../infra/postgres/.env.example) to `infra/postgres/.env` and
fill in **absolute file paths only**. Real `.env` files and `secrets/` directories
are ignored. Passwords must be 64 lowercase hexadecimal characters, optionally
followed by a newline. Missing paths, unreadable files, malformed passwords and
duplicate role passwords fail without printing their contents. Compose file-backed
secrets are local file mounts, not an encrypted secret manager. PostgreSQL copies
them into a private, postgres-owned tmpfs before dropping root privileges.

## Start, migrate and stop

Run from the repository root, with the external file-path variables configured:

```sh
docker compose -f infra/postgres/compose.yml config --quiet
docker compose -f infra/postgres/compose.yml --profile tools pull
docker compose -f infra/postgres/compose.yml up -d --wait postgres
docker compose -f infra/postgres/compose.yml run --rm migrate migrate
docker compose -f infra/postgres/compose.yml run --rm migrate validate
docker compose -f infra/postgres/compose.yml run --rm migrate info

# The owner account uses the private local socket for administrative inspection.
docker compose -f infra/postgres/compose.yml exec --user postgres postgres \
  psql --no-psqlrc --username postgres --dbname setwise_dev \
  --command 'SELECT version, success FROM setwise_migrations.flyway_schema_history;'

# Stop/remove containers and network while retaining the data volume.
docker compose -f infra/postgres/compose.yml down
```

The default project is `setwise-dev`; changing the project name selects another
volume. Recreating the container under the same project preserves data and migration
history. Do not remove the volume to fix a migration error. Credentials and roles
are initialized only for an **empty volume**: changing a password file does not
rotate an existing database password. Deliberate administrative rotation must update
the database and its corresponding private file together.

Readiness uses `pg_isready`; actual credentials and schema permissions are checked
by the migration and smoke commands. PostgreSQL uses SCRAM for TCP connections and
peer authentication on its local socket. A process running on the host cannot use
`localhost:5432`; future backend containers must join the private database network
and use the runtime role at `postgres:5432`.

## Role and schema boundaries

| Role | Allowed | Denied |
| --- | --- | --- |
| `postgres` | Initial bootstrap and explicit administration through the container | Never an application credential |
| `setwise_migrator` | Owns `setwise` and `setwise_migrations`; applies versioned DDL | Superuser, role/database creation, replication, RLS bypass and access to the maintenance database |
| `setwise_runtime` | Connects to `setwise_dev`, uses `setwise`, performs SELECT/INSERT/UPDATE/DELETE on tables created there by the migrator, and uses their sequences | DDL, temporary tables, TRUNCATE, migration history, maintenance databases and role escalation |

The public schema has no public privileges. Future application tables must be
created **by the migrator in `setwise`** to inherit runtime grants. Those grants are
infrastructure permissions; request-level authentication, ownership and coach/athlete
authorization remain required in the backend.

Database encoding is UTF-8, the cluster locale is `C.UTF-8`, and the server/session
timezone is UTC. This baseline stores no localized machine values. Tests round-trip
Persian/English text without translating or normalizing it. Future feature migrations
must preserve canonical IDs, dates, decimals and enums under the
[domain contract](domain-model.md).

## Versioned changes and failure recovery

[V1](../infra/postgres/migrations/V1__database_baseline.sql) records the infrastructure
baseline and default grants, with Flyway history isolated in `setwise_migrations`.
New schema changes receive new `V<number>__description.sql` files. Applied migrations
are immutable: checksum changes fail validation and migration. Automatic baselining
is disabled; `clean`, `repair`, additional CLI options and unknown commands are
rejected by the wrapper.

Transactional PostgreSQL migrations roll back on failure. Correct a never-applied
migration, restore connectivity/configuration when needed, then run `validate` and
`migrate`. Do not enable destructive cleanup or rewrite applied history to hide a
failure. Future nontransactional statements need their own reviewed recovery plan.

Raw Flyway/JDBC output can contain SQL or secrets, so the wrapper captures it in
private container tmpfs, removes it on exit, and publishes only command outcome.
`info` reports success rather than forwarding its raw output; inspect the version
table through the administrative command above. PostgreSQL statement/error payload
logging is suppressed for this development stack; fatal startup errors can still
identify infrastructure failures. Tests assert a synthetic migration exception and
wrong passwords stay out of published output. Review migration files and inspect
role/schema state privately when diagnosing failures.

## Reproducible checks

```sh
shellcheck --shell=sh infra/postgres/*.sh
python3 -B -m unittest discover -s .github/tests -p 'test_*.py' -v
python3 -B .github/scripts/postgres_smoke.py --output /path/outside/checkout/postgres-results
python3 -B .github/scripts/test_summary.py --label 'PostgreSQL migrations' \
  /path/outside/checkout/postgres-results
```

The smoke suite copies the stack into a private temporary directory, generates
ephemeral passwords and a random `setwise-test-*` project, and removes **only its
own** containers/network/volume. It never connects to the development or a supplied
personal/production database. The cases exercise private networking, persistent
data/history across container recreation, empty/repeated migration, checksum refusal,
transaction rollback/recovery, runtime CRUD and denied DDL/escalation, malformed or
missing configuration, wrong credentials and unavailable-database recovery. Cleanup
and setup failures are represented in JUnit, including failed subtests. No missing
runner or skipped case passes the report gate. Only safe case names/status are
published; passwords, raw SQL errors and container logs are not uploaded.

The [CI workflow](../.github/workflows/ci.yml) runs this real stack on Ubuntu in the
required **PostgreSQL migrations** job and retains JUnit for 14 days. Shell/YAML/SQL
infrastructure uses lint and real smoke evidence; no executable line/branch coverage
percentage is invented for it. Backend/client coverage requirements remain unchanged.

Local checks on 2026-12-13 passed ShellCheck **0.12.0**, actionlint **1.7.12** and
the reporting regression suite, including setup, cleanup and subtest failures. This
Mac has no Docker Engine/Compose, so the local smoke command correctly failed with
a setup error rather than skipping. Actual PostgreSQL/Flyway execution must pass in
the PR's hosted job before this task is accepted; this document alone is not proof
of that run, ARM64 runtime validation or a staging/production deployment.
