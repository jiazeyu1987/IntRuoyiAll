-- release-target-preflight: migrationId=20261130_mes_released_parameter_revision; allowedEnvironments=test,backup,prod
-- Pending creation must not adopt an unexplained table or view.
SELECT CASE WHEN NOT EXISTS (
  SELECT 1 FROM information_schema.TABLES
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_released_parameter_revision'
) THEN 'TARGET_PREFLIGHT_PASS:20261130_mes_released_parameter_revision'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261130_mes_released_parameter_revision:TARGET_ALREADY_EXISTS' END;
