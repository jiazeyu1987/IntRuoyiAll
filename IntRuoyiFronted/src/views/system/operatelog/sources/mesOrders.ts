import request from '@/config/axios'
import { field, list, gxp, type LogSource } from '../logSourceTypes'

export const mesOrderLogSources: LogSource[] = ([
  { id: 'submission-allocation-audit', label: '报工分配调整审计', permissions: ['mes:pro-process-pool-team-leader:query'], fields: [field('eventId', '提交事件编号', true), { key: 'leaderType', label: '组长类型', required: true, options: [{ label: '生产组长', value: 'PRODUCTION' }, { label: 'PQC组长', value: 'PQC' }] }], read: list('/mes/pro/process-pool/team-leader/submission/allocation/audit') },
  { id: 'workflow', label: '本人失败、取消与拦截（最近100条）', permissions: [], description: '仅显示当前登录用户的最近记录。', read: list('/mes/pro/workflow-interaction-log/own-recent') },
  { id: 'schedule', label: '排产工单操作', permissions: ['mes:pro-schedule-order:query'], fields: [field('scheduleOrderId', '排产工单编号', true)], read: list('/mes/pro/schedule-order/operation-log') },
  { id: 'employee-profile-audit', label: '生产人员档案操作追溯', permissions: ['mes:pro-process-pool-team-leader:query'], fields: [field('employeeProfileId', '人员档案编号')], description: '仅查询当前生产组长负责范围内的人员档案记录。', read: list('/mes/pro/process-pool/team-leader/employee-profile/audit/list') },
  { id: 'active-order', label: '活跃订单操作记录', permissions: ['mes:pro-process-pool-team-leader:query', 'mes:pro-in-process-order:query'], fields: [field('activeOrderId', '活跃订单编号', true)], read: list('/mes/pro/process-pool/team-leader/active-order/detail', 'operationFacts') },
  { id: 'batch-order', label: '批次订单操作记录', permissions: ['mes:pro-edhr-batch-execution:query'], fields: [field('batchExecutionId', '批次执行编号', true)], read: list('/mes/pro/edhr-batch-execution/active-order-detail', 'operationFacts') },
  { id: 'pqc-order', label: 'PQC放行订单操作记录', permissions: ['mes:pro-production-release:query'], fields: [field('applicationId', '放行申请编号', true)], read: async params => {
    const result = await request.get({ url: '/mes/pro/production-release/pqc/order-detail', params })
    if (!Array.isArray(result?.detail?.operationFacts)) throw new Error('PQC订单操作记录响应无效')
    const rows = result.detail.operationFacts
    const start = (params.pageNo - 1) * params.pageSize
    return { list: rows.slice(start, start + params.pageSize), total: rows.length }
  } },
  { id: 'submission', label: '生产/PQC 提交与复核', permissions: ['mes:pro-process-pool-team-leader:query'], fields: [field('id', '提交事件编号', true), { key: 'leaderType', label: '组长类型', required: true, options: [{ label: '生产组长', value: 'PRODUCTION' }, { label: 'PQC组长', value: 'PQC' }] }], read: async params => {
    const result = await request.get({ url: '/mes/pro/process-pool/team-leader/submission/detail', params })
    if (!result || typeof result !== 'object') throw new Error('提交事件不存在或不可见')
    return { list: [result], total: 1 }
  } },
  { ...gxp('team-gxp', '生产组长订单审计', 'mes:pro-process-pool-team-leader:query', '/mes/pro/process-pool/team-leader/active-order/audit', 'activeOrderId'), permissions: ['mes:pro-process-pool-team-leader:query', 'mes:pro-in-process-order:query'] },
  gxp('pqc-gxp', 'PQC生产放行审计', 'mes:pro-production-release:query', '/mes/pro/production-release/pqc/audit', 'applicationId'),
  gxp('batch-gxp', '批次执行审计', 'mes:pro-edhr-batch-execution:query', '/mes/pro/edhr-batch-execution/audit', 'batchExecutionId'),
  gxp('batch-order-gxp', '批次活跃订单审计', 'mes:pro-edhr-batch-execution:query', '/mes/pro/edhr-batch-execution/audit', 'activeOrderId')
] satisfies LogSource[]).map(source => ({ ...source, group: 'MES订单与人员' }))
