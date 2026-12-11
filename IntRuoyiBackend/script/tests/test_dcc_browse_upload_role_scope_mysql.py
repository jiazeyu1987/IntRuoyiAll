"""Run the role migration in task-owned MySQL schemas, never against the application database."""
import subprocess
import unittest
import uuid
from pathlib import Path

MIGRATION = Path(__file__).resolve().parents[2] / "sql/mysql/20261210_dcc_browse_upload_role_scope.sql"


def mysql(sql):
    return subprocess.run(
        ["docker", "exec", "-i", "int-ruoyi-mysql", "sh", "-c",
         'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql --user=root --default-character-set=utf8mb4 --batch --raw --skip-column-names'],
        input=sql, encoding="utf-8", capture_output=True, timeout=30)


class BrowseUploadRoleMigrationTest(unittest.TestCase):
    def setUp(self):
        self.schema = "codex_dcc_upload_scope_" + uuid.uuid4().hex[:12]
        result = mysql(f"""
CREATE DATABASE `{self.schema}` CHARACTER SET utf8mb4;
USE `{self.schema}`;
CREATE TABLE system_role(id BIGINT PRIMARY KEY,tenant_id BIGINT,code VARCHAR(100),name VARCHAR(100),status INT,deleted BIT);
CREATE TABLE system_menu(id BIGINT PRIMARY KEY,type INT,parent_id BIGINT,permission VARCHAR(100),status INT,deleted BIT);
CREATE TABLE system_role_menu(id BIGINT PRIMARY KEY,tenant_id BIGINT,role_id BIGINT,menu_id BIGINT,deleted BIT,updater VARCHAR(64),update_time DATETIME);
CREATE TABLE system_tenant(id BIGINT PRIMARY KEY,package_id BIGINT,deleted BIT);
CREATE TABLE system_tenant_package(id BIGINT PRIMARY KEY,menu_ids JSON,deleted BIT);
INSERT INTO system_role VALUES(991462,163,'dcc_20261203_910233','文控——受控浏览上传',0,0),(2,163,'doc_control','文控',0,0),(3,164,'dcc_20261203_910233','文控——受控浏览上传',0,0);
INSERT INTO system_menu VALUES(6800,1,0,'',0,0),(6807,2,6800,'dcc:controlled-file:query',0,0),(605072130,2,6800,'dcc:controlled-file:import',0,0);
INSERT INTO system_role_menu VALUES(1,163,991462,6800,0,'original',NOW()),(2,163,991462,6807,0,'original',NOW()),(3,163,991462,605072130,0,'original',NOW()),(4,163,991462,605072131,0,'original',NOW()),(5,163,991462,605071339,0,'original',NOW()),(6,163,991462,5550,0,'original',NOW()),(7,163,2,605072131,0,'original',NOW()),(8,164,3,605072131,0,'original',NOW());
INSERT INTO system_tenant VALUES(163,115,0);
INSERT INTO system_tenant_package VALUES(115,'[6800,6807,605072130,605072131]',0);
""")
        self.assertEqual(0, result.returncode, result.stderr)

    def tearDown(self):
        result = mysql(f"DROP DATABASE `{self.schema}`;")
        self.assertEqual(0, result.returncode, result.stderr)

    def query(self, sql):
        result = mysql(f"USE `{self.schema}`;\n{sql}")
        self.assertEqual(0, result.returncode, result.stderr)
        return result.stdout.strip()

    def migrate(self):
        return mysql(f"USE `{self.schema}`;\n" + MIGRATION.read_text(encoding="utf-8"))

    def test_narrows_only_exact_role_and_is_idempotent(self):
        snapshot = "SELECT id,deleted+0,updater,update_time FROM system_role_menu ORDER BY id;"
        others = self.query("SELECT id,deleted+0,updater,update_time FROM system_role_menu WHERE role_id<>991462 ORDER BY id;")
        packages = self.query("SELECT id,menu_ids FROM system_tenant_package;")
        first = self.migrate()
        self.assertEqual(0, first.returncode, first.stderr)
        self.assertEqual("6800,6807,605072130", self.query("SELECT GROUP_CONCAT(menu_id ORDER BY menu_id) FROM system_role_menu WHERE tenant_id=163 AND role_id=991462 AND deleted=0;"))
        self.assertEqual(others, self.query("SELECT id,deleted+0,updater,update_time FROM system_role_menu WHERE role_id<>991462 ORDER BY id;"))
        self.assertEqual(packages, self.query("SELECT id,menu_ids FROM system_tenant_package;"))
        after = self.query(snapshot)
        second = self.migrate()
        self.assertEqual(0, second.returncode, second.stderr)
        self.assertEqual(after, self.query(snapshot))

    def test_missing_package_permission_rejects_without_changing_role(self):
        self.query("UPDATE system_tenant_package SET menu_ids='[6800,6807]';")
        before = self.query("SELECT id,deleted+0,updater,update_time FROM system_role_menu ORDER BY id;")
        result = self.migrate()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("Tenant package does not authorize", result.stderr)
        self.assertEqual(before, self.query("SELECT id,deleted+0,updater,update_time FROM system_role_menu ORDER BY id;"))

    def test_wrong_role_identity_is_not_guessed_from_its_name(self):
        self.query("UPDATE system_role SET code='other_role' WHERE id=991462;")
        result = self.migrate()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("role missing or ambiguous", result.stderr)
        self.assertEqual("0", self.query("SELECT COUNT(*) FROM system_role_menu WHERE deleted=1;"))


if __name__ == "__main__":
    unittest.main()
