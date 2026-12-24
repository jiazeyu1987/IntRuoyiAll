-- Run with writers stopped. Abort rollback if names without MDM identities have been persisted.
DELIMITER $$
CREATE PROCEDURE rollback_rc_entrusted_names_20261224()
BEGIN
 IF EXISTS(SELECT 1 FROM dcc_registration_certificate_snapshot_entrusted WHERE enterprise_id IS NULL)
 OR EXISTS(SELECT 1 FROM dcc_registration_certificate_entrusted_name) THEN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Rollback blocked: retain approved/manual entrusted enterprise evidence';
 END IF;
 ALTER TABLE dcc_registration_certificate_snapshot_entrusted MODIFY COLUMN enterprise_id bigint NOT NULL COMMENT 'MDM entrusted enterprise id';
 DROP TABLE dcc_registration_certificate_entrusted_name;
END$$
DELIMITER ;
CALL rollback_rc_entrusted_names_20261224();
DROP PROCEDURE rollback_rc_entrusted_names_20261224;
