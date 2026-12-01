SELECT CASE WHEN
  EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')
  AND EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_operate_log' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND EXTRA='' AND (
    (COLUMN_NAME='id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='tenant_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='operation_id' AND COLUMN_TYPE='varchar(96)' AND IS_NULLABLE='NO' AND COLLATION_NAME='ascii_bin')
    OR (COLUMN_NAME='subject_id' AND COLUMN_TYPE='varchar(128)' AND IS_NULLABLE='NO' AND COLLATION_NAME='ascii_bin')
    OR (COLUMN_NAME='source_key' AND COLUMN_TYPE='varbinary(1024)' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='source_key_sha256' AND COLUMN_TYPE='binary(32)' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='source_payload_hash' AND COLUMN_TYPE='binary(32)' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='identity_json' AND COLUMN_TYPE='json' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='source_json' AND COLUMN_TYPE='json' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='result_json' AND COLUMN_TYPE='json' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='created_at_utc' AND COLUMN_TYPE='datetime(3)' AND IS_NULLABLE='NO')
    OR (COLUMN_NAME='operate_log_id' AND COLUMN_TYPE='bigint' AND IS_NULLABLE='YES')))=12
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND INDEX_NAME='PRIMARY')=1
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND INDEX_NAME='PRIMARY' AND NON_UNIQUE=0 AND SUB_PART IS NULL AND ((SEQ_IN_INDEX=1 AND COLUMN_NAME='id')))=1
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND INDEX_NAME='uk_permission_command_source')=3
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND INDEX_NAME='uk_permission_command_source' AND NON_UNIQUE=0 AND SUB_PART IS NULL AND ((SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id') OR (SEQ_IN_INDEX=2 AND COLUMN_NAME='operation_id') OR (SEQ_IN_INDEX=3 AND COLUMN_NAME='source_key_sha256')))=3
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND INDEX_NAME='uk_permission_command_log')=2
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND INDEX_NAME='uk_permission_command_log' AND NON_UNIQUE=0 AND SUB_PART IS NULL AND ((SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id') OR (SEQ_IN_INDEX=2 AND COLUMN_NAME='operate_log_id')))=2
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND INDEX_NAME='idx_permission_command_subject')=3
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt' AND INDEX_NAME='idx_permission_command_subject' AND NON_UNIQUE=1 AND SUB_PART IS NULL AND ((SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id') OR (SEQ_IN_INDEX=2 AND COLUMN_NAME='subject_id') OR (SEQ_IN_INDEX=3 AND COLUMN_NAME='id')))=3
  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_operate_log' AND COLUMN_NAME='extra' AND COLUMN_TYPE='mediumtext' AND COLLATION_NAME='utf8mb4_unicode_ci' AND IS_NULLABLE='YES' AND EXTRA='')
 THEN 'DATABASE_CONTRACT_PASS:permission-command-operate-log'
 ELSE 'DATABASE_CONTRACT_FAIL:permission-command-operate-log' END;
