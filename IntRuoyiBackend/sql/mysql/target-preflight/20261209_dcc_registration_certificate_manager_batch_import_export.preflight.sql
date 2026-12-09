-- release-target-preflight: migrationId=20261209_dcc_registration_certificate_manager_batch_import_export; allowedEnvironments=test,backup,prod
WITH registration_page AS (
  SELECT id FROM system_menu
  WHERE deleted=0 AND status=0 AND type=2 AND path='/mdm/registration-certificate'
    AND component='dcc/registration-certificate/index/index'
    AND permission='dcc:registration-certificate:query-current'
), existing_permissions AS (
  SELECT
    SUM(permission='dcc:registration-certificate:historical-import') AS import_history_count,
    MAX(CASE WHEN permission='dcc:registration-certificate:historical-import' THEN id END) AS import_history_id,
    SUM(permission='dcc:registration-certificate:upload:approve') AS upload_approval_count,
    MAX(CASE WHEN permission='dcc:registration-certificate:upload:approve' THEN id END) AS upload_approval_id
  FROM system_menu
  WHERE deleted=0 AND status=0 AND type=3
    AND parent_id=(SELECT id FROM registration_page)
), live_packages AS (
  SELECT menu_ids,
    CASE WHEN JSON_VALID(menu_ids)=1 THEN CAST(menu_ids AS JSON) ELSE JSON_ARRAY() END AS safe_menu_ids
  FROM system_tenant_package WHERE deleted=0
)
SELECT CASE
  WHEN (SELECT COUNT(*) FROM registration_page) <> 1
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:PAGE_MISMATCH'
  WHEN (SELECT import_history_count FROM existing_permissions) <> 1
    OR (SELECT upload_approval_count FROM existing_permissions) <> 1
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:SOURCE_PERMISSION_MISMATCH'
  WHEN NOT EXISTS (SELECT 1 FROM system_role
                   WHERE code='dcc_registration_certificate_approver' AND status=0 AND deleted=0)
    OR EXISTS (SELECT 1 FROM system_role
               WHERE code='dcc_registration_certificate_approver' AND status=0 AND deleted=0
               GROUP BY tenant_id HAVING COUNT(*) <> 1)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:MANAGER_ROLE_MISMATCH'
  WHEN EXISTS (SELECT 1 FROM live_packages WHERE menu_ids IS NULL OR NOT JSON_VALID(menu_ids))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:INVALID_PACKAGE_JSON'
  WHEN EXISTS (
    SELECT 1 FROM live_packages
    WHERE JSON_CONTAINS(safe_menu_ids,CAST((SELECT import_history_id FROM existing_permissions) AS JSON),'$')
      AND NOT JSON_CONTAINS(safe_menu_ids,CAST((SELECT upload_approval_id FROM existing_permissions) AS JSON),'$')
  ) THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:IMPORT_PACKAGE_APPROVAL'
  WHEN EXISTS (SELECT 1 FROM system_menu WHERE (id=2026120901
               AND NOT (permission <=> 'dcc:registration-certificate:historical-import:workbook'))
               OR (id=2026120902 AND NOT (permission <=> 'dcc:registration-certificate:export'))
               OR (permission='dcc:registration-certificate:historical-import:workbook' AND id<>2026120901)
               OR (permission='dcc:registration-certificate:export' AND id<>2026120902))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:TARGET_PERMISSION_CONFLICT'
  ELSE 'TARGET_PREFLIGHT_PASS:20261209_dcc_registration_certificate_manager_batch_import_export'
END;
