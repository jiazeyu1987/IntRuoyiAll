-- release-target-preflight: migrationId=20261202_mes_process_navigation_permission_identity; allowedEnvironments=test,backup,prod
-- Match the migration's existing directory/page identities before any menu or grant write.
SELECT CASE
  WHEN (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=1 AND (
    (id=900220 AND parent_id=0 AND path='/mes/edhr-batch-processing') OR
    (id=991514 AND parent_id=900220 AND path='/mes/edhr-process-settings') OR
    (id=991515 AND parent_id=900220 AND path='/mes/edhr-process-routes') OR
    (id=991516 AND parent_id=900220 AND path='/mes/edhr-production-execution')))<>4
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261202_mes_process_navigation_permission_identity:DIRECTORY_IDENTITY'
  WHEN (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=2 AND (
    (id=5720 AND parent_id IN (991515,991514) AND component='mes/pro/route/index' AND path='/mes/pro/route') OR
    (id=5710 AND parent_id=991514 AND component='mes/pro/process/index' AND path='/mes/pro/process') OR
    (id=2026113001 AND parent_id IN (991514,991516) AND component='mes/pro/lossreason/index' AND path='/mes/pro/loss-reason')))<>3
    OR (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=2
      AND parent_id=991516 AND permission='mes:pro-production-release:query'
      AND component='mes/pro/production-release/PqcProductionReleasePage')<>1
    OR (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=2
      AND parent_id=991514 AND component='mes/pro/craft/index' AND path='/mes/pro/craft')<>1
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261202_mes_process_navigation_permission_identity:PAGE_IDENTITY'
  WHEN EXISTS (SELECT 1 FROM system_tenant_package WHERE deleted=0
    AND CASE WHEN COALESCE(JSON_VALID(menu_ids),0)=0 THEN 1 ELSE JSON_TYPE(CAST(menu_ids AS JSON))<>'ARRAY' END)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261202_mes_process_navigation_permission_identity:INVALID_PACKAGE_SCOPE'
  ELSE 'TARGET_PREFLIGHT_PASS:20261202_mes_process_navigation_permission_identity' END;
