-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261026_craft_library_process_management,20261115_mes_loss_reason_catalog; type=menu; riskLevel=low; requiresTargetPreflight=true
-- Move the tenant catalog out of the production-leader workbench. Retain its existing query/maintain permissions.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS install_mes_loss_reason_menu;
DELIMITER $$
CREATE PROCEDURE install_mes_loss_reason_menu()
BEGIN
  DECLARE craft_id BIGINT;
  DECLARE directory_id BIGINT;
  DECLARE root_id BIGINT;
  DECLARE craft_sort INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE component='mes/pro/craft/index'
      AND type=2 AND status=0 AND deleted=0)<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Unique enabled craft library menu required';
  END IF;
  SELECT id,parent_id,sort INTO craft_id,directory_id,craft_sort FROM system_menu
    WHERE component='mes/pro/craft/index' AND type=2 AND status=0 AND deleted=0;
  IF (SELECT COUNT(*) FROM system_menu WHERE id=directory_id AND type=1 AND status=0 AND deleted=0)<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Craft library directory required';
  END IF;
  SELECT parent_id INTO root_id FROM system_menu WHERE id=directory_id;
  IF NOT EXISTS(SELECT 1 FROM system_menu WHERE id=root_id AND parent_id=0 AND type=1 AND status=0 AND deleted=0)
    OR NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='mes:pro-process-pool-team-leader:query' AND status=0 AND deleted=0)
    OR NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='mes:pro-process-pool-team-leader:maintain' AND status=0 AND deleted=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Existing root and production-leader query permission required';
  END IF;
  IF EXISTS(SELECT 1 FROM system_menu WHERE id=2026113001 AND (deleted<>0 OR type<>2
      OR parent_id<>directory_id OR path<>'/mes/pro/loss-reason' OR component<>'mes/pro/lossreason/index'))
    OR EXISTS(SELECT 1 FROM system_menu WHERE id<>2026113001 AND deleted=0
      AND (component='mes/pro/lossreason/index' OR path='/mes/pro/loss-reason')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Loss reason menu identity conflict';
  END IF;
  IF EXISTS(SELECT 1 FROM system_tenant_package WHERE deleted=0
      AND (menu_ids IS NULL OR NOT JSON_VALID(menu_ids) OR JSON_TYPE(CAST(menu_ids AS JSON))<>'ARRAY')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid tenant package menu scope';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM system_menu WHERE id=2026113001) THEN
    UPDATE system_menu SET sort=sort+1,updater='loss-reason-menu',update_time=NOW()
      WHERE parent_id=directory_id AND deleted=0 AND sort>=craft_sort;
    INSERT INTO system_menu(id,name,permission,type,sort,parent_id,path,icon,component,component_name,
        status,visible,keep_alive,always_show,creator,updater)
      VALUES(2026113001,'损耗原因','',2,craft_sort,directory_id,'/mes/pro/loss-reason','ep:list',
        'mes/pro/lossreason/index','MesProLossReason',0,1,1,1,'loss-reason-menu','loss-reason-menu');
  END IF;
  -- Only existing catalog readers receive the entry and its ancestors; write access remains unchanged.
  INSERT INTO system_role_menu(role_id,menu_id,creator,updater,tenant_id)
    SELECT DISTINCT rm.role_id,target.id,'loss-reason-menu','loss-reason-menu',rm.tenant_id
    FROM system_role_menu rm
    JOIN system_role r ON r.id=rm.role_id AND r.tenant_id=rm.tenant_id AND r.deleted=0 AND r.status=0
    JOIN system_menu source ON source.id=rm.menu_id AND source.deleted=0 AND source.status=0
      AND source.permission='mes:pro-process-pool-team-leader:query'
    JOIN system_menu target ON target.id IN (2026113001,directory_id,root_id)
    WHERE rm.deleted=0 AND NOT EXISTS(SELECT 1 FROM system_role_menu existing
      WHERE existing.role_id=rm.role_id AND existing.tenant_id=rm.tenant_id AND existing.menu_id=target.id AND existing.deleted=0);
  UPDATE system_tenant_package p
    SET menu_ids=JSON_MERGE_PRESERVE(CAST(p.menu_ids AS JSON),
      (SELECT JSON_ARRAYAGG(target.id) FROM system_menu target
       WHERE target.id IN (2026113001,directory_id,root_id)
         AND NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(target.id AS JSON),'$'))),
      updater='loss-reason-menu',update_time=NOW()
    WHERE p.deleted=0 AND EXISTS(SELECT 1 FROM system_menu source WHERE source.deleted=0 AND source.status=0
      AND source.permission='mes:pro-process-pool-team-leader:query'
      AND JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(source.id AS JSON),'$'))
      AND EXISTS(SELECT 1 FROM system_menu target WHERE target.id IN (2026113001,directory_id,root_id)
        AND NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(target.id AS JSON),'$'));
  IF NOT EXISTS(SELECT 1 FROM system_menu loss JOIN system_menu craft ON craft.id=craft_id
      WHERE loss.id=2026113001 AND loss.parent_id=craft.parent_id AND loss.sort<craft.sort
        AND loss.visible=1 AND loss.status=0 AND loss.deleted=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Loss reason entry must precede craft library';
  END IF;
  COMMIT;
END$$
DELIMITER ;
CALL install_mes_loss_reason_menu();
DROP PROCEDURE install_mes_loss_reason_menu;
