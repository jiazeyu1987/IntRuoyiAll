-- release-target-preflight: migrationId=20261202_bpm_lifecycle_handover; allowedEnvironments=test,backup,prod
-- The original migration creates a new empty table. Never adopt an unreceipted table or view.
SELECT CASE WHEN EXISTS (
  SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_lifecycle_handover'
) THEN 'TARGET_PREFLIGHT_BLOCKED:20261202_bpm_lifecycle_handover:TARGET_ALREADY_EXISTS'
ELSE 'TARGET_PREFLIGHT_PASS:20261202_bpm_lifecycle_handover' END;
