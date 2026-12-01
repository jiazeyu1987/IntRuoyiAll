"""Verify permission-log migration on an isolated, task-owned MySQL instance."""
import subprocess
import time
import unittest
import uuid
from pathlib import Path

SQL = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'

class PermissionLogMigrationTest(unittest.TestCase):
    @classmethod
    def command(cls, args, **kwargs):
        result = subprocess.run(args, capture_output=True, timeout=90, **kwargs)
        if result.returncode:
            raise AssertionError(result.stderr.decode('utf8', errors='replace'))
        return result.stdout.decode('utf8').strip()

    @classmethod
    def mysql(cls, sql):
        return cls.command(['docker', 'exec', '-i', cls.container, 'sh', '-c',
            'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --batch --raw '
            '--skip-column-names --default-character-set=utf8mb4'], input=sql.encode('utf8'))

    @classmethod
    def setUpClass(cls):
        cls.owner = 'permission-assignment-log'
        cls.container = cls.owner + '-' + uuid.uuid4().hex[:10]
        cls.command(['docker', 'run', '-d', '--name', cls.container, '--network', 'none',
            '--label', 'codex.task=' + cls.owner, '--tmpfs', '/var/lib/mysql:rw',
            '-e', 'MYSQL_ROOT_PASSWORD=' + uuid.uuid4().hex, 'mysql:8.0.39'])
        cls.addClassCleanup(cls.cleanup)
        deadline = time.monotonic() + 150
        while True:
            try:
                cls.mysql('SELECT 1;')
                break
            except AssertionError:
                if time.monotonic() > deadline:
                    raise
                time.sleep(2)
        cls.mysql('CREATE DATABASE permission_log_fixture CHARACTER SET utf8mb4;')
        cls.mysql('USE permission_log_fixture;\n' + (SQL / '20260929_system_permission_command_receipt.sql').read_text(encoding='utf8'))
        cls.mysql("""USE permission_log_fixture;
            CREATE TABLE system_operate_log (id bigint PRIMARY KEY, extra varchar(2000) NOT NULL DEFAULT '');
            INSERT INTO system_gxp_command_receipt
            VALUES (1,1,'system.permission.user-role.assign','SYSTEM_USER:12',_binary'old-request',
            UNHEX(SHA2('old-request',256)),UNHEX(SHA2('payload',256)),JSON_ARRAY('SYSTEM_USER','12','old-request'),
            JSON_OBJECT('actorId','1001'),99,UNHEX(SHA2('event',256)),JSON_OBJECT('kind','VOID'),NOW(3));
        """)

    @classmethod
    def cleanup(cls):
        owner = cls.command(['docker', 'inspect', '--format', '{{ index .Config.Labels "codex.task" }}', cls.container])
        if owner != cls.owner:
            raise AssertionError('Refusing cleanup: container owner changed')
        cls.command(['docker', 'rm', '-f', cls.container])

    def test_first_and_repeat_application_preserve_history_and_full_details(self):
        migration = (SQL / '20261201_permission_assignment_operate_log.sql').read_text(encoding='utf8')
        for _ in range(2):
            self.mysql('USE permission_log_fixture;\n' + migration)
            self.assertEqual('1', self.mysql('USE permission_log_fixture; SELECT COUNT(*) FROM system_permission_command_receipt;'))
            self.assertEqual('1', self.mysql('USE permission_log_fixture; SELECT COUNT(*) FROM system_gxp_command_receipt WHERE audit_event_id=99;'))
            self.assertEqual('1', self.mysql('USE permission_log_fixture; SELECT COUNT(*) FROM system_permission_command_receipt WHERE operate_log_id IS NULL;'))
            self.assertEqual('0', self.mysql('USE permission_log_fixture; SELECT COUNT(*) FROM system_operate_log;'))
        self.mysql("USE permission_log_fixture; INSERT INTO system_operate_log VALUES(2,REPEAT('完整明细',2000));")
        self.assertEqual('8000', self.mysql('USE permission_log_fixture; SELECT CHAR_LENGTH(extra) FROM system_operate_log WHERE id=2;'))
        self.assertEqual('mediumtext', self.mysql("SELECT DATA_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='permission_log_fixture' AND TABLE_NAME='system_operate_log' AND COLUMN_NAME='extra';"))

if __name__ == '__main__':
    unittest.main()
