-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261227_dcc_controlled_import_identity; type=schema; riskLevel=medium
-- Preserve each retired import claim even when the next version has the same basename or number.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS migrate_dcc_offline_revision;
DELIMITER $$
CREATE PROCEDURE migrate_dcc_offline_revision()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='dcc_controlled_file' AND column_name='change_form_included') THEN
    ALTER TABLE dcc_controlled_file ADD COLUMN change_form_included BIT NULL COMMENT '线下升版正文是否包含文件变更单';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='dcc_controlled_file_name_claim' AND column_name='archived_version_id') THEN
    ALTER TABLE dcc_controlled_file_name_claim
      ADD COLUMN archived_version_id BIGINT NOT NULL DEFAULT 0,
      DROP INDEX uk_dcc_c_source_name, DROP INDEX uk_dcc_c_number,
      ADD UNIQUE KEY uk_dcc_c_source_name (tenant_id, source_name_key, active_unique_flag, import_master_id, archived_version_id),
      ADD UNIQUE KEY uk_dcc_c_number
        (tenant_id, dcc_project_code_id, file_type_taxonomy_leaf_id, number_key, active_unique_flag, import_master_id, archived_version_id);
  END IF;
END$$
DELIMITER ;
CALL migrate_dcc_offline_revision();
DROP PROCEDURE migrate_dcc_offline_revision;
