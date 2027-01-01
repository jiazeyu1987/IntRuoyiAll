-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261230_registration_certificate_dashboard,20260829_dcc_registration_certificate_upload_approver_role,20260707_system_role_category_management; type=permission; riskLevel=medium
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS restrict_registration_dashboard_20261231;
DELIMITER $$
CREATE PROCEDURE restrict_registration_dashboard_20261231()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    DROP TEMPORARY TABLE IF EXISTS tmp_registration_dashboard_tenant;
    RESIGNAL;
  END;
  START TRANSACTION;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=992630 AND deleted=0
      AND parent_id=990200 AND component='dcc/registration-certificate/dashboard/index'
      AND permission='dcc:registration-certificate:dashboard') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Registration dashboard menu missing or mismatched';
  END IF;

  -- 仅在系统租户或套餐已含看板的租户创建角色，不变更套餐或人员授权。
  DROP TEMPORARY TABLE IF EXISTS tmp_registration_dashboard_tenant;
  CREATE TEMPORARY TABLE tmp_registration_dashboard_tenant (
    tenant_id BIGINT PRIMARY KEY, category_id BIGINT
  ) ENGINE=InnoDB;
  INSERT INTO tmp_registration_dashboard_tenant(tenant_id)
    SELECT t.id FROM system_tenant t
    LEFT JOIN system_tenant_package p ON p.id=t.package_id AND p.deleted=0
    WHERE t.deleted=0 AND (t.package_id=0 OR JSON_CONTAINS(CAST(p.menu_ids AS JSON),'992630','$'));

  -- 复用“文控2.0”或“文控 2.0”的现有分类标识，拒绝接管同码异名、停用或重复的分类。
  IF EXISTS (SELECT 1 FROM tmp_registration_dashboard_tenant t
      JOIN system_role_category c ON c.tenant_id=t.tenant_id AND c.deleted=0
      WHERE c.code='dcc_v2' OR REPLACE(c.name,' ','')='文控2.0'
      GROUP BY t.tenant_id HAVING COUNT(*)>1 OR MAX(c.status)<>0
          OR MAX(REPLACE(c.name,' ','')<>'文控2.0')=1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Ambiguous or disabled DCC 2.0 role category';
  END IF;
  INSERT INTO system_role_category(name,code,sort,status,remark,creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT '文控 2.0','dcc_v2',41,0,'文控 2.0 权限角色','registration-dashboard',NOW(),
           'registration-dashboard',NOW(),0,t.tenant_id
    FROM tmp_registration_dashboard_tenant t
    WHERE NOT EXISTS (SELECT 1 FROM system_role_category c WHERE c.tenant_id=t.tenant_id
        AND c.deleted=0 AND REPLACE(c.name,' ','')='文控2.0');
  UPDATE tmp_registration_dashboard_tenant t
    JOIN system_role_category c ON c.tenant_id=t.tenant_id AND c.deleted=0 AND c.status=0
      AND REPLACE(c.name,' ','')='文控2.0'
    SET t.category_id=c.id;

  -- 不把同名的自定义角色或已删除角色自动升级为集团数据查看者。
  IF EXISTS (SELECT 1 FROM tmp_registration_dashboard_tenant t
      JOIN system_role r ON r.tenant_id=t.tenant_id
      WHERE r.code='dcc_executive_viewer' OR (r.deleted=0 AND r.name='集团管理层')
      GROUP BY t.tenant_id HAVING COUNT(*)>1 OR MAX(r.deleted+0)<>0
          OR MAX(BINARY r.code<>BINARY 'dcc_executive_viewer' OR r.name<>'集团管理层'
              OR NOT (r.category_id <=> t.category_id) OR NOT (r.creator <=> 'registration-dashboard'))=1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Executive viewer role identity conflict';
  END IF;
  -- 通用数据权限为本人(5)，集团范围仅由看板按当前租户查询。
  INSERT INTO system_role(name,code,sort,category_id,data_scope,data_scope_dept_ids,status,type,remark,
                          creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT '集团管理层','dcc_executive_viewer',850,t.category_id,5,'',0,2,
           '按人员分配，仅查看本租户注册证看板及统计明细',
           'registration-dashboard',NOW(),'registration-dashboard',NOW(),0,t.tenant_id
    FROM tmp_registration_dashboard_tenant t
    WHERE NOT EXISTS (SELECT 1 FROM system_role r WHERE r.tenant_id=t.tenant_id AND r.code='dcc_executive_viewer');

  -- 只回收看板授权，保留注册证查询、审批范围及租户已配置的套餐。
  UPDATE system_role_menu rm
    LEFT JOIN system_role r ON r.id=rm.role_id AND r.tenant_id=rm.tenant_id AND r.deleted=0
      AND r.code IN ('dcc_registration_certificate_approver','dcc_executive_viewer','tenant_admin','super_admin')
    SET rm.deleted=1,rm.updater='registration-dashboard',rm.update_time=NOW()
    WHERE rm.menu_id=992630 AND rm.deleted=0 AND r.id IS NULL;

  INSERT INTO system_role_menu(role_id,menu_id,creator,create_time,updater,update_time,deleted,tenant_id)
    SELECT r.id,992630,'registration-dashboard',NOW(),'registration-dashboard',NOW(),0,r.tenant_id
    FROM system_role r
    JOIN tmp_registration_dashboard_tenant t ON t.tenant_id=r.tenant_id
    WHERE r.deleted=0 AND r.status=0
      AND r.code IN ('dcc_registration_certificate_approver','dcc_executive_viewer','tenant_admin','super_admin')
      AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.tenant_id=r.tenant_id
          AND x.role_id=r.id AND x.menu_id=992630 AND x.deleted=0);
  IF EXISTS (SELECT 1 FROM tmp_registration_dashboard_tenant t
      LEFT JOIN system_role r ON r.tenant_id=t.tenant_id AND r.code='dcc_executive_viewer' AND r.deleted=0
      LEFT JOIN system_role_menu rm ON rm.tenant_id=r.tenant_id AND rm.role_id=r.id AND rm.deleted=0
      WHERE r.id IS NULL OR t.category_id IS NULL OR (r.status=0 AND (rm.id IS NULL OR rm.menu_id<>992630))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Executive viewer dashboard-only grant verification failed';
  END IF;
  DROP TEMPORARY TABLE tmp_registration_dashboard_tenant;
  COMMIT;
END$$
DELIMITER ;
CALL restrict_registration_dashboard_20261231();
DROP PROCEDURE restrict_registration_dashboard_20261231;
