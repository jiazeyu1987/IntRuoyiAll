import type { Component } from 'vue'

import request from '@/config/axios'

export interface LogQueryField {
  key: string
  label: string
  required?: boolean
  type?: 'text' | 'number' | 'datetime'
  options?: { label: string; value: string }[]
}
export interface LogSource {
  id: string
  label: string
  permissions: string[]
  component?: Component
  internal?: boolean
  group?: string
  audit?: boolean
  description?: string
  fields?: LogQueryField[]
  // Each source uses its original read API and tenant/data-scope checks. No data copying.
  read?: (params: Record<string, any>) => Promise<{ list: Record<string, any>[]; total: number }>
  detail?: (row: Record<string, any>, params: Record<string, any>) => Promise<Record<string, any>>
}
export const field = (key: string, label: string, required = false): LogQueryField => ({ key, label, required })
export const page = (url: string) => async (params: Record<string, any>) => {
  const result = await request.get({ url, params })
  if (!Array.isArray(result?.list) || typeof result.total !== 'number') throw new Error('日志分页响应无效')
  return result
}
export const list = (url: string, property?: string) => async (params: Record<string, any>) => {
  const result = await request.get({ url, params })
  const rows = property ? result?.[property] : result
  if (!Array.isArray(rows)) throw new Error('日志列表响应无效')
  const start = (params.pageNo - 1) * params.pageSize
  return { list: rows.slice(start, start + params.pageSize), total: rows.length }
}
export const gxp = (id: string, label: string, permission: string, url: string, identity: string): LogSource => ({
  id, label, permissions: [permission], audit: true,
  fields: [field(identity, identity === 'applicationId' ? '放行申请编号' : identity === 'batchExecutionId' ? '批次执行编号' : '活跃订单编号', true), field('operationId', '操作标识'), field('action', '操作'), field('resultStatus', '结果')],
  read: page(`${url}/page`),
  detail: (row, params) => request.get({ url: `${url}/get`, params: { [identity]: params[identity], eventId: row.id } })
})
