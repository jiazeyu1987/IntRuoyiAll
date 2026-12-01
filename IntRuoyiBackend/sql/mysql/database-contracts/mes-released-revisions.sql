SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('mes_released_parameter_revision','mes_released_record_revision') AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=2
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('mes_released_parameter_revision','mes_released_record_revision') AND EXTRA=''
    AND ((IS_NULLABLE='NO' AND (
      (COLUMN_NAME IN ('tenant_id','batch_id','release_id','actor_id','signature_id') AND COLUMN_TYPE='bigint')
      OR (COLUMN_NAME='field_key' AND COLUMN_TYPE='char(64)' AND CHARACTER_SET_NAME='ascii')
      OR (COLUMN_NAME='revision' AND COLUMN_TYPE='int')
      OR (COLUMN_NAME='field_identity' AND COLUMN_TYPE='json')
      OR (COLUMN_NAME='reason' AND COLUMN_TYPE='varchar(512)' AND CHARACTER_SET_NAME='utf8mb4')
      OR (COLUMN_NAME='actor_name' AND COLUMN_TYPE='varchar(128)' AND CHARACTER_SET_NAME='utf8mb4')
      OR (COLUMN_NAME='signed_at' AND COLUMN_TYPE='datetime(3)')
      OR (TABLE_NAME='mes_released_parameter_revision' AND COLUMN_NAME='after_value' AND COLUMN_TYPE='varchar(512)' AND CHARACTER_SET_NAME='utf8mb4')
      OR (TABLE_NAME='mes_released_record_revision' AND COLUMN_NAME IN ('before_value','after_value') AND COLUMN_TYPE='mediumtext' AND CHARACTER_SET_NAME='utf8mb4')
      OR (TABLE_NAME='mes_released_record_revision' AND COLUMN_NAME='review_required' AND COLUMN_TYPE='bit(1)')))
    OR (IS_NULLABLE='YES' AND CHARACTER_SET_NAME='utf8mb4' AND (
      (TABLE_NAME='mes_released_parameter_revision' AND COLUMN_NAME='before_value' AND COLUMN_TYPE='text')
      OR (TABLE_NAME='mes_released_record_revision' AND COLUMN_NAME='review_reason' AND COLUMN_TYPE='varchar(512)')))))=28
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('mes_released_parameter_revision','mes_released_record_revision') AND INDEX_NAME='PRIMARY')=8
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('mes_released_parameter_revision','mes_released_record_revision') AND INDEX_NAME='PRIMARY' AND NON_UNIQUE=0 AND SUB_PART IS NULL
    AND ((SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id') OR (SEQ_IN_INDEX=2 AND COLUMN_NAME='batch_id')
      OR (SEQ_IN_INDEX=3 AND COLUMN_NAME='field_key') OR (SEQ_IN_INDEX=4 AND COLUMN_NAME='revision')))=8
  THEN 'DATABASE_CONTRACT_PASS:mes-released-revisions'
  ELSE 'DATABASE_CONTRACT_FAIL:mes-released-revisions' END;
