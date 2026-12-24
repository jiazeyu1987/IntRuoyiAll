-- Stop writers first. Never remove submitted receipts, private uploads, or original material during rollback.
DELIMITER $$
CREATE PROCEDURE rollback_rc_upload_draft_20261224()
BEGIN
 IF EXISTS(SELECT 1 FROM dcc_registration_certificate_upload_draft)
 OR EXISTS(SELECT 1 FROM dcc_registration_certificate_upload_draft_file)
 OR EXISTS(SELECT 1 FROM dcc_registration_certificate_file WHERE file_kind='FDA_LISTING_SCREENSHOT') THEN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Rollback blocked: retain uploads, draft receipts and listing evidence';
 END IF;
 ALTER TABLE dcc_registration_certificate_file
 DROP CHECK chk_dcc_reg_cert_file_kind,
 ADD CONSTRAINT chk_dcc_reg_cert_file_kind CHECK(file_kind IN
 ('REGISTRATION_CERTIFICATE','CERTIFICATE_ATTACHMENT','FDA_PRODUCT_DESCRIPTION',
  'FDA_PRODUCT_DESCRIPTION_SUMMARY','FDA_PRODUCT_DESCRIPTION_LABELING','FDA_PRODUCT_DESCRIPTION_OTHER',
  'CHANGE_APPROVAL','CHANGE_MODEL_SPECIFICATION','CHANGE_TECHNICAL_REQUIREMENTS','CHANGE_OTHER_FILE',
  'RENEWAL_ACCEPTANCE_RECEIPT','RENEWAL_SUPPLEMENT_NOTICE','CE_RENEWAL_CONTRACT','CE_RENEWAL_QUOTATION',
  'CE_PRODUCT_PROOF_LETTER','CE_PRODUCT_LIST_PROOF','CE_DOC','CE_IFU','CE_OTHER_FILE',
  'DOMESTIC_MODEL_SPECIFICATION','DOMESTIC_TECHNICAL_REQUIREMENTS','DOMESTIC_INSTRUCTIONS','DOMESTIC_OTHER_FILE',
  'FDA_SE_LETTER','FDA_INDICATIONS_FOR_USE'));
 DROP TABLE dcc_registration_certificate_upload_draft_file;
 DROP TABLE dcc_registration_certificate_upload_draft;
END$$
DELIMITER ;
CALL rollback_rc_upload_draft_20261224();
DROP PROCEDURE rollback_rc_upload_draft_20261224;
