"""Verify forward navigation grants in an isolated task-owned MySQL instance."""
import re
import unittest

from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT


MID = '20261201_operation_log_in_process_navigation'


class OperationLogNavigationTest(ReleaseAdmissionMysqlTest):
    def navigation_fixture(self):
        schema = (ROOT / 'ruoyi-vue-pro.sql').read_text(encoding='utf8')
        for table in ('system_menu', 'system_role', 'system_role_menu', 'system_tenant_package'):
            self.sql(re.search(r'CREATE TABLE `' + table + r'`.*?;\n', schema, re.S).group())
        self.sql("""
INSERT INTO system_menu(id,name,type,parent_id,component,permission) VALUES
 (10,'System',1,0,'',''),(11,'Logs',2,10,'system/operatelog/index',''),
 (991516,'Production',1,0,'',''),(991510,'History',2,0,'mes/pro/edhr-batch/BatchRecordHistoryPage',''),
 (13,'System data',3,11,'','system:operate-log:query'),(14,'Other',2,0,'other','other:query');
UPDATE system_menu SET path='/mes/edhr-production-execution' WHERE id=991516;
""")
        self.apply('20261027_in_process_order_menu')
        self.sql("""
INSERT INTO system_role(id,name,code,sort,status,type,tenant_id) VALUES
 (1,'Reader','reader',1,0,2,1),(2,'Other','other',2,0,2,2);
INSERT INTO system_role_menu(role_id,menu_id,tenant_id) VALUES (1,991540,1),(2,14,2);
INSERT INTO system_tenant_package(id,name,menu_ids) VALUES (1,'Reader','[991540]'),(2,'Other','[14]');
""")
        self.apply('20261112_unified_operation_log_navigation')
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM system_role_menu WHERE menu_id=11;'))

    def test_existing_in_process_reader_gets_navigation_only_and_rerun_is_safe(self):
        self.navigation_fixture()
        for _ in range(2):
            self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
            self.apply('20261201_operation_log_in_process_navigation')
            self.assertEqual('10,11,991540', self.sql('SELECT GROUP_CONCAT(menu_id ORDER BY menu_id) FROM system_role_menu WHERE role_id=1 AND tenant_id=1;'))
            self.assertEqual('14', self.sql('SELECT GROUP_CONCAT(menu_id) FROM system_role_menu WHERE role_id=2;'))
            self.assertEqual('0', self.sql('SELECT COUNT(*) FROM system_role_menu WHERE menu_id=13;'))
            self.assertEqual('1', self.sql("SELECT JSON_CONTAINS(menu_ids,'11') FROM system_tenant_package WHERE id=1;"))
            self.assertEqual('0', self.sql("SELECT JSON_CONTAINS(menu_ids,'13') FROM system_tenant_package WHERE id=1;"))
            self.assertEqual('[14]', self.sql('SELECT menu_ids FROM system_tenant_package WHERE id=2;'))

    def test_preflight_rejects_invalid_ancestry_packages_and_source_page(self):
        for mutation in (
            'UPDATE system_menu SET parent_id=11 WHERE id=10;',
            'UPDATE system_menu SET parent_id=10000 WHERE id=11;',
            "UPDATE system_menu SET permission='system:operate-log:query' WHERE id=10;",
            "UPDATE system_tenant_package SET menu_ids='invalid' WHERE id=1;",
            "UPDATE system_tenant_package SET menu_ids='{}' WHERE id=1;",
            'UPDATE system_menu SET status=1 WHERE id=991540;',
            "INSERT INTO system_menu(id,name,type,parent_id,component) VALUES(15,'duplicate',2,10,'system/operatelog/index');",
        ):
            with self.subTest(mutation=mutation):
                self.setUp()
                self.navigation_fixture()
                self.sql(mutation)
                self.assertIn('TARGET_PREFLIGHT_BLOCKED:', self.preflight(MID))


if __name__ == '__main__':
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(OperationLogNavigationTest)
    # Only this migration's case; inherited release checks are outside this task.
    suite = unittest.TestSuite(test for test in suite if test._testMethodName in ('test_existing_in_process_reader_gets_navigation_only_and_rerun_is_safe', 'test_preflight_rejects_invalid_ancestry_packages_and_source_page'))
    raise SystemExit(not unittest.TextTestRunner(verbosity=2).run(suite).wasSuccessful())
