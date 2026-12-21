-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260720_mes_edhr_work_task_runtime_entitlement_backfill,20260814_mes_production_release_flow,20260814_mes_production_release_roles; type=data; riskLevel=medium; requiresTargetPreflight=true
-- Only the missing initial claims of pending formal manager tasks. Never reactivate revoked claims.
DROP PROCEDURE IF EXISTS backfill_mes_manager_release_tasks;
DELIMITER $$
CREATE PROCEDURE backfill_mes_manager_release_tasks()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  DROP TEMPORARY TABLE IF EXISTS tmp_manager_release_tasks;
  CREATE TEMPORARY TABLE tmp_manager_release_tasks AS
  SELECT t.tenant_id, t.id, t.candidate_user_snapshot, CONCAT('WORK_TASK|', t.id) AS source_key
  FROM mes_pro_process_pool_active_order_release_application a
  JOIN mes_pro_edhr_release_transaction r ON r.tenant_id=a.tenant_id AND r.id=a.release_transaction_id
    AND r.batch_execution_id=a.batch_execution_id AND r.deleted=0 AND r.release_status='PENDING_APPROVAL'
  JOIN mes_pro_edhr_work_task t ON t.tenant_id=a.tenant_id AND t.id=a.release_approval_work_task_id
    AND t.batch_execution_id=a.batch_execution_id AND t.business_scope_id=r.id
    AND t.business_scope_type='RELEASE_TRANSACTION' AND t.task_type='RELEASE_APPROVE'
    AND t.candidate_source_type='ROLE_GROUP' AND t.responsibility_source_key='MES_MANAGEMENT_REPRESENTATIVE'
    AND t.deleted=0 AND t.status IN ('TODO','DOING','OVERDUE')
  WHERE a.deleted=0 AND a.application_status='MANAGER_RELEASE_PENDING'
    AND NOT EXISTS (SELECT 1 FROM system_entitlement_claim c WHERE c.tenant_id=t.tenant_id
      AND c.source_type='EDHR_WORK_TASK_ASSIGNEE' AND c.source_key=CONCAT('WORK_TASK|', t.id)
      AND c.policy_code='MES_EDHR_RELEASE_APPROVER_MINIMAL');

  IF EXISTS (SELECT 1 FROM tmp_manager_release_tasks WHERE candidate_user_snapshot IS NULL
        OR candidate_user_snapshot NOT REGEXP '^[1-9][0-9]*(,[1-9][0-9]*)*$') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid pending release candidate snapshot';
  END IF;
  DROP TEMPORARY TABLE IF EXISTS tmp_manager_release_users;
  CREATE TEMPORARY TABLE tmp_manager_release_users AS
  SELECT DISTINCT t.tenant_id,t.id,t.source_key,SHA2(t.candidate_user_snapshot,256) AS digest_value,u.id AS user_id
  FROM tmp_manager_release_tasks t
  JOIN JSON_TABLE(CONCAT('[',t.candidate_user_snapshot,']'), '$[*]' COLUMNS (uid BIGINT PATH '$' ERROR ON ERROR)) j
  JOIN system_users u ON u.tenant_id=t.tenant_id AND u.id=j.uid AND u.status=0 AND u.deleted=0;

  DROP TEMPORARY TABLE IF EXISTS tmp_manager_release_menus;
  CREATE TEMPORARY TABLE tmp_manager_release_menus AS
  SELECT DISTINCT m.id,m.permission FROM system_entitlement_policy p
  JOIN JSON_TABLE(p.allowed_permission_codes_json,'$[*]' COLUMNS (
    code VARCHAR(150) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci PATH '$')) allowed_code
  JOIN system_menu m ON m.permission=allowed_code.code AND m.status=0 AND m.deleted=0
  WHERE p.policy_code='MES_EDHR_RELEASE_APPROVER_MINIMAL' AND p.status=0 AND p.deleted=0
    AND m.permission IN ('bpm:task:query','bpm:task:update','mes:pro-edhr-work-task:query',
      'mes:pro-edhr-batch-execution:query','mes:pro-edhr-release:query','mes:pro-edhr-release:approve',
      'mes:pro-edhr-release:reject','mes:pro-edhr-release:event-query')
    AND NOT JSON_CONTAINS(p.forbidden_permission_codes_json,JSON_QUOTE(m.permission));
  IF (SELECT COUNT(DISTINCT permission) FROM tmp_manager_release_menus)<>8 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing or invalid release approver policy or menu';
  END IF;

  INSERT INTO system_entitlement_claim
    (tenant_id,source_type,source_key,source_version,source_digest,policy_code,subject_type,subject_id,
     resolved_user_id,status,effective_at,last_sync_status,creator,updater)
  SELECT tenant_id,'EDHR_WORK_TASK_ASSIGNEE',source_key,CAST(id AS CHAR),digest_value,
    'MES_EDHR_RELEASE_APPROVER_MINIMAL','USER',user_id,user_id,'ACTIVE',NOW(),'PASS',
    'manager-release-backfill','manager-release-backfill'
  FROM tmp_manager_release_users;

  INSERT INTO system_entitlement_grant
    (tenant_id,subject_type,subject_id,resolved_user_id,permission_code,menu_id,policy_code,
     active_claim_count,status,creator,updater)
  SELECT counts.tenant_id,'USER',counts.user_id,counts.user_id,m.permission,m.id,
    'MES_EDHR_RELEASE_APPROVER_MINIMAL',counts.claims,'ACTIVE','manager-release-backfill','manager-release-backfill'
  FROM (SELECT c.tenant_id,c.resolved_user_id AS user_id,COUNT(*) AS claims
        FROM system_entitlement_claim c
        JOIN (SELECT DISTINCT tenant_id,user_id FROM tmp_manager_release_users) u
          ON u.tenant_id=c.tenant_id AND u.user_id=c.resolved_user_id
        WHERE c.policy_code='MES_EDHR_RELEASE_APPROVER_MINIMAL' AND c.status='ACTIVE' AND c.deleted=0
        GROUP BY c.tenant_id,c.resolved_user_id) counts
  CROSS JOIN tmp_manager_release_menus m WHERE TRUE
  ON DUPLICATE KEY UPDATE active_claim_count=VALUES(active_claim_count),status='ACTIVE',deleted=0,
    updater='manager-release-backfill',update_time=NOW();

  INSERT INTO system_entitlement_audit_event
    (tenant_id,event_type,source_type,source_key,policy_code,subject_type,subject_id,after_digest,
     result_status,message,creator,updater)
  SELECT tenant_id,'BACKFILL','EDHR_WORK_TASK_ASSIGNEE',source_key,'MES_EDHR_RELEASE_APPROVER_MINIMAL',
    'USER',user_id,digest_value,'PASS','Pending manager release task entitlement backfilled',
    'manager-release-backfill','manager-release-backfill'
  FROM tmp_manager_release_users;
  DROP TEMPORARY TABLE tmp_manager_release_menus,tmp_manager_release_users,tmp_manager_release_tasks;
  COMMIT;
END$$
DELIMITER ;
CALL backfill_mes_manager_release_tasks();
DROP PROCEDURE backfill_mes_manager_release_tasks;
