-- release-target-preflight: migrationId=20261230_registration_certificate_dashboard; allowedEnvironments=test,backup,prod
SELECT CASE
  WHEN EXISTS (SELECT 1 FROM information_schema.routines WHERE routine_schema=DATABASE()
      AND routine_name='install_registration_dashboard_20261230')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261230_registration_certificate_dashboard:ROUTINE_CONFLICT'
  WHEN (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND engine='InnoDB'
      AND table_name IN ('system_menu','system_role','system_role_menu','system_tenant_package'))<>4
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261230_registration_certificate_dashboard:INVALID_TABLES'
  WHEN NOT EXISTS (SELECT 1 FROM system_menu WHERE id=990200 AND path='/mdm' AND type=1 AND status=0 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=990210 AND parent_id=990200 AND deleted=0
      AND component='dcc/controlled-file/basic-data/project-code/index' AND sort IS NOT NULL)
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=991601 AND parent_id=990253 AND type=2
      AND deleted=0 AND status=0 AND visible=1 AND component='dcc/registration-certificate/index/index'
      AND permission='dcc:registration-certificate:query-current')
    OR EXISTS (SELECT 1 FROM system_menu WHERE id<>991601 AND deleted=0
      AND component='dcc/registration-certificate/index/index')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261230_registration_certificate_dashboard:INVALID_SOURCE'
  WHEN EXISTS (SELECT 1 FROM system_menu WHERE id=992630 OR (deleted=0 AND (
      component='dcc/registration-certificate/dashboard/index' OR component_name='RegistrationDashboard'
      OR permission='dcc:registration-certificate:dashboard' OR (parent_id=990200 AND path='registration-dashboard'))))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261230_registration_certificate_dashboard:TARGET_CONFLICT'
  WHEN EXISTS (SELECT 1 FROM system_tenant_package WHERE deleted=0
      AND CASE WHEN COALESCE(JSON_VALID(menu_ids),0)=0 THEN TRUE
        ELSE JSON_TYPE(CAST(menu_ids AS JSON))<>'ARRAY' END)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261230_registration_certificate_dashboard:INVALID_PACKAGE'
  WHEN EXISTS (SELECT 1 FROM system_role_menu WHERE menu_id=992630)
    OR EXISTS (SELECT 1 FROM system_tenant_package WHERE deleted=0 AND (
      JSON_CONTAINS(CAST(menu_ids AS JSON),'992630','$')
      OR JSON_CONTAINS(CAST(menu_ids AS JSON),'"992630"','$')
      OR JSON_CONTAINS(CAST(menu_ids AS JSON),'"991601"','$')))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261230_registration_certificate_dashboard:GRANT_CONFLICT'
  WHEN EXISTS (SELECT 1 FROM system_menu WHERE parent_id=990200 AND deleted=0 AND sort=2147483647)
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261230_registration_certificate_dashboard:SORT_OVERFLOW'
  ELSE 'TARGET_PREFLIGHT_PASS:20261230_registration_certificate_dashboard'
END;
