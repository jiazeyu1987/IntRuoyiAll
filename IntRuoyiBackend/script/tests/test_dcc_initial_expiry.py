"""Run the release SQL with the actual registration guards on disposable MySQL."""
import subprocess
import time
import unittest
from pathlib import Path

MYSQL = Path(__file__).resolve().parents[2] / "sql/mysql"
MIGRATION = "20261229_dcc_registration_initial_expiry.sql"


def sql_file(name):
    return (MYSQL / name).read_text(encoding="utf-8")


def schema():
    core = sql_file("20260817_dcc_registration_certificate_core.sql")
    tables = []
    for suffix in ("", "_version", "_snapshot", "_snapshot_entrusted", "_audit"):
        start = core.index(f"CREATE TABLE IF NOT EXISTS `dcc_registration_certificate{suffix}`")
        tables.append(core[start:core.index(";", core.index(") ENGINE=", start)) + 1])
    guard = sql_file("20261224_dcc_registration_certificate_direct_correction.sql")
    return "\n".join(tables) + """
ALTER TABLE dcc_registration_certificate_snapshot ADD facts_json JSON NOT NULL;
CREATE TABLE dcc_registration_certificate_change
 (tenant_id BIGINT, certificate_id BIGINT, deleted BIT, status VARCHAR(32), source_version_id BIGINT);
CREATE TABLE dcc_registration_certificate_access_request
 (id BIGINT, tenant_id BIGINT, certificate_id BIGINT, deleted BIT, status VARCHAR(32),
  request_type VARCHAR(64), detail_json JSON);
CREATE TABLE dcc_registration_certificate_bpm_binding
 (tenant_id BIGINT, request_id BIGINT, status VARCHAR(32));
CREATE TABLE dcc_project_code
 (id BIGINT, tenant_id BIGINT, deleted BIT, library_scope VARCHAR(32), status VARCHAR(32));
CREATE TABLE dcc_product_catalog (id BIGINT, tenant_id BIGINT, deleted BIT, expiry_date VARCHAR(32));
CREATE TABLE dcc_data_relation
 (tenant_id BIGINT, product_catalog_id BIGINT, deleted BIT, registration_certificate_id BIGINT);
""" + guard.split("DROP TRIGGER IF EXISTS trg_dcc_reg_cert_master_immutable_bu;")[0] + "\n" + sql_file(
        "20261228_dcc_registration_correction_optional_project.sql")


