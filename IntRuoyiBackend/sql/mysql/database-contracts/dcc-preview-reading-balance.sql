SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='dcc_controlled_file_preview_view_session' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=1
  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='dcc_controlled_file_preview_view_session' AND COLUMN_NAME='accumulated_seconds'
    AND COLUMN_TYPE='int' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT='0' AND EXTRA='')
  AND EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='dcc_controlled_file_preview_view_session' AND COLUMN_NAME='accumulated_remainder_micros'
    AND COLUMN_TYPE='int' AND IS_NULLABLE='NO' AND COLUMN_DEFAULT='0' AND EXTRA='')
  AND EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS t
    JOIN information_schema.CHECK_CONSTRAINTS c ON t.CONSTRAINT_SCHEMA=c.CONSTRAINT_SCHEMA AND t.CONSTRAINT_NAME=c.CONSTRAINT_NAME
    WHERE t.TABLE_SCHEMA=DATABASE() AND t.TABLE_NAME='dcc_controlled_file_preview_view_session'
      AND t.CONSTRAINT_NAME='chk_dcc_preview_remainder_micros' AND t.CONSTRAINT_TYPE='CHECK' AND t.ENFORCED='YES'
      AND REGEXP_REPLACE(c.CHECK_CLAUSE,'[[:space:]]+','')='((`accumulated_remainder_micros`>=0)and(`accumulated_remainder_micros`<1000000))')
  THEN 'DATABASE_CONTRACT_PASS:dcc-preview-reading-balance'
  ELSE 'DATABASE_CONTRACT_FAIL:dcc-preview-reading-balance' END;
