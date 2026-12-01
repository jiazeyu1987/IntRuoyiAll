-- release-target-preflight: migrationId=20261201_mes_production_report_correction_permission; allowedEnvironments=test,backup,prod
-- An empty eligible role set remains explicitly NOT_APPLICABLE in the migration.
WITH target_role AS (
 SELECT r.id,r.tenant_id,t.package_id FROM system_role r
 JOIN system_tenant t ON t.id=r.tenant_id AND t.deleted=0 AND t.status=0
 WHERE r.code IN ('production_leader_permission','packaging_leader_permission') AND r.deleted=0 AND r.status=0
), production_page AS (
 SELECT id FROM system_menu WHERE component='mes/pro/processpool/ProductionLeaderWorkbenchPage' AND deleted=0 AND status=0 AND type=2
)
SELECT CASE
 WHEN (SELECT COUNT(*) FROM system_menu WHERE permission='mes:pro-process-pool:event-revision:update')<>1
   OR NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='mes:pro-process-pool:event-revision:update' AND deleted=0 AND status=0 AND type=3)
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_production_report_correction_permission:REVISION_PERMISSION'
 WHEN (SELECT COUNT(*) FROM production_page)<>1
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_production_report_correction_permission:PRODUCTION_PAGE'
 WHEN EXISTS (SELECT 1 FROM target_role r LEFT JOIN system_approval_authority_revision a ON a.tenant_id=r.tenant_id
   WHERE a.tenant_id IS NULL OR NOT EXISTS (SELECT 1 FROM system_role_menu rm JOIN production_page m ON m.id=rm.menu_id
     WHERE rm.role_id=r.id AND rm.tenant_id=r.tenant_id AND rm.deleted=0))
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_production_report_correction_permission:GRANT_OR_AUTHORITY_REVISION'
 WHEN EXISTS (SELECT 1 FROM target_role r LEFT JOIN system_tenant_package p ON p.id=r.package_id AND p.deleted=0 AND p.status=0
   WHERE NOT (r.tenant_id=1 AND r.package_id=0) AND r.package_id<>-1
     AND (p.id IS NULL OR COALESCE(JSON_VALID(p.menu_ids),0)=0))
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_production_report_correction_permission:PACKAGE_MISSING_OR_INVALID'
 WHEN EXISTS (SELECT 1 FROM target_role r JOIN system_tenant_package p ON p.id=r.package_id
   WHERE CASE WHEN COALESCE(JSON_VALID(p.menu_ids),0)=0 THEN 1
     WHEN JSON_TYPE(CAST(p.menu_ids AS JSON))<>'ARRAY' THEN 1
     ELSE NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST((SELECT id FROM production_page) AS JSON),'$') END)
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261201_mes_production_report_correction_permission:PACKAGE_PRODUCTION_SCOPE'
 ELSE 'TARGET_PREFLIGHT_PASS:20261201_mes_production_report_correction_permission' END;
