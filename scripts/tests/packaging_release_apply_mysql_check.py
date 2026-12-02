"""Check packaging completion grants in disposable MySQL, without completing an order."""
import unittest
from production_report_correction_permission_mysql_check import CorrectionPermissionTest
from release_20261201_mysql_check import ROOT

MID = '20261202_mes_packaging_leader_release_apply'


class PackagingReleaseGrantTest(CorrectionPermissionTest):
    def test_release_grant(self):
        self.sql("""INSERT INTO system_menu(id,name,type,parent_id,permission) VALUES
            (900451,'completion',3,10,'mes:pro-process-pool-team-leader:release-apply');""")
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        for _ in range(2):
            self.apply(MID)
            self.assertEqual('2', self.sql('SELECT role_id FROM system_role_menu WHERE menu_id=900451'))
            self.assertEqual('1\n0', self.sql("SELECT JSON_CONTAINS(menu_ids,'900451') FROM system_tenant_package ORDER BY id"))
            self.assertEqual('8\n9', self.sql('SELECT revision FROM system_approval_authority_revision ORDER BY tenant_id'))
        self.sql('DELETE FROM system_role_menu WHERE role_id=2 AND menu_id=10;')
        self.assertIn('TARGET_PREFLIGHT_BLOCKED:', self.preflight(MID))
        self.assertIn('Missing production page grant', self.sql(
            (ROOT / (MID + '.sql')).read_text('utf8'), rejected=True))


if __name__ == '__main__':
    suite = unittest.TestSuite([PackagingReleaseGrantTest('test_release_grant')])
    raise SystemExit(not unittest.TextTestRunner(verbosity=2).run(suite).wasSuccessful())
