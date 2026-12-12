-- release-migration: allowedEnvironments=test; dependsOn=; type=config; riskLevel=low
-- The built-in DCC obsolete process requires one explicit published policy for the test tenant.
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS configure_dcc_tenant163_obsolete_policy;
DELIMITER $$
CREATE PROCEDURE configure_dcc_tenant163_obsolete_policy()
BEGIN
  DECLARE policy_count INT DEFAULT 0;
  DECLARE exact_count INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    RESIGNAL;
  END;

  IF (SELECT COUNT(*) FROM information_schema.TABLES
      WHERE TABLE_SCHEMA=DATABASE() AND ENGINE='InnoDB'
        AND TABLE_NAME IN ('system_tenant','bpm_business_approval_policy')) <> 2
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_tenant'
          AND COLUMN_NAME IN ('id','name','deleted')) <> 3
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='bpm_business_approval_policy'
          AND COLUMN_NAME IN ('tenant_id','data_domain','system_code','object_type','action_code','object_state',
            'policy_mode','process_definition_key','effect_executor_code','form_policy_type','form_slots_json',
            'status','remark','creator','create_time','updater','update_time','deleted')) <> 18 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Tenant 163 obsolete policy requires the exact InnoDB tenant and policy tables';
  END IF;

  IF (SELECT COUNT(*) FROM system_tenant
      WHERE id=163 AND deleted=b'0' AND BINARY name=BINARY '12月测试') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Tenant 163 is not the exact active 12月测试 tenant';
  END IF;

  SELECT COUNT(*) INTO policy_count
  FROM bpm_business_approval_policy
  WHERE tenant_id=163 AND deleted=b'0'
    AND data_domain='DCC' AND system_code='DCC'
    AND object_type='CONTROLLED_FILE' AND action_code='OBSOLETE'
    AND object_state='ACTIVE';

  IF policy_count > 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Tenant 163 obsolete policy has duplicate rows';
  END IF;

  IF policy_count = 1 THEN
    SELECT COUNT(*) INTO exact_count
    FROM bpm_business_approval_policy
    WHERE tenant_id=163 AND deleted=b'0'
      AND BINARY data_domain=BINARY 'DCC' AND BINARY system_code=BINARY 'DCC'
      AND BINARY object_type=BINARY 'CONTROLLED_FILE' AND BINARY action_code=BINARY 'OBSOLETE'
      AND BINARY object_state=BINARY 'ACTIVE' AND BINARY policy_mode=BINARY 'BPM_REQUIRED'
      AND BINARY process_definition_key=BINARY 'dcc-controlled-file-obsolete'
      AND BINARY effect_executor_code=BINARY 'DCC_OBSOLETE'
      AND BINARY form_policy_type=BINARY 'NONE' AND BINARY form_slots_json=BINARY '[]'
      AND BINARY status=BINARY 'PUBLISHED';
    IF exact_count <> 1 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Tenant 163 obsolete policy conflicts with the required built-in policy';
    END IF;
  ELSE
    START TRANSACTION;
    INSERT INTO bpm_business_approval_policy (
      tenant_id,data_domain,system_code,object_type,action_code,object_state,
      policy_mode,process_definition_key,effect_executor_code,form_policy_type,form_slots_json,
      status,remark,creator,create_time,updater,update_time,deleted
    ) VALUES (
      163,'DCC','DCC','CONTROLLED_FILE','OBSOLETE','ACTIVE',
      'BPM_REQUIRED','dcc-controlled-file-obsolete','DCC_OBSOLETE','NONE','[]',
      'PUBLISHED','Fixed DCC obsolete approval for 12月测试','release-migration-20261212',NOW(),
      'release-migration-20261212',NOW(),b'0'
    );
    COMMIT;
  END IF;
END$$
DELIMITER ;

CALL configure_dcc_tenant163_obsolete_policy();
DROP PROCEDURE configure_dcc_tenant163_obsolete_policy;
