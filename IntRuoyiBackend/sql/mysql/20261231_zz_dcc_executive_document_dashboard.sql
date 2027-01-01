-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261231_dcc_document_dashboard,20261231_registration_dashboard_roles; type=permission; riskLevel=medium
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS grant_executive_document_dashboard_20261231;
DELIMITER $$
CREATE PROCEDURE grant_executive_document_dashboard_20261231()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=992640 AND parent_id=6800 AND deleted=0
      AND permission='dcc:controlled-file:dashboard' AND component='dcc/controlled-file/dashboard/index') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Document dashboard menu missing or mismatched';
  END IF;

  -- 只补已有集团管理层角色的看板菜单，不扩大租户套餐、人员名单或文件操作权限。
  INSERT INTO system_role_menu(role_id,menu_id,creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT r.id,992640,'dcc-dashboard',NOW(),'dcc-dashboard',NOW(),0,r.tenant_id
    FROM system_role r
    JOIN system_tenant t ON t.id=r.tenant_id AND t.deleted=0
    LEFT JOIN system_tenant_package p ON p.id=t.package_id AND p.deleted=0
    WHERE r.deleted=0 AND r.status=0 AND BINARY r.code='dcc_executive_viewer'
      AND r.name='集团管理层' AND r.creator='registration-dashboard'
      AND (t.package_id=0 OR (JSON_CONTAINS(CAST(p.menu_ids AS JSON),'6800','$')
                        AND JSON_CONTAINS(CAST(p.menu_ids AS JSON),'992640','$')))
      AND NOT EXISTS (SELECT 1 FROM system_role_menu rm WHERE rm.role_id=r.id
          AND rm.tenant_id=r.tenant_id AND rm.menu_id=992640 AND rm.deleted=0);

  UPDATE system_role r JOIN system_role_menu rm ON rm.tenant_id=r.tenant_id AND rm.role_id=r.id
      AND rm.menu_id=992640 AND rm.deleted=0
    SET r.remark='按人员分配，仅查看本租户已开通的注册证和文控看板及统计明细',
        r.updater='dcc-dashboard',r.update_time=NOW()
    WHERE r.deleted=0 AND r.code='dcc_executive_viewer' AND r.creator='registration-dashboard'
      AND r.remark='按人员分配，仅查看本租户注册证看板及统计明细';
  COMMIT;
END$$
DELIMITER ;
CALL grant_executive_document_dashboard_20261231();
DROP PROCEDURE grant_executive_document_dashboard_20261231;
