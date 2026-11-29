-- release-migration: allowedEnvironments=test,prod,backup; dependsOn=20260715_mes_edhr_template_config_menu_removal; type=permission; riskLevel=low
-- Test1 process_engineer reads formal batch-record choices when configuring routes.
-- All release environments may carry this migration; its business target remains
-- tenant 186 / process_engineer 990819819 in every environment.
-- Missing or changed target prerequisites fail explicitly; no other tenant is granted.
-- Read the tenant's CURRENT enabled package and require existing 5729 and 900002.
-- Package 116 was historical identity evidence and is no longer a prerequisite.
-- Current UI evidence: tenants 186 and 210 share package 119; package 119 already
-- contains 900002, but role 990819819 does not. Never change a shared package here.
-- 20261111_test1_dcc_project_menu_initialization is identity evidence, not an execution
-- dependency: this repair needs no project-menu reparenting or project-query grants.
-- Reuse hidden query permission 900002; no Form Center navigation or template writes.
-- Recovery: remove only the role grant inserted by this execution, if still appropriate.
-- No menu definition or tenant package is changed. Advance tenant authority
-- revision in the same reviewed transaction. Capture before/after row IDs on execution.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS repair_mainchain_route_template_query;
DELIMITER $$
CREATE PROCEDURE repair_mainchain_route_template_query()
BEGIN
  DECLARE lockedRevision BIGINT;
  DECLARE currentPackageId BIGINT;
  DECLARE currentPackageMenus LONGTEXT;
  DECLARE grantsAdded INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF NOT EXISTS (SELECT 1 FROM system_approval_authority_revision WHERE tenant_id=186) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Test1 authority revision prerequisite missing';
  END IF;
  SELECT revision INTO lockedRevision FROM system_approval_authority_revision
    WHERE tenant_id=186 FOR UPDATE;
  IF NOT EXISTS (SELECT 1 FROM system_tenant WHERE id=186 AND name='测试1'
      AND status=0 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_role WHERE id=990819819 AND tenant_id=186
      AND code='process_engineer' AND status=0 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_role_menu WHERE role_id=990819819 AND tenant_id=186
      AND menu_id=5729 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=5729 AND parent_id=5720
      AND permission='mes:pro-route:batch-record-config:update' AND status=0 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=900002 AND parent_id=900220
      AND permission='mes:pro-batch-record-template:query' AND type=3 AND visible=0
      AND status=0 AND deleted=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Test1 route template query prerequisites changed';
  END IF;
  SELECT package_id INTO currentPackageId FROM system_tenant
    WHERE id=186 AND name='测试1' AND status=0 AND deleted=0 FOR UPDATE;
  IF currentPackageId IS NULL OR NOT EXISTS (SELECT 1 FROM system_tenant_package
      WHERE id=currentPackageId AND deleted=0 AND status=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Test1 current enabled package missing; review package separately';
  END IF;
  SELECT menu_ids INTO currentPackageMenus FROM system_tenant_package
    WHERE id=currentPackageId AND deleted=0 AND status=0 FOR UPDATE;
  IF currentPackageMenus IS NULL OR NOT JSON_VALID(currentPackageMenus) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Test1 current package menu JSON invalid';
  END IF;
  IF JSON_TYPE(CAST(currentPackageMenus AS JSON))<>'ARRAY'
    OR NOT JSON_CONTAINS(CAST(currentPackageMenus AS JSON),'5729') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Test1 current package lacks route configuration permission';
  END IF;
  IF NOT JSON_CONTAINS(CAST(currentPackageMenus AS JSON),'900002') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Current package lacks 900002; assess shared package separately; no grant made';
  END IF;
  INSERT INTO system_role_menu (role_id,menu_id,creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT 990819819,900002,'mainchain-route-query',NOW(),'mainchain-route-query',NOW(),b'0',186
    WHERE NOT EXISTS (SELECT 1 FROM system_role_menu WHERE tenant_id=186
      AND role_id=990819819 AND menu_id=900002 AND deleted=0);
  SET grantsAdded=ROW_COUNT();
  IF NOT EXISTS (SELECT 1 FROM system_role_menu WHERE tenant_id=186 AND role_id=990819819
      AND menu_id=900002 AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_tenant_package WHERE id=currentPackageId
      AND JSON_CONTAINS(CAST(menu_ids AS JSON),'900002')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Route template query grant verification failed';
  END IF;
  IF grantsAdded>0 THEN
    UPDATE system_approval_authority_revision SET revision=revision+1,updated_at=NOW() WHERE tenant_id=186;
  END IF;
  COMMIT;
  SELECT grantsAdded AS role_grants_added,currentPackageId AS validated_package_id;
END$$
DELIMITER ;
CALL repair_mainchain_route_template_query();
DROP PROCEDURE repair_mainchain_route_template_query;
