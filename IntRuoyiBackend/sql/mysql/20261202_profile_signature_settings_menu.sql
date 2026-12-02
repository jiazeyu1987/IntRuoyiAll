-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260730_signature_regular_users_my_signature_only; type=menu; riskLevel=low
-- 个人签名设置由个人中心提供。保留菜单 ID 和原权限绑定，只撤销页面入口。
UPDATE system_menu
SET type = 3, name = '电子签名查询权限', visible = b'0', path = '',
    component = '', component_name = '', updater = 'profile-signature', update_time = NOW()
WHERE id = 900418 AND path = 'my-signature' AND component = 'signature-governance/index'
  AND permission = 'signature-governance:policy:query' AND deleted = b'0';
