"""Verify receipt admission, historical copy and retry identities in isolated MySQL."""
import re
import unittest
from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT

MID = '20261201_permission_assignment_operate_log'
CONTRACT = 'permission-command-operate-log'
OLD = 'system_gxp_command_receipt'
NEW = 'system_permission_command_receipt'

class PermissionLogMigrationTest(ReleaseAdmissionMysqlTest):
    def setUp(self):
        super().setUp()
        self.apply('20260929_system_permission_command_receipt')
        schema = (ROOT / 'ruoyi-vue-pro.sql').read_text('utf8')
        self.sql(re.search(r'CREATE TABLE `system_operate_log`.*?;\n', schema, re.S).group())
        self.sql("""
INSERT INTO system_gxp_command_receipt VALUES
 (1,1,'system.permission.user-role.assign','SYSTEM_USER:12',_binary'old-request',
  UNHEX(SHA2('old-request',256)),UNHEX(SHA2('payload',256)),JSON_ARRAY('SYSTEM_USER','12','old-request'),
  JSON_OBJECT('actorId','1001'),99,UNHEX(SHA2('event',256)),JSON_OBJECT('kind','VOID'),'2026-11-30 12:34:56.123');
INSERT INTO system_operate_log(id,user_id,type,sub_type,biz_id,extra)
 VALUES(1,1001,'已有日志','保留',12,'历史明细🌱');
""")

    def test_first_and_repeat_application_preserve_history_and_full_details(self):
        fields = 'id,tenant_id,operation_id,subject_id,HEX(source_key),HEX(source_key_sha256),HEX(source_payload_hash),identity_json,source_json,result_json,created_at_utc'
        old_fields = fields + ',audit_event_id,HEX(audit_event_hash)'
        old = self.sql('SELECT ' + old_fields + ' FROM ' + OLD + ';')
        logs = self.sql('SELECT * FROM system_operate_log;')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.assertEqual('DATABASE_CONTRACT_FAIL:' + CONTRACT, self.contract(CONTRACT))
        for _ in range(2):
            self.apply(MID)
            self.assertEqual(old, self.sql('SELECT ' + old_fields + ' FROM ' + OLD + ';'))
            self.assertEqual(logs, self.sql('SELECT * FROM system_operate_log;'))
            self.assertEqual(self.sql('SELECT ' + fields + ' FROM ' + OLD + ';'),
                             self.sql('SELECT ' + fields + ' FROM ' + NEW + ';'))
            self.assertEqual('1', self.sql('SELECT operate_log_id IS NULL FROM ' + NEW + ';'))
            self.assertEqual('DATABASE_CONTRACT_PASS:' + CONTRACT, self.contract(CONTRACT))
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(MID))
        self.sql("UPDATE system_operate_log SET extra=REPEAT('完整明细',2000) WHERE id=1;")
        self.assertEqual('8000', self.sql('SELECT CHAR_LENGTH(extra) FROM system_operate_log;'))
        self.assertIn('Duplicate entry', self.sql('INSERT INTO ' + NEW + ' SELECT 2,tenant_id,operation_id,subject_id,source_key,source_key_sha256,source_payload_hash,identity_json,source_json,NULL,result_json,created_at_utc FROM ' + NEW + ';', rejected=True))
        self.sql('ALTER TABLE ' + NEW + ' DROP INDEX uk_permission_command_source;')
        self.assertEqual('DATABASE_CONTRACT_FAIL:' + CONTRACT, self.contract(CONTRACT))

    def test_preexisting_target_is_not_silently_adopted(self):
        self.sql('CREATE TABLE ' + NEW + '(id bigint);')
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(MID))
        self.sql('DROP TABLE ' + NEW + '; CREATE VIEW ' + NEW + ' AS SELECT 1 AS id;')
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(MID))

    def test_source_drift_blocks_before_copy(self):
        for mutation in (
            'DROP TABLE ' + OLD + ';',
            'ALTER TABLE ' + OLD + ' MODIFY source_key varbinary(128) NOT NULL;',
            'ALTER TABLE ' + OLD + ' DROP INDEX uk_permission_receipt_source;',
            'ALTER TABLE system_operate_log MODIFY extra longtext;',
        ):
            with self.subTest(mutation=mutation):
                self.setUp()
                self.sql(mutation)
                self.assertIn(':SOURCE_SHAPE', self.preflight(MID))

if __name__ == '__main__':
    suite = unittest.TestSuite(PermissionLogMigrationTest(name) for name in (
        'test_first_and_repeat_application_preserve_history_and_full_details',
        'test_preexisting_target_is_not_silently_adopted', 'test_source_drift_blocks_before_copy'))
    raise SystemExit(not unittest.TextTestRunner(verbosity=2).run(suite).wasSuccessful())
