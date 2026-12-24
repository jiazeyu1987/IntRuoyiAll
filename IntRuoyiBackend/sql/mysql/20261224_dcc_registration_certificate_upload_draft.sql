-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261223_dcc_registration_certificate_ce_product_list_proof; type=schema; riskLevel=high; requiresTargetPreflight=true; applyOrder=3
SET NAMES utf8mb4;

-- Incomplete applications are private. No certificate, approved snapshot or public file exists at this point.
CREATE TABLE dcc_registration_certificate_upload_draft (
  id char(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  tenant_id bigint NOT NULL,
  owner_user_id bigint NOT NULL,
  revision int NOT NULL,
  save_key char(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  form_json json NOT NULL,
  submitted_request_id bigint NULL,
  submit_key varchar(128) NULL,
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_rc_upload_owner (tenant_id, owner_user_id, submitted_request_id, update_time),
  UNIQUE KEY uk_rc_upload_request (tenant_id, submitted_request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Transient bytes stay behind draft ownership checks. Submission moves them to the normal protected file service.
CREATE TABLE dcc_registration_certificate_upload_draft_file (
  id bigint NOT NULL AUTO_INCREMENT,
  tenant_id bigint NOT NULL,
  draft_id char(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  slot_name varchar(64) NOT NULL,
  original_name varchar(512) NOT NULL,
  mime_type varchar(255) NOT NULL,
  file_size bigint NOT NULL,
  content longblob NOT NULL,
  PRIMARY KEY (id),
  KEY idx_rc_upload_file (tenant_id, draft_id, id),
  CONSTRAINT fk_rc_upload_file_draft FOREIGN KEY (draft_id) REFERENCES dcc_registration_certificate_upload_draft (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE dcc_registration_certificate_file
 DROP CHECK chk_dcc_reg_cert_file_kind,
 ADD CONSTRAINT chk_dcc_reg_cert_file_kind CHECK(file_kind IN
 ('REGISTRATION_CERTIFICATE','CERTIFICATE_ATTACHMENT','FDA_PRODUCT_DESCRIPTION',
  'FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_PRODUCT_DESCRIPTION_LABELING','FDA_PRODUCT_DESCRIPTION_OTHER',
  'CHANGE_APPROVAL','CHANGE_MODEL_SPECIFICATION','CHANGE_TECHNICAL_REQUIREMENTS','CHANGE_OTHER_FILE',
  'RENEWAL_ACCEPTANCE_RECEIPT','RENEWAL_SUPPLEMENT_NOTICE','CE_RENEWAL_CONTRACT','CE_RENEWAL_QUOTATION',
  'CE_PRODUCT_PROOF_LETTER','CE_PRODUCT_LIST_PROOF','CE_DOC','CE_IFU','CE_OTHER_FILE',
  'DOMESTIC_MODEL_SPECIFICATION','DOMESTIC_TECHNICAL_REQUIREMENTS','DOMESTIC_INSTRUCTIONS','DOMESTIC_OTHER_FILE',
  'FDA_SE_LETTER','FDA_INDICATIONS_FOR_USE','FDA_LISTING_SCREENSHOT'));
