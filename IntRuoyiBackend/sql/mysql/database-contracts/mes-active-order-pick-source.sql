SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME IN ('mes_pro_process_pool_active_order','mes_pro_active_order_pick_revision')
    AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=2
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_pro_process_pool_active_order' AND EXTRA=''
    AND ((COLUMN_NAME='pick_selection_json' AND COLUMN_TYPE='mediumtext' AND IS_NULLABLE='YES'
      AND COLUMN_DEFAULT IS NULL AND CHARACTER_SET_NAME='utf8mb4')
    OR (COLUMN_NAME='pick_source_referenced' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT='b''0''')))=2
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_pro_active_order_pick_revision' AND EXTRA='' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT IS NULL
    AND ((COLUMN_NAME IN ('tenant_id','active_order_id') AND COLUMN_TYPE='bigint')
      OR (COLUMN_NAME='revision' AND COLUMN_TYPE='int')
      OR (COLUMN_NAME='selection_json' AND COLUMN_TYPE='mediumtext' AND CHARACTER_SET_NAME='utf8mb4')))=4
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_pro_active_order_pick_revision' AND INDEX_NAME='PRIMARY')=3
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_pro_active_order_pick_revision' AND INDEX_NAME='PRIMARY' AND NON_UNIQUE=0 AND SUB_PART IS NULL
    AND ((SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id') OR (SEQ_IN_INDEX=2 AND COLUMN_NAME='active_order_id')
      OR (SEQ_IN_INDEX=3 AND COLUMN_NAME='revision')))=3
  THEN 'DATABASE_CONTRACT_PASS:mes-active-order-pick-source'
  ELSE 'DATABASE_CONTRACT_FAIL:mes-active-order-pick-source' END;
