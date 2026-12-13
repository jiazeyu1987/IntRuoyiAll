"""Run the current certificate migration/contract against isolated real MySQL.

No target servers, business data, ports or persistent volumes are used.
Requires the existing mysql:8.0.39 image. Run directly with Python.
"""
import json
import re
import subprocess
import time
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SQL = ROOT / 'IntRuoyiBackend/sql/mysql'
NAME = 'codex-certificate-contract-' + uuid.uuid4().hex[:10]
LABEL = 'certificate-attribute-contract-1212'
IMAGE = 'mysql:8.0.39'
CONTRACT = (SQL / 'database-contracts/dcc-certificate-retained-delete.sql').read_text('utf-8')
MIGRATION = (SQL / '20261211_dcc_registration_certificate_attribute_modification.sql').read_text('utf-8')
OLD_MIGRATION = (SQL / '20261127_dcc_registration_certificate_retained_delete.sql').read_text('utf-8')
MASTER = 'trg_dcc_reg_cert_master_immutable_bu'
old_trigger = re.search(r'CREATE TRIGGER ' + MASTER + r'\b.*?END\$\$', OLD_MIGRATION, re.S).group()
checks = []


def query(statement, rejected=False):
    result = subprocess.run(['docker', 'exec', '-i', NAME, 'mysql', '-uroot',
                             '--batch', '--raw', '--skip-column-names'],
                            input=statement.encode(), capture_output=True, timeout=60)
    if rejected:
        assert result.returncode != 0 and b'ERROR 1644' in result.stderr, result.stderr.decode()
    else:
        assert result.returncode == 0, result.stderr.decode()
    return result.stdout.decode().strip()


def fixture(statement, rejected=False):
    return query('USE fixture;\n' + statement, rejected)


def contract_status():
    return fixture(CONTRACT)


