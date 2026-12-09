-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261124_registration_certificate_workbook_import_permission,20260829_dcc_registration_certificate_upload_approver_role; type=menu; riskLevel=medium; requiresTargetPreflight=true
-- Give only the registration manager role the dedicated workbook import and Excel export permissions.
-- Package access is added only where registration is already explicitly enabled; role membership is unchanged.
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ensure_regcert_manager_batch_permissions_20261209;
DELIMITER $$
CREATE PROCEDURE ensure_regcert_manager_batch_permissions_20261209()
BEGIN
  DECLARE page_id BIGINT;
  DECLARE import_history_id BIGINT;
  DECLARE upload_approval_id BIGINT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;

  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=2
      AND path='/mdm/registration-certificate'
      AND component='dcc/registration-certificate/index/index'
      AND permission='dcc:registration-certificate:query-current') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Expected one enabled registration certificate page';
  END IF;
  SELECT id INTO page_id FROM system_menu WHERE deleted=0 AND status=0 AND type=2
      AND path='/mdm/registration-certificate'
      AND component='dcc/registration-certificate/index/index'
      AND permission='dcc:registration-certificate:query-current';

  IF (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=3
      AND parent_id=page_id AND permission='dcc:registration-certificate:historical-import') <> 1
     OR (SELECT COUNT(*) FROM system_menu WHERE deleted=0 AND status=0 AND type=3
      AND parent_id=page_id AND permission='dcc:registration-certificate:upload:approve') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Expected existing workbook import and approval permissions';
  END IF;
  SELECT id INTO import_history_id FROM system_menu WHERE deleted=0 AND status=0 AND type=3
      AND parent_id=page_id AND permission='dcc:registration-certificate:historical-import';
  SELECT id INTO upload_approval_id FROM system_menu WHERE deleted=0 AND status=0 AND type=3
      AND parent_id=page_id AND permission='dcc:registration-certificate:upload:approve';

  IF EXISTS (SELECT 1 FROM system_role WHERE code='dcc_registration_certificate_approver'
      AND status=0 AND deleted=0 GROUP BY tenant_id HAVING COUNT(*)<>1)
     OR NOT EXISTS (SELECT 1 FROM system_role WHERE code='dcc_registration_certificate_approver'
      AND status=0 AND deleted=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing or ambiguous registration manager role';
  END IF;
  IF EXISTS (SELECT 1 FROM system_tenant_package WHERE deleted=0
      AND (menu_ids IS NULL OR NOT JSON_VALID(menu_ids))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid tenant package menu JSON';
  END IF;

  IF EXISTS (SELECT 1 FROM system_menu WHERE id IN (2026120901,2026120902)
      AND NOT (
        (id=2026120901 AND permission='dcc:registration-certificate:historical-import:workbook') OR
        (id=2026120902 AND permission='dcc:registration-certificate:export')
      )) OR EXISTS (SELECT 1 FROM system_menu
      WHERE permission='dcc:registration-certificate:historical-import:workbook' AND id<>2026120901)
      OR EXISTS (SELECT 1 FROM system_menu
      WHERE permission='dcc:registration-certificate:export' AND id<>2026120902) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Registration manager batch permission identity conflict';
  END IF;

  INSERT INTO system_menu
    (id,name,permission,type,sort,parent_id,path,icon,component,component_name,status,
     visible,keep_alive,always_show,creator,create_time,updater,update_time,deleted)
  SELECT 2026120901,'注册证批量导入','dcc:registration-certificate:historical-import:workbook',3,151,page_id,'','','','',0,
    1,1,1,'regcert-manager-batch',NOW(),'regcert-manager-batch',NOW(),0
  WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE id=2026120901);
  INSERT INTO system_menu
    (id,name,permission,type,sort,parent_id,path,icon,component,component_name,status,
     visible,keep_alive,always_show,creator,create_time,updater,update_time,deleted)
  SELECT 2026120902,'注册证批量导出','dcc:registration-certificate:export',3,152,page_id,'','','','',0,
    1,1,1,'regcert-manager-batch',NOW(),'regcert-manager-batch',NOW(),0
  WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE id=2026120902);
  UPDATE system_menu SET name='注册证批量导入',type=3,sort=151,parent_id=page_id,status=0,
      path='',icon='',component='',component_name='',visible=1,keep_alive=1,always_show=1,
      deleted=0,updater='regcert-manager-batch',update_time=NOW()
    WHERE id=2026120901 AND permission='dcc:registration-certificate:historical-import:workbook';
  UPDATE system_menu SET name='注册证批量导出',type=3,sort=152,parent_id=page_id,status=0,
      path='',icon='',component='',component_name='',visible=1,keep_alive=1,always_show=1,
      deleted=0,updater='regcert-manager-batch',update_time=NOW()
    WHERE id=2026120902 AND permission='dcc:registration-certificate:export';

  -- Preserve explicit package opt-in: import requires the old import and approval entries;
  -- export requires the current registration certificate page entry.
  UPDATE system_tenant_package SET menu_ids=JSON_ARRAY_APPEND(CAST(menu_ids AS JSON),'$',2026120901),
      updater='regcert-manager-batch',update_time=NOW()
    WHERE deleted=0 AND JSON_CONTAINS(CAST(menu_ids AS JSON),CAST(import_history_id AS JSON),'$')
      AND JSON_CONTAINS(CAST(menu_ids AS JSON),CAST(upload_approval_id AS JSON),'$')
      AND NOT JSON_CONTAINS(CAST(menu_ids AS JSON),'2026120901','$');
  UPDATE system_tenant_package SET menu_ids=JSON_ARRAY_APPEND(CAST(menu_ids AS JSON),'$',2026120902),
      updater='regcert-manager-batch',update_time=NOW()
    WHERE deleted=0 AND JSON_CONTAINS(CAST(menu_ids AS JSON),CAST(page_id AS JSON),'$')
      AND NOT JSON_CONTAINS(CAST(menu_ids AS JSON),'2026120902','$');

  UPDATE system_role_menu rm JOIN system_role r ON r.id=rm.role_id AND r.tenant_id=rm.tenant_id
      AND r.code='dcc_registration_certificate_approver' AND r.status=0 AND r.deleted=0
    JOIN system_tenant t ON t.id=r.tenant_id AND t.status=0 AND t.deleted=0
    JOIN system_tenant_package p ON p.id=t.package_id AND p.status=0 AND p.deleted=0
    SET rm.deleted=0,rm.updater='regcert-manager-batch',rm.update_time=NOW()
    WHERE rm.menu_id IN (2026120901,2026120902) AND rm.deleted<>0
      AND JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(rm.menu_id AS JSON),'$');
  INSERT INTO system_role_menu (role_id,menu_id,creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT r.id,m.id,'regcert-manager-batch',NOW(),'regcert-manager-batch',NOW(),0,r.tenant_id
    FROM system_role r JOIN system_menu m ON m.id IN (2026120901,2026120902) AND m.deleted=0 AND m.status=0
    JOIN system_tenant t ON t.id=r.tenant_id AND t.status=0 AND t.deleted=0
    JOIN system_tenant_package p ON p.id=t.package_id AND p.status=0 AND p.deleted=0
    WHERE r.code='dcc_registration_certificate_approver' AND r.status=0 AND r.deleted=0
      AND JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(m.id AS JSON),'$')
      AND NOT EXISTS (SELECT 1 FROM system_role_menu rm WHERE rm.role_id=r.id AND rm.tenant_id=r.tenant_id
        AND rm.menu_id=m.id AND rm.deleted=0);
  UPDATE system_role_menu rm JOIN system_role r ON r.id=rm.role_id AND r.tenant_id=rm.tenant_id
      AND r.code='dcc_registration_certificate_approver' AND rm.deleted=0
    JOIN system_tenant t ON t.id=r.tenant_id AND t.status=0 AND t.deleted=0
    JOIN system_tenant_package p ON p.id=t.package_id AND p.status=0 AND p.deleted=0
    SET rm.deleted=1,rm.updater='regcert-manager-batch',rm.update_time=NOW()
    WHERE rm.menu_id IN (2026120901,2026120902) AND rm.creator='regcert-manager-batch'
      AND NOT JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(rm.menu_id AS JSON),'$');
  IF EXISTS (SELECT 1 FROM system_role r JOIN system_tenant t ON t.id=r.tenant_id AND t.status=0 AND t.deleted=0
      JOIN system_tenant_package p ON p.id=t.package_id AND p.status=0 AND p.deleted=0
      CROSS JOIN system_menu m
      LEFT JOIN system_role_menu rm ON rm.role_id=r.id AND rm.tenant_id=r.tenant_id
        AND rm.menu_id=m.id AND rm.deleted=0
      WHERE r.code='dcc_registration_certificate_approver' AND r.status=0 AND r.deleted=0
        AND m.id IN (2026120901,2026120902)
        AND JSON_CONTAINS(CAST(p.menu_ids AS JSON),CAST(m.id AS JSON),'$')
        AND rm.id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Registration manager batch permission grant incomplete';
  END IF;
  IF EXISTS (SELECT rm.tenant_id,rm.role_id,rm.menu_id FROM system_role_menu rm
      JOIN system_role r ON r.id=rm.role_id AND r.tenant_id=rm.tenant_id
      WHERE r.code='dcc_registration_certificate_approver' AND r.status=0 AND r.deleted=0
        AND rm.menu_id IN (2026120901,2026120902) AND rm.deleted=0
      GROUP BY rm.tenant_id,rm.role_id,rm.menu_id HAVING COUNT(*)>1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Duplicate registration manager batch permission binding';
  END IF;
  COMMIT;
END$$
DELIMITER ;
CALL ensure_regcert_manager_batch_permissions_20261209();
DROP PROCEDURE ensure_regcert_manager_batch_permissions_20261209;
