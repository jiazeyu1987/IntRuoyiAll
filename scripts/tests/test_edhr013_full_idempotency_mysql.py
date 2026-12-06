"""EDHR-013 real MySQL regression. Creates only a disposable, network-isolated container."""
import base64
import json
from pathlib import Path
import subprocess
import time
import unittest
import uuid

ROOT = Path(__file__).resolve().parents[2]
SQL = ROOT / 'IntRuoyiBackend/sql/mysql/20261205_system_esign_full_idempotency_index.sql'
DDL = ROOT / 'IntRuoyiBackend/sql/mysql/20260908_system_electronic_signature_t3.sql'

class FullIdentityIndexTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.container = 'edhr013-index-' + uuid.uuid4().hex[:12]
        # The schema/identity fixture is disposable and never tests crash recovery.
        subprocess.run(['docker', 'run', '-d', '--name', cls.container, '--network', 'none',
                        '--tmpfs', '/var/lib/mysql:rw,size=1g',
                        '-e', 'MYSQL_ALLOW_EMPTY_PASSWORD=yes', 'mysql:8.0.39'], check=True, capture_output=True)
        cls.addClassCleanup(lambda: subprocess.run(['docker', 'rm', '-f', cls.container], check=True, capture_output=True))
        for _ in range(60):
            if subprocess.run(['docker', 'exec', cls.container, 'mysqladmin', 'ping', '-h127.0.0.1', '-uroot'], capture_output=True).returncode == 0:
                break
            time.sleep(1)
        else:
            raise RuntimeError('isolated MySQL did not become ready')

    def query(self, sql, ok=True):
        result = subprocess.run(['docker', 'exec', '-i', self.container, 'mysql', '-uroot', '-N', '-B'],
                                input=sql, text=True, capture_output=True, encoding='utf-8')
        if ok:
            self.assertEqual(0, result.returncode, result.stderr)
        else:
            self.assertNotEqual(0, result.returncode)
        return result

    def test_long_version_node_identity_and_history(self):
        self.query('CREATE DATABASE edhr013; USE edhr013;' + DDL.read_text('utf-8-sig'))
        def key(version, node):
            subject = base64.urlsafe_b64encode(json.dumps({'context': 'long-context-' * 16,
                'handlingId': 11, 'node': node, 'contentVersion': version,
                'hash': str(version) * 64}, separators=(',', ':')).encode()).decode()
            return 'MES|99|DEVIATION_HANDLING_QUALITY|' + subject
        # Keep within the production varchar(512) capacity, with differences after index prefix.
        keys = [key(v, n) for v, n in [(8, 'QA'), (9, 'QA'), (9, 'QUALITY_OWNER')]]
        self.assertTrue(all(len(k) <= 512 for k in keys))
        self.assertEqual(1, len({k[:191] for k in keys}))
        def insert(k, tenant=1, deleted=0):
            return "USE edhr013; INSERT INTO system_electronic_signature (tenant_id,module_code,action_code,subject_type,subject_id,subject_version,actor_id,meaning_code,meaning_label,reason,signed_at,time_evidence_id,authentication_method,content_hash,canonical_content_json,evidence_hash,algorithm,key_version,policy_version,verification_status,idempotency_key,command_hash,deleted) VALUES (%d,'MES','QUALITY','TEST','subject','8',99,'SIGN','sign','fixture','2026-12-05','time','PIN',REPEAT('a',64),'{}',REPEAT('b',64),'SHA256','1','1','VALID','%s',REPEAT('c',64),%d);" % (tenant, k, deleted)
        self.query(insert(keys[0]))
        before = self.query('USE edhr013; SELECT * FROM system_electronic_signature WHERE id=1;').stdout
        self.assertIn('Duplicate entry', self.query(insert(keys[1]), False).stderr)
        migration = 'USE edhr013;' + SQL.read_text('utf-8-sig')
        self.query(migration)
        self.query(insert(keys[1]))
        self.query(insert(keys[2]))
        self.assertIn('Duplicate entry', self.query(insert(keys[1]), False).stderr)
        self.query(insert(keys[1], tenant=2))
        self.query(insert(keys[1], deleted=1))
        self.assertEqual(before, self.query('USE edhr013; SELECT * FROM system_electronic_signature WHERE id=1;').stdout)
        self.assertIn('already installed', self.query(migration).stdout)
        self.assertEqual('5', self.query('USE edhr013; SELECT COUNT(*) FROM system_electronic_signature;').stdout.strip())
        self.query('USE edhr013; ALTER TABLE system_electronic_signature DROP INDEX uk_system_esign_idempotency;')
        self.assertIn('missing or unexpected', self.query(migration, False).stderr)

if __name__ == '__main__':
    unittest.main()
