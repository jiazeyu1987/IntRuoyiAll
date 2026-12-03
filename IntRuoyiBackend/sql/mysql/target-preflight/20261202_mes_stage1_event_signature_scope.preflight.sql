-- release-target-preflight: migrationId=20261202_mes_stage1_event_signature_scope; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_process_pool_event'
        AND INDEX_NAME='uk_mes_pro_process_pool_event_signature' AND NON_UNIQUE=0)='tenant_id,signature_id,deleted'
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_pro_process_pool_event'
    AND COLUMN_NAME IN ('simulated','simulation_stage','event_type','template_type','signature_id'))=5
  AND NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='mes_pro_process_pool_event' AND COLUMN_NAME='checked_signature_id')
  THEN 'TARGET_PREFLIGHT_PASS:20261202_mes_stage1_event_signature_scope'
  ELSE 'TARGET_PREFLIGHT_BLOCKED:20261202_mes_stage1_event_signature_scope:EVENT_SIGNATURE_SHAPE' END;
