"""Run the current certificate migration/contract against isolated real MySQL.

No target servers, business data, ports or persistent volumes are used.
Run directly with Python using a locally installed MySQL 8.0 image (--image).
"""
import argparse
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
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--image', choices=['mysql:8.0.39', 'mysql:8.0.40'], default='mysql:8.0.39')
IMAGE = parser.parse_args().image
CONTRACT = (SQL / 'database-contracts/dcc-certificate-retained-delete.sql').read_text('utf-8')
PREVIOUS = (SQL / '20261211_dcc_registration_certificate_attribute_modification.sql').read_text('utf-8')
MIGRATION_ID = '20261223_dcc_registration_certificate_project_identity'
MIGRATION = (SQL / (MIGRATION_ID + '.sql')).read_text('utf-8')
PREFLIGHT = (SQL / 'target-preflight' / (MIGRATION_ID + '.preflight.sql')).read_text('utf-8')
OLD_MIGRATION = (SQL / '20261127_dcc_registration_certificate_retained_delete.sql').read_text('utf-8')
DIRECT = (SQL / '20261224_dcc_registration_certificate_direct_correction.sql').read_text('utf-8')
OPTIONAL_PROJECT = (SQL / '20261228_dcc_registration_correction_optional_project.sql').read_text('utf-8')
MASTER = 'trg_dcc_reg_cert_master_immutable_bu'
old_trigger = re.search(r'CREATE TRIGGER ' + MASTER + r'\b.*?END\$\$', OLD_MIGRATION, re.S).group()
checks = []


def query(statement, rejected=False, error_code=1644):
    result = subprocess.run(['docker', 'exec', '-i', NAME, 'mysql', '-uroot',
                             '--batch', '--raw', '--skip-column-names'],
                            input=statement.encode(), capture_output=True, timeout=60)
    if rejected:
        assert result.returncode != 0 and f'ERROR {error_code} '.encode() in result.stderr, result.stderr.decode()
    else:
        assert result.returncode == 0, result.stderr.decode()
    return result.stdout.decode().strip()


def fixture(statement, rejected=False, error_code=1644):
    return query('USE fixture;\n' + statement, rejected, error_code)


def contract_status():
    return fixture(CONTRACT)


