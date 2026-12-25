-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261223_dcc_registration_certificate_project_identity; type=schema; riskLevel=high; requiresTargetPreflight=true; applyOrder=2
-- Stop writers and verify both predecessor guards. No existing facts, files, approvals or audits are rewritten.
-- Old in-flight approvals still use their original guard. Only an audited administrator correction can change stated facts.
DROP TRIGGER IF EXISTS trg_dcc_reg_cert_version_immutable_bu;
DELIMITER $$
CREATE TRIGGER `trg_dcc_reg_cert_version_immutable_bu`
BEFORE UPDATE ON `dcc_registration_certificate_version`
FOR EACH ROW
BEGIN
  IF OLD.`status` <> NEW.`status` AND NOT (
    (OLD.`status` = 'DRAFT' AND NEW.`status` IN ('CURRENT', 'PENDING_EFFECTIVE'))
    OR (OLD.`status` = 'PENDING_EFFECTIVE' AND NEW.`status` IN ('CURRENT', 'VOIDED'))
    OR (OLD.`status` = 'CURRENT' AND NEW.`status` IN ('OLD', 'VOIDED'))
    OR (OLD.`status` = 'OLD' AND NEW.`status` = 'VOIDED')
  ) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Invalid registration certificate version status transition';
  END IF;
  IF OLD.`status` <> 'DRAFT' AND (
    NOT (OLD.`id` <=> NEW.`id`)
    OR NOT (OLD.`tenant_id` <=> NEW.`tenant_id`)
    OR NOT (OLD.`certificate_id` <=> NEW.`certificate_id`)
    OR NOT (OLD.`version_no` <=> NEW.`version_no`)
    OR NOT (OLD.`version_type` <=> NEW.`version_type`)
    OR NOT (OLD.`category_changed` <=> NEW.`category_changed`)
    OR NOT (OLD.`base_snapshot_id` <=> NEW.`base_snapshot_id`)
    OR NOT (OLD.`formalized_at` <=> NEW.`formalized_at`)
    OR NOT (OLD.`formalized_by` <=> NEW.`formalized_by`)
    OR NOT (OLD.`deleted` <=> NEW.`deleted`)
  ) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Formal registration certificate version facts are immutable';
  END IF;
  IF OLD.status<>'DRAFT' AND (
    NOT (OLD.certificate_no<=>NEW.certificate_no)
    OR NOT (OLD.classification<=>NEW.classification)
    OR NOT (OLD.approval_date<=>NEW.approval_date)
    OR NOT (OLD.effective_date<=>NEW.effective_date)
    OR NOT (OLD.expiry_date<=>NEW.expiry_date)
    OR NOT (OLD.remark<=>NEW.remark)
  ) THEN
    IF OLD.status NOT IN ('CURRENT','PENDING_EFFECTIVE') OR NEW.status<>OLD.status OR NOT EXISTS (
      SELECT 1 FROM dcc_registration_certificate_audit a
      JOIN dcc_registration_certificate c ON c.tenant_id=a.tenant_id AND c.id=a.certificate_id AND c.deleted=0
      JOIN dcc_registration_certificate_snapshot s ON s.tenant_id=a.tenant_id AND s.id=a.snapshot_id
       AND s.version_id=a.version_id AND s.deleted=0
      JOIN dcc_registration_certificate_snapshot previous ON previous.tenant_id=a.tenant_id
       AND previous.version_id=a.version_id AND previous.revision_no=s.revision_no-1 AND previous.deleted=0
      WHERE a.tenant_id=OLD.tenant_id AND a.certificate_id=OLD.certificate_id AND a.version_id=OLD.id
        AND a.event_type='MODIFY_CERTIFICATE_ATTRIBUTES' AND a.event_key LIKE 'DIRECT_CORRECTION:%'
        AND a.result='SUCCESS' AND a.result_code='0' AND BINARY CAST(a.actor_id AS CHAR)=BINARY NEW.updater
        AND JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.mode'))='DIRECT'
        AND CHAR_LENGTH(TRIM(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.input.reason'))))>0
        AND JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.versionStatus'))=OLD.status
        AND CAST(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.input.expectedRowVersion')) AS UNSIGNED)=c.row_version
        AND CAST(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.snapshotId')) AS UNSIGNED)=previous.id
        AND ((OLD.status='CURRENT' AND c.status='ACTIVE' AND c.current_version_id=OLD.id AND c.current_snapshot_id=previous.id)
          OR (OLD.status='PENDING_EFFECTIVE' AND c.status IN ('ACTIVE','PENDING_FIRST_EFFECTIVE') AND c.pending_version_id=OLD.id
              AND NOT EXISTS(SELECT 1 FROM dcc_registration_certificate_snapshot newer
                             WHERE newer.tenant_id=a.tenant_id AND newer.version_id=a.version_id
                               AND newer.deleted=0 AND newer.revision_no>s.revision_no)))
        AND (BINARY NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.certificateNo')),'null')<=>BINARY CAST(NEW.certificate_no AS CHAR))
        AND (BINARY NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.classification')),'null')<=>BINARY CAST(NEW.classification AS CHAR))
        AND (BINARY NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.approvalDate')),'null')<=>BINARY CAST(NEW.approval_date AS CHAR))
        AND (BINARY NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.effectiveDate')),'null')<=>BINARY CAST(NEW.effective_date AS CHAR))
        AND (BINARY NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.expiryDate')),'null')<=>BINARY CAST(NEW.expiry_date AS CHAR))
        AND (BINARY NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.remark')),'null')<=>BINARY CAST(NEW.remark AS CHAR))
    ) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Version correction requires matching live version, revision and audit';
    END IF;
  END IF;
END$$
DELIMITER ;
DROP TRIGGER IF EXISTS trg_dcc_reg_cert_master_immutable_bu;
DELIMITER $$
CREATE TRIGGER trg_dcc_reg_cert_master_immutable_bu BEFORE UPDATE ON dcc_registration_certificate FOR EACH ROW
BEGIN
  DECLARE direct_update BOOLEAN DEFAULT FALSE;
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
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Formal registration certificate master facts are immutable';
  END IF;
  -- A pending correction cannot affect the active master before the version switch.
  IF OLD.status IN ('ACTIVE','PENDING_FIRST_EFFECTIVE') AND NEW.status='ACTIVE'
    AND OLD.deleted=0 AND NEW.deleted=0 AND NEW.row_version=OLD.row_version+1
    AND (NEW.product_master_id<=>OLD.product_master_id)
    AND NOT(NEW.current_snapshot_id<=>OLD.current_snapshot_id)
    AND (NOT(NEW.first_obtained_date<=>OLD.first_obtained_date) OR NOT(NEW.owner_company_id<=>OLD.owner_company_id)
         OR NOT(NEW.project_code_id<=>OLD.project_code_id)) THEN
    SET direct_update=EXISTS (
      SELECT 1 FROM dcc_registration_certificate_audit a
      JOIN dcc_registration_certificate_snapshot s ON s.id=NEW.current_snapshot_id AND s.tenant_id=a.tenant_id
       AND s.version_id=a.version_id AND s.deleted=0
      JOIN dcc_registration_certificate_version v ON v.id=a.version_id AND v.tenant_id=a.tenant_id
       AND v.certificate_id=OLD.id AND v.status='CURRENT' AND v.deleted=0
      JOIN dcc_project_code p ON p.tenant_id=a.tenant_id AND p.id=NEW.project_code_id
       AND p.deleted=0 AND p.library_scope='PROJECT' AND p.status='ENABLE'
      WHERE a.tenant_id=OLD.tenant_id AND a.certificate_id=OLD.id AND a.version_id=NEW.current_version_id
        AND a.event_type='MODIFY_CERTIFICATE_ATTRIBUTES' AND a.event_key LIKE 'DIRECT_CORRECTION:%'
        AND a.result='SUCCESS' AND a.result_code='0' AND a.actor_id IS NOT NULL
        AND JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.mode'))='DIRECT'
        AND CHAR_LENGTH(TRIM(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.input.reason'))))>0
        AND a.owner_company_id=NEW.owner_company_id
        AND CAST(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.after.ownerCompanyId')) AS UNSIGNED)=NEW.owner_company_id
        AND CAST(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.after.projectCodeIds[0]')) AS UNSIGNED)=NEW.project_code_id
        AND JSON_EXTRACT(s.facts_json,'$.projectCodeIds')=JSON_EXTRACT(a.detail_json,'$.after.projectCodeIds')
        AND JSON_EXTRACT(s.facts_json,'$.ownProduct')=JSON_EXTRACT(a.detail_json,'$.after.ownProduct')
        AND (NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.firstObtainedDate')),'null')<=>CAST(NEW.first_obtained_date AS CHAR))
        AND (
          (OLD.current_version_id=NEW.current_version_id AND a.snapshot_id=s.id
           AND (OLD.pending_version_id<=>NEW.pending_version_id)
           AND BINARY CAST(a.actor_id AS CHAR)=BINARY NEW.updater
           AND JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.versionStatus'))='CURRENT'
           AND CAST(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.input.expectedRowVersion')) AS UNSIGNED)=OLD.row_version
           AND CAST(JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.snapshotId')) AS UNSIGNED)=OLD.current_snapshot_id)
          OR
          (OLD.pending_version_id=NEW.current_version_id AND NEW.pending_version_id IS NULL
           AND JSON_UNQUOTE(JSON_EXTRACT(a.detail_json,'$.versionStatus'))='PENDING_EFFECTIVE'
           AND a.id=(SELECT MAX(last_a.id) FROM dcc_registration_certificate_audit last_a
                     WHERE last_a.tenant_id=a.tenant_id AND last_a.certificate_id=a.certificate_id
                       AND last_a.version_id=a.version_id AND last_a.event_type=a.event_type
                       AND last_a.event_key LIKE 'DIRECT_CORRECTION:%' AND last_a.result='SUCCESS')
           AND EXISTS (SELECT 1 FROM dcc_registration_certificate_snapshot fixed
                       WHERE fixed.tenant_id=a.tenant_id AND fixed.version_id=a.version_id AND fixed.id=a.snapshot_id
                         AND fixed.deleted=0 AND fixed.revision_no<=s.revision_no
                         AND (JSON_EXTRACT(fixed.facts_json,'$.firstObtainedDate')<=>JSON_EXTRACT(s.facts_json,'$.firstObtainedDate'))))
        )
    );
  END IF;
  IF OLD.status<>'DRAFT' AND NOT direct_update AND NOT(OLD.first_obtained_date<=>NEW.first_obtained_date) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='First obtained date correction requires matching snapshot and audit';
  END IF;
  IF OLD.status<>'DRAFT' AND NOT direct_update AND (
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
