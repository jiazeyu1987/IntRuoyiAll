-- release-target-preflight: migrationId=20261129_erp_kingdee_sync_target_admission; allowedEnvironments=test,backup,prod
-- Admission for the immutable ALTER: both target objects must be absent.
SELECT CASE WHEN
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
THEN 'TARGET_PREFLIGHT_PASS:20261129_erp_kingdee_sync_target_admission'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261129_erp_kingdee_sync_target_admission:UNSUPPORTED_RUN_SCHEMA' END;
