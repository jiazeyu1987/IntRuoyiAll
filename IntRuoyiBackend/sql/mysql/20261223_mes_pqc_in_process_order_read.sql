-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261027_in_process_order_menu; type=permission; riskLevel=low; requiresTargetPreflight=true
-- Grant only the existing read-only page and its two navigation directories.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS grant_pqc_in_process_order_read;
DELIMITER $$
CREATE PROCEDURE grant_pqc_in_process_order_read()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  DROP TEMPORARY TABLE IF EXISTS pqc_order_roles;
  CREATE TEMPORARY TABLE pqc_order_roles AS
    SELECT r.id AS role_id,r.tenant_id,r.code,t.package_id
    FROM system_role r JOIN system_tenant t ON t.id=r.tenant_id AND t.status=0 AND t.deleted=0
    WHERE r.status=0 AND r.deleted=0 AND BINARY r.code IN ('pqc_permission','pqc_leader_permission');
  IF (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND visible=1 AND (
      (id=900220 AND type=1 AND parent_id=0 AND path='/mes/edhr-batch-processing' AND permission='mes:pro-edhr-batch-processing:query')
      OR (id=991516 AND type=1 AND parent_id=900220 AND path='/mes/edhr-production-execution' AND permission='')
      OR (id=991540 AND type=2 AND parent_id=991516 AND path='/mes/pro/in-process-order'
          AND component='mes/pro/in-process-order/index' AND permission='mes:pro-in-process-order:query')))<>3 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid in-process order menu or navigation directories';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pqc_order_roles) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='No active PQC roles';
  END IF;
  IF EXISTS (SELECT 1 FROM pqc_order_roles GROUP BY tenant_id,code HAVING COUNT(*)>1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Duplicate active PQC role in tenant';
  END IF;
  IF EXISTS (SELECT 1 FROM pqc_order_roles r LEFT JOIN system_approval_authority_revision a
      ON a.tenant_id=r.tenant_id WHERE a.tenant_id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing PQC tenant authority revision';
  END IF;
  IF EXISTS (SELECT 1 FROM pqc_order_roles r LEFT JOIN system_tenant_package p
      ON p.id=r.package_id AND p.deleted=0 AND p.status=0
      WHERE r.package_id NOT IN (-1,0) AND
        CASE WHEN p.id IS NULL OR COALESCE(JSON_VALID(p.menu_ids),0)=0 THEN 1
             ELSE JSON_TYPE(p.menu_ids)<>'ARRAY' END) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing or invalid PQC tenant package';
  END IF;

  DROP TEMPORARY TABLE IF EXISTS pqc_order_missing;
  CREATE TEMPORARY TABLE pqc_order_missing AS
    SELECT r.tenant_id,r.role_id,m.id AS menu_id
    FROM pqc_order_roles r CROSS JOIN system_menu m
    WHERE m.id IN (900220,991516,991540) AND NOT EXISTS (
      SELECT 1 FROM system_role_menu rm WHERE rm.tenant_id=r.tenant_id
        AND rm.role_id=r.role_id AND rm.menu_id=m.id AND rm.deleted=0);

  UPDATE system_tenant_package p JOIN (SELECT DISTINCT package_id FROM pqc_order_roles
      WHERE package_id NOT IN (-1,0)) r ON r.package_id=p.id
    SET p.menu_ids=JSON_MERGE_PRESERVE(p.menu_ids,
      IF(JSON_CONTAINS(p.menu_ids,'900220'),'[]','[900220]'),
      IF(JSON_CONTAINS(p.menu_ids,'991516'),'[]','[991516]'),
      IF(JSON_CONTAINS(p.menu_ids,'991540'),'[]','[991540]')),
      p.updater='pqc-in-process-order',p.update_time=NOW()
    WHERE NOT JSON_CONTAINS(p.menu_ids,'[900220,991516,991540]');

  INSERT INTO system_role_menu (tenant_id,role_id,menu_id,creator,create_time,updater,update_time,deleted)
    SELECT tenant_id,role_id,menu_id,'pqc-in-process-order',NOW(),'pqc-in-process-order',NOW(),b'0'
    FROM pqc_order_missing;
  UPDATE system_approval_authority_revision a JOIN (SELECT DISTINCT tenant_id FROM pqc_order_missing) r
    ON r.tenant_id=a.tenant_id SET a.revision=a.revision+1,a.updated_at=NOW();
  DROP TEMPORARY TABLE pqc_order_missing,pqc_order_roles;
  COMMIT;
END$$
DELIMITER ;
CALL grant_pqc_in_process_order_read();
DROP PROCEDURE grant_pqc_in_process_order_read;
