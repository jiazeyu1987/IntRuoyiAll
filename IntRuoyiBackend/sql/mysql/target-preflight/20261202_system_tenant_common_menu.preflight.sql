-- release-target-preflight: migrationId=20261202_system_tenant_common_menu; allowedEnvironments=test,backup,prod
SELECT CASE
 WHEN EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_tenant_common_menu')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261202_system_tenant_common_menu:TARGET_ALREADY_EXISTS'
 WHEN NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_permission_command_receipt')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261202_system_tenant_common_menu:MISSING_PERMISSION_RECEIPT'
 ELSE 'TARGET_PREFLIGHT_PASS:20261202_system_tenant_common_menu' END;
