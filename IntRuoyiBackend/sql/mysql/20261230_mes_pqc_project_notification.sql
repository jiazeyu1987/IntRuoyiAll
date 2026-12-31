-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261112_tenant_notification_resources,20261204_mes_pqc_inspection_groups; type=schema; riskLevel=medium; requiresTargetPreflight=true
SET NAMES utf8mb4;

-- 只存各组当前的分工。更换接收人不能改变其他组的配置或已经送达的消息。
CREATE TABLE IF NOT EXISTS mes_pqc_project_recipient (
    tenant_id BIGINT NOT NULL,
    leader_user_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, leader_user_id, project_id, user_id),
    KEY idx_pqc_project_recipient (tenant_id, project_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PQC 组长按项目配置的报工通知接收人';

DROP PROCEDURE IF EXISTS seed_mes_pqc_project_notification;
DELIMITER $$
CREATE PROCEDURE seed_mes_pqc_project_notification()
BEGIN
    DECLARE template_code VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT 'MES_PQC_PROJECT_REPORTED';
    DECLARE template_body VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT '生产订单 {workOrderCode} · 项目代码 {projectCode}{batchInfo}
{reporterName} 于 {submittedAt} 在「{processName}」提交报工 {productionQuantity} 支。
请到「检验填报」查看待检项目。';
    DECLARE template_params VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT '["workOrderCode","projectCode","batchInfo","reporterName","submittedAt","processName","productionQuantity"]';
    DECLARE old_body VARCHAR(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT '工单 {workOrderCode}{batchInfo} 已有生产报工。请在检验填报中查看 {projectName}（{projectCode}）的待检项目。';
    DECLARE old_params VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT '["projectCode","projectName","workOrderCode","batchInfo"]';
    DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
    START TRANSACTION;
    -- 仅升级原始正文和参数都匹配的旧模板。自定义内容仍按下方冲突检查处理。
    UPDATE system_notify_template
       SET content=template_body, params=template_params, updater='pqc-project', update_time=NOW()
     WHERE code=template_code AND content=old_body AND params=old_params AND deleted=0 AND status=0 AND type=2;
    UPDATE system_tenant_notify_template x JOIN system_notify_template s ON s.id=x.source_id
       SET x.content=template_body, x.params=template_params, x.updater='pqc-project', x.update_time=NOW()
     WHERE s.code=template_code AND x.code=template_code AND x.content=old_body AND x.params=old_params
       AND x.deleted=0 AND x.status=0 AND x.type=2;
    -- 新租户初始化读取源模板，现有租户发送时读取各自的租户模板。
    INSERT INTO system_notify_template
        (name,code,nickname,content,type,params,status,creator,updater,create_time,update_time,deleted)
    SELECT 'PQC 项目报工通知',template_code,'PQC 检验提醒',template_body,2,template_params,0,
           'pqc-project','pqc-project',NOW(),NOW(),0
    WHERE NOT EXISTS (SELECT 1 FROM system_notify_template WHERE code=template_code);
    IF (SELECT COUNT(*) FROM system_notify_template WHERE code=template_code) <> 1
       OR NOT EXISTS (SELECT 1 FROM system_notify_template WHERE code=template_code AND status=0
            AND deleted=0 AND content=template_body AND params=template_params AND type=2) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid or conflicting MES_PQC_PROJECT_REPORTED template';
    END IF;

    INSERT INTO system_tenant_notify_template
        (tenant_id,source_id,name,code,nickname,content,type,params,status,creator,updater,create_time,update_time,deleted)
    SELECT t.id,s.id,s.name,s.code,s.nickname,s.content,s.type,s.params,s.status,
           'pqc-project','pqc-project',NOW(),NOW(),0
    FROM system_tenant t JOIN system_notify_template s ON s.code=template_code
    WHERE t.deleted=0 AND NOT EXISTS (SELECT 1 FROM system_tenant_notify_template x
        WHERE x.tenant_id=t.id AND x.source_id=s.id);
    IF EXISTS (SELECT 1 FROM system_tenant t JOIN system_notify_template s ON s.code=template_code
        WHERE t.deleted=0 AND NOT EXISTS (SELECT 1 FROM system_tenant_notify_template x
            WHERE x.tenant_id=t.id AND x.source_id=s.id AND x.code=s.code AND x.status=0 AND x.deleted=0
              AND x.content=s.content AND x.params=s.params AND x.type=s.type)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid tenant MES_PQC_PROJECT_REPORTED template';
    END IF;
    COMMIT;
END$$
DELIMITER ;
CALL seed_mes_pqc_project_notification();
DROP PROCEDURE seed_mes_pqc_project_notification;
