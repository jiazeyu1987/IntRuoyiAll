-- release-target-preflight: migrationId=20261228_system_registration_approval_types; allowedEnvironments=test,backup,prod
SELECT CASE
  WHEN NOT EXISTS (
    SELECT 1 FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'system_user_role' AND TABLE_TYPE = 'BASE TABLE'
  ) THEN 'TARGET_PREFLIGHT_BLOCKED:20261228_system_registration_approval_types:MISSING_ROLE_TABLE'
  WHEN (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'system_user_role'
      AND COLUMN_NAME IN ('id', 'user_id', 'role_id', 'tenant_id')
  ) <> 4 THEN 'TARGET_PREFLIGHT_BLOCKED:20261228_system_registration_approval_types:MISSING_ROLE_COLUMNS'
  WHEN EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'system_user_role' AND COLUMN_NAME = 'registration_types'
  ) THEN 'TARGET_PREFLIGHT_BLOCKED:20261228_system_registration_approval_types:REGISTRATION_TYPES_EXISTS'
  ELSE 'TARGET_PREFLIGHT_PASS:20261228_system_registration_approval_types'
END;
