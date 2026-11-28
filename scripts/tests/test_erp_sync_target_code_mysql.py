"""Exercise immutable target-code DDL and admission on isolated real MySQL.

Requires the local mysql:8.0.39 image. No ports, server data or external services.
"""
from pathlib import Path
import shutil
import subprocess
import time
import unittest
import uuid


ROOT = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
MID = '20261129_erp_kingdee_sync_target_admission'
CONTRACT = 'erp-kingdee-sync-target-code'


class TargetCodeMySQLTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.docker = shutil.which('docker')
        if cls.docker is None:
            raise RuntimeError('Docker executable required for real MySQL verification')
        cls.container = 'codex-erp-sync-target-' + uuid.uuid4().hex[:10]
        cls.docker_command('run', '--detach', '--name', cls.container, '--network', 'none',
                '--label', 'intruoyi.task=erp-sync-target-admission-20261129',
                '--tmpfs', '/var/lib/mysql:rw,size=536870912',
                '-e', 'MYSQL_ALLOW_EMPTY_PASSWORD=yes', 'mysql:8.0.39',
                '--innodb-redo-log-capacity=67108864', '--innodb-buffer-pool-size=67108864')
        cls.addClassCleanup(lambda: cls.docker_command('rm', '--force', cls.container))
        for _ in range(100):
            ping = cls.docker_command('exec', cls.container, 'mysqladmin', '-uroot', 'ping', check=False)
            if ping.returncode == 0:
                comm = cls.docker_command('exec', cls.container, 'cat', '/proc/1/comm')
                if comm.stdout.strip() == b'mysqld':
                    break
            time.sleep(.2)
        else:
            raise RuntimeError('Isolated MySQL startup failed')

    @classmethod
    def docker_command(cls, *args, check=True):
        return subprocess.run([cls.docker, *args], check=check,
                              stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=60)

    def sql(self, text, *, fails=False):
        result = subprocess.run([self.docker, 'exec', '-i', self.container,
                                 'mysql', '-uroot', '--batch', '--raw', '--skip-column-names',
                                 '--default-character-set=utf8mb4'],
                                input=('USE fixture;\n' + text).encode(),
                                stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=60)
        self.assertEqual(fails, result.returncode != 0, result.stderr.decode())
        return result.stdout.decode().strip()

    def setUp(self):
        subprocess.run([self.docker, 'exec', self.container, 'mysql', '-uroot', '-e',
                        'DROP DATABASE IF EXISTS fixture; CREATE DATABASE fixture;'],
                       check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=60)
        self.sql((ROOT / '20260612_erp_kingdee_sync_runtime.sql').read_text('utf8'))

    def admission(self, passed):
        pre = self.sql((ROOT / 'target-preflight' / (MID + '.preflight.sql')).read_text('utf8'))
        self.assertEqual(passed, pre == 'TARGET_PREFLIGHT_PASS:' + MID)
        self.sql((ROOT / (MID + '.sql')).read_text('utf8'), fails=not passed)

    def upgrade(self):
        self.admission(True)
        self.sql((ROOT / '20261128_erp_kingdee_sync_target_code.sql').read_text('utf8'))

    def contract(self, passed):
        actual = self.sql((ROOT / 'database-contracts' / (CONTRACT + '.sql')).read_text('utf8'))
        self.assertEqual('DATABASE_CONTRACT_' + ('PASS:' if passed else 'FAIL:') + CONTRACT, actual)

    def test_upgrade_preserves_history_and_accepts_targeted_results(self):
        self.sql("INSERT INTO erp_kingdee_sync_run(sync_type,trigger_type,status,started_at,tenant_id) "
                 "VALUES('PRODUCTION_ORDER','MANUAL',20,'2026-11-28 00:00:00',169)")
        before = self.sql('SELECT id,sync_type,trigger_type,status,started_at,tenant_id FROM erp_kingdee_sync_run')
        self.contract(False)
        self.upgrade()
        self.contract(True)
        self.assertEqual(before, self.sql('SELECT id,sync_type,trigger_type,status,started_at,tenant_id FROM erp_kingdee_sync_run'))
        self.assertEqual('1', self.sql('SELECT COUNT(*) FROM erp_kingdee_sync_run WHERE target_code IS NULL'))
        self.sql("INSERT INTO erp_kingdee_sync_run(sync_type,trigger_type,target_code,status,started_at,tenant_id) "
                 "VALUES('PRODUCTION_ORDER','MANUAL','ORDER-EXACT-001',10,NOW(),169),"
                 "('PRODUCTION_ORDER','MANUAL','ORDER-EXACT-002',30,NOW(),169)")
        self.assertEqual('ORDER-EXACT-001\nORDER-EXACT-002', self.sql('SELECT target_code FROM erp_kingdee_sync_run WHERE target_code IS NOT NULL ORDER BY id'))
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM erp_kingdee_sync_watermark'))
        self.admission(False)  # Never adopt existing DDL without its recorded execution.
        self.sql((ROOT / '20261128_erp_kingdee_sync_target_code.sql').read_text('utf8'), fails=True)

    def test_admission_rejects_missing_or_drifted_dependencies(self):
        for drift in ('DROP TABLE erp_kingdee_sync_run',
                      'ALTER TABLE erp_kingdee_sync_run DROP COLUMN trigger_type',
                      'ALTER TABLE erp_kingdee_sync_run MODIFY trigger_type varchar(64) NOT NULL',
                      'ALTER TABLE erp_kingdee_sync_run DROP INDEX idx_erp_kingdee_sync_run_type_status, DROP INDEX idx_erp_kingdee_sync_run_create_time, DROP COLUMN tenant_id',
                      'ALTER TABLE erp_kingdee_sync_run ENGINE=MyISAM'):
            with self.subTest(drift=drift):
                self.setUp()
                self.sql(drift)
                self.admission(False)

    def test_admission_rejects_partial_or_unrecorded_target_ddl(self):
        for drift in ('ALTER TABLE erp_kingdee_sync_run ADD target_code varchar(100) NULL',
                      'CREATE INDEX idx_erp_sync_run_target ON erp_kingdee_sync_run(tenant_id)',
                      (ROOT / '20261128_erp_kingdee_sync_target_code.sql').read_text('utf8')):
            with self.subTest(drift=drift):
                self.setUp()
                self.sql(drift)
                self.admission(False)

    def test_current_contract_rejects_column_and_index_drift(self):
        for drift in ('ALTER TABLE erp_kingdee_sync_run MODIFY target_code varchar(99) NULL',
                      "ALTER TABLE erp_kingdee_sync_run MODIFY target_code varchar(100) NOT NULL DEFAULT ''",
                      "ALTER TABLE erp_kingdee_sync_run ALTER target_code SET DEFAULT 'guessed'",
                      'DROP INDEX idx_erp_sync_run_target ON erp_kingdee_sync_run',
                      'ALTER TABLE erp_kingdee_sync_run ALTER INDEX idx_erp_sync_run_target INVISIBLE',
                      'ALTER TABLE erp_kingdee_sync_run DROP INDEX idx_erp_sync_run_target, ADD INDEX idx_erp_sync_run_target(sync_type,tenant_id,target_code,deleted)',
                      'ALTER TABLE erp_kingdee_sync_run DROP INDEX idx_erp_sync_run_target, ADD UNIQUE INDEX idx_erp_sync_run_target(tenant_id,sync_type,target_code,deleted)',
                      'ALTER TABLE erp_kingdee_sync_run DROP INDEX idx_erp_sync_run_target, ADD INDEX idx_erp_sync_run_target(tenant_id,sync_type,target_code(20),deleted)',
                      'ALTER TABLE erp_kingdee_sync_run DROP INDEX idx_erp_sync_run_target, ADD INDEX idx_erp_sync_run_target(tenant_id,sync_type,target_code,deleted,id)'):
            with self.subTest(drift=drift):
                self.setUp()
                self.upgrade()
                self.sql(drift)
                self.contract(False)


if __name__ == '__main__':
    unittest.main()
