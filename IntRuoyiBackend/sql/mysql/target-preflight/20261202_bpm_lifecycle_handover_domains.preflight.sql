-- release-target-preflight: migrationId=20261202_bpm_lifecycle_handover_domains; allowedEnvironments=test,backup,prod
-- A missing table is admitted only because the declared creation dependency runs first.
-- When present, require the original source shape; reject partial/already-applied target columns.
SELECT CASE WHEN
  NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover')
  OR (
    EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover'
      AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')
    AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover')=14
    AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover'
      AND IS_NULLABLE='NO' AND GENERATION_EXPRESSION='' AND (
        (COLUMN_NAME='id' AND COLUMN_TYPE='bigint' AND EXTRA='auto_increment')
        OR (COLUMN_NAME IN ('tenant_id','previous_user_id','recipient_id','actor_id') AND COLUMN_TYPE='bigint' AND EXTRA='')
        OR (COLUMN_NAME IN ('task_id','process_instance_id','document_no') AND COLUMN_TYPE='varchar(64)' AND EXTRA='')
        OR (COLUMN_NAME IN ('task_name','previous_name','recipient_name') AND COLUMN_TYPE='varchar(255)' AND EXTRA='')
        OR (COLUMN_NAME='document_type' AND COLUMN_TYPE='varchar(32)' AND EXTRA='')
        OR (COLUMN_NAME='reason' AND COLUMN_TYPE='varchar(500)' AND EXTRA='')
        OR (COLUMN_NAME='create_time' AND COLUMN_TYPE='datetime' AND COLUMN_DEFAULT='CURRENT_TIMESTAMP' AND EXTRA='DEFAULT_GENERATED')
      ))=14
    AND (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover' AND INDEX_NAME='PRIMARY' AND NON_UNIQUE=0)='id'
    AND (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover' AND INDEX_NAME='idx_previous')='tenant_id,previous_user_id,id'
    AND (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover' AND INDEX_NAME='idx_recipient')='tenant_id,recipient_id,id'
  )
THEN 'TARGET_PREFLIGHT_PASS:20261202_bpm_lifecycle_handover_domains'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261202_bpm_lifecycle_handover_domains:SOURCE_SHAPE_OR_TARGET_COLLISION' END;
