-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260930_dcc_a_lifecycle; type=schema; riskLevel=medium
-- Preserve the original department obligation and historical single-person signatures.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS dcc_multiple_signoff_members;
DELIMITER $$
CREATE PROCEDURE dcc_multiple_signoff_members()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_controlled_file_task_assignee_snapshot'
        AND COLUMN_NAME='signoff_members_json') THEN
    ALTER TABLE dcc_controlled_file_task_assignee_snapshot
      ADD COLUMN signoff_members_json LONGTEXT NULL COMMENT 'Frozen actual signers and their individual BPM tasks';
  END IF;
END$$
DELIMITER ;
CALL dcc_multiple_signoff_members();
DROP PROCEDURE dcc_multiple_signoff_members;
