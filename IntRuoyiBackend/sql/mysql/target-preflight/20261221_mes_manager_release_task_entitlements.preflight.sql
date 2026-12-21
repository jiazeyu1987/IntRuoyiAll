-- release-target-preflight: migrationId=20261221_mes_manager_release_task_entitlements; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN
    ('mes_pro_process_pool_active_order_release_application','mes_pro_edhr_release_transaction',
     'mes_pro_edhr_work_task','system_users','system_menu','system_entitlement_policy',
     'system_entitlement_claim','system_entitlement_grant','system_entitlement_audit_event'))=9
  AND (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE()
    AND table_name='mes_pro_edhr_work_task' AND column_name IN
    ('business_scope_id','business_scope_type','candidate_source_type','responsibility_source_key','candidate_user_snapshot'))=5
THEN 'TARGET_PREFLIGHT_PASS:20261221_mes_manager_release_task_entitlements'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261221_mes_manager_release_task_entitlements' END;