class RegistrationExpiryTest(unittest.TestCase):
    def query(self, sql, success=True):
        result = subprocess.run(self.client, input=sql.encode("utf-8"), capture_output=True, timeout=60)
        errors = result.stderr.decode("utf-8")
        if success:
            self.assertEqual(result.returncode, 0, errors)
        else:
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("Version correction requires matching live version, revision and audit", errors)
        return result.stdout.decode("utf-8").strip()

    def setUp(self):
        cid = subprocess.check_output([
            "docker", "run", "--detach", "--network=none", "--pull=never",
            "--tmpfs", "/var/lib/mysql", "-e", "MYSQL_ALLOW_EMPTY_PASSWORD=yes",
            "-e", "MYSQL_DATABASE=expiry_test", "mysql:8.0.39",
        ], text=True).strip()
        self.addCleanup(subprocess.run, ["docker", "rm", "-fv", cid], check=True)
        self.client = ["docker", "exec", "-i", cid, "mysql", "-uroot", "-N", "-B",
                       "--default-character-set=utf8mb4", "--protocol=TCP", "-h127.0.0.1", "expiry_test"]
        for _ in range(90):
            if subprocess.run(self.client, input=b"SELECT 1;", capture_output=True).returncode == 0:
                break
            time.sleep(1)
        else:
            self.fail("Isolated MySQL did not become ready")
        self.query(schema())

    def add_certificate(self, number, version_remark, snapshot_remark, expiry="2029-01-01"):
        self.query(f"""
INSERT INTO dcc_registration_certificate
 (id,tenant_id,owner_company_id,status,current_version_id,current_snapshot_id)
 VALUES ({number},122,1,'ACTIVE',{number},{number});
INSERT INTO dcc_registration_certificate_version
 (id,tenant_id,certificate_id,version_no,version_type,classification,status,effective_date,expiry_date,remark)
 VALUES ({number},122,{number},1,'INITIAL_CERTIFICATE','II','CURRENT','2024-01-01','{expiry}',{version_remark});
INSERT INTO dcc_registration_certificate_snapshot
 (id,tenant_id,version_id,revision_no,product_name,self_production,entrusted_production,
  entrusted_enterprises_json,effective_at,facts_json)
 VALUES ({number},122,{number},1,'expiry regression',1,0,JSON_ARRAY(),NOW(),
 JSON_OBJECT('certificateType','DOMESTIC','classification','II','effectiveDate','2024-01-01',
             'expiryDate','{expiry}'{snapshot_remark}));
""")

    def test_block_only_conflicting_remarks_on_eligible_versions(self):
        preflight = sql_file("target-preflight/" + MIGRATION[:-4] + ".preflight.sql")
        passed = "TARGET_PREFLIGHT_PASS:" + MIGRATION[:-4]
        self.add_certificate(1, "''", ",'remark',NULL")
        self.add_certificate(2, "''", "")
        self.add_certificate(3, "'note'", ",'remark','note'")
        self.add_certificate(4, "NULL", ",'remark',NULL")
        self.add_certificate(6, "''", ",'remark','historical'", expiry="2028-12-31")
        self.assertEqual(passed, self.query(preflight))
        self.add_certificate(5, "''", ",'remark','historical'")
        self.assertEqual("TARGET_PREFLIGHT_BLOCKED:" + MIGRATION[:-4] + ":REMARK_CONFLICT",
                         self.query(preflight))
        self.assertEqual("0", self.query("SELECT COUNT(*) FROM dcc_registration_certificate_audit;"))

    def test_preserve_historical_remark_and_audit_new_snapshot(self):
        self.add_certificate(1, "''", ",'remark',NULL")
        self.add_certificate(2, "''", "")
        self.add_certificate(3, "'note'", ",'remark','note'")
        self.add_certificate(4, "NULL", ",'remark',NULL")
        versions = "SELECT id,HEX(remark) FROM dcc_registration_certificate_version ORDER BY id;"
        remarks = self.query(versions)
        original = "SELECT id,facts_json FROM dcc_registration_certificate_snapshot WHERE revision_no=1 ORDER BY id;"
        before = self.query(original)
        for _ in range(2):
            self.query(sql_file(MIGRATION))
            self.assertEqual(before, self.query(original))
            self.assertEqual(remarks, self.query(versions))
            self.assertEqual("4", self.query("""
SELECT COUNT(*) FROM dcc_registration_certificate c
JOIN dcc_registration_certificate_version v ON v.id=c.current_version_id
JOIN dcc_registration_certificate_snapshot s ON s.id=c.current_snapshot_id
JOIN dcc_registration_certificate_audit a ON a.snapshot_id=s.id
WHERE v.expiry_date='2028-12-31' AND s.revision_no=2 AND c.row_version=1
 AND a.detail_json->'$.factsAfter'=s.facts_json
 AND s.facts_json->>'$.expiryDate'='2028-12-31'
 AND (BINARY v.remark <=> BINARY NULLIF(s.facts_json->>'$.remark','null'));
"""))
            self.assertEqual("8", self.query("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot;"))
            self.assertEqual("4", self.query("SELECT COUNT(*) FROM dcc_registration_certificate_audit;"))
            self.assertEqual("1", self.query("SELECT COUNT(*) FROM dcc_registration_certificate_version WHERE remark IS NULL;"))
        self.add_certificate(19, "''", ",'remark',NULL")
        self.add_certificate(20, "''", ",'remark','historical'")
        self.query(sql_file(MIGRATION), success=False)
        self.assertEqual("10", self.query("SELECT COUNT(*) FROM dcc_registration_certificate_snapshot;"))
        self.assertEqual("2", self.query(
            "SELECT COUNT(*) FROM dcc_registration_certificate_version WHERE expiry_date='2029-01-01';"))
        self.assertEqual("4", self.query("SELECT COUNT(*) FROM dcc_registration_certificate_audit;"))


if __name__ == "__main__":
    unittest.main()
