"""Exercise PQC read grants against the repository schema in an isolated MySQL instance."""
import re

import release_20261201_mysql_check as mysql


MID = '20261223_mes_pqc_in_process_order_read'


class PqcInProcessOrderTest(mysql.ReleaseAdmissionMysqlTest):
    def grant_fixture(self):
        schema = (mysql.ROOT / 'ruoyi-vue-pro.sql').read_text(encoding='utf8')
        for table in ('system_menu', 'system_role', 'system_role_menu', 'system_tenant', 'system_tenant_package'):
            self.sql(re.search(r'CREATE TABLE `' + table + r'`.*?;\n', schema, re.S).group())
        revision = (mysql.ROOT / '20261022_edhr_approval_release_runtime.sql').read_text(encoding='utf8')
        self.sql(re.search(r'CREATE TABLE system_approval_authority_revision .*?;\n', revision, re.S).group())
        self.sql("""
INSERT INTO system_menu(id,name,type,parent_id,path,component,permission) VALUES
 (900220,'eDHR',1,0,'/mes/edhr-batch-processing','','mes:pro-edhr-batch-processing:query'),
 (991516,'Production',1,900220,'/mes/edhr-production-execution','',''),
 (991510,'History',2,0,'','mes/pro/edhr-batch/BatchRecordHistoryPage','');
INSERT INTO system_tenant(id,name,contact_name,package_id,expire_time,account_count,status) VALUES
 (1,'A','A',1,'2099-01-01',10,0),(2,'B','B',2,'2099-01-01',10,0),(3,'C','C',2,'2099-01-01',10,1);
INSERT INTO system_tenant_package(id,name,menu_ids) VALUES (1,'A','[900220,42]'),(2,'B','[42]');
INSERT INTO system_role(id,name,code,sort,status,type,tenant_id) VALUES
 (1,'Inspector','pqc_permission',1,0,2,1),(2,'Leader','pqc_leader_permission',2,0,2,1),
 (3,'Packaging','pqc_packaging_leader_permission',3,0,2,1),(4,'Disabled','pqc_permission',4,1,2,2),
 (5,'Inactive tenant','pqc_permission',5,0,2,3);
INSERT INTO system_approval_authority_revision VALUES (1,1,NOW());
INSERT INTO system_role_menu(role_id,menu_id,tenant_id) VALUES (1,42,1),(2,991516,1);
""")
        self.apply('20261027_in_process_order_menu')

    def test_exact_grants_and_idempotence(self):
        self.grant_fixture()
        for _ in range(2):
            self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
            self.apply(MID)
            self.assertEqual('1\t1\t42,900220,991516,991540\n1\t2\t900220,991516,991540', self.sql("""
SELECT tenant_id,role_id,GROUP_CONCAT(menu_id ORDER BY menu_id)
FROM system_role_menu WHERE deleted=0 GROUP BY tenant_id,role_id ORDER BY role_id;"""))
            self.assertEqual('1\t4', self.sql("""
SELECT JSON_CONTAINS(menu_ids,'[42,900220,991516,991540]'),JSON_LENGTH(menu_ids)
FROM system_tenant_package WHERE id=1;"""))
            self.assertEqual('[42]', self.sql('SELECT menu_ids FROM system_tenant_package WHERE id=2;'))
            self.assertEqual('2', self.sql('SELECT revision FROM system_approval_authority_revision;'))

    def test_invalid_scope_is_rejected_before_any_grant(self):
        for mutation in ("UPDATE system_menu SET permission='wrong:order:edit' WHERE id=991540;",
                         "UPDATE system_tenant_package SET menu_ids='{}' WHERE id=1;",
                         'DELETE FROM system_approval_authority_revision;'):
            with self.subTest(mutation=mutation):
                self.setUp()
                self.grant_fixture()
                self.sql(mutation)
                self.assertIn('TARGET_PREFLIGHT_BLOCKED:', self.preflight(MID))
                self.assertIn('ERROR 1644', self.sql((mysql.ROOT / (MID + '.sql')).read_text('utf8'), rejected=True))
                self.assertEqual('2', self.sql('SELECT COUNT(*) FROM system_role_menu;'))
