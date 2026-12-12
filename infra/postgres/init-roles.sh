#!/bin/sh
set -eu

SETWISE_MIGRATOR_PASSWORD=$(cat /run/setwise-passwords/migrator)
SETWISE_RUNTIME_PASSWORD=$(cat /run/setwise-passwords/runtime)
export SETWISE_MIGRATOR_PASSWORD SETWISE_RUNTIME_PASSWORD

psql --no-psqlrc --no-password --set=ON_ERROR_STOP=1 --username=postgres --dbname=setwise_dev <<'SQL'
\getenv migrator_password SETWISE_MIGRATOR_PASSWORD
\getenv runtime_password SETWISE_RUNTIME_PASSWORD
CREATE ROLE setwise_migrator LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'migrator_password';
CREATE ROLE setwise_runtime LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'runtime_password';
REVOKE ALL ON DATABASE setwise_dev FROM PUBLIC;
REVOKE CONNECT ON DATABASE postgres, template1 FROM PUBLIC;
GRANT CONNECT ON DATABASE setwise_dev TO setwise_migrator, setwise_runtime;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
CREATE SCHEMA setwise AUTHORIZATION setwise_migrator;
CREATE SCHEMA setwise_migrations AUTHORIZATION setwise_migrator;
GRANT USAGE ON SCHEMA setwise TO setwise_runtime;
ALTER ROLE setwise_migrator IN DATABASE setwise_dev SET search_path = setwise, pg_catalog;
ALTER ROLE setwise_runtime IN DATABASE setwise_dev SET search_path = setwise, pg_catalog;
ALTER DATABASE setwise_dev SET timezone = 'UTC';
SQL

unset SETWISE_MIGRATOR_PASSWORD SETWISE_RUNTIME_PASSWORD
