-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261130_mes_loss_reason_menu,20261026_rename_production_execution_menus; supersedes=20261201_mes_process_navigation_grouping; type=menu; riskLevel=low; requiresTargetPreflight=true
-- Forward successor of the immutable 20261201 migration; never rewrite historical receipts.
-- Identify the existing PQC page by its query permission and component; retain its path and grants.
-- Group existing process pages and move loss reasons immediately after production release.
-- Only existing page holders receive the destination ancestors; leaf permissions stay unchanged.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS regroup_mes_process_navigation_permission_identity;
DELIMITER $$
CREATE PROCEDURE regroup_mes_process_navigation_permission_identity()
BEGIN
  DECLARE craft_id BIGINT;
  DECLARE release_id BIGINT;
  DECLARE release_sort INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=1 AND (
      (id=900220 AND parent_id=0 AND path='/mes/edhr-batch-processing') OR
      (id=991514 AND parent_id=900220 AND path='/mes/edhr-process-settings') OR
      (id=991515 AND parent_id=900220 AND path='/mes/edhr-process-routes') OR
      (id=991516 AND parent_id=900220 AND path='/mes/edhr-production-execution')))<>4 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Required eDHR navigation directories missing or changed';
  END IF;
  IF (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=2 AND (
      (id=5720 AND parent_id IN (991515,991514) AND component='mes/pro/route/index' AND path='/mes/pro/route') OR
      (id=5710 AND parent_id=991514 AND component='mes/pro/process/index' AND path='/mes/pro/process') OR
      (id=2026113001 AND parent_id IN (991514,991516) AND component='mes/pro/lossreason/index' AND path='/mes/pro/loss-reason')))<>3
    OR (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=2
      AND parent_id=991516 AND permission='mes:pro-production-release:query'
      AND component='mes/pro/production-release/PqcProductionReleasePage')<>1
    OR (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=2
      AND parent_id=991514 AND component='mes/pro/craft/index' AND path='/mes/pro/craft')<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Required process, craft, loss or release menu missing or changed';
  END IF;
  IF EXISTS (SELECT 1 FROM system_tenant_package WHERE deleted=0 AND
      CASE WHEN COALESCE(JSON_VALID(menu_ids),0)=0 THEN 1
        ELSE JSON_TYPE(CAST(menu_ids AS JSON))<>'ARRAY' END) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid tenant package menu scope';
  END IF;
  SELECT id INTO craft_id FROM system_menu WHERE deleted=0 AND status=0 AND type=2
    AND parent_id=991514 AND component='mes/pro/craft/index' AND path='/mes/pro/craft';
  SELECT id INTO release_id FROM system_menu WHERE deleted=0 AND status=0 AND type=2
    AND parent_id=991516 AND permission='mes:pro-production-release:query'
    AND component='mes/pro/production-release/PqcProductionReleasePage';
  SELECT sort INTO release_sort FROM system_menu WHERE id=release_id;
  UPDATE system_menu SET parent_id=991514,sort=35,updater='process-navigation',update_time=NOW()
    WHERE id=5720 AND (parent_id<>991514 OR sort<>35);
  UPDATE system_menu SET sort=36,updater='process-navigation',update_time=NOW()
    WHERE id=craft_id AND sort<>36;
  UPDATE system_menu SET sort=40,updater='process-navigation',update_time=NOW()
    WHERE id=5710 AND sort<>40;
  IF EXISTS (SELECT 1 FROM system_menu WHERE id=2026113001
      AND (parent_id<>991516 OR sort<>release_sort+1)) THEN
    UPDATE system_menu SET sort=sort+1,updater='process-navigation',update_time=NOW()
      WHERE parent_id=991516 AND deleted=0 AND id<>2026113001 AND sort>=release_sort+1;
    UPDATE system_menu SET parent_id=991516,sort=release_sort+1,updater='process-navigation',update_time=NOW()
      WHERE id=2026113001;
  END IF;
  INSERT INTO system_role_menu(role_id,menu_id,creator,updater,tenant_id)
    SELECT DISTINCT source.role_id,target.id,'process-navigation','process-navigation',source.tenant_id
    FROM system_role_menu source
    JOIN system_menu target ON target.id=900220
      OR (source.menu_id=5720 AND target.id=991514)
      OR (source.menu_id=2026113001 AND target.id=991516)
    WHERE source.deleted=0 AND source.menu_id IN (5720,2026113001)
      AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.deleted=0
        AND existing.role_id=source.role_id AND existing.tenant_id=source.tenant_id AND existing.menu_id=target.id);
  UPDATE system_tenant_package p
    SET menu_ids=JSON_ARRAY_APPEND(CAST(p.menu_ids AS JSON),'$',991514),updater='process-navigation',update_time=NOW()
    WHERE p.deleted=0 AND JSON_CONTAINS(CAST(p.menu_ids AS JSON),'5720','$')
      AND NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),'991514','$');
  UPDATE system_tenant_package p
    SET menu_ids=JSON_ARRAY_APPEND(CAST(p.menu_ids AS JSON),'$',991516),updater='process-navigation',update_time=NOW()
    WHERE p.deleted=0 AND JSON_CONTAINS(CAST(p.menu_ids AS JSON),'2026113001','$')
      AND NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),'991516','$');
  UPDATE system_tenant_package p
    SET menu_ids=JSON_ARRAY_APPEND(CAST(p.menu_ids AS JSON),'$',900220),updater='process-navigation',update_time=NOW()
    WHERE p.deleted=0 AND (JSON_CONTAINS(CAST(p.menu_ids AS JSON),'5720','$')
      OR JSON_CONTAINS(CAST(p.menu_ids AS JSON),'2026113001','$'))
      AND NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),'900220','$');
  COMMIT;
END$$
DELIMITER ;
CALL regroup_mes_process_navigation_permission_identity();
DROP PROCEDURE regroup_mes_process_navigation_permission_identity;
