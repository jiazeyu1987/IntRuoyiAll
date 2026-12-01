"""Verify forward navigation grants in an isolated task-owned MySQL instance."""
import re
import unittest

from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT


class OperationLogNavigationTest(ReleaseAdmissionMysqlTest):
    def test_existing_in_process_reader_gets_navigation_only_and_rerun_is_safe(self):
        schema = (ROOT / 'ruoyi-vue-pro.sql').read_text(encoding='utf8')
        for table in ('system_menu', 'system_role', 'system_role_menu', 'system_tenant_package'):
            self.sql(re.search(r'CREATE TABLE `' + table + r'`.*?;\n', schema, re.S).group())
        self.sql("""
INSERT INTO system_menu(id,name,type,parent_id,component,permission) VALUES
 (10,'System',1,0,'',''),(11,'Logs',2,10,'system/operatelog/index',''),
 (12,'In process',2,0,'mes/pro/in-process-order/index','mes:pro-in-process-order:query'),
 (13,'System data',3,11,'','system:operate-log:query'),(14,'Other',2,0,'other','other:query');
INSERT INTO system_role(id,name,code,sort,status,type,tenant_id) VALUES
 (1,'Reader','reader',1,0,2,1),(2,'Other','other',2,0,2,2);
INSERT INTO system_role_menu(role_id,menu_id,tenant_id) VALUES (1,12,1),(2,14,2);
INSERT INTO system_tenant_package(id,name,menu_ids) VALUES (1,'Reader','[12]'),(2,'Other','[14]');
""")
        self.apply('20261112_unified_operation_log_navigation')
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM system_role_menu WHERE menu_id=11;'))
        for _ in range(2):
            self.apply('20261201_operation_log_in_process_navigation')
            self.assertEqual('10,11,12', self.sql('SELECT GROUP_CONCAT(menu_id ORDER BY menu_id) FROM system_role_menu WHERE role_id=1 AND tenant_id=1;'))
            self.assertEqual('14', self.sql('SELECT GROUP_CONCAT(menu_id) FROM system_role_menu WHERE role_id=2;'))
            self.assertEqual('0', self.sql('SELECT COUNT(*) FROM system_role_menu WHERE menu_id=13;'))
            self.assertEqual('1', self.sql("SELECT JSON_CONTAINS(menu_ids,'11') FROM system_tenant_package WHERE id=1;"))
            self.assertEqual('0', self.sql("SELECT JSON_CONTAINS(menu_ids,'13') FROM system_tenant_package WHERE id=1;"))
            self.assertEqual('[14]', self.sql('SELECT menu_ids FROM system_tenant_package WHERE id=2;'))


if __name__ == '__main__':
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(OperationLogNavigationTest)
    # Only this migration's case; inherited release checks are outside this task.
    suite = unittest.TestSuite(test for test in suite if test._testMethodName.startswith('test_existing_'))
    raise SystemExit(not unittest.TextTestRunner(verbosity=2).run(suite).wasSuccessful())
