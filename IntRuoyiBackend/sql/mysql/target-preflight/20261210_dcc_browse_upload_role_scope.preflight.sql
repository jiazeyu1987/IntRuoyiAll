-- release-target-preflight: migrationId=20261210_dcc_browse_upload_role_scope; allowedEnvironments=test,backup,prod
-- Mirror the migration's exact role, menu, existing grants and package prerequisites without changing data.
WITH target_roles AS (
 SELECT id FROM system_role WHERE tenant_id=163 AND BINARY code=BINARY 'dcc_20261203_910233'
 AND BINARY name=BINARY '文控——受控浏览上传' AND status=0 AND deleted=b'0'
), target_packages AS (
 SELECT p.menu_ids FROM system_tenant t JOIN system_tenant_package p ON p.id=t.package_id AND p.deleted=b'0'
 WHERE t.id=163 AND t.deleted=b'0'
)
SELECT CASE
 WHEN (SELECT COUNT(*) FROM target_roles)<>1
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261210_dcc_browse_upload_role_scope:ROLE_IDENTITY'
 WHEN (SELECT COUNT(*) FROM system_menu WHERE deleted=b'0' AND status=0 AND
 ((id=6800 AND type=1) OR (id=6807 AND parent_id=6800 AND permission='dcc:controlled-file:query')
 OR (id=605072130 AND parent_id=6800 AND permission='dcc:controlled-file:import')))<>3
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261210_dcc_browse_upload_role_scope:MENU_IDENTITY'
 WHEN (SELECT COUNT(DISTINCT menu_id) FROM system_role_menu WHERE tenant_id=163
 AND role_id IN (SELECT id FROM target_roles) AND deleted=b'0' AND menu_id IN (6800,6807,605072130))<>3
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261210_dcc_browse_upload_role_scope:EXISTING_GRANTS'
 WHEN NOT EXISTS (SELECT 1 FROM target_packages WHERE JSON_VALID(menu_ids)
 AND JSON_CONTAINS(menu_ids,'6800','$') AND JSON_CONTAINS(menu_ids,'6807','$') AND JSON_CONTAINS(menu_ids,'605072130','$'))
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261210_dcc_browse_upload_role_scope:TENANT_PACKAGE'
 ELSE 'TARGET_PREFLIGHT_PASS:20261210_dcc_browse_upload_role_scope' END;
