"""Permission migration regression in a disposable MySQL instance; not business E2E."""
import re
import unittest
from release_20261201_mysql_check import ReleaseAdmissionMysqlTest, ROOT

MID = '20261201_mes_production_report_correction_permission'


class CorrectionPermissionTest(ReleaseAdmissionMysqlTest):
    def setUp(self):
        super().setUp()
        source = (ROOT / 'ruoyi-vue-pro.sql').read_text('utf8')
        for table in ('system_menu', 'system_role', 'system_role_menu', 'system_tenant_package', 'system_tenant'):
            self.sql(re.search(r'CREATE TABLE `' + table + r'`.*?;\n', source, re.S).group())
        self.sql("""
CREATE TABLE system_approval_authority_revision(tenant_id BIGINT PRIMARY KEY, revision BIGINT, updated_at DATETIME);
INSERT INTO system_menu(id,name,type,parent_id,path,component,sort,permission) VALUES
(10,'production',2,0,'production','mes/pro/processpool/ProductionLeaderWorkbenchPage',1,''),
(20,'revision',3,99,'','',1,'mes:pro-process-pool:event-revision:update');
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

    def test_correction_scope_and_replay(self):
        self.apply(MID)
        self.assertEqual('1\n2', self.sql('SELECT role_id FROM system_role_menu WHERE menu_id=20 ORDER BY role_id;'))
        self.assertEqual('1\n0', self.sql("SELECT JSON_CONTAINS(menu_ids,'20') FROM system_tenant_package ORDER BY id;"))
        self.assertEqual('8\n9', self.sql('SELECT revision FROM system_approval_authority_revision ORDER BY tenant_id;'))
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM system_role_menu WHERE menu_id=99;'))
        before = self.sql('SELECT * FROM system_role_menu ORDER BY id;')
        self.apply(MID)
        self.assertEqual(before, self.sql('SELECT * FROM system_role_menu ORDER BY id;'))
        self.assertEqual('8\n9', self.sql('SELECT revision FROM system_approval_authority_revision ORDER BY tenant_id;'))

    def test_correction_missing_prerequisites_roll_back(self):
        for mutation in ("UPDATE system_menu SET status=1 WHERE id=20;",
                         "DELETE FROM system_role_menu WHERE role_id=2;",
                         "UPDATE system_tenant_package SET menu_ids='[]' WHERE id=1;",
                         "UPDATE system_tenant_package SET menu_ids='invalid-json' WHERE id=1;",
                         "DELETE FROM system_approval_authority_revision WHERE tenant_id=2;"):
            with self.subTest(mutation=mutation):
                self.setUp()
                self.sql(mutation)
                before = self.sql('SELECT * FROM system_role_menu ORDER BY id;')
                self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True)
                self.assertEqual(before, self.sql('SELECT * FROM system_role_menu ORDER BY id;'))


if __name__ == '__main__':
    suite = unittest.TestSuite(CorrectionPermissionTest(name) for name in (
        'test_correction_scope_and_replay', 'test_correction_missing_prerequisites_roll_back'))
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    raise SystemExit(not result.wasSuccessful())
