"""Verify immutable release bytes and new admission checks in isolated MySQL."""
import hashlib
import json
import unittest

from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT

BASE = '20261202_bpm_lifecycle_handover'
DOMAINS = BASE + '_domains'
COMMON = '20261202_system_tenant_common_menu'
NAVIGATION = '20261202_mes_process_navigation_permission_identity'


class ReleaseHistoryTest(unittest.TestCase):
    def test_sealed_navigation_and_preflight_bytes_are_preserved(self):
        sealed = {
            '20261201_mes_process_navigation_grouping.sql': 'd4c560ce44c804bd6416a647151d712038695671d5cc7abda80dd5919819fb3e',
            'target-preflight/20261201_mes_process_navigation_grouping.preflight.sql': '1e6b6d884cd6bdacca553e43c5cd8a4539fd781c9b458a7fcd1e413541efec63',
        }
        for path, expected in sealed.items():
            # The sealed Windows package uses CRLF; also compare Git LF checkouts identically.
            packaged = (ROOT / path).read_bytes().replace(b'\r\n', b'\n').replace(b'\n', b'\r\n')
            self.assertEqual(expected, hashlib.sha256(packaged).hexdigest(), path)

    def test_new_sources_are_registered_with_readonly_preflights(self):
        catalog = json.loads((ROOT / 'release-sources.json').read_text('utf8'))
        for mid in (BASE, DOMAINS, COMMON, NAVIGATION):
            self.assertEqual(1, catalog['migrations'].count(mid + '.sql'))
            self.assertTrue((ROOT / 'target-preflight' / (mid + '.preflight.sql')).is_file())
            self.assertIn('requiresTargetPreflight=true', (ROOT / (mid + '.sql')).read_text('utf8').splitlines()[0])
        header = (ROOT / (NAVIGATION + '.sql')).read_text('utf8').splitlines()[0]
        self.assertIn('supersedes=20261201_mes_process_navigation_grouping;', header)
        self.assertIn('requiresTargetPreflight=true', header)


class HandoverAdmissionMysqlTest(ReleaseAdmissionMysqlTest):
    def test_fresh_chain_and_historical_rows(self):
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + BASE, self.preflight(BASE))
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + DOMAINS, self.preflight(DOMAINS))
        self.apply(BASE)
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(BASE))
        columns = 'id,tenant_id,task_id,task_name,process_instance_id,previous_user_id,previous_name,recipient_id,recipient_name,document_type,document_no,reason,actor_id,create_time'
        self.sql("INSERT INTO bpm_lifecycle_handover (" + columns + ") VALUES (1,2,'task','Task','process',3,'Previous',4,'Recipient','TRANSFER','doc','Reason',5,'2026-12-01 12:34:56');")
        before = self.sql('SELECT ' + columns + ' FROM bpm_lifecycle_handover;')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + DOMAINS, self.preflight(DOMAINS))
        self.apply(DOMAINS)
        self.assertEqual(before, self.sql('SELECT ' + columns + ' FROM bpm_lifecycle_handover;'))
        self.assertEqual('BPM', self.sql('SELECT source_type FROM bpm_lifecycle_handover;'))
        self.assertEqual('YES', self.sql("SELECT IS_NULLABLE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover' AND COLUMN_NAME='process_instance_id';"))
        self.assertIn(':SOURCE_SHAPE_OR_TARGET_COLLISION', self.preflight(DOMAINS))

    def test_handover_rejects_views_partial_targets_and_source_drift(self):
        self.sql('CREATE VIEW bpm_lifecycle_handover AS SELECT 1 AS id;')
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(BASE))
        self.assertIn(':SOURCE_SHAPE_OR_TARGET_COLLISION', self.preflight(DOMAINS))
        self.sql('DROP VIEW bpm_lifecycle_handover;')
        for mutation in (
            'ADD COLUMN source_type VARCHAR(24) NOT NULL DEFAULT \'BPM\'',
            'MODIFY COLUMN process_instance_id VARCHAR(64) NULL',
            'MODIFY COLUMN task_name VARCHAR(128) NOT NULL',
            'DROP INDEX idx_recipient',
        ):
            with self.subTest(mutation=mutation):
                self.apply(BASE)
                self.sql('ALTER TABLE bpm_lifecycle_handover ' + mutation + ';')
                self.assertIn(':SOURCE_SHAPE_OR_TARGET_COLLISION', self.preflight(DOMAINS))
                self.sql('DROP TABLE bpm_lifecycle_handover;')

    def test_common_permissions_start_empty_and_reject_collisions(self):
        self.assertIn(':MISSING_PERMISSION_RECEIPT', self.preflight(COMMON))
        self.sql('CREATE TABLE system_permission_command_receipt (id BIGINT PRIMARY KEY);')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + COMMON, self.preflight(COMMON))
        self.apply(COMMON)
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM system_tenant_common_menu;'))
        self.sql('INSERT INTO system_tenant_common_menu VALUES (1,10),(2,10);')
        before = self.sql('SELECT * FROM system_tenant_common_menu ORDER BY tenant_id,menu_id;')
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(COMMON))
        self.assertEqual(before, self.sql('SELECT * FROM system_tenant_common_menu ORDER BY tenant_id,menu_id;'))
        self.assertIn('Duplicate entry', self.sql('INSERT INTO system_tenant_common_menu VALUES (1,10);', rejected=True))


if __name__ == '__main__':
    suite = unittest.TestSuite(unittest.defaultTestLoader.loadTestsFromTestCase(ReleaseHistoryTest))
    suite.addTests(HandoverAdmissionMysqlTest(name) for name in (
        'test_fresh_chain_and_historical_rows',
        'test_handover_rejects_views_partial_targets_and_source_drift',
        'test_common_permissions_start_empty_and_reject_collisions',
    ))
    raise SystemExit(not unittest.TextTestRunner(verbosity=2).run(suite).wasSuccessful())
