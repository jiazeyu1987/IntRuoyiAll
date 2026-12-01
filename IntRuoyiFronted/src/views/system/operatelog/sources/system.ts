import { defineAsyncComponent } from 'vue'
import request from '@/config/axios'
import { field, page, list } from '../logSourceTypes'
import type { LogSource } from '../logSourceTypes'

export const systemLogSources: LogSource[] = [
  { id: 'system', group: '系统与权限', label: '系统操作（含权限分配、工艺流程、QA、CRM）', permissions: ['system:operate-log:query'], component: defineAsyncComponent(() => import('../SystemOperateLogList.vue')) },
  { id: 'gxp', group: '系统与权限', audit: true, label: '统一 GxP 审计', description: '直属主管、配置导入、审批签名等统一审计记录。', permissions: ['system:gxp-audit:query'], fields: [field('domain', '业务域'), field('subjectType', '对象类型'), field('subjectId', '对象编号'), field('operationId', '操作标识'), field('action', '操作'), field('resultStatus', '结果'), field('actorId', '操作人编号')], read: page('/system/gxp-audit-event/page'), detail: row => request.get({ url: '/system/gxp-audit-event/get', params: { id: row.id } }) },
  { id: 'login', group: '系统与权限', label: '登录', permissions: ['system:login-log:query'], component: defineAsyncComponent(() => import('@/views/system/loginlog/index.vue')) },
  { id: 'sms', group: '系统与权限', label: '短信发送', permissions: ['system:sms-log:query'], component: defineAsyncComponent(() => import('@/views/system/sms/log/index.vue')) },
  { id: 'mail', group: '系统与权限', label: '邮件发送', permissions: ['system:mail-log:query'], component: defineAsyncComponent(() => import('@/views/system/mail/log/index.vue')) },
  { id: 'notify', group: '系统与权限', label: '站内信发送', permissions: ['system:notify-message:query'], component: defineAsyncComponent(() => import('@/views/system/notify/message/index.vue')) },
  { id: 'permission', group: '系统与权限', audit: true, label: '权限变更历史审计', description: '新的权限分配日志请在系统操作中查询。', permissions: ['system:gxp-audit:query'], fields: [{ key: 'operationId', label: '权限操作', required: true, options: [{ label: '角色菜单授权', value: 'system.permission.role-menu.assign' }, { label: '用户角色授权', value: 'system.permission.user-role.assign' }, { label: '角色数据权限', value: 'system.permission.role-data-scope.assign' }] }, field('subjectId', '对象编号')], read: params => {
    if (!['system.permission.role-menu.assign', 'system.permission.user-role.assign', 'system.permission.role-data-scope.assign'].includes(params.operationId)) throw new Error('请选择有效的历史权限操作')
    return page('/system/gxp-audit-event/page')(params)
  }, detail: row => request.get({ url: '/system/gxp-audit-event/get', params: { id: row.id } }) },
  { id: 'temporary-role', group: '系统与权限', label: '临时角色授权', permissions: ['system:temporary-role-grant:query'], fields: [field('grantId', '授权编号', true)], read: list('/system/temporary-role-grant/audit-list') }
]
