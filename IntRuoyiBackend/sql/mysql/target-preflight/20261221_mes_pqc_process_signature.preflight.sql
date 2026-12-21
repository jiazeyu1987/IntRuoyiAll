-- release-target-preflight: migrationId=20261221_mes_pqc_process_signature; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_process_pool_event'
        AND INDEX_NAME='uk_mes_pro_process_pool_event_signature' AND NON_UNIQUE=0)='tenant_id,checked_signature_id,deleted'
  AND NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_pro_process_pool_event' AND COLUMN_NAME='pqc_signature_member_task_id')
  THEN 'TARGET_PREFLIGHT_PASS:20261221_mes_pqc_process_signature'
  ELSE 'TARGET_PREFLIGHT_BLOCKED:20261221_mes_pqc_process_signature:EVENT_SIGNATURE_SHAPE' END;
