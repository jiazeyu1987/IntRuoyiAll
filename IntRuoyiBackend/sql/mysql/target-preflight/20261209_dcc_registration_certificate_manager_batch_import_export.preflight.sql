-- release-target-preflight: migrationId=20261209_dcc_registration_certificate_manager_batch_import_export; allowedEnvironments=test,backup,prod
WITH registration_page AS (
  SELECT id FROM system_menu
  WHERE deleted=0 AND status=0 AND type=2 AND path='/mdm/registration-certificate'
    AND component='dcc/registration-certificate/index/index'
    AND permission='dcc:registration-certificate:query-current'
)
SELECT CASE
  WHEN (SELECT COUNT(*) FROM registration_page) <> 1
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:PAGE_MISMATCH'
  WHEN (SELECT COUNT(*) FROM system_menu m JOIN registration_page p ON p.id=m.parent_id
        WHERE m.deleted=0 AND m.status=0 AND m.type=3
          AND m.permission='dcc:registration-certificate:historical-import') <> 1
    OR (SELECT COUNT(*) FROM system_menu m JOIN registration_page p ON p.id=m.parent_id
        WHERE m.deleted=0 AND m.status=0 AND m.type=3
          AND m.permission='dcc:registration-certificate:upload:approve') <> 1
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:SOURCE_PERMISSION_MISMATCH'
  WHEN NOT EXISTS (SELECT 1 FROM system_role
                   WHERE code='dcc_registration_certificate_approver' AND status=0 AND deleted=0)
    OR EXISTS (SELECT 1 FROM system_role
               WHERE code='dcc_registration_certificate_approver' AND status=0 AND deleted=0
               GROUP BY tenant_id HAVING COUNT(*) <> 1)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:MANAGER_ROLE_MISMATCH'
  WHEN EXISTS (SELECT 1 FROM system_tenant_package
               WHERE deleted=0 AND (menu_ids IS NULL OR JSON_VALID(menu_ids)=0))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:INVALID_PACKAGE_JSON'
  WHEN EXISTS (SELECT 1 FROM system_menu WHERE (id=2026120901
               AND NOT (permission <=> 'dcc:registration-certificate:historical-import:workbook'))
               OR (id=2026120902 AND NOT (permission <=> 'dcc:registration-certificate:export'))
               OR (permission='dcc:registration-certificate:historical-import:workbook' AND id<>2026120901)
               OR (permission='dcc:registration-certificate:export' AND id<>2026120902))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_registration_certificate_manager_batch_import_export:TARGET_PERMISSION_CONFLICT'
  ELSE 'TARGET_PREFLIGHT_PASS:20261209_dcc_registration_certificate_manager_batch_import_export'
END;
