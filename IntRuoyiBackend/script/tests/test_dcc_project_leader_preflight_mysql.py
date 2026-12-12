"""Exercise release admission on isolated MySQL data, never application schemas."""
import subprocess
import unittest
import uuid
from pathlib import Path

SQL_ROOT = Path(__file__).resolve().parents[2] / 'sql/mysql'
MIGRATION_ID = '20261210_dcc_project_single_leader_sync'


class ProjectLeaderPreflightTest(unittest.TestCase):
    def query(self, sql):
        result = subprocess.run(
            ['docker', 'exec', '-i', 'int-ruoyi-mysql', 'sh', '-c',
             'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql --user=root --default-character-set=utf8mb4 --batch --raw --skip-column-names'],
            input=sql, encoding='utf-8', capture_output=True, timeout=30)
        self.assertEqual(0, result.returncode, result.stderr)
        return result.stdout.strip()

    def setUp(self):
        self.schema = 'codex_leader_preflight_' + uuid.uuid4().hex[:12]
        self.query(f'CREATE DATABASE `{self.schema}`;')
        self.addCleanup(self.query, f'DROP DATABASE `{self.schema}`;')
        self.query(f'''USE `{self.schema}`;
CREATE TABLE dcc_project_code(id BIGINT,tenant_id BIGINT,deleted BIT,status VARCHAR(20),library_scope VARCHAR(20),project_leader_user_id BIGINT);
CREATE TABLE dcc_project_access_rule(tenant_id BIGINT,dcc_project_code_id BIGINT,deleted BIT,access_level VARCHAR(20),subject_id BIGINT,subject_type VARCHAR(20),active BIT,valid_from DATETIME,expire_time DATETIME);
CREATE TABLE system_users(id BIGINT,tenant_id BIGINT,deleted BIT,status INT);
INSERT INTO dcc_project_code VALUES(1,163,0,'ENABLE','PROJECT',10);
INSERT INTO dcc_project_access_rule VALUES(163,1,0,'OWNER',10,'USER',1,NULL,NULL);
INSERT INTO system_users VALUES(10,163,0,0);
''')

    def admission(self):
        return self.query(f'USE `{self.schema}`;\n' +
                          (SQL_ROOT / 'target-preflight' / (MIGRATION_ID + '.preflight.sql')).read_text('utf-8'))

    def test_matching_owner_passes(self):
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MIGRATION_ID, self.admission())

    def test_explicitly_unconfigured_project_passes(self):
        self.query(f'USE `{self.schema}`; DELETE FROM dcc_project_access_rule; UPDATE dcc_project_code SET project_leader_user_id=NULL;')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MIGRATION_ID, self.admission())

    def test_ambiguous_or_invalid_owner_blocks(self):
        changes = (
            'UPDATE dcc_project_code SET project_leader_user_id=11',
            "UPDATE dcc_project_access_rule SET subject_type='GROUP'",
            'UPDATE dcc_project_access_rule SET active=0',
            'UPDATE dcc_project_access_rule SET valid_from=NOW()',
            'UPDATE dcc_project_access_rule SET expire_time=NOW()',
            'UPDATE system_users SET status=1',
            'UPDATE system_users SET deleted=1',
            'INSERT INTO dcc_project_access_rule SELECT * FROM dcc_project_access_rule',
            'DELETE FROM dcc_project_access_rule',
        )
        for change in changes:
            with self.subTest(change=change):
                output = self.query(f'USE `{self.schema}`; START TRANSACTION; {change};\n' +
                                    (SQL_ROOT / 'target-preflight' / (MIGRATION_ID + '.preflight.sql')).read_text('utf-8') +
                                    '\nROLLBACK;')
                self.assertEqual('TARGET_PREFLIGHT_BLOCKED:' + MIGRATION_ID + ':OWNER_CONFLICT', output)
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MIGRATION_ID, self.admission())


if __name__ == '__main__':
    unittest.main()
