-- release-target-preflight: migrationId=20261215_mes_erp_work_order_create_time; allowedEnvironments=test,backup,prod
-- Admit only the expected sync-record table shape, with the new column absent.
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_kingdee_production_order_sync_record'
      AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=1
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_kingdee_production_order_sync_record' AND (
      (COLUMN_NAME='id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') OR
      (COLUMN_NAME='source_fid' AND COLUMN_TYPE='varchar(64)' AND IS_NULLABLE='NO') OR
      (COLUMN_NAME='source_material_number' AND COLUMN_TYPE='varchar(64)' AND IS_NULLABLE='NO') OR
      (COLUMN_NAME='work_order_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') OR
      (COLUMN_NAME='tenant_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') OR
      (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO')))=6
  AND NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_kingdee_production_order_sync_record'
      AND COLUMN_NAME='source_create_time')
THEN 'TARGET_PREFLIGHT_PASS:20261215_mes_erp_work_order_create_time'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261215_mes_erp_work_order_create_time:UNSUPPORTED_SYNC_RECORD_SCHEMA' END;
