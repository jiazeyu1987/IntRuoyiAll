"""Exercise key-free receipt migration on private MySQL, including frozen evidence and rollback."""
import json
import subprocess
import time
import unittest
import uuid
import release_20261201_mysql_check as mysql_support

ROOT = mysql_support.ROOT

MID = '20261209_dcc_approval_preparation_proof'


class PreparationProofMysqlTest(unittest.TestCase):
    cleanup = classmethod(mysql_support.ReleaseAdmissionMysqlTest.cleanup.__func__)
    run_command = classmethod(mysql_support.ReleaseAdmissionMysqlTest.run_command.__func__)
    mysql_args = classmethod(mysql_support.ReleaseAdmissionMysqlTest.mysql_args.__func__)
    sql = mysql_support.ReleaseAdmissionMysqlTest.sql
    apply = mysql_support.ReleaseAdmissionMysqlTest.apply
    preflight = mysql_support.ReleaseAdmissionMysqlTest.preflight
    contract = mysql_support.ReleaseAdmissionMysqlTest.contract

    @classmethod
    def setUpClass(cls):
        cls.owner = 'dcc-key-free-proof-20261209'
        cls.container = cls.owner + '-' + uuid.uuid4().hex[:10]
        cls.run_command(['docker', 'run', '--pull=never', '-d', '--name', cls.container,
                         '--network', 'none', '--label', 'codex.task=' + cls.owner,
                         '--tmpfs', '/var/lib/mysql:rw', '-e', 'MYSQL_ROOT_PASSWORD=' + uuid.uuid4().hex,
                         'mysql:8.0.40'])
        cls.addClassCleanup(cls.cleanup)
        deadline = time.monotonic() + 180
        while True:
            try:
                result = subprocess.run(cls.mysql_args() + ['-e', 'SELECT 1'], capture_output=True, timeout=20)
            except subprocess.TimeoutExpired:
                if time.monotonic() >= deadline:
                    raise
                continue
            if result.returncode == 0 and result.stdout.strip() == b'1':
                break
            if time.monotonic() >= deadline:
                raise RuntimeError('Task MySQL did not become ready')
            time.sleep(1)

    def setUp(self):
        mysql_support.ReleaseAdmissionMysqlTest.setUp(self)
        self.sql('''CREATE TABLE dcc_controlled_file_route_snapshot(
          tenant_id BIGINT, runtime_approval_nodes_json LONGTEXT);
          CREATE TABLE dcc_obsolete_form_runtime_snapshot(
          tenant_id BIGINT, canonical_preparation_json LONGTEXT);
          CREATE TABLE bpm_form_action_instance(tenant_id BIGINT,id BIGINT,data_domain VARCHAR(32),
          system_code VARCHAR(32),object_type VARCHAR(32),action_code VARCHAR(32),bpm_process_instance_id VARCHAR(128));
          CREATE TABLE bpm_form_action_snapshot(tenant_id BIGINT,instance_id BIGINT,snapshot_type VARCHAR(32),form_data_json LONGTEXT);''')

    def snapshot(self, tenant, payload, nonce, custom=False):
        proof = {'payload': payload, 'sourceToken': 'encoded.' + nonce}
        body = {'applicationCustomSource': {'proof': proof}} if custom else {'nativeSupervisorSource': proof}
        self.sql("INSERT INTO dcc_controlled_file_route_snapshot VALUES (" + str(tenant) + ",CONVERT(0x" +
                 json.dumps(body, ensure_ascii=False).encode().hex() + " USING utf8mb4));")

    def test_frozen_evidence_is_preserved_and_replay_does_not_overwrite_receipts(self):
        self.snapshot(1, {'purpose': 'NATIVE_SUPERVISOR_SOURCE', 'actor': '7'}, 'A' * 43)
        self.snapshot(1, {'purpose': 'NATIVE_SUPERVISOR_SOURCE', 'actor': '7'}, 'A' * 43)
        self.snapshot(2, {'purpose': 'NATIVE_SUPERVISOR_SOURCE', 'actor': '8'}, 'A' * 43)
        self.snapshot(1, {'purpose': 'APPLICATION_CUSTOM_NATIVE_SUPERVISOR', 'value': '配置'}, 'B' * 43, True)
        self.sql("INSERT INTO dcc_obsolete_form_runtime_snapshot VALUES(1,JSON_OBJECT('authorizationToken',REPEAT('C',43),'formatVersion','DCC_OBSOLETE_FORM_PREPARATION_V2','controlledFileId','20'));")
        before = self.sql('SELECT * FROM dcc_controlled_file_route_snapshot; SELECT * FROM dcc_obsolete_form_runtime_snapshot;')
        self.assertEqual('TARGET_PREFLIGHT_PASS:' + MID, self.preflight(MID))
        self.apply(MID)
        self.assertEqual('4', self.sql('SELECT COUNT(*) FROM dcc_approval_preparation_proof;'))
        self.assertEqual('DATABASE_CONTRACT_PASS:dcc-approval-preparation-proof', self.contract('dcc-approval-preparation-proof'))
        rows = self.sql('SELECT * FROM dcc_approval_preparation_proof ORDER BY tenant_id,proof_type,token_hash;')
        self.apply(MID)
        self.assertEqual(rows, self.sql('SELECT * FROM dcc_approval_preparation_proof ORDER BY tenant_id,proof_type,token_hash;'))
        self.assertEqual(before, self.sql('SELECT * FROM dcc_controlled_file_route_snapshot; SELECT * FROM dcc_obsolete_form_runtime_snapshot;'))
        self.assertEqual('0', self.sql("SELECT COUNT(*) FROM dcc_approval_preparation_proof WHERE proof_type='OBSOLETE' AND JSON_CONTAINS_PATH(payload_json,'one','$.authorizationToken');"))

    def test_legacy_v1_imports_only_bound_verified_submission_snapshots(self):
        self.sql("""INSERT INTO bpm_form_action_instance VALUES
          (1,10,'DCC','DCC','CONTROLLED_FILE','OBSOLETE','bpm-10'),
          (1,11,'DCC','DCC','CONTROLLED_FILE','OBSOLETE',NULL),
          (2,10,'DCC','DCC','CONTROLLED_FILE','UPLOAD','bpm-other');
          SET @prep=JSON_OBJECT('formatVersion','DCC_OBSOLETE_FORM_PREPARATION_V1','authorizationToken',REPEAT('V',43),'formInstanceId','10');
          INSERT INTO bpm_form_action_snapshot VALUES(1,10,'SUBMIT',JSON_OBJECT('dccExecutionPreparation',CAST(@prep AS JSON)));
          SET @prep=JSON_SET(@prep,'$.authorizationToken',REPEAT('D',43));
          INSERT INTO bpm_form_action_snapshot VALUES(1,10,'DRAFT',JSON_OBJECT('dccExecutionPreparation',CAST(@prep AS JSON)));
          INSERT INTO bpm_form_action_snapshot VALUES(1,10,'REWORK_SUBMIT',JSON_OBJECT('dccExecutionPreparation',CAST(@prep AS JSON)));
          INSERT INTO bpm_form_action_snapshot VALUES(1,11,'SUBMIT',JSON_OBJECT('dccExecutionPreparation',CAST(@prep AS JSON)));
          INSERT INTO bpm_form_action_snapshot VALUES(2,10,'SUBMIT',JSON_OBJECT('dccExecutionPreparation',CAST(@prep AS JSON)));""")
        self.apply(MID)
        self.assertEqual('1', self.sql('SELECT COUNT(*) FROM dcc_approval_preparation_proof;'))
        self.assertEqual('1', self.sql("SELECT COUNT(*) FROM dcc_approval_preparation_proof WHERE tenant_id=1 AND proof_type='OBSOLETE' AND token_hash=SHA2(REPEAT('V',43),256) AND JSON_UNQUOTE(JSON_EXTRACT(payload_json,'$.formatVersion'))='DCC_OBSOLETE_FORM_PREPARATION_V1';"))

    def test_conflicting_frozen_evidence_blocks_without_registering_any_receipts(self):
        self.snapshot(1, {'actor': '7'}, 'A' * 43)
        self.snapshot(1, {'actor': '8'}, 'A' * 43)
        error = self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True)
        self.assertIn('DCC_PREPARATION_PROOF_CONFLICTING_FROZEN_SOURCE', error)
        self.assertEqual('0', self.sql('SELECT COUNT(*) FROM dcc_approval_preparation_proof;'))
        self.assertEqual('DATABASE_CONTRACT_FAIL:dcc-approval-preparation-proof', self.contract('dcc-approval-preparation-proof'))

    def test_missing_source_and_unknown_target_shape_are_blocked(self):
        self.sql('DROP TABLE dcc_obsolete_form_runtime_snapshot;')
        self.assertIn(':SOURCE_SHAPE', self.preflight(MID))
        self.sql('CREATE TABLE dcc_approval_preparation_proof(id int);')
        self.assertIn(':TARGET_ALREADY_EXISTS', self.preflight(MID))
        self.assertEqual('DATABASE_CONTRACT_FAIL:dcc-approval-preparation-proof', self.contract('dcc-approval-preparation-proof'))

    def test_existing_receipt_cannot_be_overwritten_even_by_reordered_array(self):
        self.snapshot(1, {'departments': ['1', '2']}, 'A' * 43)
        self.apply(MID)
        self.sql("UPDATE dcc_approval_preparation_proof SET payload_json='{" +
                 '\"departments\":[\"2\",\"1\"]' + "}';")
        error = self.sql((ROOT / (MID + '.sql')).read_text('utf8'), rejected=True)
        self.assertIn('DCC_PREPARATION_PROOF_EXISTING_RECEIPT_CHANGED', error)
        self.assertEqual('{"departments":["2","1"]}', self.sql('SELECT payload_json FROM dcc_approval_preparation_proof;'))


if __name__ == '__main__':
    unittest.main()
