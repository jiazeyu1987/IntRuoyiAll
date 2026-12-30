-- release-target-preflight: migrationId=20261229_dcc_registration_initial_expiry; allowedEnvironments=test,backup,prod
SELECT CASE
 WHEN NOT EXISTS (SELECT 1 FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA=DATABASE()
   AND TRIGGER_NAME='trg_dcc_reg_cert_version_immutable_bu'
   AND SHA2(REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]`]+',''),256)='c1984d813f3791841b18663acce5246697ebf3ebb21122cab1597a0cb56d8d5e')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261229_dcc_registration_initial_expiry:UNSUPPORTED_VERSION_TRIGGER'
 WHEN NOT EXISTS (SELECT 1 FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA=DATABASE()
   AND TRIGGER_NAME='trg_dcc_reg_cert_master_immutable_bu'
   AND SHA2(REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]`]+',''),256) IN (
     -- Same 20261228 trigger, with or without the SQL client's removal of its internal line comment.
     '7e1413b4c58f6cf047e8c8db7d64f94dc2e0c97dbe2526ea9ad27a1e042ca321',
     'c4fdbf3d2ee50098485196616678e3db064680559fb1d64487bbedaa0e1646a9'))
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261229_dcc_registration_initial_expiry:UNSUPPORTED_MASTER_TRIGGER'
 WHEN (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND ENGINE='InnoDB'
   AND TABLE_NAME IN ('dcc_registration_certificate','dcc_registration_certificate_version',
     'dcc_registration_certificate_snapshot','dcc_registration_certificate_snapshot_entrusted',
     'dcc_registration_certificate_access_request','dcc_registration_certificate_change',
     'dcc_registration_certificate_audit','dcc_data_relation','dcc_product_catalog'))<>9
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261229_dcc_registration_initial_expiry:MISSING_TRANSACTIONAL_TABLE'
 -- Keep the same candidate predicate as the expiry migration. Missing or JSON null
 -- becomes an empty string only when the live remark has zero bytes.
 WHEN EXISTS (
   SELECT 1
   FROM dcc_registration_certificate c
   JOIN dcc_registration_certificate_version v ON v.tenant_id=c.tenant_id AND v.certificate_id=c.id AND v.id=c.current_version_id
   JOIN dcc_registration_certificate_snapshot s ON s.tenant_id=c.tenant_id AND s.version_id=v.id AND s.id=c.current_snapshot_id
   WHERE c.deleted=0 AND v.deleted=0 AND s.deleted=0 AND c.status='ACTIVE'
     AND v.status='CURRENT' AND v.version_type='INITIAL_CERTIFICATE'
     AND s.facts_json->>'$.certificateType'='DOMESTIC'
     AND UPPER(REGEXP_REPLACE(REGEXP_REPLACE(REGEXP_REPLACE(s.facts_json->>'$.classification',
                   ' ','',1,0,'c'),'Ⅲ','III',1,0,'c'),'Ⅱ','II',1,0,'c'))
         IN ('第二类','二类','II类','II','第三类','三类','III类','III')
     AND v.effective_date IS NOT NULL
     AND BINARY CAST(v.effective_date AS CHAR)=BINARY (s.facts_json->>'$.effectiveDate')
     AND BINARY v.classification=BINARY (s.facts_json->>'$.classification')
     AND c.pending_version_id IS NULL AND s.source_change_id IS NULL
     AND NOT EXISTS (SELECT 1 FROM dcc_registration_certificate_change ch
         WHERE ch.tenant_id=c.tenant_id AND ch.certificate_id=c.id AND ch.deleted=0
           AND (ch.status='PENDING_APPROVAL' OR (ch.status='APPLIED' AND ch.source_version_id=v.id)))
     AND NOT EXISTS (SELECT 1 FROM dcc_registration_certificate_access_request r
         WHERE r.tenant_id=c.tenant_id AND r.certificate_id=c.id AND r.deleted=0
           AND r.status IN ('SUBMITTED','BPM_BOUND'))
     AND (NOT (v.expiry_date <=> DATE_SUB(DATE_ADD(v.effective_date,INTERVAL 5 YEAR),INTERVAL 1 DAY))
       OR NOT (s.facts_json->>'$.expiryDate' <=> CAST(DATE_SUB(DATE_ADD(v.effective_date,INTERVAL 5 YEAR),INTERVAL 1 DAY) AS CHAR)))
     AND NOT (BINARY NULLIF(s.facts_json->>'$.remark','null') <=> BINARY CAST(v.remark AS CHAR))
     AND NOT ((OCTET_LENGTH(v.remark) <=> 0) AND (JSON_EXTRACT(s.facts_json,'$.remark') IS NULL
              OR JSON_TYPE(JSON_EXTRACT(s.facts_json,'$.remark'))='NULL'))
 )
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261229_dcc_registration_initial_expiry:REMARK_CONFLICT'
 ELSE 'TARGET_PREFLIGHT_PASS:20261229_dcc_registration_initial_expiry'
END;
