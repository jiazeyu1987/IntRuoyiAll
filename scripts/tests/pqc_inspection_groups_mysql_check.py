"""Verify group migration against MySQL in a task-owned, network-isolated container."""
import subprocess
import time
import unittest
import uuid
from pathlib import Path

MIGRATION = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql/20261204_mes_pqc_inspection_groups.sql'


class PqcInspectionGroupsMysqlTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.owner = 'pqc-inspection-groups'
        cls.container = cls.owner + '-' + uuid.uuid4().hex[:10]
        cls.command(['docker', 'run', '-d', '--name', cls.container, '--network', 'none',
                     '--label', 'codex.task=' + cls.owner, '--tmpfs', '/var/lib/mysql:rw',
                     '-e', 'MYSQL_ROOT_PASSWORD=' + uuid.uuid4().hex, 'mysql:8.0.39'])
        cls.addClassCleanup(cls.cleanup)
        deadline = time.monotonic() + 180
        while True:
            result = subprocess.run(cls.mysql_args() + ['-e', 'SELECT 1'], capture_output=True, timeout=20)
            if result.returncode == 0 and result.stdout.strip() == b'1':
                break
            if time.monotonic() >= deadline:
                raise RuntimeError('Task-owned MySQL did not become ready')
            time.sleep(2)

    @classmethod
    def mysql_args(cls):
        return ['docker', 'exec', '-i', cls.container, 'sh', '-c',
                'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --protocol=TCP --host=127.0.0.1 '
                '--batch --raw --skip-column-names --default-character-set=utf8mb4 "$@"', 'mysql']

    @classmethod
    def command(cls, args, **kwargs):
        result = subprocess.run(args, capture_output=True, timeout=90, **kwargs)
        if result.returncode:
            raise AssertionError(result.stderr.decode('utf8', errors='replace'))
        return result.stdout.decode('utf8').strip()

    @classmethod
    def cleanup(cls):
        owner = cls.command(['docker', 'inspect', '--format', '{{ index .Config.Labels "codex.task" }}', cls.container])
        if owner != cls.owner:
            raise AssertionError('Container ownership changed')
        cls.command(['docker', 'rm', '-f', cls.container])

    def sql(self, sql, rejected=False):
        result = subprocess.run(self.mysql_args(), input=sql.encode('utf8'), capture_output=True, timeout=90)
        if rejected:
            self.assertNotEqual(0, result.returncode)
            return result.stderr.decode('utf8', errors='replace')
        if result.returncode:
            raise AssertionError(result.stderr.decode('utf8', errors='replace'))
        return result.stdout.decode('utf8').strip()

    def test_migration_preserves_history_and_separates_unique_identities(self):
        self.sql('''CREATE DATABASE fixture; USE fixture;
CREATE TABLE mes_pqc_inspection_task (
 id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL, active_order_id BIGINT NOT NULL,
 route_process_id BIGINT NULL, regulation_version_id BIGINT NOT NULL, qa_process_id BIGINT NOT NULL,
 qa_item_code VARCHAR(64) NOT NULL, inspection_rule_key VARCHAR(32) NOT NULL,
 business_date DATE NOT NULL, shift_code VARCHAR(32) NOT NULL, round_no INT NOT NULL,
 deleted BIT NOT NULL DEFAULT 0, inspection_item_plan_json JSON NULL,
 submitted_event_id BIGINT NULL, submitted_content_hash VARCHAR(64) NULL,
 qa_stage_active_order_id BIGINT GENERATED ALWAYS AS
  (CASE WHEN inspection_item_plan_json IS NOT NULL THEN active_order_id ELSE NULL END) STORED,
 UNIQUE KEY uk_mes_pqc_task_process_item_rule_identity
  (tenant_id,active_order_id,route_process_id,regulation_version_id,qa_process_id,qa_item_code,inspection_rule_key,business_date,shift_code,round_no,deleted),
 UNIQUE KEY uk_mes_pqc_order_qa_stage
  (tenant_id,qa_stage_active_order_id,regulation_version_id,qa_process_id,inspection_rule_key,business_date,shift_code,round_no,deleted),
 UNIQUE KEY uk_mes_pqc_task_submitted_event (tenant_id,submitted_event_id,deleted)
);
INSERT INTO mes_pqc_inspection_task(id,tenant_id,active_order_id,regulation_version_id,qa_process_id,
 qa_item_code,inspection_rule_key,business_date,shift_code,round_no,inspection_item_plan_json,
 submitted_event_id,submitted_content_hash)
 VALUES(1,1,10,20,30,'','FIRST','2026-12-04','FIRST',1,JSON_OBJECT('appearance',2),99,'original');''')
        before = self.sql('USE fixture; SELECT id,submitted_event_id,submitted_content_hash,inspection_item_plan_json FROM mes_pqc_inspection_task;')
        migration = 'USE fixture;\n' + MIGRATION.read_text('utf8')
        self.sql(migration)
        self.sql(migration)
        self.assertEqual(before, self.sql('USE fixture; SELECT id,submitted_event_id,submitted_content_hash,inspection_item_plan_json FROM mes_pqc_inspection_task;'))
        self.assertEqual('1', self.sql('USE fixture; SELECT inspection_group_no FROM mes_pqc_inspection_task;'))
        insert = '''USE fixture; INSERT INTO mes_pqc_inspection_task(id,tenant_id,active_order_id,
 regulation_version_id,qa_process_id,qa_item_code,inspection_rule_key,business_date,shift_code,
 round_no,inspection_item_plan_json,inspection_group_no)
 VALUES({id},1,10,20,30,'','FIRST','2026-12-04','FIRST',1,JSON_OBJECT('appearance',2),{group});'''
        self.sql(insert.format(id=2, group=2))
        self.assertIn('uk_mes_pqc_order_qa_stage', self.sql(insert.format(id=3, group=2), rejected=True))
        self.assertIn('chk_mes_pqc_inspection_group', self.sql(insert.format(id=4, group=0), rejected=True))
        self.assertIn('uk_mes_pqc_task_submitted_event', self.sql('USE fixture; UPDATE mes_pqc_inspection_task SET submitted_event_id=99 WHERE id=2;', rejected=True))
        self.sql('USE fixture; UPDATE mes_pqc_inspection_task SET deleted=1 WHERE id=2;')
        self.assertEqual('2', self.sql('USE fixture; SELECT MAX(inspection_group_no) FROM mes_pqc_inspection_task WHERE active_order_id=10;'))
        self.sql(insert.format(id=3, group=3))
        self.assertEqual('1\t1\n2\t2\n3\t3', self.sql('USE fixture; SELECT id,inspection_group_no FROM mes_pqc_inspection_task ORDER BY id;'))


if __name__ == '__main__':
    unittest.main()
