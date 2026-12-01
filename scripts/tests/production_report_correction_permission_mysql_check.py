"""Permission migration regression in a disposable MySQL instance; not business E2E."""
import re
import unittest
from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT

MID = '20261201_mes_production_report_correction_permission'


class CorrectionPermissionTest(ReleaseAdmissionMysqlTest):
    def setUp(self):
        super().setUp()
        source = (ROOT / 'ruoyi-vue-pro.sql').read_text('utf8')
        for table in ('system_menu', 'system_role', 'system_role_menu', 'system_tenant_package', 'system_tenant', 'system_role_category'):
            self.sql(re.search(r'CREATE TABLE `' + table + r'`.*?;\n', source, re.S).group())
        authority = (ROOT / '20261022_edhr_approval_release_runtime.sql').read_text('utf8')
        self.sql(re.search(r'CREATE TABLE system_approval_authority_revision.*?;\n', authority, re.S).group())
        self.sql("""
INSERT INTO system_menu(id,name,type,parent_id,path,component,sort,permission) VALUES
(10,'production',2,0,'production','mes/pro/processpool/ProductionLeaderWorkbenchPage',1,''),
(99,'PQC',2,0,'pqc','mes/pro/processpool/PqcLeaderWorkbenchPage',2,'');
INSERT INTO system_tenant_package(id,name,status,menu_ids) VALUES (1,'production',0,'[10]'),(2,'unrelated',0,'[10]');
INSERT INTO system_tenant(id,name,contact_name,package_id,status,expire_time,account_count) VALUES
(2,'target','test',1,0,'2099-01-01',100),(3,'other','test',2,0,'2099-01-01',100);
INSERT INTO system_role(id,name,code,sort,status,type,tenant_id) VALUES
(1,'production','production_leader_permission',1,0,2,2),
(2,'packaging','packaging_leader_permission',2,0,2,2),
(3,'employee','production_permission',3,0,2,2),
(4,'disabled','production_leader_permission',4,1,2,3);
INSERT INTO system_role_menu(role_id,menu_id,tenant_id) VALUES (1,10,2),(2,10,2),(3,10,2);
INSERT INTO system_approval_authority_revision VALUES (2,7,NOW()),(3,9,NOW());
""")

        # Run the historical permission creator against its real required permission set.
        permissions = ('mes:pro-process-pool-team-leader:query','mes:pro-process-pool-team-leader:maintain',
                       'mes:pro-process-pool-team-leader:review','mes:pro-process-pool-pqc-leader:query',
                       'mes:pro-edhr-work-task:query','mes:pro-feedback:query','mes:pro-feedback:create',
                       'mes:pro-edhr-nonconformance-review:query','mes:pro-edhr-nonconformance-review:create')
        for permission in permissions:
            self.sql("INSERT INTO system_menu(name,type,parent_id,permission) VALUES('required',3,99,'" + permission + "');")
        self.apply('20261109_mes_pqc_packaging_leader_role')
        # Give the generated historical permission a stable test-only reference in queries.
        self.revision_id = self.sql("SELECT id FROM system_menu WHERE permission='mes:pro-process-pool:event-revision:update';")

    def test_correction_scope_and_replay(self):
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual('1\n2', self.sql('SELECT role_id FROM system_role_menu WHERE menu_id=' + self.revision_id + ' ORDER BY role_id;'))
        self.assertEqual('1\n0', self.sql("SELECT JSON_CONTAINS(menu_ids,'" + self.revision_id + "') FROM system_tenant_package ORDER BY id;"))
        self.assertEqual('8\n9', self.sql('SELECT revision FROM system_approval_authority_revision ORDER BY tenant_id;'))
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM system_role_menu WHERE menu_id=99;'))
        before = self.sql('SELECT * FROM system_role_menu ORDER BY id;')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual(before, self.sql('SELECT * FROM system_role_menu ORDER BY id;'))
        self.assertEqual('8\n9', self.sql('SELECT revision FROM system_approval_authority_revision ORDER BY tenant_id;'))

    def test_correction_missing_prerequisites_roll_back(self):
        for mutation in ("UPDATE system_menu SET status=1 WHERE permission='mes:pro-process-pool:event-revision:update';",
                         "DELETE FROM system_role_menu WHERE role_id=2;",
                         "UPDATE system_tenant_package SET menu_ids='[]' WHERE id=1;",
                         "UPDATE system_tenant_package SET menu_ids='invalid-json' WHERE id=1;",
                         "DELETE FROM system_approval_authority_revision WHERE tenant_id=2;"):
            with self.subTest(mutation=mutation):
                self.setUp()
                self.sql(mutation)
                before = self.sql('SELECT * FROM system_role_menu ORDER BY id;')
                self.assertIn('TARGET_PREFLIGHT_BLOCKED:', self.preflight(MID))
                self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True)
                self.assertEqual(before, self.sql('SELECT * FROM system_role_menu ORDER BY id;'))


    def test_empty_role_scope_and_platform_packages(self):
        self.sql('UPDATE system_role SET status=1;')
        before = self.sql('SELECT * FROM system_role_menu; SELECT * FROM system_tenant_package; SELECT * FROM system_approval_authority_revision;')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.assertIn('NOT_APPLICABLE:', self.apply(MID))
        self.assertEqual(before, self.sql('SELECT * FROM system_role_menu; SELECT * FROM system_tenant_package; SELECT * FROM system_approval_authority_revision;'))
        for tenant, package in ((1,0),(2,-1)):
            with self.subTest(tenant=tenant, package=package):
                self.setUp()
                self.sql(f'UPDATE system_tenant SET id={tenant},package_id={package} WHERE id=2; '
                         f'UPDATE system_role SET tenant_id={tenant} WHERE tenant_id=2; '
                         f'UPDATE system_role_menu SET tenant_id={tenant} WHERE tenant_id=2; '
                         f'UPDATE system_approval_authority_revision SET tenant_id={tenant} WHERE tenant_id=2;')
                self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
                self.apply(MID)
                self.assertEqual('2', self.sql('SELECT COUNT(*) FROM system_role_menu WHERE menu_id=' + self.revision_id + ';'))


if __name__ == '__main__':
    suite = unittest.TestSuite(CorrectionPermissionTest(name) for name in (
        'test_correction_scope_and_replay', 'test_correction_missing_prerequisites_roll_back',
        'test_empty_role_scope_and_platform_packages'))
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    raise SystemExit(not result.wasSuccessful())
