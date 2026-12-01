-- release-target-preflight: migrationId=20261201_dcc_preview_reading_microsecond_balance; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='dcc_controlled_file_preview_view_session' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=1
  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='dcc_controlled_file_preview_view_session' AND COLUMN_NAME='accumulated_seconds'
    AND COLUMN_TYPE='int' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT='0' AND EXTRA='')
  AND NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='dcc_controlled_file_preview_view_session' AND COLUMN_NAME='accumulated_remainder_micros')
  AND NOT EXISTS (SELECT 1 FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE()
    AND CONSTRAINT_NAME='chk_dcc_preview_remainder_micros')
  THEN 'TARGET_PREFLIGHT_PASS:20261201_dcc_preview_reading_microsecond_balance'
  ELSE 'TARGET_PREFLIGHT_BLOCKED:20261201_dcc_preview_reading_microsecond_balance:SOURCE_SHAPE_OR_TARGET_COLLISION' END;
