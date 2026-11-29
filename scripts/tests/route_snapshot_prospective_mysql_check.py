"""Run the prospective route identity contract against an isolated local MySQL.

Only synthetic fixtures are written. No application container or server is used.
"""
import hashlib
import json
import subprocess
import time
import unittest
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2] / 'IntRuoyiBackend/sql/mysql'
MID = '20261130_mes_route_snapshot_prospective_contract'


class RouteSnapshotProspectiveCheck(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.owner = 'route-prospective-20261130'
        cls.container = cls.owner + '-' + uuid.uuid4().hex[:10]
        cls.command(['docker', 'run', '-d', '--name', cls.container, '--network', 'none',
                     '--label', 'codex.task=' + cls.owner, '--tmpfs', '/var/lib/mysql:rw',
                     '-e', 'MYSQL_ROOT_PASSWORD=' + uuid.uuid4().hex, 'mysql:8.0.39'])
        cls.addClassCleanup(cls.cleanup_container)
        deadline = time.monotonic() + 90
        while True:
            ready = subprocess.run(cls.mysql_args() + ['-e', 'SELECT 1'],
                                   capture_output=True, timeout=5)
            if ready.returncode == 0 and ready.stdout.strip() == b'1':
                break
            if time.monotonic() > deadline:
                raise RuntimeError('Isolated MySQL readiness timed out')
            time.sleep(2)

    @classmethod
    def command(cls, args, **kwargs):
        result = subprocess.run(args, capture_output=True, timeout=90, **kwargs)
        if result.returncode:
            raise AssertionError(result.stderr.decode('utf8', errors='replace'))
        return result.stdout.decode('utf8').strip()

    @classmethod
    def mysql_args(cls):
        return ['docker', 'exec', '-i', cls.container, 'sh', '-c',
                'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --batch --raw '
                '--skip-column-names --default-character-set=utf8mb4 "$@"', 'mysql']

    @classmethod
    def cleanup_container(cls):
        owner = cls.command(['docker', 'inspect', '--format',
                             '{{ index .Config.Labels "codex.task" }}', cls.container])
        if owner != cls.owner:
            raise AssertionError('Temporary MySQL ownership differs')
        cls.command(['docker', 'rm', '-f', cls.container])

    def sql(self, text, rejected=False):
        result = subprocess.run(self.mysql_args(), input=('USE fixture;\n' + text).encode('utf8'),
                                capture_output=True, timeout=90)
        if rejected:
            self.assertNotEqual(0, result.returncode, text)
            return result.stderr.decode('utf8', errors='replace')
        if result.returncode:
            raise AssertionError(result.stderr.decode('utf8', errors='replace'))
        return result.stdout.decode('utf8').strip()

    def fixture(self, nullable=False):
        self.command(self.mysql_args(), input=b'DROP DATABASE IF EXISTS fixture; CREATE DATABASE fixture CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;')
        nullability = 'NULL' if nullable else 'NOT NULL'
        self.sql(f"""
CREATE TABLE system_tenant(id bigint PRIMARY KEY, deleted bit NOT NULL);
INSERT INTO system_tenant VALUES(1,0),(169,1),(170,1),(173,1),(174,1);
CREATE TABLE mes_pro_route_version(
 id bigint PRIMARY KEY, tenant_id bigint, route_id bigint,
 route_snapshot_json longtext,
 route_snapshot_sha256 varchar(64) {nullability},
 route_snapshot_format_version varchar(32) {nullability},
 lifecycle_status varchar(32), active bit, remark varchar(100),
 update_time datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;
CREATE TABLE controlled_content_version_ref(id bigint PRIMARY KEY, payload longtext) ENGINE=InnoDB;
CREATE TABLE controlled_content_transition_audit(id bigint PRIMARY KEY, reason longtext) ENGINE=InnoDB;
INSERT INTO controlled_content_version_ref VALUES(1,'original retained reference');
INSERT INTO controlled_content_transition_audit VALUES(1,'original approved archive audit');
""")
        for i, tenant in enumerate((1, 169, 170, 173, 174, 999), 1):
            # Missing SOP is historical evidence, never converted to an explicit NULL binding.
            snapshot = json.dumps({'routeId': i, 'configSnapshots': {'flowGraph': {'nodes': [
                {'routeProcessId': i, 'processId': i}]}}}, separators=(',', ':'))
            text = "CONVERT(0x" + snapshot.encode().hex() + " USING utf8mb4)"
            identity = "NULL,NULL" if nullable else "'" + 'a' * 64 + "','MES_ROUTE_SNAPSHOT_CANONICAL_V1'"
            self.sql(f"INSERT INTO mes_pro_route_version VALUES({i},{tenant},{i},{text},{identity},'ACTIVE',1,'retained','2026-01-01 00:00:00');")
        self.sql((ROOT / '20261102_mes_route_snapshot_prospective_identity.sql').read_text('utf8'))

    def digest(self):
        rows = self.sql('SELECT * FROM mes_pro_route_version ORDER BY id; '
                        'SELECT * FROM controlled_content_version_ref ORDER BY id; '
                        'SELECT * FROM controlled_content_transition_audit ORDER BY id; '
                        'SELECT * FROM system_tenant ORDER BY id;')
        return hashlib.sha256(rows.encode()).hexdigest()

    def preflight(self):
        return self.sql('START TRANSACTION READ ONLY;\n' +
                        (ROOT / 'target-preflight' / (MID + '.preflight.sql')).read_text('utf8') + '\nCOMMIT;')

    def contract(self):
        return self.sql('START TRANSACTION READ ONLY;\n' +
                        (ROOT / 'database-contracts/mes-route-snapshot-prospective.sql').read_text('utf8') + '\nCOMMIT;')

    def migrate(self, **kwargs):
        return self.sql((ROOT / (MID + '.sql')).read_text('utf8'), **kwargs)

    def test_upgrade_and_repeat_preserve_every_historical_row_and_audit(self):
        for nullable in (False, True):
            with self.subTest(nullable=nullable):
                self.fixture(nullable)
                before = self.digest()
                self.assertIn('TARGET_PREFLIGHT_PASS:', self.preflight())
                if not nullable:
                    self.assertIn('DATABASE_CONTRACT_FAIL:', self.contract())
                for _ in range(2):
                    self.migrate()
                    self.assertEqual(before, self.digest())
                    self.assertIn('DATABASE_CONTRACT_PASS:', self.contract())
                self.assertEqual('2', self.sql("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_route_version' AND COLUMN_NAME IN ('route_snapshot_sha256','route_snapshot_format_version') AND IS_NULLABLE='YES';"))

    def test_new_identity_and_changed_legacy_publication_stay_guarded(self):
        self.fixture(True)
        self.migrate()
        before = self.digest()
        rejected = [
            "INSERT INTO mes_pro_route_version(id,route_snapshot_json) VALUES(100,'{}');",
            "UPDATE mes_pro_route_version SET route_snapshot_json='{}' WHERE id=1;",
            "UPDATE mes_pro_route_version SET route_snapshot_sha256=REPEAT('a',64) WHERE id=1;",
            "UPDATE mes_pro_route_version SET lifecycle_status='DRAFT',active=0 WHERE id=1; UPDATE mes_pro_route_version SET lifecycle_status='ACTIVE',active=1 WHERE id=1;",
        ]
        for statement in rejected[:3]:
            with self.subTest(statement=statement):
                self.assertIn('requires valid JSON and canonical identity', self.sql(statement, rejected=True))
                self.assertEqual(before, self.digest())
        self.sql("UPDATE mes_pro_route_version SET lifecycle_status='DRAFT',active=0 WHERE id=1;")
        self.assertIn('requires valid JSON and canonical identity', self.sql("UPDATE mes_pro_route_version SET lifecycle_status='ACTIVE',active=1 WHERE id=1;", rejected=True))
        for json_value, hash_value, format_value in [('invalid', 'a'*64, 'MES_ROUTE_SNAPSHOT_CANONICAL_V1'), ('{}', 'A'*64, 'MES_ROUTE_SNAPSHOT_CANONICAL_V1'), ('{}', 'g'*64, 'MES_ROUTE_SNAPSHOT_CANONICAL_V1'), ('{}', 'a'*64, 'unknown')]:
            with self.subTest(values=(json_value, hash_value, format_value)):
                self.sql(f"INSERT INTO mes_pro_route_version(id,route_snapshot_json,route_snapshot_sha256,route_snapshot_format_version) VALUES(100,'{json_value}','{hash_value}','{format_value}');", rejected=True)
        self.sql("INSERT INTO mes_pro_route_version(id,route_snapshot_json,route_snapshot_sha256,route_snapshot_format_version) VALUES(100,'{}',REPEAT('a',64),'MES_ROUTE_SNAPSHOT_CANONICAL_V1');")
        self.sql("UPDATE mes_pro_route_version SET remark='historical annotation' WHERE id=2;")
        self.assertEqual('1', self.sql("SELECT route_snapshot_sha256 IS NULL AND route_snapshot_format_version IS NULL FROM mes_pro_route_version WHERE id=2;"))

    def test_unknown_trigger_or_schema_is_blocked_before_ddl(self):
        mutations = [
            'DROP TRIGGER mes_route_snapshot_identity_insert;',
            'DROP TRIGGER mes_route_snapshot_identity_update;',
            "DROP TRIGGER mes_route_snapshot_identity_insert; CREATE TRIGGER mes_route_snapshot_identity_insert BEFORE INSERT ON mes_pro_route_version FOR EACH ROW SET @unsafe=1;",
            "CREATE TRIGGER unexpected BEFORE UPDATE ON mes_pro_route_version FOR EACH ROW SET @unsafe=1;",
            'ALTER TABLE mes_pro_route_version MODIFY route_snapshot_sha256 varchar(128) NOT NULL;',
            "ALTER TABLE mes_pro_route_version MODIFY route_snapshot_sha256 varchar(64) NOT NULL DEFAULT 'unknown';",
            'ALTER TABLE mes_pro_route_version MODIFY route_snapshot_sha256 varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL;',
        ]
        for mutation in mutations:
            with self.subTest(mutation=mutation):
                self.fixture(False)
                self.sql(mutation)
                before = self.digest()
                self.assertIn('TARGET_PREFLIGHT_BLOCKED:', self.preflight())
                self.assertIn('ROUTE_PROSPECTIVE_SCHEMA_OR_TRIGGERS_UNRECOGNIZED', self.migrate(rejected=True))
                self.assertEqual(before, self.digest())
                self.assertEqual('NO', self.sql("SELECT IS_NULLABLE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_route_version' AND COLUMN_NAME='route_snapshot_format_version';"))
                self.assertIn('DATABASE_CONTRACT_FAIL:', self.contract())

    def test_current_contract_rejects_post_migration_drift(self):
        for mutation in ('DROP TRIGGER mes_route_snapshot_identity_update;',
                         'ALTER TABLE mes_pro_route_version MODIFY route_snapshot_sha256 varchar(64) NOT NULL;'):
            with self.subTest(mutation=mutation):
                self.fixture(False)
                self.migrate()
                self.sql(mutation)
                self.assertIn('DATABASE_CONTRACT_FAIL:', self.contract())


if __name__ == '__main__':
    unittest.main(verbosity=2)
