-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261231_dcc_qms_folder_browse_grant; type=menu; riskLevel=medium
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS install_dcc_dashboard_20261231;
DELIMITER $$
CREATE PROCEDURE install_dcc_dashboard_20261231()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=6800 AND path='/dcc' AND deleted=0)
    OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=6807 AND parent_id=6800 AND deleted=0
        AND permission='dcc:controlled-file:query' AND component='dcc/controlled-file/browser/index')
    OR EXISTS (SELECT 1 FROM system_menu WHERE (id=992640 AND (deleted=1 OR parent_id<>6800
          OR path<>'controlled-file/dashboard' OR permission<>'dcc:controlled-file:dashboard'
          OR NOT (component <=> 'dcc/controlled-file/dashboard/index')))
        OR (id<>992640 AND deleted=0 AND (permission='dcc:controlled-file:dashboard'
          OR component='dcc/controlled-file/dashboard/index' OR (parent_id=6800 AND path='controlled-file/dashboard')))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='DCC dashboard menu identity conflict';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=992640) THEN
    INSERT INTO system_menu(id,name,permission,type,sort,parent_id,path,icon,component,component_name,status,
        visible,keep_alive,always_show,creator,updater,deleted)
      VALUES(992640,'文控看板','dcc:controlled-file:dashboard',2,0,6800,'controlled-file/dashboard',
        'ep:data-analysis','dcc/controlled-file/dashboard/index','DccDocumentDashboard',0,1,0,1,'dcc-dashboard','dcc-dashboard',0);
  END IF;
  UPDATE system_tenant_package SET menu_ids=JSON_ARRAY_APPEND(CAST(menu_ids AS JSON),'$',992640),
      updater='dcc-dashboard',update_time=NOW()
    WHERE deleted=0 AND JSON_CONTAINS(CAST(menu_ids AS JSON),'6807','$')
      AND JSON_CONTAINS(CAST(menu_ids AS JSON),'6800','$')
      AND NOT JSON_CONTAINS(CAST(menu_ids AS JSON),'992640','$');
  INSERT INTO system_role_menu(role_id,menu_id,creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT r.id,992640,'dcc-dashboard',NOW(),'dcc-dashboard',NOW(),0,r.tenant_id
    FROM system_role r JOIN system_tenant t ON t.id=r.tenant_id AND t.deleted=0
    LEFT JOIN system_tenant_package p ON p.id=t.package_id AND p.deleted=0
    WHERE r.deleted=0 AND r.status=0 AND r.code IN ('tenant_admin','super_admin','doc_control')
      AND (t.package_id=0 OR JSON_CONTAINS(CAST(p.menu_ids AS JSON),'992640','$'))
      AND (r.code<>'doc_control' OR EXISTS (SELECT 1 FROM system_role_menu a WHERE a.tenant_id=r.tenant_id
          AND a.role_id=r.id AND a.menu_id=6807 AND a.deleted=0))
      AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.tenant_id=r.tenant_id
          AND x.role_id=r.id AND x.menu_id=992640 AND x.deleted=0);
  COMMIT;
END$$
DELIMITER ;
CALL install_dcc_dashboard_20261231();
DROP PROCEDURE install_dcc_dashboard_20261231;
