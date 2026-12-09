-- release-target-preflight: migrationId=20261209_mes_pqc_review_group_lock_index; allowedEnvironments=test,backup,prod
SELECT CASE
  WHEN (SELECT COUNT(*) FROM information_schema.TABLES
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_process_pool_event'
          AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 1
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_process_pool_event'
          AND COLUMN_NAME IN ('tenant_id','event_type','deleted','raw_payload','id')) <> 5
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_mes_pqc_review_group_lock_index:EVENT_SCHEMA_MISMATCH'
  WHEN EXISTS (SELECT 1 FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_process_pool_event'
                 AND COLUMN_NAME='pqc_submission_group_hash')
    OR EXISTS (SELECT 1 FROM information_schema.STATISTICS
               WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_process_pool_event'
                 AND INDEX_NAME='idx_pqc_review_group')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_mes_pqc_review_group_lock_index:TARGET_ALREADY_EXISTS'
  WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_event
               WHERE raw_payload IS NOT NULL AND JSON_VALID(raw_payload)=0)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_mes_pqc_review_group_lock_index:INVALID_PAYLOAD_JSON'
  ELSE 'TARGET_PREFLIGHT_PASS:20261209_mes_pqc_review_group_lock_index'
END;