subprocess.run(['docker', 'image', 'inspect', IMAGE], check=True, capture_output=True)
container_id = subprocess.check_output([
    'docker', 'run', '--detach', '--name', NAME, '--network', 'none', '--memory', '1g',
    '-e', 'MYSQL_INITDB_SKIP_TZINFO=1', '--cpus', '2', '--tmpfs', '/var/lib/mysql:rw,size=536870912', '--label', 'intruoyi.task=' + LABEL,
    '-e', 'MYSQL_ALLOW_EMPTY_PASSWORD=yes', IMAGE, '--innodb-redo-log-capacity=67108864'
]).decode().strip()
try:
    deadline = time.monotonic() + 900
    while time.monotonic() < deadline:
        ping = subprocess.run(['docker', 'exec', NAME, 'mysqladmin', '-uroot', 'ping'], capture_output=True)
        if ping.returncode == 0 and subprocess.check_output(['docker', 'exec', NAME, 'cat', '/proc/1/comm']).strip() == b'mysqld':
            break
        time.sleep(2)
    else:
        raise RuntimeError('Isolated MySQL did not become ready')
    query('''CREATE DATABASE fixture; USE fixture;
CREATE TABLE dcc_registration_certificate (
 id BIGINT PRIMARY KEY,tenant_id BIGINT,owner_company_id BIGINT,product_master_id BIGINT,project_code_id BIGINT,
 first_obtained_date DATE,deleted TINYINT DEFAULT 0,status VARCHAR(32),row_version BIGINT,
 current_version_id BIGINT,pending_version_id BIGINT,current_snapshot_id BIGINT,
 creator VARCHAR(64),create_time DATETIME,updater VARCHAR(64));
CREATE TABLE dcc_registration_certificate_version (
 id BIGINT,tenant_id BIGINT,status VARCHAR(32),deleted TINYINT,certificate_id BIGINT,
 version_no INT,version_type VARCHAR(32),certificate_no VARCHAR(100),approval_date DATE,effective_date DATE,
 expiry_date DATE,classification VARCHAR(32),category_changed TINYINT,base_snapshot_id BIGINT,
 formalized_at DATETIME,formalized_by BIGINT,updater VARCHAR(64),remark VARCHAR(255));
CREATE TABLE dcc_registration_certificate_snapshot (id BIGINT,tenant_id BIGINT,version_id BIGINT,deleted TINYINT,facts_json JSON,revision_no INT);
CREATE TABLE dcc_registration_certificate_access_request (id BIGINT,tenant_id BIGINT,certificate_id BIGINT,deleted TINYINT,status VARCHAR(32),request_type VARCHAR(64),detail_json JSON);
CREATE TABLE dcc_registration_certificate_bpm_binding (tenant_id BIGINT,request_id BIGINT,status VARCHAR(32));
CREATE TABLE dcc_project_code (id BIGINT,tenant_id BIGINT,product_master_id BIGINT,deleted TINYINT,library_scope VARCHAR(24),status VARCHAR(24));
CREATE TABLE dcc_registration_certificate_audit (
 tenant_id BIGINT,owner_company_id BIGINT,certificate_id BIGINT,version_id BIGINT,snapshot_id BIGINT,
 event_key VARCHAR(64),event_type VARCHAR(64),actor_id BIGINT,result VARCHAR(32),result_code VARCHAR(32),detail_json JSON,
 id BIGINT AUTO_INCREMENT PRIMARY KEY, UNIQUE KEY uk_dcc_reg_cert_audit_event(tenant_id,event_key));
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
    # This is a real approved project reassignment. Both product snapshots and the
    # original certificate master stay intact even when the new project's master differs.
    def reassign(master, expected, *, old=None, updated=None, reviewed=None,
                 approval='APPROVED', tenant=7, project_status='ENABLE', scope='PROJECT',
                 project_tenant=7, revision=5, request_status='APPROVED', new_master=None, project_master='30'):
        base = {'projectCodeIds': [50], 'ownProduct': True,
                'projectProducts': [], 'catalogDetailIds': [701, 702]}
        base.update(old or {})
        after = dict(base, projectCodeIds=[51])
        after.update(updated or {})
        if base.get('projectProducts') is None:
            del base['projectProducts']
            if 'projectProducts' not in (updated or {}):
                del after['projectProducts']
        choice = {'ownerCompanyId': 8, 'ownProduct': True, 'projectCodeIds': [51],
                  'products': base.get('projectProducts')}
        choice.update(reviewed or {})
        request = {'operation': 'MODIFY_CERTIFICATE_ATTRIBUTES', 'snapshotId': 300,
                   'input': {'expectedRowVersion': revision, 'projectCodeIds': [51]},
                   'before': {'products': base.get('projectProducts'), 'projectCodeIds': [50]},
                   'after': choice}
        sql = f"""
START TRANSACTION;
INSERT INTO dcc_registration_certificate VALUES(2,7,8,{master},50,'2025-12-01',0,'ACTIVE',5,3000,NULL,300,'55',NOW(),'55');
INSERT INTO dcc_project_code VALUES(51,{project_tenant},{project_master},0,'{scope}','{project_status}');
INSERT INTO dcc_registration_certificate_snapshot (id,tenant_id,version_id,deleted,facts_json) VALUES
 (300,7,3000,0,'{json.dumps(base)}'),(301,7,3000,0,'{json.dumps(after)}');
INSERT INTO dcc_registration_certificate_access_request
 VALUES(2,{tenant},2,0,'{request_status}','UPLOAD_CERTIFICATE','{json.dumps(request)}');
INSERT INTO dcc_registration_certificate_bpm_binding VALUES(7,2,'{approval}');
UPDATE dcc_registration_certificate SET project_code_id=51,product_master_id={new_master or master},
 current_snapshot_id=301,row_version=6 WHERE id=2;
SELECT project_code_id,product_master_id,current_snapshot_id,row_version FROM dcc_registration_certificate WHERE id=2;
ROLLBACK;
"""
        result = fixture(sql, rejected=not expected)
        if expected:
            assert result == f'51\t{master}\t301\t6', result

    assert fixture(PREFLIGHT).endswith(':UNSUPPORTED_MASTER_TRIGGER')
    fixture(PREVIOUS)
    assert contract_status() == 'DATABASE_CONTRACT_FAIL:dcc-certificate-retained-delete'
    reassign('NULL', False)
    reassign('20', False)
    checks.append('12/11 blocks a valid reassignment with a different or missing original master')
    assert fixture(PREFLIGHT) == 'TARGET_PREFLIGHT_PASS:' + MIGRATION_ID
    fixture(MIGRATION)
    assert fixture(PREFLIGHT).endswith(':UNSUPPORTED_MASTER_TRIGGER')
    assert contract_status() == 'DATABASE_CONTRACT_FAIL:dcc-certificate-retained-delete'
    fixture(DIRECT)
    assert contract_status() == 'DATABASE_CONTRACT_FAIL:dcc-certificate-retained-delete'
    fixture(OPTIONAL_PROJECT)
    assert contract_status() == 'DATABASE_CONTRACT_PASS:dcc-certificate-retained-delete'
    checks.append('only the final optional-project migration satisfies the current contract')
    fixture(OPTIONAL_PROJECT.replace("b.status='APPROVED'", "b.status='PENDING'"))
    assert contract_status() == 'DATABASE_CONTRACT_FAIL:dcc-certificate-retained-delete'
    fixture(OPTIONAL_PROJECT)
    checks.append('changing the required approval state is rejected')
    def clear_project(audited_ids, allowed):
        facts = {'ownProduct': True, 'projectCodeIds': [], 'firstObtainedDate': '2025-12-01'}
        audit = {'mode': 'DIRECT', 'input': {'reason': 'project removed', 'expectedRowVersion': 5},
                 'snapshotId': 300, 'versionStatus': 'CURRENT',
                 'after': {'ownerCompanyId': 8, 'ownProduct': True, 'projectCodeIds': audited_ids}}
        result = fixture(f"""
START TRANSACTION;
INSERT INTO dcc_registration_certificate VALUES(2,7,8,20,50,'2025-12-01',0,'ACTIVE',5,3000,NULL,300,'55',NOW(),'55');
INSERT INTO dcc_registration_certificate_version (id,tenant_id,status,deleted,certificate_id) VALUES(3000,7,'CURRENT',0,2);
INSERT INTO dcc_registration_certificate_snapshot VALUES(301,7,3000,0,'{json.dumps(facts)}',2);
INSERT INTO dcc_registration_certificate_audit
 (tenant_id,owner_company_id,certificate_id,version_id,snapshot_id,event_key,event_type,actor_id,result,result_code,detail_json)
 VALUES(7,8,2,3000,301,'DIRECT_CORRECTION:2','MODIFY_CERTIFICATE_ATTRIBUTES',55,'SUCCESS','0','{json.dumps(audit)}');
UPDATE dcc_registration_certificate SET project_code_id=NULL,current_snapshot_id=301,row_version=6 WHERE id=2;
SELECT project_code_id IS NULL FROM dcc_registration_certificate WHERE id=2;
ROLLBACK;
""", rejected=not allowed, error_code=1292 if audited_ids is None else 1644)
        if allowed:
            assert result == '1'

    clear_project([50], False)
    # A JSON null is rejected by MySQL strict conversion before the custom guard.
    clear_project(None, False)
    clear_project([], True)
    checks.append('only a matching, explicitly empty audited project selection can clear the project')
    reassign('NULL', True)
    reassign('NULL', True, project_master='NULL')
    reassign('NULL', True, old={'projectProducts': None, 'projectProduct': {'id': 52}})
    reassign('20', True, old={'catalogDetailIds': None, 'projectProducts': []})
    reassign('20', True, old={'catalogDetailIds': [], 'projectProducts': [{'id': 52}]})
    reassign('20', True, old={'catalogDetailIds': [701], 'projectProduct': {'id': 52}})
    reassign('20', True, old={'projectProducts': [{'id': 52}, {'id': 53}]})
    checks.append('a project change retains null and non-null masters, legacy products and zero, one or several catalog selections')
    for kwargs in [
        {'old': {'catalogDetailIds': None}, 'updated': {'catalogDetailIds': []}},
        {'tenant': 8}, {'project_tenant': 8}, {'scope': 'GENERAL'}, {'project_status': 'DISABLE'},
        {'approval': 'PENDING'}, {'request_status': 'SUBMITTED'}, {'revision': 4},
        {'new_master': '27'}, {'new_master': '30'}, {'reviewed': {'products': [{'id': 52}]}},
        {'updated': {'catalogDetailIds': []}}, {'updated': {'projectProduct': {'id': 52}}},
        {'updated': {'projectProducts': [{'id': 52}]}}, {'updated': {'ownProduct': False}},
        {'updated': {'projectCodeIds': [50]}},
        {'old': {'projectProducts': [{'id': 52}]}, 'updated': {'projectProducts': []}, 'reviewed': {'products': []}},
    ]:
        reassign('20', False, **kwargs)
    reassign('NULL', False, project_master='NULL', project_tenant=8)
    reassign('NULL', False, project_master='NULL', updated={'catalogDetailIds': []})
    checks.append('unauthorized, stale, inactive, cross-tenant and changed relationship attempts are rejected')
    fixture('''INSERT INTO dcc_registration_certificate VALUES(1,1,10,20,30,'2000-01-01',0,'ACTIVE',1,100,NULL,1000,'55',NOW(),'55');
INSERT INTO dcc_registration_certificate_version (id,tenant_id,status,deleted) VALUES(100,1,'ACTIVE',0);
INSERT INTO dcc_project_code VALUES(30,1,20,0,'PROJECT','ENABLE'),(31,1,21,0,'PROJECT','ENABLE');
INSERT INTO dcc_registration_certificate_snapshot (id,tenant_id,version_id,deleted,facts_json) VALUES(1000,1,100,0,'{}'),(1001,1,100,0,'{"ownProduct":true,"projectCodeIds":[31],"projectProducts":[{"id":21}]}');
''')
    correction = 'UPDATE dcc_registration_certificate SET owner_company_id=11,product_master_id=21,project_code_id=31,current_snapshot_id=1001,row_version=2 WHERE id=1;'
    fixture(correction, True)
    fixture('''INSERT INTO dcc_registration_certificate_access_request VALUES(1,1,1,0,'APPROVED','UPLOAD_CERTIFICATE','{"operation":"MODIFY_CERTIFICATE_ATTRIBUTES","input":{"expectedRowVersion":1},"snapshotId":1000,"after":{"ownerCompanyId":11,"projectCodeIds":[31],"ownProduct":true,"products":[{"id":21}]}}');
INSERT INTO dcc_registration_certificate_bpm_binding VALUES(1,1,'APPROVED');''')
    fixture(correction)
    assert fixture('SELECT owner_company_id,product_master_id,project_code_id,row_version FROM dcc_registration_certificate WHERE id=1;') == '11\t21\t31\t2'
    checks.append('unapproved identity change is rejected; matching approved correction succeeds')
    fixture('UPDATE dcc_registration_certificate SET deleted=1,row_version=3 WHERE id=1;', True)
    fixture('''INSERT INTO dcc_registration_certificate_audit (tenant_id,owner_company_id,certificate_id,version_id,snapshot_id,event_key,event_type,actor_id,result,result_code,detail_json) VALUES(1,11,1,100,1001,'delete-1','CERTIFICATE_DELETE_SUCCEEDED',55,'SUCCESS','OK','{"commandKind":"CERTIFICATE_DELETE","expectedRowVersion":2}');''')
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
