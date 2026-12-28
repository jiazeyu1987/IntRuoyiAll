-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260930_dcc_c_revision_identity,20261102_dcc_controlled_import_provenance; type=schema; riskLevel=medium
-- Empty variant / zero owner preserve the existing workflow and legacy keys.
-- Old imports are checked against the actual source names and versions at upload time.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS migrate_dcc_controlled_import_identity;
DELIMITER $$
CREATE PROCEDURE migrate_dcc_controlled_import_identity()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='dcc_controlled_file_master' AND column_name='import_variant') THEN
    ALTER TABLE dcc_controlled_file_master
      ADD COLUMN import_variant CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '',
      DROP INDEX uk_dcc_new_logical_file_identity,
      ADD UNIQUE KEY uk_dcc_new_logical_file_identity
        (tenant_id, dcc_project_code_id, file_type_taxonomy_leaf_id, normalized_file_number, import_variant);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='dcc_controlled_file_name_claim' AND column_name='import_master_id') THEN
    ALTER TABLE dcc_controlled_file_name_claim
      ADD COLUMN import_master_id BIGINT NOT NULL DEFAULT 0,
      DROP INDEX uk_dcc_c_source_name, DROP INDEX uk_dcc_c_number,
      ADD UNIQUE KEY uk_dcc_c_source_name (tenant_id, source_name_key, active_unique_flag, import_master_id),
      ADD UNIQUE KEY uk_dcc_c_number
        (tenant_id, dcc_project_code_id, file_type_taxonomy_leaf_id, number_key, active_unique_flag, import_master_id);
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND non_unique=0 AND
        ((table_name='dcc_controlled_file_master' AND index_name='uk_dcc_new_logical_file_identity'
           AND seq_in_index=5 AND column_name='import_variant')
        OR (table_name='dcc_controlled_file_name_claim' AND index_name='uk_dcc_c_source_name'
           AND seq_in_index=4 AND column_name='import_master_id')
        OR (table_name='dcc_controlled_file_name_claim' AND index_name='uk_dcc_c_number'
           AND seq_in_index=6 AND column_name='import_master_id'))) <> 3 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Unexpected DCC controlled upload identity indexes';
  END IF;
END$$
DELIMITER ;
CALL migrate_dcc_controlled_import_identity();
DROP PROCEDURE migrate_dcc_controlled_import_identity;
