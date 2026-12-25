-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261211_dcc_registration_certificate_attribute_modification; type=schema; riskLevel=high; requiresTargetPreflight=true; applyOrder=1
-- Apply with certificate writers stopped after the exact predecessor check. Does not modify any data.
-- An existing approved product correction still requires a matching project master and proposed products.
-- If the approved products are unchanged, retain the original master and all three association fields.
-- Rollback with writers stopped: restore the 20261211 master trigger, never rewrite approved evidence.
DROP TRIGGER IF EXISTS trg_dcc_reg_cert_master_immutable_bu;
DELIMITER $$
CREATE TRIGGER trg_dcc_reg_cert_master_immutable_bu BEFORE UPDATE ON dcc_registration_certificate FOR EACH ROW
BEGIN
  IF OLD.deleted=1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Deleted registration certificate master is retained evidence';
  END IF;
  IF OLD.status<>'DRAFT' AND NEW.status='DRAFT' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Formal registration certificate master cannot return to DRAFT';
  END IF;
  IF OLD.status='VOIDED' AND NEW.status<>'VOIDED' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='VOIDED registration certificate master status is terminal';
  END IF;
  IF OLD.status<>'DRAFT' AND (
    NOT(OLD.id<=>NEW.id) OR NOT(OLD.tenant_id<=>NEW.tenant_id)
    OR NOT(OLD.first_obtained_date<=>NEW.first_obtained_date)
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Formal registration certificate master facts are immutable';
  END IF;
  IF OLD.status<>'DRAFT' AND (
    NOT(OLD.owner_company_id<=>NEW.owner_company_id)
    OR NOT(OLD.product_master_id<=>NEW.product_master_id)
    OR NOT(OLD.project_code_id<=>NEW.project_code_id)
  ) THEN
    IF OLD.status<>'ACTIVE' OR NOT(NEW.status<=>OLD.status)
      OR NOT(NEW.deleted<=>OLD.deleted) OR NOT(NEW.row_version<=>OLD.row_version+1)
      OR NOT(NEW.current_version_id<=>OLD.current_version_id)
      OR OLD.pending_version_id IS NOT NULL OR NEW.pending_version_id IS NOT NULL
      OR NEW.current_snapshot_id<=>OLD.current_snapshot_id
      OR NOT EXISTS (
        SELECT 1 FROM dcc_registration_certificate_access_request r
        JOIN dcc_registration_certificate_bpm_binding b
          ON b.tenant_id=r.tenant_id AND b.request_id=r.id AND b.status='APPROVED'
        JOIN dcc_registration_certificate_snapshot s
          ON s.tenant_id=r.tenant_id AND s.id=NEW.current_snapshot_id
          AND s.version_id=OLD.current_version_id AND s.deleted=0
        LEFT JOIN dcc_project_code p
          ON p.tenant_id=r.tenant_id AND p.id=NEW.project_code_id AND p.deleted=0
        WHERE r.tenant_id=OLD.tenant_id AND r.certificate_id=OLD.id AND r.deleted=0
          AND r.status='APPROVED' AND r.request_type='UPLOAD_CERTIFICATE'
          AND JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.operation'))='MODIFY_CERTIFICATE_ATTRIBUTES'
          AND CAST(JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.input.expectedRowVersion')) AS UNSIGNED)=OLD.row_version
          AND CAST(JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.snapshotId')) AS UNSIGNED)=OLD.current_snapshot_id
          AND CAST(JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.after.ownerCompanyId')) AS UNSIGNED)=NEW.owner_company_id
          AND (CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(r.detail_json,'$.after.projectCodeIds[0]')),'null') AS UNSIGNED)<=>NEW.project_code_id)
          AND JSON_EXTRACT(s.facts_json,'$.ownProduct')=JSON_EXTRACT(r.detail_json,'$.after.ownProduct')
          AND JSON_EXTRACT(s.facts_json,'$.projectCodeIds')=JSON_EXTRACT(r.detail_json,'$.after.projectCodeIds')
          AND (NEW.project_code_id IS NULL OR (p.id IS NOT NULL AND p.library_scope='PROJECT' AND p.status='ENABLE'))
          AND (
            (
              (p.product_master_id<=>NEW.product_master_id)
              AND (NEW.project_code_id IS NULL OR NOT (JSON_EXTRACT(r.detail_json,'$.before.products')<=>JSON_EXTRACT(r.detail_json,'$.after.products')))
              AND JSON_EXTRACT(s.facts_json,'$.projectProducts')=JSON_EXTRACT(r.detail_json,'$.after.products')
            )
            OR (
              (NEW.product_master_id<=>OLD.product_master_id)
              AND NEW.project_code_id IS NOT NULL
              AND JSON_EXTRACT(r.detail_json,'$.input.projectCodeIds')=JSON_EXTRACT(r.detail_json,'$.after.projectCodeIds')
              AND (JSON_EXTRACT(r.detail_json,'$.before.products')<=>JSON_EXTRACT(r.detail_json,'$.after.products'))
              AND (
                JSON_EXTRACT(s.facts_json,'$.projectProducts')=JSON_EXTRACT(r.detail_json,'$.after.products')
                OR (
                  COALESCE(JSON_TYPE(JSON_EXTRACT(s.facts_json,'$.projectProducts')),'NULL')='NULL'
                  AND COALESCE(JSON_TYPE(JSON_EXTRACT(r.detail_json,'$.after.products')),'NULL')='NULL'
                )
              )
              AND EXISTS (
                SELECT 1 FROM dcc_registration_certificate_snapshot prev
                WHERE prev.tenant_id=OLD.tenant_id AND prev.version_id=OLD.current_version_id
                  AND prev.id=OLD.current_snapshot_id AND prev.deleted=0
                  AND (JSON_EXTRACT(prev.facts_json,'$.catalogDetailIds')<=>JSON_EXTRACT(s.facts_json,'$.catalogDetailIds'))
                  AND (JSON_EXTRACT(prev.facts_json,'$.projectProducts')<=>JSON_EXTRACT(s.facts_json,'$.projectProducts'))
                  AND (JSON_EXTRACT(prev.facts_json,'$.projectProduct')<=>JSON_EXTRACT(s.facts_json,'$.projectProduct'))
              )
            )
          )
      ) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Certificate identity correction requires matching approved attribute request';
    END IF;
  END IF;
  IF OLD.status<>'DRAFT' AND NOT(OLD.deleted<=>NEW.deleted) THEN
    IF NOT(OLD.deleted=0 AND NEW.deleted=1)
      OR NOT(NEW.row_version<=>OLD.row_version+1)
      OR NOT(OLD.status<=>NEW.status)
      OR NOT(OLD.current_version_id<=>NEW.current_version_id)
      OR NOT(OLD.pending_version_id<=>NEW.pending_version_id)
      OR NOT(OLD.current_snapshot_id<=>NEW.current_snapshot_id)
      OR NOT(OLD.creator<=>NEW.creator) OR NOT(OLD.create_time<=>NEW.create_time)
      OR NOT EXISTS (
        SELECT 1 FROM dcc_registration_certificate_audit a
        WHERE a.tenant_id=OLD.tenant_id AND a.certificate_id=OLD.id
          AND a.owner_company_id=OLD.owner_company_id
          AND a.version_id<=>OLD.current_version_id
          AND a.snapshot_id<=>OLD.current_snapshot_id
          AND a.event_type IN ('CERTIFICATE_DELETE_SUCCEEDED','CERTIFICATE_DISPOSAL_SUCCEEDED') AND a.result='SUCCESS'
          AND a.result_code='OK'
          AND BINARY CAST(a.actor_id AS CHAR)=BINARY NEW.updater
          AND JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.commandKind'))=
            CASE a.event_type WHEN 'CERTIFICATE_DELETE_SUCCEEDED' THEN 'CERTIFICATE_DELETE' ELSE 'CERTIFICATE_DISPOSAL' END
          AND JSON_TYPE(JSON_EXTRACT(a.detail_json,'$.expectedRowVersion'))='INTEGER'
          AND CAST(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.expectedRowVersion')) AS SIGNED)=OLD.row_version
      ) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Formal certificate deletion requires matching audit and unchanged evidence';
    END IF;
  END IF;
END$$
DELIMITER ;
