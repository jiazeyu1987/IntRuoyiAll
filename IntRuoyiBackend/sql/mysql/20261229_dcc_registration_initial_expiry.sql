-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261228_dcc_registration_correction_optional_project,20261223_dcc_product_catalog_directory; type=data; riskLevel=high; requiresTargetPreflight=true
-- Run once with registration writers stopped. System actor 0, no changes to approval snapshots.
DROP PROCEDURE IF EXISTS dcc_recalculate_initial_expiry_20261229;
DELIMITER $$
CREATE PROCEDURE dcc_recalculate_initial_expiry_20261229()
BEGIN
  DECLARE expected_count BIGINT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    DROP TEMPORARY TABLE IF EXISTS rc_expiry_20261229;
    RESIGNAL;
  END;
  START TRANSACTION;
  CREATE TEMPORARY TABLE rc_expiry_20261229 (PRIMARY KEY(tenant_id,cert_id))
  AS
SELECT c.tenant_id,c.id AS cert_id,c.row_version,c.owner_company_id,v.id AS version_id,
       s.id AS snapshot_id,s.revision_no,
       (OCTET_LENGTH(v.remark)=0 AND (JSON_EXTRACT(s.facts_json,'$.remark') IS NULL
           OR JSON_TYPE(JSON_EXTRACT(s.facts_json,'$.remark'))='NULL')) AS snapshot_empty_remark,
       v.certificate_no,v.approval_date,v.effective_date,v.expiry_date,
       DATE_SUB(DATE_ADD(v.effective_date,INTERVAL 5 YEAR),INTERVAL 1 DAY) AS new_expiry