subprocess.run(['docker', 'image', 'inspect', IMAGE], check=True, capture_output=True)
container_id = subprocess.check_output([
    'docker', 'run', '--detach', '--name', NAME, '--network', 'none', '--memory', '1g',
    '--cpus', '2', '--tmpfs', '/var/lib/mysql:rw,size=536870912', '--label', 'intruoyi.task=' + LABEL,
    '-e', 'MYSQL_ALLOW_EMPTY_PASSWORD=yes', IMAGE, '--innodb-redo-log-capacity=67108864'
]).decode().strip()
try:
    for _ in range(120):
        ping = subprocess.run(['docker', 'exec', NAME, 'mysqladmin', '-uroot', 'ping'], capture_output=True)
        if ping.returncode == 0 and subprocess.check_output(['docker', 'exec', NAME, 'cat', '/proc/1/comm']).strip() == b'mysqld':
            break
        time.sleep(.5)
    else:
        raise RuntimeError('Isolated MySQL did not become ready')
    query('''CREATE DATABASE fixture; USE fixture;
CREATE TABLE dcc_registration_certificate (
 id BIGINT PRIMARY KEY,tenant_id BIGINT,owner_company_id BIGINT,product_master_id BIGINT,project_code_id BIGINT,
 first_obtained_date DATE,deleted TINYINT DEFAULT 0,status VARCHAR(32),row_version BIGINT,
 current_version_id BIGINT,pending_version_id BIGINT,current_snapshot_id BIGINT,
 creator VARCHAR(64),create_time DATETIME,updater VARCHAR(64));
CREATE TABLE dcc_registration_certificate_version (id BIGINT,tenant_id BIGINT,status VARCHAR(32),deleted TINYINT);
CREATE TABLE dcc_registration_certificate_snapshot (id BIGINT,tenant_id BIGINT,version_id BIGINT,deleted TINYINT,facts_json JSON);
CREATE TABLE dcc_registration_certificate_access_request (id BIGINT,tenant_id BIGINT,certificate_id BIGINT,deleted TINYINT,status VARCHAR(32),request_type VARCHAR(64),detail_json JSON);
CREATE TABLE dcc_registration_certificate_bpm_binding (tenant_id BIGINT,request_id BIGINT,status VARCHAR(32));
CREATE TABLE dcc_project_code (id BIGINT,tenant_id BIGINT,product_master_id BIGINT,deleted TINYINT);
CREATE TABLE dcc_registration_certificate_audit (
 tenant_id BIGINT,owner_company_id BIGINT,certificate_id BIGINT,version_id BIGINT,snapshot_id BIGINT,
 event_key VARCHAR(64),event_type VARCHAR(64),actor_id BIGINT,result VARCHAR(32),result_code VARCHAR(32),detail_json JSON,
 UNIQUE KEY uk_dcc_reg_cert_audit_event(tenant_id,event_key));
''')
    # Install the unchanged evidence-protection triggers as fixture dependencies.
    for name, encoded in re.findall(r"TRIGGER_NAME='([^']+)'.*?=X'([0-9a-fA-F]+)'", CONTRACT):
        if name == MASTER:
            continue
        table = 'dcc_registration_certificate' + ('_snapshot' if '_snapshot_' in name else '_audit' if '_audit_' in name else '')
        event = 'DELETE' if name.endswith('_bd') else 'UPDATE'
        body = bytes.fromhex(encoded).decode()
        # The canonical contract text has no token whitespace; use original SQL
        # literals to restore the four unchanged trigger definitions explicitly.
        bodies = {
            'trg_dcc_reg_cert_snapshot_immutable_bu': "BEGIN DECLARE linked_version_status VARCHAR(32); IF NOT(OLD.id<=>NEW.id) OR NOT(OLD.version_id<=>NEW.version_id) OR NOT(OLD.tenant_id<=>NEW.tenant_id) THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Cross-version snapshot reattachment is forbidden'; END IF; SELECT status INTO linked_version_status FROM dcc_registration_certificate_version WHERE id=OLD.version_id AND tenant_id=OLD.tenant_id AND deleted=b'0'; IF linked_version_status IS NULL OR linked_version_status<>'DRAFT' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Formal registration certificate snapshot is append-only'; END IF; END",
            'trg_dcc_reg_cert_master_immutable_bd': "BEGIN IF OLD.status<>'DRAFT' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Formal registration certificate master cannot be deleted'; END IF; END",
            'trg_dcc_reg_cert_audit_immutable_bu': "BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Registration certificate audit is append-only'; END",
            'trg_dcc_reg_cert_audit_immutable_bd': "BEGIN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Registration certificate audit cannot be deleted'; END",
        }
        actual = bodies[name]
        assert re.sub(r'[\s`]+', '', actual) == body
        fixture('DELIMITER $$\nCREATE TRIGGER ' + name + ' BEFORE ' + event + ' ON ' + table + ' FOR EACH ROW\n' + actual + '$$\nDELIMITER ;')
    fixture('DELIMITER $$\n' + old_trigger + '\nDELIMITER ;')
    assert contract_status() == 'DATABASE_CONTRACT_FAIL:dcc-certificate-retained-delete'
    checks.append('old master trigger is rejected by the current release contract')
    fixture(MIGRATION)
    assert contract_status() == 'DATABASE_CONTRACT_PASS:dcc-certificate-retained-delete'
    checks.append('actual migration produces the exact current contract')
    fixture(MIGRATION.replace("b.status='APPROVED'", "b.status='PENDING'"))
    assert contract_status() == 'DATABASE_CONTRACT_FAIL:dcc-certificate-retained-delete'
    fixture(MIGRATION)
    checks.append('changing the required approval state is rejected')
    fixture('''INSERT INTO dcc_registration_certificate VALUES(1,1,10,20,30,'2000-01-01',0,'ACTIVE',1,100,NULL,1000,'55',NOW(),'55');
INSERT INTO dcc_registration_certificate_version VALUES(100,1,'ACTIVE',0);
INSERT INTO dcc_project_code VALUES(30,1,20,0),(31,1,21,0);
INSERT INTO dcc_registration_certificate_snapshot VALUES(1000,1,100,0,'{}'),(1001,1,100,0,'{"ownProduct":true,"projectCodeIds":[31],"projectProducts":[{"id":21}]}');
''')
    correction = 'UPDATE dcc_registration_certificate SET owner_company_id=11,product_master_id=21,project_code_id=31,current_snapshot_id=1001,row_version=2 WHERE id=1;'
    fixture(correction, True)
    fixture('''INSERT INTO dcc_registration_certificate_access_request VALUES(1,1,1,0,'APPROVED','UPLOAD_CERTIFICATE','{"operation":"MODIFY_CERTIFICATE_ATTRIBUTES","input":{"expectedRowVersion":1},"snapshotId":1000,"after":{"ownerCompanyId":11,"projectCodeIds":[31],"ownProduct":true,"products":[{"id":21}]}}');
INSERT INTO dcc_registration_certificate_bpm_binding VALUES(1,1,'APPROVED');''')
    fixture(correction)
    assert fixture('SELECT owner_company_id,product_master_id,project_code_id,row_version FROM dcc_registration_certificate WHERE id=1;') == '11\t21\t31\t2'
    checks.append('unapproved identity change is rejected; matching approved correction succeeds')
    fixture('UPDATE dcc_registration_certificate SET deleted=1,row_version=3 WHERE id=1;', True)
    fixture('''INSERT INTO dcc_registration_certificate_audit VALUES(1,11,1,100,1001,'delete-1','CERTIFICATE_DELETE_SUCCEEDED',55,'SUCCESS','OK','{"commandKind":"CERTIFICATE_DELETE","expectedRowVersion":2}');''')
    fixture('UPDATE dcc_registration_certificate SET deleted=1,row_version=4 WHERE id=1;', True)
    fixture('UPDATE dcc_registration_certificate SET deleted=1,row_version=3,pending_version_id=101 WHERE id=1;', True)
    fixture('UPDATE dcc_registration_certificate SET deleted=1,row_version=3 WHERE id=1;')
    fixture('UPDATE dcc_registration_certificate SET deleted=0 WHERE id=1;', True)
    fixture('DELETE FROM dcc_registration_certificate WHERE id=1;', True)
    fixture("UPDATE dcc_registration_certificate_snapshot SET facts_json='{}' WHERE id=1001;", True)
    fixture("UPDATE dcc_registration_certificate_audit SET result='FAILED';", True)
    fixture('DELETE FROM dcc_registration_certificate_audit;', True)
    assert contract_status() == 'DATABASE_CONTRACT_PASS:dcc-certificate-retained-delete'
    checks.append('audited deletion succeeds; missing audit, wrong revision, pointer changes, resurrection, physical deletion and evidence edits are rejected')
    print(json.dumps(dict(status='PASS',checks=checks)))
finally:
    identity=json.loads(subprocess.check_output(['docker','inspect',NAME]))[0]
    assert identity['Id']==container_id and identity['Config']['Labels']['intruoyi.task']==LABEL
    subprocess.run(['docker','rm','-f',container_id],check=True,capture_output=True)
