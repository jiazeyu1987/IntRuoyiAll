-- release-target-preflight: migrationId=20261221_mes_frontline_order_eligibility; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND ENGINE='InnoDB'
    AND TABLE_NAME IN ('mes_pro_edhr_nonconformance_review', 'mes_pro_process_pool_active_order',
                       'mes_pro_active_order_dirty', 'mes_pro_active_order_summary')) = 4
  AND (SELECT COUNT(*) FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA=DATABASE()
    AND TRIGGER_NAME IN ('trg_aos_ncr_ai', 'trg_aos_ncr_au', 'trg_aos_ncr_ad')) = 3
  AND NOT EXISTS (SELECT 1 FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA=DATABASE()
    AND TRIGGER_NAME IN ('trg_aos_ncr_work_ai', 'trg_aos_ncr_work_au', 'trg_aos_ncr_work_ad'))
THEN 'TARGET_PREFLIGHT_PASS:20261221_mes_frontline_order_eligibility'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261221_mes_frontline_order_eligibility:UNSUPPORTED_SOURCE_OR_TARGET_SCHEMA' END;
