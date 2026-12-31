-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260816_dcc_registration_certificate_menu; type=menu; riskLevel=medium
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS install_registration_dashboard_20261230;
DELIMITER $$
CREATE PROCEDURE install_registration_dashboard_20261230()
BEGIN
  DECLARE project_sort INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  SELECT sort INTO project_sort FROM system_menu WHERE id=990210 AND parent_id=990200 AND deleted=0
    AND component='dcc/controlled-file/basic-data/project-code/index';
  IF project_sort IS NULL OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=990230 AND deleted=0
       AND component='dcc/registration-certificate/index/index' AND permission='dcc:registration-certificate:query-current')
     OR NOT EXISTS (SELECT 1 FROM system_menu WHERE id=990200 AND path='/mdm' AND deleted=0)
     OR EXISTS (SELECT 1 FROM system_menu WHERE (id=992630 AND (deleted=1 OR NOT (component <=> 'dcc/registration-certificate/dashboard/index')
       OR parent_id<>990200 OR permission<>'dcc:registration-certificate:dashboard'))
       OR (id<>992630 AND deleted=0 AND (component='dcc/registration-certificate/dashboard/index'
       OR permission='dcc:registration-certificate:dashboard' OR (parent_id=990200 AND path='registration-dashboard')))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Registration dashboard menu identity conflict';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM system_menu WHERE id=992630) THEN
    IF EXISTS(SELECT 1 FROM system_menu WHERE parent_id=990200 AND deleted=0 AND sort=project_sort+1) THEN
      UPDATE system_menu SET sort=sort+1 WHERE parent_id=990200 AND deleted=0 AND sort>project_sort;
    END IF;
    INSERT INTO system_menu(id,name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater,deleted)
    VALUES(992630,'注册证看板','dcc:registration-certificate:dashboard',2,project_sort+1,990200,'registration-dashboard',
      'ep:data-analysis','dcc/registration-certificate/dashboard/index','RegistrationDashboard',0,1,0,1,'registration-dashboard','registration-dashboard',0);
  END IF;
  INSERT INTO system_role_menu(role_id,menu_id,creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT DISTINCT src.role_id,992630,'registration-dashboard',NOW(),'registration-dashboard',NOW(),0,src.tenant_id
    FROM system_role_menu src JOIN system_role r ON src.role_id=r.id AND src.tenant_id=r.tenant_id AND r.deleted=0
    WHERE src.menu_id=990230 AND src.deleted=0 AND NOT EXISTS
      (SELECT 1 FROM system_role_menu x WHERE x.role_id=src.role_id AND x.tenant_id=src.tenant_id AND x.menu_id=992630 AND x.deleted=0);
  UPDATE system_tenant_package SET menu_ids=JSON_ARRAY_APPEND(CAST(menu_ids AS JSON),'$',992630),
      updater='registration-dashboard',update_time=NOW()
    WHERE deleted=0 AND JSON_CONTAINS(CAST(menu_ids AS JSON),'990230','$')
      AND NOT JSON_CONTAINS(CAST(menu_ids AS JSON),'992630','$');
  COMMIT;
END$$
DELIMITER ;
CALL install_registration_dashboard_20261230();
DROP PROCEDURE install_registration_dashboard_20261230;
