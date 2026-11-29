-- release-target-preflight: migrationId=20261129_mainchain_route_template_query_permission; allowedEnvironments=test,prod,backup
-- Mirror the immutable Test1-only grant. Never select another tenant or alter a shared package.
WITH target_tenant AS (
  SELECT package_id FROM system_tenant
  WHERE id=186 AND name='测试1' AND status=0 AND deleted=0
), target_package AS (
  SELECT p.menu_ids,
    CASE WHEN JSON_VALID(p.menu_ids)=1 THEN CAST(p.menu_ids AS JSON) ELSE JSON_ARRAY() END AS safe_menu_ids
  FROM system_tenant_package p JOIN target_tenant t ON p.id=t.package_id
  WHERE p.deleted=0 AND p.status=0
)
SELECT CASE
  WHEN NOT EXISTS (SELECT 1 FROM system_approval_authority_revision WHERE tenant_id=186)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261129_mainchain_route_template_query_permission:AUTHORITY_REVISION'
  WHEN NOT EXISTS (SELECT 1 FROM target_tenant)
    OR NOT EXISTS (SELECT 1 FROM system_role WHERE id=990819819 AND tenant_id=186
      AND code='process_engineer' AND status=0 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_role_menu WHERE role_id=990819819 AND tenant_id=186
      AND menu_id=5729 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=5729 AND parent_id=5720
      AND permission='mes:pro-route:batch-record-config:update' AND status=0 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=900002 AND parent_id=900220
      AND permission='mes:pro-batch-record-template:query' AND type=3 AND visible=0
      AND status=0 AND deleted=0)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261129_mainchain_route_template_query_permission:TARGET_IDENTITY'
  WHEN NOT EXISTS (SELECT 1 FROM target_package)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261129_mainchain_route_template_query_permission:CURRENT_ENABLED_PACKAGE'
  WHEN EXISTS (SELECT 1 FROM target_package WHERE menu_ids IS NULL OR NOT JSON_VALID(menu_ids))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261129_mainchain_route_template_query_permission:PACKAGE_JSON'
  WHEN EXISTS (SELECT 1 FROM target_package
      WHERE JSON_TYPE(safe_menu_ids)<>'ARRAY' OR NOT JSON_CONTAINS(safe_menu_ids,'5729'))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261129_mainchain_route_template_query_permission:PACKAGE_ROUTE_PERMISSION'
  WHEN EXISTS (SELECT 1 FROM target_package WHERE NOT JSON_CONTAINS(safe_menu_ids,'900002'))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261129_mainchain_route_template_query_permission:PACKAGE_TEMPLATE_QUERY'
  ELSE 'TARGET_PREFLIGHT_PASS:20261129_mainchain_route_template_query_permission'
END;
