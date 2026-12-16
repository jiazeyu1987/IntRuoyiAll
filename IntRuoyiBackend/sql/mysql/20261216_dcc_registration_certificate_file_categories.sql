-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261210_dcc_registration_certificate_ce_supporting_materials_restore; type=schema; riskLevel=medium
SET NAMES utf8mb4;

-- New FDA and CE attachment categories are stored in the existing file_kind column.
-- Keep all categories accepted by the current services and preserve historical rows.
ALTER TABLE dcc_registration_certificate_file
 DROP CHECK chk_dcc_reg_cert_file_kind,
 ADD CONSTRAINT chk_dcc_reg_cert_file_kind CHECK(file_kind IN
 ('REGISTRATION_CERTIFICATE','CERTIFICATE_ATTACHMENT','FDA_PRODUCT_DESCRIPTION',
  'FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_PRODUCT_DESCRIPTION_LABELING','FDA_PRODUCT_DESCRIPTION_OTHER',
  'CHANGE_APPROVAL','CHANGE_MODEL_SPECIFICATION','CHANGE_TECHNICAL_REQUIREMENTS','CHANGE_OTHER_FILE',
  'RENEWAL_ACCEPTANCE_RECEIPT','RENEWAL_SUPPLEMENT_NOTICE','CE_RENEWAL_CONTRACT','CE_RENEWAL_QUOTATION',
  'CE_PRODUCT_PROOF_LETTER','CE_DOC','CE_IFU','CE_OTHER_FILE'));
