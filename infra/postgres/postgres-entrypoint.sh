#!/bin/sh
set -eu
umask 077

# Run as root before the official entrypoint drops to postgres. Compose file-backed
# secrets can retain host ownership; copy them into postgres-owned private tmpfs.
for role in admin migrator runtime; do
    source_file="/run/secrets/${role}_password"
    if [ ! -r "$source_file" ]; then
        printf 'Missing readable %s password file.\n' "$role" >&2
        exit 1
    fi
    password=$(cat "$source_file")
    case "$password" in
        *[!0-9a-f]*) printf 'Invalid %s password file.\n' "$role" >&2; exit 1 ;;
    esac
    if [ "${#password}" -ne 64 ]; then
        printf 'Invalid %s password file.\n' "$role" >&2
        exit 1
    fi
    # Normalize the optional trailing newline before comparing role passwords.
    target_file="/run/setwise-passwords/$role"
    printf '%s' "$password" >"$target_file"
    chown postgres:postgres "$target_file"
    chmod 0400 "$target_file"
done
unset password

if cmp -s /run/setwise-passwords/admin /run/setwise-passwords/migrator ||
    cmp -s /run/setwise-passwords/admin /run/setwise-passwords/runtime ||
    cmp -s /run/setwise-passwords/migrator /run/setwise-passwords/runtime; then
    printf 'Database roles require different passwords.\n' >&2
    exit 1
fi

exec /usr/local/bin/docker-entrypoint.sh "$@"
