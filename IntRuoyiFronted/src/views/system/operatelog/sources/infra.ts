import { defineAsyncComponent } from 'vue'
import request from '@/config/axios'
import { type LogSource, field, page, list } from '../logSourceTypes'

export const infraLogSources: LogSource[] = [
  { id: 'erp-failure-retry', label: '业务数据更新失败重试（最近50条）', permissions: ['erp:kingdee-sync:query'], fields: [field('runId', '更新运行编号', true), field('failureId', '失败记录编号', true)], description: '查询指定更新运行和失败记录的最近50条重试执行结果。', read: list('/erp/kingdee-sync/failure/retry') },
  { id: 'api-access', label: '接口访问', permissions: ['infra:api-access-log:query'], component: defineAsyncComponent(() => import('@/views/infra/apiAccessLog/index.vue')) },
  { id: 'api-error', label: '接口异常', permissions: ['infra:api-error-log:query'], component: defineAsyncComponent(() => import('@/views/infra/apiErrorLog/index.vue')) },
  { id: 'job', label: '任务调度', permissions: ['infra:job:query'], component: defineAsyncComponent(() => import('@/views/infra/job/logger/index.vue')) },
  { id: 'nas-table-sync', label: 'NAS表格自动更新执行', permissions: ['mes:pro-batch-record-execution:golden-finger'], read: page('/erp/nas-table-sync/run/page') },
  { id: 'runtime-operation', label: '运维操作执行日志', permissions: ['infra:runtime-control:query'], fields: [field('operationId', '操作编号', true)], read: async params => {
    const result = await request.get({ url: `/infra/runtime-control/operations/${encodeURIComponent(params.operationId)}/log`, params: { maxBytes: 65536 } })
    if (!result || typeof result !== 'object' || Array.isArray(result)) throw new Error('运维日志响应无效')
    return { list: [result], total: 1 }
  } },
  { id: 'runtime-history', label: '运维操作历史', permissions: ['infra:runtime-control:query'], read: list('/infra/runtime-control/operations'), detail: async row => ({ operation: row, executionLog: await request.get({ url: `/infra/runtime-control/operations/${encodeURIComponent(row.operationId)}/log`, params: { maxBytes: 65536 } }) }) },
  { id: 'file-time', label: '文件上传时间修改', permissions: ['intern-user:time-maintenance:file-upload-time-audit:query'], fields: [field('fileId', '文件编号', true)], read: list('/intern-user/time-maintenance/file/upload-time/audits') }
]
infraLogSources.forEach(source => { source.group = '基础设施' })
