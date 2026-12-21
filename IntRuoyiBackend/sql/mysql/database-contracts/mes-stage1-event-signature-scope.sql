SELECT CASE WHEN
  (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_process_pool_event'
        AND INDEX_NAME='uk_mes_pro_process_pool_event_signature' AND NON_UNIQUE=0)='tenant_id,checked_signature_id,deleted,pqc_signature_member_task_id'
  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_pro_process_pool_event' AND COLUMN_NAME='checked_signature_id'
    AND DATA_TYPE='bigint' AND EXTRA='VIRTUAL GENERATED')
  THEN 'DATABASE_CONTRACT_PASS:mes-stage1-event-signature-scope'
  ELSE 'DATABASE_CONTRACT_FAIL:mes-stage1-event-signature-scope' END;
