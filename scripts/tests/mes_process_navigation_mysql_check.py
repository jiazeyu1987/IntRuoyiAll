"""Replay historical menu migrations before testing grouping in isolated MySQL, not E2E."""
import re
import unittest

from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT

LEGACY_MID = '20261201_mes_process_navigation_grouping'
MID = '20261202_mes_process_navigation_permission_identity'


class NavigationMysqlTest(ReleaseAdmissionMysqlTest):
    def navigation_fixture(self):
        source = (ROOT / 'ruoyi-vue-pro.sql').read_text('utf8')
        for table in ('system_menu', 'system_role', 'system_role_menu', 'system_tenant_package'):
            self.sql(re.search(r'CREATE TABLE `' + table + r'`.*?;\n', source, re.S).group())
        # Bootstrap the unrelated historical leaves from the historical migration's
        # own input identities, never from the new grouping SQL or its preflight.
        lifecycle = (ROOT / '20261026_edhr_lifecycle_directories.sql').read_text('utf8')
        pages = re.search(r'INSERT INTO tmp_edhr_lifecycle_pages VALUES\s*(.*?);', lifecycle, re.S).group(1)
        staging = re.search(r'CREATE TEMPORARY TABLE tmp_edhr_lifecycle_pages\s*\(.*?;', lifecycle, re.S).group()
        self.sql(staging + '\nINSERT INTO tmp_edhr_lifecycle_pages VALUES ' + pages + ';\n'
                 'INSERT INTO system_menu(id,parent_id,name,path,component,sort,type) '
                 'SELECT id,900220,name,path,component,sort,2 FROM tmp_edhr_lifecycle_pages;\n'
                 'DROP TEMPORARY TABLE tmp_edhr_lifecycle_pages;')
        self.sql("""
INSERT INTO system_menu(id,name,type,parent_id,path,component,sort,permission) VALUES
 (900220,'eDHR',1,0,'/mes/edhr-batch-processing','',1,''),
 (991511,'数据同步',1,900220,'/mes/edhr-data-sync','',-1,''),
 (42,'生产工艺管理',2,900220,'/craft','mes/pro/craft/index',50,'mes:pro-craft:query'),
 (80,'query',3,900436,'','',1,'mes:pro-process-pool-team-leader:query'),
 (81,'maintain',3,900436,'','',2,'mes:pro-process-pool-team-leader:maintain'),
 (605071316,'PQC生产放行通过',3,900230,'','',20,'mes:pro-production-release:pqc-approve'),
 (99,'next',2,991516,'/next','next/index',51,'');
-- Start production release as its original permission button. The August
-- migration must establish the route/component; October establishes its parent/order/name.
UPDATE system_menu SET name='生产放行查询',type=3,parent_id=900230,path='',component='',sort=10,
 permission='mes:pro-production-release:query' WHERE id=605071315;
""")
        for migration in (
            '20260831_mes_pqc_production_release_menu',
            '20261026_edhr_lifecycle_directories',
            '20261026_rename_production_execution_menus',
            '20261026_rename_process_management_directory',
            '20261026_craft_library_process_management',
            '20261130_mes_loss_reason_menu',
        ):
            self.apply(migration)
        self.assertEqual('605071315\t991516\t/mes/production-release/pqc\tmes/pro/production-release/PqcProductionReleasePage\t50\t生产放行',
                         self.sql('SELECT id,parent_id,path,component,sort,name FROM system_menu WHERE id=605071315;'))
        # Separate grant-boundary fixtures: existing leaf holders and an unrelated holder.
        self.sql("""
INSERT INTO system_role_menu(role_id,menu_id,tenant_id) VALUES
 (1,5720,1),(2,2026113001,2),(3,99,3);
INSERT INTO system_tenant_package(id,name,status,menu_ids) VALUES
 (1,'route',0,'[5720]'),(2,'loss',0,'[2026113001]'),(3,'outsider',0,'[99]');
""")

    def test_navigation_grouping(self):
        self.navigation_fixture()
        release_before = self.sql('SELECT * FROM system_menu WHERE id IN (605071315,605071316) ORDER BY id;')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual(release_before, self.sql('SELECT * FROM system_menu WHERE id IN (605071315,605071316) ORDER BY id;'))
        self.assertEqual('5720\n42\n5710', self.sql(
            'SELECT id FROM system_menu WHERE parent_id=991514 AND id IN (5720,42,5710) ORDER BY sort;'))
        self.assertEqual('605071315\t50\n2026113001\t51\n99\t52', self.sql(
            'SELECT id,sort FROM system_menu WHERE parent_id=991516 AND id IN (605071315,2026113001,99) ORDER BY sort;'))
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
        self.sql("UPDATE system_tenant_package SET menu_ids='[5720]' WHERE id=1; UPDATE system_menu SET component='wrong' WHERE id=605071315;")
        self.assertIn(':PAGE_IDENTITY', self.preflight(MID))
        self.assertIn('menu missing or changed', self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True))
        self.assertEqual('991514', self.sql('SELECT parent_id FROM system_menu WHERE id=2026113001;'))

    def test_successor_after_sealed_migration_preserves_rows_and_grants(self):
        self.navigation_fixture()
        self.apply(LEGACY_MID)
        snapshot = 'SELECT * FROM system_menu ORDER BY id; SELECT * FROM system_role_menu ORDER BY id; SELECT * FROM system_tenant_package ORDER BY id;'
        before = self.sql(snapshot)
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual(before, self.sql(snapshot))

    def test_local_menu_path_and_ambiguous_identity(self):
        self.navigation_fixture()
        self.sql("UPDATE system_menu SET path='/mes/pro/production-release/pqc' WHERE id=605071315;")
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual('/mes/pro/production-release/pqc', self.sql('SELECT path FROM system_menu WHERE id=605071315;'))
        self.sql("""INSERT INTO system_menu(id,name,type,parent_id,path,component,permission)
          SELECT 44,'another release',type,parent_id,'/another',component,permission FROM system_menu WHERE id=605071315;""")
        snapshot = 'SELECT * FROM system_menu ORDER BY id; SELECT * FROM system_role_menu ORDER BY id; SELECT * FROM system_tenant_package ORDER BY id;'
        before = self.sql(snapshot)
        self.assertIn(':PAGE_IDENTITY', self.preflight(MID))
        self.assertIn('menu missing or changed', self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True))
        self.assertEqual(before, self.sql(snapshot))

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
        'test_preflight_rejects_changed_directories_pages_and_package_shapes',
        'test_local_menu_path_and_ambiguous_identity',
        'test_successor_after_sealed_migration_preserves_rows_and_grants'))
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    raise SystemExit(not result.wasSuccessful())
