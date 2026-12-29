DELIMITER $$
CREATE PROCEDURE rollback_rc_holder_names_20261229()
BEGIN
 IF EXISTS(SELECT 1 FROM dcc_registration_certificate_holder_name) THEN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Rollback blocked: retain approved holder names';
 END IF;
 DROP TABLE dcc_registration_certificate_holder_name;
END$$
DELIMITER ;
CALL rollback_rc_holder_names_20261229();
DROP PROCEDURE rollback_rc_holder_names_20261229;
