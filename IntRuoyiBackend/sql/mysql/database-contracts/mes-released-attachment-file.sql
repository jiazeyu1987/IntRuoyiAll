SELECT CASE WHEN
  EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_released_attachment_file' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_released_attachment_file'
    AND ((IS_NULLABLE='NO' AND (
      (COLUMN_NAME='id' AND COLUMN_TYPE='bigint' AND EXTRA='auto_increment')
      OR (EXTRA='' AND (
        (COLUMN_NAME IN ('tenant_id','batch_id','active_order_id','file_id','actor_id') AND COLUMN_TYPE='bigint')
        OR (COLUMN_NAME='source_attachment_id' AND COLUMN_TYPE='bigint' AND COLUMN_DEFAULT='0')
        OR (COLUMN_NAME IN ('category_key','sha256') AND COLUMN_TYPE='varchar(64)' AND CHARACTER_SET_NAME='utf8mb4')
        OR (COLUMN_NAME='file_name' AND COLUMN_TYPE='varchar(512)' AND CHARACTER_SET_NAME='utf8mb4')
        OR (COLUMN_NAME='content_type' AND COLUMN_TYPE='varchar(255)' AND CHARACTER_SET_NAME='utf8mb4')
        OR (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)' AND COLUMN_DEFAULT='b''0''')))
      OR (COLUMN_NAME='create_time' AND COLUMN_TYPE='datetime' AND COLUMN_DEFAULT='CURRENT_TIMESTAMP' AND EXTRA='DEFAULT_GENERATED')
      OR (COLUMN_NAME='update_time' AND COLUMN_TYPE='datetime' AND COLUMN_DEFAULT='CURRENT_TIMESTAMP' AND EXTRA='DEFAULT_GENERATED on update CURRENT_TIMESTAMP')))
    OR (COLUMN_NAME IN ('creator','updater') AND IS_NULLABLE='YES' AND COLUMN_TYPE='varchar(64)' AND CHARACTER_SET_NAME='utf8mb4' AND COLUMN_DEFAULT='' AND EXTRA='')))=16
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_released_attachment_file'
    AND INDEX_NAME IN ('PRIMARY','uk_released_attachment_file','idx_released_attachment_batch'))=6
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_released_attachment_file'
    AND SUB_PART IS NULL AND IS_VISIBLE='YES' AND (
      (INDEX_NAME='PRIMARY' AND NON_UNIQUE=0 AND SEQ_IN_INDEX=1 AND COLUMN_NAME='id')
      OR (INDEX_NAME='uk_released_attachment_file' AND NON_UNIQUE=0 AND SEQ_IN_INDEX=1 AND COLUMN_NAME='file_id')
      OR (INDEX_NAME='idx_released_attachment_batch' AND NON_UNIQUE=1 AND (
        (SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id') OR (SEQ_IN_INDEX=2 AND COLUMN_NAME='batch_id')
        OR (SEQ_IN_INDEX=3 AND COLUMN_NAME='category_key') OR (SEQ_IN_INDEX=4 AND COLUMN_NAME='source_attachment_id')))))=6
  THEN 'DATABASE_CONTRACT_PASS:mes-released-attachment-file'
  ELSE 'DATABASE_CONTRACT_FAIL:mes-released-attachment-file' END;