FROM dcc_registration_certificate c
JOIN dcc_registration_certificate_version v ON v.tenant_id=c.tenant_id AND v.certificate_id=c.id AND v.id=c.current_version_id
JOIN dcc_registration_certificate_snapshot s ON s.tenant_id=c.tenant_id AND s.version_id=v.id AND s.id=c.current_snapshot_id
WHERE c.deleted=0 AND v.deleted=0 AND s.deleted=0 AND c.status='ACTIVE'
  AND v.status='CURRENT' AND v.version_type='INITIAL_CERTIFICATE'
  AND s.facts_json->>'$.certificateType'='DOMESTIC'
  AND UPPER(REPLACE(REPLACE(REPLACE(s.facts_json->>'$.classification',' ',''),'Ⅲ','III'),'Ⅱ','II'))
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
    OR NOT (s.facts_json->>'$.expiryDate' <=> CAST(DATE_SUB(DATE_ADD(v.effective_date,INTERVAL 5 YEAR),INTERVAL 1 DAY) AS CHAR)));
  SELECT COUNT(*) INTO expected_count FROM rc_expiry_20261229;

  INSERT INTO dcc_registration_certificate_snapshot
    (tenant_id,version_id,revision_no,source_change_id,product_name,registrant_name,model_specification,
     structure_composition,intended_use,technical_requirements,residence_address,production_address,
     entrusted_production,self_production,entrusted_enterprises_json,
     effective_at,creator,updater,facts_json)
  SELECT s.tenant_id,s.version_id,s.revision_no+1,NULL,s.product_name,s.registrant_name,s.model_specification,
         s.structure_composition,s.intended_use,s.technical_requirements,s.residence_address,s.production_address,
         s.entrusted_production,s.self_production,s.entrusted_enterprises_json,
         NOW(),'0','0',
         -- Preserve the live zero-length remark in the new revision only. The guard
         -- must still reject a conflicting remark or any other mismatched facts.
         JSON_SET(CASE WHEN t.snapshot_empty_remark THEN JSON_SET(s.facts_json,'$.remark','')
                       ELSE s.facts_json END,
                  '$.expiryDate',CAST(t.new_expiry AS CHAR))
  FROM rc_expiry_20261229 t JOIN dcc_registration_certificate_snapshot s
    ON s.tenant_id=t.tenant_id AND s.id=t.snapshot_id;

  INSERT INTO dcc_registration_certificate_snapshot_entrusted
    (tenant_id,snapshot_id,enterprise_id,enterprise_name_snapshot,sort_order,creator,updater)
  SELECT t.tenant_id,n.id,e.enterprise_id,e.enterprise_name_snapshot,e.sort_order,'0','0'
  FROM rc_expiry_20261229 t JOIN dcc_registration_certificate_snapshot n
    ON n.tenant_id=t.tenant_id AND n.version_id=t.version_id AND n.revision_no=t.revision_no+1
  JOIN dcc_registration_certificate_snapshot_entrusted e
    ON e.tenant_id=t.tenant_id AND e.snapshot_id=t.snapshot_id AND e.deleted=0;

  INSERT INTO dcc_registration_certificate_audit
    (tenant_id,owner_company_id,certificate_id,version_id,snapshot_id,event_key,event_type,actor_id,
     result,result_code,request_trace_id,detail_json,occurred_at,creator)
  SELECT t.tenant_id,t.owner_company_id,t.cert_id,t.version_id,n.id,
         CONCAT('DIRECT_CORRECTION:INITIAL_EXPIRY_20261229:',t.snapshot_id),'MODIFY_CERTIFICATE_ATTRIBUTES',0,
         'SUCCESS','0',CONCAT('INITIAL_EXPIRY_20261229:',t.snapshot_id),
         JSON_OBJECT('mode','DIRECT','migration','20261229_dcc_registration_initial_expiry',
          'versionStatus','CURRENT','snapshotId',t.snapshot_id,'actorId',0,
          'input',JSON_OBJECT('expectedRowVersion',t.row_version,'reason','国内二、三类首次注册证有效期按生效日期重算'),
          'before',JSON_OBJECT('expiryDate',t.expiry_date),'after',JSON_OBJECT('expiryDate',t.new_expiry),
          'factsAfter',n.facts_json,'result',JSON_OBJECT('snapshotId',n.id,'versionId',t.version_id,'expiryDate',t.new_expiry)),
         NOW(),'0'
  FROM rc_expiry_20261229 t JOIN dcc_registration_certificate_snapshot n
    ON n.tenant_id=t.tenant_id AND n.version_id=t.version_id AND n.revision_no=t.revision_no+1;

  UPDATE dcc_registration_certificate_version v JOIN rc_expiry_20261229 t
    ON v.tenant_id=t.tenant_id AND v.id=t.version_id
  SET v.expiry_date=t.new_expiry,v.updater='0',v.update_time=NOW()
  WHERE v.status='CURRENT' AND v.deleted=0 AND v.expiry_date<=>t.expiry_date;

  UPDATE dcc_registration_certificate c JOIN rc_expiry_20261229 t
    ON c.tenant_id=t.tenant_id AND c.id=t.cert_id
  JOIN dcc_registration_certificate_snapshot n
    ON n.tenant_id=t.tenant_id AND n.version_id=t.version_id AND n.revision_no=t.revision_no+1
  JOIN dcc_registration_certificate_version v
    ON v.tenant_id=t.tenant_id AND v.id=t.version_id AND v.expiry_date=t.new_expiry AND v.status='CURRENT'
  SET c.current_snapshot_id=n.id,c.row_version=c.row_version+1,c.updater='0',c.update_time=NOW()
  WHERE c.current_snapshot_id=t.snapshot_id AND c.current_version_id=t.version_id
    AND c.row_version=t.row_version AND c.status='ACTIVE' AND c.deleted=0;
  IF ROW_COUNT()<>expected_count THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Registration expiry migration: concurrent change or incomplete update';
  END IF;

  UPDATE dcc_product_catalog p JOIN dcc_data_relation r
    ON r.tenant_id=p.tenant_id AND r.product_catalog_id=p.id AND r.deleted=0
  JOIN rc_expiry_20261229 t ON t.tenant_id=r.tenant_id AND t.cert_id=r.registration_certificate_id
  SET p.expiry_date=CAST(t.new_expiry AS CHAR)
  WHERE p.deleted=0;
  DROP TEMPORARY TABLE rc_expiry_20261229;
  COMMIT;
END$$
DELIMITER ;
CALL dcc_recalculate_initial_expiry_20261229();
DROP PROCEDURE dcc_recalculate_initial_expiry_20261229;
