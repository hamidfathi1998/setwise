"""Exercise the development Compose stack using a fresh, disposable database only."""

import argparse
import json
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import sys
import tempfile
import time
import unittest
import uuid
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[2]


class PostgresSmoke(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if shutil.which("docker") is None:
            print("Docker Engine and Docker Compose v2 are required.", file=sys.stderr)
            raise RuntimeError("Docker Engine and Docker Compose v2 are required; no tests were skipped")
        cls.folder = tempfile.TemporaryDirectory(prefix="setwise-postgres-")
        cls.addClassCleanup(cls.folder.cleanup)
        cls.root = Path(cls.folder.name)
        cls.config = cls.root / "postgres"
        shutil.copytree(ROOT / "infra/postgres", cls.config,
                        ignore=shutil.ignore_patterns(".env", ".env.*", "secrets"))
        cls.env = os.environ.copy()
        cls.passwords = {}
        for role in ("admin", "migrator", "runtime"):
            password = secrets.token_hex(32)
            cls.passwords[role] = password
            file = cls.root / (role + ".password")
            file.write_text(password + "\n", encoding="utf-8")
            file.chmod(0o600)
            cls.env[f"SETWISE_POSTGRES_{role.upper()}_PASSWORD_FILE"] = str(file)
        cls.project = "setwise-test-" + uuid.uuid4().hex[:12]
        cls.command = [
            "docker", "compose", "--project-name", cls.project,
            "--file", str(cls.config / "compose.yml"),
        ]
        cls.addClassCleanup(cls.cleanup_stack)
        cls.run_command(["docker", "info"], timeout=30)
        cls.run_command(["docker", "compose", "version"], timeout=30)
        cls.compose("config", "--quiet")
        # Pull before joining the internal network; containers have no Internet egress.
        cls.compose("--profile", "tools", "pull", timeout=300)
        cls.compose("up", "--detach", "--wait", "--wait-timeout", "90", "postgres", timeout=120)

    @classmethod
    def cleanup_stack(cls):
        # The random project owns every removed resource. Never touch setwise-dev.
        cls.compose("down", "--volumes", "--remove-orphans", timeout=60)

    @classmethod
    def run_command(cls, command, *, env=None, timeout=60, success=True, input=None):
        result = subprocess.run(
            command, env=cls.env if env is None else env, input=input,
            text=True, capture_output=True, timeout=timeout,
        )
        if success and result.returncode:
            # Do not publish raw subprocess output: JDBC/SQL errors can contain secrets.
            print("Database smoke command failed (exit " + str(result.returncode) + "): " +
                  " ".join(command), file=sys.stderr)
            raise AssertionError("Database smoke command failed (exit " + str(result.returncode) + ")")
        return result

    @classmethod
    def compose(cls, *args, **kwargs):
        return cls.run_command(cls.command + list(args), **kwargs)

    @classmethod
    def sql(cls, statement, role="postgres", database="setwise_dev", success=True):
        args = ["exec", "--no-TTY", "--user", "postgres"]
        if role != "postgres":
            # Inherit through the client environment, never the process arguments.
            args += ["--env", "PGPASSWORD"]
        args += ["postgres", "psql", "--no-psqlrc", "--no-password", "--tuples-only", "--no-align",
                 "--set", "ON_ERROR_STOP=1", "--username", role, "--dbname", database]
        if role != "postgres":
            args += ["--host", "127.0.0.1"]
        env = cls.env.copy()
        if role != "postgres":
            env["PGPASSWORD"] = cls.passwords[role.removeprefix("setwise_")]
        return cls.compose(*args, input=statement, env=env, success=success)

    @classmethod
    def migrate(cls, *args, success=True):
        return cls.compose("run", "--rm", "--no-deps", "migrate", *args, success=success, timeout=60)

    def test_network_and_volume_are_private(self):
        configuration = json.loads(self.compose("config", "--format", "json").stdout)
        self.assertNotIn("ports", configuration["services"]["postgres"])
        self.assertTrue(configuration["networks"]["database"]["internal"])
        self.assertEqual({"data"}, set(configuration["volumes"]))
        container = self.compose("ps", "--quiet", "postgres").stdout.strip()
        details = json.loads(self.run_command(["docker", "inspect", container]).stdout)[0]
        self.assertFalse(details["HostConfig"]["PortBindings"])
        mounts = [m for m in details["Mounts"] if m["Destination"] == "/var/lib/postgresql/data"]
        self.assertEqual("volume", mounts[0]["Type"])
        self.assertEqual("UTC", self.sql("SHOW timezone;").stdout.strip())

    def test_configuration_fails_without_secret_paths(self):
        for role in ("ADMIN", "MIGRATOR", "RUNTIME"):
            with self.subTest(role=role):
                env = self.env.copy()
                del env[f"SETWISE_POSTGRES_{role}_PASSWORD_FILE"]
                self.assertNotEqual(0, self.compose("config", "--quiet", env=env, success=False).returncode)

    def test_password_validation_never_echoes_invalid_values(self):
        role_file = self.root / "migrator.password"
        original = role_file.read_text(encoding="utf-8")
        try:
            for invalid in ("", "short", "G" * 64, "a" * 63, self.passwords["admin"], self.passwords["runtime"]):
                with self.subTest(length=len(invalid)):
                    role_file.write_text(invalid + "\n", encoding="utf-8")
                    result = self.compose(
                        "run", "--rm", "--no-deps", "postgres", "postgres", "--version", success=False,
                    )
                    self.assertNotEqual(0, result.returncode)
                    if invalid:
                        self.assertNotIn(invalid, result.stdout + result.stderr)
            # The same password with different final-newline conventions is still
            # a duplicate, rather than two independent database credentials.
            role_file.write_text(self.passwords["admin"], encoding="utf-8")
            result = self.compose("run", "--rm", "--no-deps", "postgres", "postgres", "--version", success=False)
            self.assertNotEqual(0, result.returncode)
        finally:
            role_file.write_text(original, encoding="utf-8")

    def test_empty_database_migrates_twice_with_stable_history(self):
        self.migrate("migrate")
        first = self.sql("SELECT version || ':' || checksum || ':' || success FROM setwise_migrations.flyway_schema_history WHERE version IS NOT NULL;").stdout
        self.assertRegex(first.strip(), r"^1:-?\d+:true$")
        self.migrate("migrate")
        self.migrate("validate")
        second = self.sql("SELECT version || ':' || checksum || ':' || success FROM setwise_migrations.flyway_schema_history WHERE version IS NOT NULL;").stdout
        self.assertEqual(first, second)
        self.assertEqual("0", self.sql("SELECT count(*) FROM information_schema.tables WHERE table_schema='setwise';").stdout.strip())

    def test_roles_are_unprivileged_and_cannot_escalate(self):
        self.migrate("migrate")
        flags = self.sql("SELECT rolname || ':' || rolsuper || ':' || rolcreatedb || ':' || rolcreaterole || ':' || rolreplication || ':' || rolbypassrls FROM pg_roles WHERE rolname LIKE 'setwise_%' ORDER BY rolname;").stdout.strip().splitlines()
        self.assertEqual([
            "setwise_migrator:false:false:false:false:false",
            "setwise_runtime:false:false:false:false:false",
        ], flags)
        for role in ("setwise_runtime", "setwise_migrator"):
            for denied in ("CREATE DATABASE forbidden;", "CREATE ROLE forbidden;", "SET ROLE postgres;", "CREATE TABLE public.forbidden(id integer);"):
                with self.subTest(role=role, command=denied):
                    self.assertNotEqual(0, self.sql(denied, role, success=False).returncode)
            self.assertNotEqual(0, self.sql("SELECT 1;", role, "postgres", success=False).returncode)
        for denied in ("CREATE TABLE setwise.forbidden(id integer);", "CREATE TEMP TABLE forbidden(id integer);", "SET ROLE setwise_migrator;", "SELECT * FROM setwise_migrations.flyway_schema_history;"):
            self.assertNotEqual(0, self.sql(denied, "setwise_runtime", success=False).returncode)

    def test_runtime_can_use_future_tables_but_cannot_change_schema(self):
        self.migrate("migrate")
        self.sql("CREATE TABLE setwise.permission_probe(id bigserial PRIMARY KEY, content text NOT NULL);", "setwise_migrator")
        try:
            value = "تمرین ۱۲ / Workout 12"
            self.sql("INSERT INTO setwise.permission_probe(content) VALUES ('" + value + "');", "setwise_runtime")
            self.assertEqual(value, self.sql("SELECT content FROM setwise.permission_probe;", "setwise_runtime").stdout.strip())
            self.sql("UPDATE setwise.permission_probe SET content='updated';", "setwise_runtime")
            self.assertEqual("updated", self.sql("SELECT content FROM setwise.permission_probe;", "setwise_runtime").stdout.strip())
            for denied in ("DROP TABLE setwise.permission_probe;", "ALTER TABLE setwise.permission_probe ADD COLUMN forbidden int;", "TRUNCATE setwise.permission_probe;"):
                self.assertNotEqual(0, self.sql(denied, "setwise_runtime", success=False).returncode)
            self.sql("DELETE FROM setwise.permission_probe;", "setwise_runtime")
            self.assertEqual("0", self.sql("SELECT count(*) FROM setwise.permission_probe;", "setwise_runtime").stdout.strip())
        finally:
            self.sql("DROP TABLE setwise.permission_probe;", "setwise_migrator")

    def test_failed_migration_rolls_back_and_can_recover(self):
        self.migrate("migrate")
        file = self.config / "migrations/V2__failure_probe.sql"
        sentinel = "synthetic-sensitive-migration-text"
        file.write_text("CREATE TABLE setwise.must_rollback(id int);\nDO $$ BEGIN RAISE EXCEPTION '" + sentinel + "'; END $$;\n", encoding="utf-8")
        try:
            result = self.migrate("migrate", success=False)
            self.assertNotEqual(0, result.returncode)
            self.assertNotIn(sentinel, result.stdout + result.stderr)
            self.assertNotIn(sentinel, self.compose("logs", "--no-color", "postgres").stdout)
            self.assertEqual("true", self.sql("SELECT (to_regclass('setwise.must_rollback') IS NULL)::text;").stdout.strip())
            self.assertEqual("0", self.sql("SELECT count(*) FROM setwise_migrations.flyway_schema_history WHERE version='2';").stdout.strip())
        finally:
            file.unlink()
        self.migrate("validate")
        self.migrate("migrate")

    def test_changed_migration_checksum_is_rejected(self):
        self.migrate("migrate")
        file = self.config / "migrations/V1__database_baseline.sql"
        original = file.read_text(encoding="utf-8")
        try:
            file.write_text(original + "\nSELECT 2;\n", encoding="utf-8")
            self.assertNotEqual(0, self.migrate("validate", success=False).returncode)
            self.assertNotEqual(0, self.migrate("migrate", success=False).returncode)
        finally:
            file.write_text(original, encoding="utf-8")
        self.migrate("validate")

    def test_migration_commands_reject_clean_and_extra_arguments(self):
        for args in (("",), ("clean",), ("repair",), ("migrate", "-cleanDisabled=false")):
            with self.subTest(args=args):
                self.assertNotEqual(0, self.migrate(*args, success=False).returncode)
        # No Compose arguments use the service's default migrate command. Clear
        # positional arguments inside the container to test the wrapper itself.
        result = self.compose("run", "--rm", "--no-deps", "--entrypoint", "/bin/sh", "migrate",
                              "-c", "exec /bin/sh /setwise/flyway-entrypoint.sh", success=False)
        self.assertNotEqual(0, result.returncode)

    def test_recreation_keeps_data_and_history(self):
        self.migrate("migrate")
        self.sql("CREATE TABLE setwise.restart_probe(value integer); INSERT INTO setwise.restart_probe VALUES (42);", "setwise_migrator")
        try:
            self.compose("up", "--detach", "--force-recreate", "--wait", "--wait-timeout", "90", "postgres", timeout=120)
            self.assertEqual("42", self.sql("SELECT value FROM setwise.restart_probe;", "setwise_runtime").stdout.strip())
            self.migrate("validate")
            self.assertEqual("1", self.sql("SELECT count(*) FROM setwise_migrations.flyway_schema_history WHERE version='1';").stdout.strip())
        finally:
            self.sql("DROP TABLE setwise.restart_probe;", "setwise_migrator")

    def test_unavailable_database_fails_then_recovers(self):
        self.migrate("migrate")
        self.compose("stop", "postgres")
        try:
            result = self.migrate("migrate", success=False)
            self.assertNotEqual(0, result.returncode)
            for password in self.passwords.values():
                self.assertNotIn(password, result.stdout + result.stderr)
        finally:
            self.compose("up", "--detach", "--wait", "--wait-timeout", "90", "postgres", timeout=120)
        self.migrate("validate")

    def test_wrong_migration_password_fails_without_disclosure(self):
        file = self.root / "migrator.password"
        original = file.read_text(encoding="utf-8")
        wrong = secrets.token_hex(32)
        try:
            file.write_text(wrong + "\n", encoding="utf-8")
            result = self.migrate("migrate", success=False)
            self.assertNotEqual(0, result.returncode)
            self.assertNotIn(wrong, result.stdout + result.stderr)
        finally:
            file.write_text(original, encoding="utf-8")

    def test_migration_password_file_validation(self):
        file = self.root / "migrator.password"
        original = file.read_text(encoding="utf-8")
        try:
            for invalid in ("", "short", "G" * 64, "a" * 63):
                with self.subTest(length=len(invalid)):
                    file.write_text(invalid + "\n", encoding="utf-8")
                    result = self.migrate("migrate", success=False)
                    self.assertNotEqual(0, result.returncode)
                    if invalid:
                        self.assertNotIn(invalid, result.stdout + result.stderr)
        finally:
            file.write_text(original, encoding="utf-8")


class SafeResult(unittest.TextTestResult):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.cases = {}

    def record(self, test, tag=None):
        # unittest reports setup/cleanup errors as synthetic tests. Keep them so
        # unavailable Docker cannot produce a zero-test or successful XML report.
        name = str(test)
        if name not in self.cases or tag is not None:
            self.cases[name] = tag

    def addSuccess(self, test):
        super().addSuccess(test)
        self.record(test)

    def addError(self, test, err):
        super().addError(test, err)
        self.record(test, "error")

    def addFailure(self, test, err):
        super().addFailure(test, err)
        self.record(test, "failure")

    def addSubTest(self, test, subtest, err):
        super().addSubTest(test, subtest, err)
        if err is not None:
            self.record(subtest, "failure" if issubclass(err[0], test.failureException) else "error")

    def addSkip(self, test, reason):
        super().addSkip(test, reason)
        self.record(test, "skipped")

    def addExpectedFailure(self, test, err):
        super().addExpectedFailure(test, err)
        self.record(test, "failure")

    def addUnexpectedSuccess(self, test):
        super().addUnexpectedSuccess(test)
        self.record(test, "failure")

    def printErrors(self):
        # Tracebacks may embed SQL results; publish case names and status only.
        for test, _ in self.errors + self.failures:
            self.stream.writeln("FAILED: " + str(test))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    start = time.monotonic()
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(PostgresSmoke)
    result = unittest.TextTestRunner(verbosity=2, resultclass=SafeResult).run(suite)
    root = ET.Element("testsuite", name="PostgreSQL Compose smoke", tests=str(len(result.cases)),
                      failures=str(sum(tag == "failure" for tag in result.cases.values())),
                      errors=str(sum(tag == "error" for tag in result.cases.values())),
                      skipped=str(sum(tag == "skipped" for tag in result.cases.values())),
                      time=f"{time.monotonic() - start:.3f}")
    for name, tag in result.cases.items():
        case = ET.SubElement(root, "testcase", classname="PostgresSmoke", name=name)
        if tag is not None:
            ET.SubElement(case, tag, message="Database smoke did not pass; inspect this case privately.")
    ET.indent(root)
    ET.ElementTree(root).write(args.output / "TEST-postgres-smoke.xml", encoding="utf-8", xml_declaration=True)
    return 0 if result.wasSuccessful() and result.cases and all(tag is None for tag in result.cases.values()) else 1


if __name__ == "__main__":
    raise SystemExit(main())
