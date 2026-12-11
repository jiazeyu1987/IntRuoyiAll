-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260901_dcc_registration_certificate_threshold_notify_template; type=data; riskLevel=low; requiresTargetPreflight=true
SET NAMES utf8mb4;
-- Keep already-created templates aligned with the payload contract.
UPDATE system_notify_template
SET content = '公司：{companyName}，注册证：{certificateNo}，已进入{thresholdLevel}提醒窗口，到期日：{dueDate}，业务日期：{businessDate}。{action}',
    params = '["certificateId","certificateNo","companyName","action","thresholdLevel","dueDate","businessDate"]',
    update_time = NOW()
WHERE code = 'DCC_REGISTRATION_CERTIFICATE_THRESHOLD_REMINDER' AND deleted = b'0';
