#!/bin/sh
set -eu

if [ "$#" -ne 1 ]; then
    printf 'Choose one migration command: migrate, validate or info.\n' >&2
    exit 2
fi
case "$1" in
    migrate|validate|info) ;;
    *) printf 'Unsupported migration command.\n' >&2; exit 2 ;;
esac
if [ ! -r /run/secrets/migrator_password ]; then
    printf 'Missing readable migrator password file.\n' >&2
    exit 1
fi
FLYWAY_PASSWORD=$(cat /run/secrets/migrator_password)
case "$FLYWAY_PASSWORD" in
    *[!0-9a-f]*) printf 'Invalid migrator password file.\n' >&2; exit 1 ;;
esac
if [ "${#FLYWAY_PASSWORD}" -ne 64 ]; then
    printf 'Invalid migrator password file.\n' >&2
    exit 1
fi
export FLYWAY_PASSWORD

# Raw JDBC/migration errors can contain SQL or credentials. Keep them in private
# ephemeral tmpfs, never container logs or CI artifacts. Exit status stays truthful.
umask 077
output=$(mktemp /tmp/setwise-migration.XXXXXX)
trap 'rm -f "$output"' EXIT HUP INT TERM
if flyway "$1" >"$output" 2>&1; then
    printf 'Database %s completed successfully.\n' "$1"
else
    printf 'Database %s failed; check configuration and migration files privately.\n' "$1" >&2
    exit 1
fi
