"""Exercise release admission and current contracts using synthetic, isolated MySQL data."""
import re
import subprocess
import time
import unittest
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
MENU = '20261130_mes_loss_reason_menu'
BALANCE = '20261201_dcc_preview_reading_microsecond_balance'
TABLES = {
    '20261130_mes_released_parameter_revision': 'mes_released_parameter_revision',
    '20261130_mes_released_record_revision': 'mes_released_record_revision',
    '20261130_released_attachment_file': 'mes_released_attachment_file',
}


class ReleaseAdmissionMysqlTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.owner = 'release-sources-20261201'
        cls.container = cls.owner + '-' + uuid.uuid4().hex[:10]
        cls.run_command(['docker', 'run', '-d', '--name', cls.container, '--network', 'none',
                         '--label', 'codex.task=' + cls.owner, '--tmpfs', '/var/lib/mysql:rw',
                         '-e', 'MYSQL_ROOT_PASSWORD=' + uuid.uuid4().hex, 'mysql:8.0.39'])
        cls.addClassCleanup(cls.cleanup)
        deadline = time.monotonic() + 180
        while True:
            try:
                result = subprocess.run(cls.mysql_args() + ['-e', 'SELECT 1'], capture_output=True, timeout=20)
            except subprocess.TimeoutExpired:
                if time.monotonic() >= deadline:
                    raise
                continue
            if result.returncode == 0 and result.stdout.strip() == b'1':
                break
            if time.monotonic() > deadline:
                raise RuntimeError('Task MySQL did not become ready')
            time.sleep(2)

    @classmethod
    def run_command(cls, args, **kwargs):
        result = subprocess.run(args, capture_output=True, timeout=90, **kwargs)
        if result.returncode:
            raise AssertionError(result.stderr.decode('utf8', errors='replace'))
        return result.stdout.decode('utf8').strip()

    @classmethod
    def mysql_args(cls):
        # The image's initialization-only server accepts sockets before restarting.
        # TCP becomes available only on the final server, inside this isolated container.
        return ['docker', 'exec', '-i', cls.container, 'sh', '-c',
                'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --protocol=TCP --host=127.0.0.1 --batch --raw '
                '--skip-column-names --default-character-set=utf8mb4 "$@"', 'mysql']

    @classmethod
    def cleanup(cls):
        owner = cls.run_command(['docker', 'inspect', '--format',
                                 '{{ index .Config.Labels "codex.task" }}', cls.container])
        if owner != cls.owner:
            raise AssertionError('Container ownership changed')
        cls.run_command(['docker', 'rm', '-f', cls.container])

    def setUp(self):
        self.run_command(self.mysql_args(), input=b'DROP DATABASE IF EXISTS fixture; CREATE DATABASE fixture CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;')

    def sql(self, sql, rejected=False):
        result = subprocess.run(self.mysql_args(), input=('USE fixture;\n' + sql).encode(),
                                capture_output=True, timeout=90)
        if rejected:
            self.assertNotEqual(0, result.returncode, sql)
            return result.stderr.decode('utf8', errors='replace')
        if result.returncode:
            raise AssertionError(result.stderr.decode('utf8', errors='replace'))
        return result.stdout.decode('utf8').strip()

    def apply(self, mid):
        return self.sql((ROOT / (mid + '.sql')).read_text('utf8'))

    def preflight(self, mid):
        return self.sql('START TRANSACTION READ ONLY;\n' +
                        (ROOT / 'target-preflight' / (mid + '.preflight.sql')).read_text('utf8') + '\nCOMMIT;')

    def contract(self, identity):
        return self.sql('START TRANSACTION READ ONLY;\n' +
                        (ROOT / 'database-contracts' / (identity + '.sql')).read_text('utf8') + '\nCOMMIT;')

    def test_revision_and_attachment_tables_require_fresh_creation_then_current_shape(self):
        for identity in ('mes-released-revisions', 'mes-released-attachment-file'):
            self.assertEqual('DATABASE_CONTRACT_FAIL:' + identity, self.contract(identity))
        for mid in TABLES:
            self.assertEqual('TARGET_PREFLIGHT_PASS:' + mid, self.preflight(mid))
            self.apply(mid)
            self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(mid))
        for identity in ('mes-released-revisions', 'mes-released-attachment-file'):
            self.assertEqual('DATABASE_CONTRACT_PASS:' + identity, self.contract(identity))
        self.sql("INSERT INTO mes_released_attachment_file(tenant_id,batch_id,active_order_id,category_key,file_id,file_name,content_type,sha256,actor_id) VALUES(1,2,3,'original',4,'original.pdf','application/pdf',REPEAT('a',64),5);")
        before = self.sql('SELECT * FROM mes_released_attachment_file;')
        for mid in TABLES:
            self.apply(mid)
        self.assertEqual(before, self.sql('SELECT * FROM mes_released_attachment_file;'))
        self.sql('ALTER TABLE mes_released_record_revision MODIFY before_value TEXT NOT NULL;')
        self.assertIn('DATABASE_CONTRACT_FAIL:', self.contract('mes-released-revisions'))
        self.sql('ALTER TABLE mes_released_attachment_file DROP INDEX uk_released_attachment_file;')
        self.assertIn('DATABASE_CONTRACT_FAIL:', self.contract('mes-released-attachment-file'))

    def test_unknown_table_and_view_are_not_silently_adopted(self):
        for mid, table in TABLES.items():
            with self.subTest(table=table):
                self.sql('CREATE TABLE ' + table + '(id int);')
                self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(mid))
                self.sql('DROP TABLE ' + table + '; CREATE VIEW ' + table + ' AS SELECT 1 AS id;')
                self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(mid))

    def test_reading_balance_preserves_old_seconds_and_rejects_drift(self):
        self.apply('20261015_dcc_preview_reading_session')
        # Populate every legacy column, including evidence identifiers and timestamps.
        rows = self.sql("SELECT COLUMN_NAME,DATA_TYPE,EXTRA FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_controlled_file_preview_view_session' ORDER BY ORDINAL_POSITION;")
        names, values = [], []
        for row in rows.splitlines():
            name, data_type, extra = row.split('\t')
            if 'GENERATED' in extra:
                continue
            names.append('`' + name + '`')
            values.append('17' if data_type in ('bigint', 'int', 'tinyint') else "'2026-11-30 12:34:56.123456'" if data_type == 'datetime' else "'retained'")
        self.sql('INSERT INTO dcc_controlled_file_preview_view_session(' + ','.join(names) + ') VALUES(' + ','.join(values) + ');')
        fields = ','.join(names)
        before = self.sql('SELECT ' + fields + ' FROM dcc_controlled_file_preview_view_session;')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + BALANCE, self.preflight(BALANCE))
        self.assertIn('DATABASE_CONTRACT_FAIL:', self.contract('dcc-preview-reading-balance'))
        self.apply(BALANCE)
        self.assertEqual(before, self.sql('SELECT ' + fields + ' FROM dcc_controlled_file_preview_view_session;'))
        self.assertEqual('0', self.sql('SELECT accumulated_remainder_micros FROM dcc_controlled_file_preview_view_session;'))
        self.assertEqual('DATABASE_CONTRACT_PASS:dcc-preview-reading-balance', self.contract('dcc-preview-reading-balance'))
        self.assertIn('TARGET_PREFLIGHT_BLOCKED:', self.preflight(BALANCE))
        self.sql('UPDATE dcc_controlled_file_preview_view_session SET accumulated_remainder_micros=999999;')
        for value in ('-1', '1000000'):
            self.assertIn('chk_dcc_preview_remainder_micros', self.sql('UPDATE dcc_controlled_file_preview_view_session SET accumulated_remainder_micros=' + value + ';', rejected=True))
        self.sql('ALTER TABLE dcc_controlled_file_preview_view_session ALTER CHECK chk_dcc_preview_remainder_micros NOT ENFORCED;')
        self.assertIn('DATABASE_CONTRACT_FAIL:', self.contract('dcc-preview-reading-balance'))

    def menu_fixture(self):
        source = (ROOT / 'ruoyi-vue-pro.sql').read_text('utf8')
        for table in ('system_menu', 'system_role', 'system_role_menu', 'system_tenant_package'):
            ddl = re.search(r'CREATE TABLE `' + table + r'`.*?;\n', source, re.S).group()
            self.sql(ddl)
        self.sql("""
INSERT INTO system_menu(id,name,type,parent_id,component,permission,sort) VALUES
 (10,'root',1,0,NULL,'',1),(11,'directory',1,10,NULL,'',1),
 (12,'craft',2,11,'mes/pro/craft/index','mes:pro-craft:query',50),
 (13,'query',3,11,NULL,'mes:pro-process-pool-team-leader:query',51),
 (14,'maintain',3,11,NULL,'mes:pro-process-pool-team-leader:maintain',52);
INSERT INTO system_role(id,name,code,sort,status,type,tenant_id) VALUES
 (1,'reader','reader',1,0,2,1),(2,'outsider','outsider',2,0,2,2);
INSERT INTO system_role_menu(role_id,menu_id,tenant_id) VALUES(1,13,1);
INSERT INTO system_tenant_package(id,name,status,menu_ids) VALUES(1,'reader',0,'[13]'),(2,'outsider',0,'[14]');
""")

    def test_menu_preflight_and_grants_follow_existing_readers(self):
        self.menu_fixture()
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MENU, self.preflight(MENU))
        self.apply(MENU)
        self.assertEqual('2026113001\n12', self.sql("SELECT id FROM system_menu WHERE parent_id=11 AND type=2 ORDER BY sort;"))
        self.assertEqual('10\n11\n2026113001', self.sql('SELECT menu_id FROM system_role_menu WHERE menu_id<>13 ORDER BY menu_id;'))
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM system_role_menu WHERE role_id=2 OR menu_id=14;'))
        self.assertEqual('[14]', self.sql('SELECT menu_ids FROM system_tenant_package WHERE id=2;'))
        self.assertEqual('1', self.sql("SELECT JSON_LENGTH(menu_ids)=4 AND JSON_CONTAINS(menu_ids,'[10,11,13,2026113001]') FROM system_tenant_package WHERE id=1;"))
        before = self.sql('SELECT * FROM system_menu; SELECT * FROM system_role_menu; SELECT * FROM system_tenant_package;')
        self.apply(MENU)
        self.assertEqual(before, self.sql('SELECT * FROM system_menu; SELECT * FROM system_role_menu; SELECT * FROM system_tenant_package;'))
        for invalid in ("'null'", "'{}'", "'invalid'"):
            self.sql('UPDATE system_tenant_package SET menu_ids=' + invalid + ' WHERE id=1;')
            self.assertIn(':INVALID_PACKAGE_SCOPE', self.preflight(MENU))
        self.sql("UPDATE system_tenant_package SET menu_ids='[13]' WHERE id=1; UPDATE system_menu SET component=NULL WHERE id=2026113001;")
        self.assertIn(':MENU_IDENTITY_OR_ORDER', self.preflight(MENU))


if __name__ == '__main__':
    unittest.main(verbosity=2)
