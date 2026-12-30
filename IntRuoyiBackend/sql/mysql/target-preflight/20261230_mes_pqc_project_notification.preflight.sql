-- release-target-preflight: migrationId=20261230_mes_pqc_project_notification; allowedEnvironments=test,backup,prod
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND ENGINE='InnoDB'
   AND TABLE_NAME IN ('system_notify_template','system_tenant_notify_template','system_tenant_notify_message',
     'system_tenant','system_users','system_user_role','system_role','mes_pro_process_pool_team_leader_scope',
     'mes_pro_process_pool_active_order','mes_pro_work_order','mes_pro_process_pool_event','mes_pqc_inspection_task',
     'dcc_project_code','mes_pro_process_pool_team_employee_profile',
     'mes_pro_process_pool_active_order_process_snapshot'))=15
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND (
         (TABLE_NAME='mes_pro_process_pool_event' AND COLUMN_NAME IN
            ('actual_employee_id','route_process_id','process_id','server_submit_time','report_output_quantity'))
         OR (TABLE_NAME='mes_pro_process_pool_team_employee_profile' AND COLUMN_NAME='employee_name')
         OR (TABLE_NAME='mes_pro_process_pool_active_order_process_snapshot' AND COLUMN_NAME IN
            ('active_order_id','route_process_id','process_id','process_name_snapshot','simulated'))))=11
  AND EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
    AND TABLE_NAME='system_tenant_notify_message' AND NON_UNIQUE=0
    GROUP BY INDEX_NAME HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)='tenant_id,business_key')
  AND (NOT EXISTS (SELECT 1 FROM information_schema.TABLES
         WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pqc_project_recipient')
       OR ((SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) FROM information_schema.STATISTICS
          WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pqc_project_recipient' AND INDEX_NAME='PRIMARY')
            ='tenant_id,leader_user_id,project_id,user_id'
          AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
             AND TABLE_NAME='mes_pqc_project_recipient' AND COLUMN_NAME IN ('tenant_id','leader_user_id','project_id','user_id')
             AND DATA_TYPE='bigint' AND IS_NULLABLE='NO')=4))
THEN 'TARGET_PREFLIGHT_PASS:20261230_mes_pqc_project_notification'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261230_mes_pqc_project_notification:MISSING_TABLE_OR_KEY' END;
