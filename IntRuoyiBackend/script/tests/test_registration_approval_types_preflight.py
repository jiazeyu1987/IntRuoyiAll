"""Exercise the actual migration and its read-only gate on isolated MySQL."""
import subprocess
import time
import unittest
from pathlib import Path


MYSQL = Path(__file__).resolve().parents[2] / "sql/mysql"
MIGRATION = "20261228_system_registration_approval_types"


class RegistrationApprovalPreflightTest(unittest.TestCase):
    def test_only_supported_predecessor_passes(self):
        gate = (MYSQL / "target-preflight" / f"{MIGRATION}.preflight.sql").read_bytes()
        migration = (MYSQL / f"{MIGRATION}.sql").read_bytes()
        container = subprocess.check_output([
            "docker", "run", "--detach", "--network=none", "--pull=never",
            "--tmpfs", "/var/lib/mysql", "-e", "MYSQL_ALLOW_EMPTY_PASSWORD=yes",
            "-e", "MYSQL_DATABASE=gate_test", "mysql:8.0.39",
        ], text=True).strip()
        self.addCleanup(subprocess.run, ["docker", "rm", "-f", "-v", container], check=True)
        client = ["docker", "exec", "-i", container, "mysql", "-uroot", "-N", "-B",
                  "--protocol=TCP", "-h127.0.0.1", "gate_test"]
        for _ in range(90):
            if subprocess.run(client, input=b"SELECT 1;", capture_output=True).returncode == 0:
                break
            time.sleep(1)
        else:
            self.fail("Isolated MySQL did not become ready")

        def query(sql):
            return subprocess.check_output(client, input=sql).decode("utf-8").strip()

        def preflight():
            return query(b"START TRANSACTION READ ONLY;\n" + gate + b"\nROLLBACK;")

        blocked = f"TARGET_PREFLIGHT_BLOCKED:{MIGRATION}:"
        self.assertEqual(preflight(), blocked + "MISSING_ROLE_TABLE")
        query(b"CREATE TABLE system_user_role (id BIGINT PRIMARY KEY, user_id BIGINT NOT NULL, role_id BIGINT NOT NULL) ENGINE=InnoDB")
        self.assertEqual(preflight(), blocked + "MISSING_ROLE_COLUMNS")
        query(b"ALTER TABLE system_user_role ADD tenant_id BIGINT NOT NULL")
        self.assertEqual(preflight(), blocked + "UNSUPPORTED_COLUMNS")
        query(b"ALTER TABLE system_user_role ADD deleted BIT(1), ENGINE=MyISAM")
        self.assertEqual(preflight(), blocked + "UNSUPPORTED_TABLE")
        query(b"ALTER TABLE system_user_role ENGINE=InnoDB")
        self.assertEqual(preflight(), f"TARGET_PREFLIGHT_PASS:{MIGRATION}")
        query(migration)
        self.assertEqual(preflight(), blocked + "REGISTRATION_TYPES_EXISTS")


if __name__ == "__main__":
    unittest.main()
