import request from '@/config/axios'
import { field, list, page, type LogSource } from '../logSourceTypes'

// CRM controller explicitly requests PAGE_SIZE_NONE and wraps all rows in PageResult.
// Slice its list once locally; payment uses real server pagination.
const crmTypes: [string, string, number][] = [
  ['clue', '线索', 1], ['customer', '客户', 2], ['contact', '联系人', 3],
  ['business', '商机', 4], ['contract', '合同', 5], ['product', '产品', 6],
  ['receivable', '回款', 7], ['receivable-plan', '回款计划', 8]
]
export const commerceLogSources: LogSource[] = [
  {
    id: 'payment', label: '支付回调日志', group: '商务业务', permissions: ['pay:notify:query'],
    fields: [field('appId', '应用编号'), field('merchantOrderId', '商户订单编号')],
    read: page('/pay/notify/page'),
    detail: (row) => request.get({ url: '/pay/notify/get-detail', params: { id: row.id } })
  },
  ...crmTypes.map(([id, label, bizType]): LogSource => ({
    id: `crm-${id}`, label: `CRM${label}日志`, group: '商务业务',
    permissions: [`crm:${id}:query`], fields: [field('bizId', `${label}编号`, true)],
    read: (params) => list('/crm/operate-log/page', 'list')({ ...params, bizType })
  })),
  {
    id: 'trade-order', label: '商城订单日志', group: '商务业务', permissions: ['trade:order:query'],
    fields: [field('id', '订单编号', true)], read: list('/trade/order/get-detail', 'logs')
  },
  {
    id: 'after-sale', label: '商城售后日志', group: '商务业务', permissions: ['trade:after-sale:query'],
    fields: [field('id', '售后编号', true)], read: list('/trade/after-sale/get-detail', 'logs')
  }
]
