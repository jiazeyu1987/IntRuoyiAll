-- release-target-preflight: migrationId=20261228_system_registration_approval_types; allowedEnvironments=test,backup,prod
-- The forward migration uses ADD COLUMN. Never replay it over existing approval assignments.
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
  WHEN NOT EXISTS (SELECT 1 FROM information_schema.TABLES
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_user_role'
      AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261228_system_registration_approval_types:UNSUPPORTED_TABLE'
  WHEN (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_user_role'
      AND ((COLUMN_NAME IN ('id','tenant_id','role_id','user_id') AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)')))<>5
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261228_system_registration_approval_types:UNSUPPORTED_COLUMNS'
  ELSE 'TARGET_PREFLIGHT_PASS:20261228_system_registration_approval_types'
END;
