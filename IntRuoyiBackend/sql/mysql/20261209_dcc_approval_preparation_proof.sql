-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261012_dcc_obsolete_form_runtime; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Deploy with the key-free receipt verifier. Preserve frozen database evidence; never import client tokens.
-- Stop old application writers during migration and backend switch. Existing browser previews must be refreshed.
CREATE TABLE IF NOT EXISTS dcc_approval_preparation_proof (
  tenant_id BIGINT NOT NULL,
  proof_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  payload_json LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  create_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (tenant_id,proof_type,token_hash)
) ENGINE=InnoDB;

DROP PROCEDURE IF EXISTS migrate_dcc_preparation_proof_20261209;
DELIMITER $$
CREATE PROCEDURE migrate_dcc_preparation_proof_20261209()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  DROP TEMPORARY TABLE IF EXISTS tmp_dcc_preparation_proof;
  CREATE TEMPORARY TABLE tmp_dcc_preparation_proof (
    tenant_id BIGINT NOT NULL, proof_type VARCHAR(16) NOT NULL,
    token VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    payload_json LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL
  );
  START TRANSACTION;
  INSERT INTO tmp_dcc_preparation_proof
  SELECT tenant_id,'MATRIX',SUBSTRING_INDEX(JSON_UNQUOTE(JSON_EXTRACT(runtime_approval_nodes_json,'$.nativeSupervisorSource.sourceToken')),'.',-1),
    JSON_EXTRACT(runtime_approval_nodes_json,'$.nativeSupervisorSource.payload')
  FROM dcc_controlled_file_route_snapshot
  WHERE JSON_TYPE(JSON_EXTRACT(runtime_approval_nodes_json,'$.nativeSupervisorSource'))='OBJECT';
  INSERT INTO tmp_dcc_preparation_proof
  SELECT tenant_id,'MATRIX',SUBSTRING_INDEX(JSON_UNQUOTE(JSON_EXTRACT(runtime_approval_nodes_json,'$.applicationCustomSource.proof.sourceToken')),'.',-1),
    JSON_EXTRACT(runtime_approval_nodes_json,'$.applicationCustomSource.proof.payload')
  FROM dcc_controlled_file_route_snapshot
  WHERE JSON_TYPE(JSON_EXTRACT(runtime_approval_nodes_json,'$.applicationCustomSource.proof'))='OBJECT';
  INSERT INTO tmp_dcc_preparation_proof
  SELECT tenant_id,'OBSOLETE',JSON_UNQUOTE(JSON_EXTRACT(canonical_preparation_json,'$.authorizationToken')),
    JSON_REMOVE(canonical_preparation_json,'$.authorizationToken')
  FROM dcc_obsolete_form_runtime_snapshot;
  -- V1 predates the obsolete runtime table. Only verified SUBMIT snapshots are evidence;
  -- editable instance data, DRAFT and unverified REWORK_SUBMIT snapshots are not.
  INSERT INTO tmp_dcc_preparation_proof
  SELECT s.tenant_id,'OBSOLETE',JSON_UNQUOTE(JSON_EXTRACT(s.form_data_json,'$.dccExecutionPreparation.authorizationToken')),
    JSON_REMOVE(JSON_EXTRACT(s.form_data_json,'$.dccExecutionPreparation'),'$.authorizationToken')
  FROM bpm_form_action_snapshot s JOIN bpm_form_action_instance i
    ON i.tenant_id=s.tenant_id AND i.id=s.instance_id
  WHERE s.snapshot_type='SUBMIT' AND i.data_domain='DCC' AND i.system_code='DCC'
    AND i.object_type='CONTROLLED_FILE' AND i.action_code='OBSOLETE'
    AND i.bpm_process_instance_id IS NOT NULL AND LENGTH(TRIM(i.bpm_process_instance_id))>0
    AND JSON_UNQUOTE(JSON_EXTRACT(s.form_data_json,'$.dccExecutionPreparation.formatVersion'))='DCC_OBSOLETE_FORM_PREPARATION_V1';
  IF EXISTS(SELECT 1 FROM tmp_dcc_preparation_proof WHERE tenant_id<=0
      OR token NOT REGEXP '^[A-Za-z0-9_-]{43}$' OR JSON_TYPE(payload_json)<>'OBJECT') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='DCC_PREPARATION_PROOF_INVALID_FROZEN_SOURCE';
  END IF;
  -- All imported payloads above are normalized by MySQL JSON functions.
  IF EXISTS(SELECT 1 FROM tmp_dcc_preparation_proof
      GROUP BY tenant_id,proof_type,token HAVING COUNT(DISTINCT payload_json)>1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='DCC_PREPARATION_PROOF_CONFLICTING_FROZEN_SOURCE';
  END IF;
  IF EXISTS(SELECT 1 FROM tmp_dcc_preparation_proof a JOIN dcc_approval_preparation_proof b
      ON a.tenant_id=b.tenant_id AND a.proof_type=b.proof_type AND SHA2(a.token,256)=b.token_hash
      WHERE JSON_EXTRACT(a.payload_json,'$')<>JSON_EXTRACT(b.payload_json,'$')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='DCC_PREPARATION_PROOF_EXISTING_RECEIPT_CHANGED';
  END IF;
  INSERT INTO dcc_approval_preparation_proof(tenant_id,proof_type,token_hash,payload_json)
  SELECT DISTINCT a.tenant_id,a.proof_type,SHA2(a.token,256),a.payload_json
  FROM tmp_dcc_preparation_proof a
  WHERE NOT EXISTS(SELECT 1 FROM dcc_approval_preparation_proof b
    WHERE b.tenant_id=a.tenant_id AND b.proof_type=a.proof_type AND b.token_hash=SHA2(a.token,256));
  COMMIT;
  DROP TEMPORARY TABLE tmp_dcc_preparation_proof;
END$$
DELIMITER ;
CALL migrate_dcc_preparation_proof_20261209();
DROP PROCEDURE migrate_dcc_preparation_proof_20261209;
-- The local launcher must not mistake a failed backfill for a completed migration.
ALTER TABLE dcc_approval_preparation_proof COMMENT='DCC_PREPARATION_PROOF_V1_READY';
