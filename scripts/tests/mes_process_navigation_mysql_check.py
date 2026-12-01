"""Verify menu moves and grant boundaries in task-owned isolated MySQL, not E2E."""
import re
import unittest

from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT

MID = '20261201_mes_process_navigation_grouping'


class NavigationMysqlTest(ReleaseAdmissionMysqlTest):
    def navigation_fixture(self):
        source = (ROOT / 'ruoyi-vue-pro.sql').read_text('utf8')
        for table in ('system_menu', 'system_role_menu', 'system_tenant_package'):
            self.sql(re.search(r'CREATE TABLE `' + table + r'`.*?;\n', source, re.S).group())
        self.sql("""
INSERT INTO system_menu(id,name,type,parent_id,path,component,sort) VALUES
 (900220,'eDHR',1,0,'/mes/edhr-batch-processing','',1),
 (991514,'工序管理',1,900220,'/mes/edhr-process-settings','',3),
 (991515,'工艺流程',1,900220,'/mes/edhr-process-routes','',4),
 (991516,'生产执行',1,900220,'/mes/edhr-production-execution','',5),
 (5720,'工艺流程',2,991515,'/mes/pro/route','mes/pro/route/index',20),
 (5710,'工序设置',2,991514,'/mes/pro/process','mes/pro/process/index',40),
 (42,'生产工艺管理',2,991514,'/mes/pro/craft','mes/pro/craft/index',51),
 (2026113001,'损耗原因',2,991514,'/mes/pro/loss-reason','mes/pro/lossreason/index',50),
 (605071316,'生产放行',2,991516,'/mes/pro/production-release/pqc','mes/pro/production-release/PqcProductionReleasePage',50),
 (605071315,'unrelated',3,6807,'','',91),
 (99,'next',2,991516,'/next','next/index',51);
INSERT INTO system_role_menu(role_id,menu_id,tenant_id) VALUES
 (1,5720,1),(2,2026113001,2),(3,99,3);
INSERT INTO system_tenant_package(id,name,status,menu_ids) VALUES
 (1,'route',0,'[5720]'),(2,'loss',0,'[2026113001]'),(3,'outsider',0,'[99]');
""")

    def test_navigation_grouping(self):
        self.navigation_fixture()
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual('6807\t91', self.sql('SELECT parent_id,sort FROM system_menu WHERE id=605071315;'))
        self.assertEqual('5720\n42\n5710', self.sql(
            'SELECT id FROM system_menu WHERE parent_id=991514 ORDER BY sort;'))
        self.assertEqual('605071316\n2026113001\n99', self.sql(
            'SELECT id FROM system_menu WHERE parent_id=991516 ORDER BY sort;'))
        self.assertEqual('5720\n900220\n991514', self.sql(
            'SELECT menu_id FROM system_role_menu WHERE role_id=1 ORDER BY menu_id;'))
        self.assertEqual('900220\n991516\n2026113001', self.sql(
            'SELECT menu_id FROM system_role_menu WHERE role_id=2 ORDER BY menu_id;'))
        self.assertEqual('99', self.sql('SELECT menu_id FROM system_role_menu WHERE role_id=3;'))
        self.assertEqual('1\n1\n1', self.sql("""
SELECT JSON_CONTAINS(menu_ids,'[5720,900220,991514]') AND JSON_LENGTH(menu_ids)=3 FROM system_tenant_package WHERE id=1;
SELECT JSON_CONTAINS(menu_ids,'[2026113001,900220,991516]') AND JSON_LENGTH(menu_ids)=3 FROM system_tenant_package WHERE id=2;
SELECT menu_ids='[99]' FROM system_tenant_package WHERE id=3;
"""))
        snapshot = 'SELECT * FROM system_menu ORDER BY id; SELECT * FROM system_role_menu ORDER BY id; SELECT * FROM system_tenant_package ORDER BY id;'
        before = self.sql(snapshot)
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual(before, self.sql(snapshot), 'Repeat execution must not drift order or grants')

    def test_invalid_prerequisites_do_not_move_menus(self):
        self.navigation_fixture()
        self.sql("UPDATE system_tenant_package SET menu_ids='invalid' WHERE id=1;")
        self.assertIn(':INVALID_PACKAGE_SCOPE', self.preflight(MID))
        self.assertIn('Invalid tenant package', self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True))
        self.assertEqual('991515', self.sql('SELECT parent_id FROM system_menu WHERE id=5720;'))
        self.sql("UPDATE system_tenant_package SET menu_ids='[5720]' WHERE id=1; UPDATE system_menu SET component='wrong' WHERE id=605071316;")
        self.assertIn(':PAGE_IDENTITY', self.preflight(MID))
        self.assertIn('menu missing or changed', self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True))
        self.assertEqual('991514', self.sql('SELECT parent_id FROM system_menu WHERE id=2026113001;'))

    def test_preflight_rejects_changed_directories_pages_and_package_shapes(self):
        self.navigation_fixture()
        self.assertIn('cannot be null', self.sql('UPDATE system_tenant_package SET menu_ids=NULL WHERE id=1;', rejected=True))
        for value in ("'null'", "'{}'", "'invalid'"):
            with self.subTest(package=value):
                self.sql('UPDATE system_tenant_package SET menu_ids=' + value + ' WHERE id=1;')
                self.assertIn(':INVALID_PACKAGE_SCOPE', self.preflight(MID))
        self.sql("UPDATE system_tenant_package SET menu_ids='[5720]' WHERE id=1;")
        self.sql('UPDATE system_menu SET status=1 WHERE id=991514;')
        self.assertIn(':DIRECTORY_IDENTITY', self.preflight(MID))
        self.sql('UPDATE system_menu SET status=0 WHERE id=991514; UPDATE system_menu SET parent_id=0 WHERE id=5720;')
        self.assertIn(':PAGE_IDENTITY', self.preflight(MID))
        self.sql('UPDATE system_menu SET parent_id=991515 WHERE id=5720;')
        self.sql("INSERT INTO system_menu(id,name,type,parent_id,path,component,sort) "
                 "VALUES(43,'duplicate craft',2,991514,'/mes/pro/craft','mes/pro/craft/index',52);")
        self.assertIn(':PAGE_IDENTITY', self.preflight(MID))


if __name__ == '__main__':
    suite = unittest.TestSuite(NavigationMysqlTest(name) for name in (
        'test_navigation_grouping', 'test_invalid_prerequisites_do_not_move_menus',
        'test_preflight_rejects_changed_directories_pages_and_package_shapes'))
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    raise SystemExit(not result.wasSuccessful())
