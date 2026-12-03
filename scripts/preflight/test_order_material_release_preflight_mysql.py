"""Run the material registration admission against isolated real MySQL schemas."""
import json
import subprocess
import unittest
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
MID = '20261203_mes_order_material_registration'


def mysql(query, database=None):
    command = ['docker', 'exec', '-i', 'int-ruoyi-mysql', 'sh', '-lc',
               'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot '
               '--default-character-set=utf8mb4 --batch --skip-column-names'
               + (' ' + database if database else '')]
    result = subprocess.run(command, input=query, text=True, encoding='utf-8',
                            capture_output=True, timeout=30)
    if result.returncode:
        raise AssertionError('Task schema MySQL command failed: ' + result.stderr)
    return result.stdout.strip()


class MaterialAdmissionTest(unittest.TestCase):
    def setUp(self):
        self.database = 'material_admission_' + uuid.uuid4().hex[:12]
        mysql('CREATE DATABASE `' + self.database + '` CHARACTER SET utf8mb4;')
        self.addCleanup(mysql, 'DROP DATABASE `' + self.database + '`;')
        self.preflight = (ROOT / 'target-preflight' / (MID + '.preflight.sql')).read_text(encoding='utf-8')

    def source_table(self):
        mysql('''CREATE TABLE mes_pro_process_pool_active_order (
          id bigint NOT NULL PRIMARY KEY, tenant_id bigint NOT NULL,
          pick_selection_json mediumtext NULL, pick_source_referenced bit(1) NOT NULL
        ) ENGINE=InnoDB;''', self.database)

    def verdict(self):
        return mysql(self.preflight, self.database)

    def test_admits_once_and_refuses_existing_target_without_mutation(self):
        self.source_table()
        before = mysql('SHOW TABLES;', self.database)
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.verdict())
        self.assertEqual(before, mysql('SHOW TABLES;', self.database))
        mysql((ROOT / (MID + '.sql')).read_text(encoding='utf-8'), self.database)
        self.assertEqual('TARGET_PREFLIGHT_BLOCKED:' + MID + ':TARGET_ALREADY_EXISTS', self.verdict())

    def test_missing_or_incompatible_source_is_blocked(self):
        self.assertEqual('TARGET_PREFLIGHT_BLOCKED:' + MID + ':SOURCE_SHAPE', self.verdict())
        self.source_table()
        mysql('ALTER TABLE mes_pro_process_pool_active_order DROP COLUMN pick_selection_json;', self.database)
        self.assertEqual('TARGET_PREFLIGHT_BLOCKED:' + MID + ':SOURCE_SHAPE', self.verdict())

    def test_unsafe_target_defaults_are_blocked(self):
        self.source_table()
        mysql('ALTER DATABASE `' + self.database + '` CHARACTER SET latin1;', self.database)
        self.assertEqual('TARGET_PREFLIGHT_BLOCKED:' + MID + ':TARGET_DEFAULTS', self.verdict())

    def test_migrations_are_unique_forward_inputs(self):
        migrations = json.loads((ROOT / 'release-sources.json').read_text(encoding='utf-8'))['migrations']
        for name in (MID, '20261203_mes_schedule_order_optional_promise_date'):
            self.assertEqual(1, migrations.count(name + '.sql'))


if __name__ == '__main__':
    unittest.main()
