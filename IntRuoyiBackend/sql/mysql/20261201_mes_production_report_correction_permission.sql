-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261109_mes_pqc_packaging_leader_role,20261114_mes_production_leader_deviation_create; type=permission; riskLevel=medium; requiresTargetPreflight=true
-- Reuse the existing revision permission; grant only existing production/packaging leader roles.
-- Do not grant the PQC page or change employee ownership, signatures or report data.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS grant_production_report_correction;
DELIMITER $$
CREATE PROCEDURE grant_production_report_correction()
migration: BEGIN
  DECLARE revision_menu BIGINT;
  DECLARE production_menu BIGINT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE permission='mes:pro-process-pool:event-revision:update')<>1
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='mes:pro-process-pool:event-revision:update'
      AND deleted=0 AND status=0 AND type=3) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing or invalid event revision permission';
  END IF;
  SELECT id INTO revision_menu FROM system_menu WHERE permission='mes:pro-process-pool:event-revision:update';
  IF (SELECT COUNT(*) FROM system_menu WHERE component='mes/pro/processpool/ProductionLeaderWorkbenchPage'
      AND deleted=0 AND status=0 AND type=2)<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing or duplicate production leader page';
  END IF;
  SELECT id INTO production_menu FROM system_menu WHERE component='mes/pro/processpool/ProductionLeaderWorkbenchPage'
    AND deleted=0 AND status=0 AND type=2;
  DROP TEMPORARY TABLE IF EXISTS tmp_report_correction_role;
  CREATE TEMPORARY TABLE tmp_report_correction_role (id BIGINT PRIMARY KEY,tenant_id BIGINT,package_id BIGINT);
  INSERT INTO tmp_report_correction_role SELECT r.id,r.tenant_id,t.package_id FROM system_role r
    JOIN system_tenant t ON t.id=r.tenant_id AND t.deleted=0 AND t.status=0
    WHERE r.code IN ('production_leader_permission','packaging_leader_permission') AND r.deleted=0 AND r.status=0;
  IF NOT EXISTS (SELECT 1 FROM tmp_report_correction_role) THEN
    DROP TEMPORARY TABLE tmp_report_correction_role;
    COMMIT;
    SELECT 'NOT_APPLICABLE: no active production or packaging leader role' AS migration_scope;
    LEAVE migration;
  END IF;
  IF EXISTS (SELECT 1 FROM tmp_report_correction_role r
      LEFT JOIN system_approval_authority_revision a ON a.tenant_id=r.tenant_id
      WHERE a.tenant_id IS NULL OR NOT EXISTS (SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id=r.id AND rm.tenant_id=r.tenant_id AND rm.menu_id=production_menu AND rm.deleted=0)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing production page grant or authority revision';
  END IF;
  IF EXISTS (SELECT 1 FROM tmp_report_correction_role r
      LEFT JOIN system_tenant_package p ON p.id=r.package_id AND p.deleted=0 AND p.status=0
      WHERE NOT (r.tenant_id=1 AND r.package_id=0) AND r.package_id<>-1
        AND (p.id IS NULL OR p.menu_ids IS NULL OR NOT JSON_VALID(p.menu_ids))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing or invalid production tenant package';
  END IF;
  IF EXISTS (SELECT 1 FROM tmp_report_correction_role r JOIN system_tenant_package p ON p.id=r.package_id
      WHERE JSON_TYPE(CAST(p.menu_ids AS JSON))<>'ARRAY'
        OR NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(production_menu AS JSON),'$')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Tenant package does not authorize production page';
  END IF;
  DROP TEMPORARY TABLE IF EXISTS tmp_report_correction_changed;
  CREATE TEMPORARY TABLE tmp_report_correction_changed (id BIGINT PRIMARY KEY);
  INSERT INTO tmp_report_correction_changed SELECT DISTINCT r.tenant_id FROM tmp_report_correction_role r
    WHERE NOT EXISTS (SELECT 1 FROM system_role_menu rm WHERE rm.role_id=r.id AND rm.tenant_id=r.tenant_id
      AND rm.menu_id=revision_menu AND rm.deleted=0)
    OR EXISTS (SELECT 1 FROM system_tenant_package p WHERE p.id=r.package_id
      AND NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(revision_menu AS JSON),'$'));
  UPDATE system_tenant_package p JOIN (SELECT DISTINCT package_id FROM tmp_report_correction_role) r
    ON r.package_id=p.id SET p.menu_ids=JSON_ARRAY_APPEND(CAST(p.menu_ids AS JSON),'$',revision_menu),
    p.updater='report-correction-grant',p.update_time=NOW()
    WHERE NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(revision_menu AS JSON),'$');
  INSERT INTO system_role_menu (role_id,menu_id,creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT r.id,revision_menu,'report-correction-grant',NOW(),'report-correction-grant',NOW(),b'0',r.tenant_id
    FROM tmp_report_correction_role r
    WHERE NOT EXISTS (SELECT 1 FROM system_role_menu rm WHERE rm.role_id=r.id AND rm.tenant_id=r.tenant_id
      AND rm.menu_id=revision_menu AND rm.deleted=0);
  UPDATE system_approval_authority_revision a JOIN tmp_report_correction_changed t ON t.id=a.tenant_id
    SET a.revision=a.revision+1,a.updated_at=NOW();
  COMMIT;
  DROP TEMPORARY TABLE tmp_report_correction_changed;
  DROP TEMPORARY TABLE tmp_report_correction_role;
END$$
DELIMITER ;
CALL grant_production_report_correction();
DROP PROCEDURE grant_production_report_correction;
