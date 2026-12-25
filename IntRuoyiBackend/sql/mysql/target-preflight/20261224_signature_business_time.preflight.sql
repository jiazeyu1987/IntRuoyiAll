-- release-target-preflight: migrationId=20261224_signature_business_time; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name IN ('system_electronic_signature', 'showroom_change_request_signature')
      AND column_name = 'signed_at' AND data_type = 'datetime') = 2
  AND NOT EXISTS (SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name IN ('system_electronic_signature', 'showroom_change_request_signature')
      AND column_name = 'business_occurred_at'
      AND (column_type <> 'datetime' OR is_nullable <> 'YES' OR column_default IS NOT NULL OR extra <> ''))
  AND NOT EXISTS (SELECT 1 FROM information_schema.routines
    WHERE routine_schema = DATABASE() AND routine_name = 'migrate_20261224_signature_business_time')
  THEN 'TARGET_PREFLIGHT_PASS:20261224_signature_business_time'
  ELSE 'TARGET_PREFLIGHT_BLOCKED:20261224_signature_business_time:SIGNATURE_SCHEMA' END;
