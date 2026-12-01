"""Check pick-source DDL admission and runtime schema in task-owned MySQL, not E2E."""
import re
import unittest

from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT

MID = '20261201_mes_active_order_pick_source'
CONTRACT = 'mes-active-order-pick-source'
ORDER = 'mes_pro_process_pool_active_order'
HISTORY = 'mes_pro_active_order_pick_revision'
BINDING = ORDER + '_pick_list_binding'


class PickSourceMysqlTest(ReleaseAdmissionMysqlTest):
    def fixture(self):
        source = (ROOT / '20260731_mes_process_pool_team_leader_p1_runtime_config.sql').read_text('utf8')
        self.sql(re.search(r'CREATE TABLE IF NOT EXISTS `' + ORDER + r'`.*?;\n', source, re.S).group())
        self.sql('ALTER TABLE ' + ORDER + ' ADD COLUMN version int NOT NULL DEFAULT 0;')
        self.apply('20260822_mes_active_order_pick_list_binding')
        self.apply('20260903_mes_active_order_multiple_pick_list_binding')
        self.sql("INSERT INTO " + ORDER + "(id,leader_user_id,work_order_id,active_status,joined_at,remark,tenant_id,version) "
                 "VALUES(17,18,19,'ACTIVE','2026-11-30 12:34:56','保留原订单',20,3);")

    def test_preserves_orders_and_requires_runtime_shape(self):
        self.fixture()
        fields = self.sql("SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY ORDINAL_POSITION) FROM information_schema.COLUMNS "
                          "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='" + ORDER + "';")
        old_query = 'SELECT ' + fields + ' FROM ' + ORDER + ';'
        before = self.sql(old_query)
        self.assertEqual('DATABASE_CONTRACT_FAIL:' + CONTRACT, self.contract(CONTRACT))
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual(before, self.sql(old_query))
        self.assertEqual('1\t0', self.sql('SELECT pick_selection_json IS NULL,pick_source_referenced+0 FROM ' + ORDER + ';'))
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM ' + HISTORY + ';'))
        self.assertEqual('DATABASE_CONTRACT_PASS:' + CONTRACT, self.contract(CONTRACT))
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(MID))
        self.assertIn('Duplicate column', self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True))
        self.assertEqual(before, self.sql(old_query))
        # Revision identity is per tenant/order; repeated identities must fail.
        self.sql("INSERT INTO " + HISTORY + " VALUES(20,17,1,'{\"material\":\"批号🌱\"}'),(21,17,1,'{}');")
        self.assertIn('Duplicate entry', self.sql("INSERT INTO " + HISTORY + " VALUES(20,17,1,'{}');", rejected=True))
        self.assertEqual('DATABASE_CONTRACT_PASS:' + CONTRACT, self.contract(CONTRACT))
        self.sql('ALTER TABLE ' + ORDER + " ALTER COLUMN pick_source_referenced SET DEFAULT b'1';")
        self.assertEqual('DATABASE_CONTRACT_FAIL:' + CONTRACT, self.contract(CONTRACT))
        self.sql('ALTER TABLE ' + ORDER + " ALTER COLUMN pick_source_referenced SET DEFAULT b'0';")
        self.sql('ALTER TABLE ' + HISTORY + ' DROP PRIMARY KEY;')
        self.assertEqual('DATABASE_CONTRACT_FAIL:' + CONTRACT, self.contract(CONTRACT))

    def test_existing_targets_are_not_adopted(self):
        self.fixture()
        for name, definition in (('pick_selection_json', 'mediumtext'), ('pick_source_referenced', 'bit')):
            with self.subTest(column=name):
                self.sql('ALTER TABLE ' + ORDER + ' ADD COLUMN ' + name + ' ' + definition + ';')
                self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(MID))
                self.sql('ALTER TABLE ' + ORDER + ' DROP COLUMN ' + name + ';')
        self.sql('CREATE TABLE ' + HISTORY + '(unknown_id int);')
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(MID))
        self.sql('DROP TABLE ' + HISTORY + '; CREATE VIEW ' + HISTORY + ' AS SELECT 1 AS unknown_id;')
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(MID))

    def test_source_shape_and_inherited_defaults_are_required(self):
        self.assertIn(':SOURCE_SHAPE', self.preflight(MID))
        self.fixture()
        check = (ROOT / 'target-preflight' / (MID + '.preflight.sql')).read_text('utf8')
        self.assertIn(':TARGET_DEFAULTS', self.sql("SET SESSION default_storage_engine='MyISAM'; START TRANSACTION READ ONLY;\n" + check + '\nCOMMIT;'))
        self.sql('ALTER DATABASE fixture CHARACTER SET latin1;')
        self.assertIn(':TARGET_DEFAULTS', self.preflight(MID))
        self.sql('ALTER DATABASE fixture CHARACTER SET utf8mb4;')
        self.sql('ALTER TABLE ' + ORDER + ' MODIFY COLUMN version int NULL;')
        self.assertIn(':SOURCE_SHAPE', self.preflight(MID))
        self.sql('ALTER TABLE ' + ORDER + ' MODIFY COLUMN version int NOT NULL DEFAULT 0;')
        self.sql('ALTER TABLE ' + BINDING + ' ADD UNIQUE INDEX uk_active_order_pick_binding_active(tenant_id,active_order_id,deleted);')
        self.assertIn(':BINDING_PREREQUISITE', self.preflight(MID))
        self.sql('ALTER TABLE ' + BINDING + ' DROP INDEX uk_active_order_pick_binding_active, DROP INDEX uk_active_order_pick_binding_pick_list;')
        self.assertIn(':BINDING_PREREQUISITE', self.preflight(MID))


if __name__ == '__main__':
    suite = unittest.TestSuite(PickSourceMysqlTest(name) for name in (
        'test_preserves_orders_and_requires_runtime_shape', 'test_existing_targets_are_not_adopted',
        'test_source_shape_and_inherited_defaults_are_required'))
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    raise SystemExit(not result.wasSuccessful())
