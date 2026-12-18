-- release-migration: allowedEnvironments=test; dependsOn=20261217_mes_route_product_migration,20261118_mes_route_batch_change_bpm_seed; type=seed; riskLevel=medium; requiresTargetPreflight=true
-- 本地/测试专用：只允许唯一启用的“测试A”，不使用固定租户编号。复用本租户审批人，不创建权限、不改既有策略。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS seed_route_product_migration_test_a;
DELIMITER $$
CREATE PROCEDURE seed_route_product_migration_test_a()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_tenant t WHERE t.deleted=b'0' AND t.status=0 AND t.name='测试A')<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='ROUTE_PRODUCT_MIGRATION:INVALID_TENANT_SCOPE';
  END IF;
  IF EXISTS (SELECT 1 FROM system_tenant t WHERE t.deleted=b'0' AND t.status=0 AND t.name='测试A'
      AND (SELECT COUNT(*) FROM act_re_procdef d
           JOIN bpm_process_definition_info i ON i.process_definition_id=d.ID_ AND i.tenant_id=t.id AND i.deleted=b'0'
           WHERE d.TENANT_ID_=CAST(t.id AS CHAR) AND d.KEY_='mes-route-batch-change-approval-v1'
             AND d.SUSPENSION_STATE_=1 AND d.VERSION_=(SELECT MAX(v.VERSION_) FROM act_re_procdef v
                 WHERE v.TENANT_ID_=d.TENANT_ID_ AND v.KEY_=d.KEY_))<>1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='ROUTE_PRODUCT_MIGRATION:BATCH_APPROVAL_NOT_DEPLOYED_OR_INACTIVE';
  END IF;
  IF EXISTS (SELECT 1 FROM system_tenant t JOIN bpm_business_approval_policy p ON p.tenant_id=t.id
      WHERE t.deleted=b'0' AND t.status=0 AND t.name='测试A'
        AND p.deleted=b'0' AND p.data_domain='MES' AND p.system_code='MES'
        AND p.object_type='ROUTE_PRODUCT_MIGRATION' AND p.action_code='PUBLISH' AND p.object_state='DRAFT') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='ROUTE_PRODUCT_MIGRATION:POLICY_CONFLICT';
  END IF;
  INSERT INTO bpm_business_approval_policy
    (tenant_id,data_domain,system_code,object_type,action_code,object_state,policy_mode,
     process_definition_key,effect_executor_code,status,remark,creator,updater,deleted)
  SELECT t.id,'MES','MES','ROUTE_PRODUCT_MIGRATION','PUBLISH','DRAFT','BPM_REQUIRED',
         'mes-route-batch-change-approval-v1','MES_ROUTE_PRODUCT_MIGRATION_PUBLISH','PUBLISHED',
         '产品跨路线迁移，两条路线整单审批、同时生效','1','1',b'0'
  FROM system_tenant t WHERE t.deleted=b'0' AND t.status=0 AND t.name='测试A';
  IF ROW_COUNT()<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='ROUTE_PRODUCT_MIGRATION:UNEXPECTED_ROW_COUNT';
  END IF;
  COMMIT;
END$$
DELIMITER ;
CALL seed_route_product_migration_test_a();
DROP PROCEDURE seed_route_product_migration_test_a;
