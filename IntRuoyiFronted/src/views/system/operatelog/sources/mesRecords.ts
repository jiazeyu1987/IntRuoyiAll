import { defineAsyncComponent } from 'vue'
import request from '@/config/axios'
import { field, page, list } from '../logSourceTypes'
import type { LogSource } from '../logSourceTypes'

export const mesRecordLogSources: LogSource[] = [
  { id: 'recordbook-event', label: 'eDHR 记录本事件', group: 'MES生产记录', permissions: ['mes:pro-edhr-recordbook-entry:query'], fields: [field('recordbookId', '记录本编号'), field('entryId', '条目编号'), field('eventType', '事件类型'), field('resultStatus', '结果')], read: page('/mes/pro/edhr-recordbook-entry/event/page') },
  { id: 'production-report-revision', label: '组长可见报工修改记录', group: 'MES生产记录', permissions: ['mes:pro-process-pool-team-leader:query'], fields: [field('eventId', '报工事件编号', true)], read: list('/mes/pro/process-pool/event-revision/production-report-logs') },
  { id: 'field', label: 'eDHR 字段审计', group: 'MES生产记录', permissions: ['mes:pro-batch-record-execution:field-audit-query'], component: defineAsyncComponent(() => import('@/views/mes/pro/edhr/FieldAuditPage.vue')) },
  { id: 'field-detail', label: 'eDHR 字段审计详情', group: 'MES生产记录', permissions: ['mes:pro-batch-record-execution:field-audit-query'], internal: true, component: defineAsyncComponent(() => import('@/views/mes/pro/edhr/FieldAuditDetailPage.vue')) },
  { id: 'edhr-operation', label: 'eDHR 操作审计', group: 'MES生产记录', permissions: ['mes:pro-edhr-operation-audit:query'], component: defineAsyncComponent(() => import('@/views/mes/pro/edhr/OperationAuditPage.vue')) },
  { id: 'batch-operation-audit', label: 'eDHR 批次操作审计', group: 'MES生产记录', permissions: ['mes:pro-edhr-operation-audit:query'], fields: [field('batchExecutionId', '批次执行编号', true), field('executionId', '执行编号'), field('recordCategory', '记录类型'), field('operationType', '操作类型'), field('resultStatus', '结果')], read: page('/mes/pro/edhr-operation-audit/page'), detail: row => request.get({ url: `/mes/pro/edhr-operation-audit/${encodeURIComponent(row.id)}` }) },
  { id: 'form-fill', label: '表单填写与报工修改', group: 'MES生产记录', permissions: ['mes:pro-edhr-form-fill-log:query'], component: defineAsyncComponent(() => import('@/views/mes/pro/edhr/FormFillLogPage.vue')) },
  { id: 'workrecord', label: '员工上下工记录', group: 'MES生产记录', permissions: ['mes:pro-workrecord:query'], component: defineAsyncComponent(() => import('@/views/mes/pro/workrecord/WorkRecordLogList.vue')) },
  { id: 'release-event', label: 'eDHR 放行事务事件', group: 'MES生产记录', permissions: ['mes:pro-edhr-release:event-query'], fields: [field('releaseTransactionId', '放行事务编号', true), field('eventType', '事件类型')], read: page('/mes/pro/edhr-release/event/page') },
  { id: 'form-event', label: 'eDHR 表单事件', group: 'MES生产记录', permissions: ['mes:pro-edhr-form-instance:query'], fields: [field('instanceId', '表单实例编号'), field('templateId', '表单模板编号'), field('eventType', '事件类型'), field('resultStatus', '结果')], read: page('/mes/pro/edhr-form-instance/event/page') },
  { id: 'traveler-event', label: 'eDHR 流转单事件', group: 'MES生产记录', permissions: ['mes:pro-edhr-traveler:query'], fields: [field('travelerId', '流转单编号'), field('travelerCode', '流转单编码'), field('eventType', '事件类型'), field('resultStatus', '结果')], read: page('/mes/pro/edhr-traveler/event/page') },
  { id: 'change-event', label: 'eDHR 统一变更事件', group: 'MES生产记录', permissions: ['mes:pro-edhr-change:event-query'], fields: [field('changeRequestId', '变更申请编号', true), field('eventType', '事件类型')], read: page('/mes/pro/edhr-change/unified/event/page') },
  { id: 'flow', label: 'eDHR 流程事件', group: 'MES生产记录', permissions: ['mes:pro-edhr-flow-intervention:event-query'], fields: [field('businessObjectType', '业务对象类型', true), field('businessObjectId', '业务对象编号', true), field('flowInstanceId', '流程实例编号'), field('eventType', '事件类型')], read: page('/mes/pro/edhr-flow-intervention/event/page') },
  { id: 'report-export', label: 'eDHR 报表导出', group: 'MES生产记录', permissions: ['mes:pro-edhr-report:query'], fields: [field('reportCode', '报表编码'), field('operationType', '操作类型'), field('resultStatus', '结果')], read: page('/mes/pro/edhr-report-query/export-audit/page') },
]
