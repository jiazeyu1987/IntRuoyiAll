-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260612_erp_kingdee_sync_runtime; type=schema; riskLevel=low; requiresTargetPreflight=true; applyOrder=1
-- Guard only. Keep the 20261128 ALTER immutable; never backfill target codes or adopt unrecorded DDL.
-- Recheck with writers stopped immediately before its catalog-bound dependent ALTER.
DROP PROCEDURE IF EXISTS check_erp_sync_target_admission_20261129;
DELIMITER $$
CREATE PROCEDURE check_erp_sync_target_admission_20261129()
BEGIN
  IF NOT (
  (SELECT COUNT(*) FROM information_schema.TABLES
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='erp_kingdee_sync_run'
      AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=1
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='erp_kingdee_sync_run' AND (
      (COLUMN_NAME='trigger_type' AND COLUMN_TYPE='varchar(32)' AND IS_NULLABLE='NO') OR
      (COLUMN_NAME='sync_type' AND COLUMN_TYPE='varchar(64)' AND IS_NULLABLE='NO') OR
      (COLUMN_NAME='tenant_id' AND DATA_TYPE='bigint' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') OR
      (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO')))=4
  AND NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='erp_kingdee_sync_run' AND COLUMN_NAME='target_code')
  AND NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='erp_kingdee_sync_run' AND INDEX_NAME='idx_erp_sync_run_target')
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='ERP_SYNC_TARGET_UNSUPPORTED_RUN_SCHEMA';
  END IF;
END$$
DELIMITER ;
CALL check_erp_sync_target_admission_20261129();
DROP PROCEDURE check_erp_sync_target_admission_20261129;
