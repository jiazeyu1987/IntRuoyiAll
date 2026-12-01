import { defineAsyncComponent } from 'vue'
const DccLogs = defineAsyncComponent(() => import('@/views/dcc/controlled-file/logs/index.vue'))
import { field, page, list, type LogSource } from '../logSourceTypes'

export const dccLogSources: LogSource[] = [
  {
    id: 'certificate-download-audit', label: '注册证下载流水', group: 'DCC 文控',
    permissions: ['system:operate-log:query'],
    description: '仅管理员和审计人员可查询当前租户的服务端交付记录。“成功”表示服务端已读取文件并登记授权使用，不证明响应传输完整或客户端已保存文件；下载申请编号为空时可按文件或下载人查询。',
    fields: [field('requestId', '下载申请编号'), field('businessFileId', '业务文件编号'), field('actorUserId', '下载人编号')],
    read: page('/dcc/registration-certificate-download-audits/page')
  },
  {
    id: 'dcc-access-audit', label: '受控文件访问审计', group: 'DCC 文控',
    permissions: ['dcc:controlled-file:audit:query'],
    description: '按访问事件、水印追溯和请求编号查询原始访问日志及关联证据。',
    fields: [field('accessEventCode', '访问事件码'), field('watermarkTraceCode', '水印追踪码'),
      field('controlledFileId', '受控文件编号'), field('userId', '访问用户编号'),
      field('actionType', '操作类型'), field('result', '访问结果'), field('failureCode', '失败码'),
      field('requestId', '请求编号'),
      { key: 'occurredAtStart', label: '开始时间', type: 'datetime' },
      { key: 'occurredAtEnd', label: '结束时间', type: 'datetime' }],
    read: ({ occurredAtStart, occurredAtEnd, ...params }) => {
      if (Boolean(occurredAtStart) !== Boolean(occurredAtEnd)) throw new Error('请同时填写开始时间和结束时间')
      return page('/dcc/controlled-file-audits/page')({ ...params,
        ...(occurredAtStart ? { occurredAt: [occurredAtStart, occurredAtEnd] } : {}) })
    }
  },
  {
    id: 'dcc', label: 'DCC 文控日志', group: 'DCC 文控',
    permissions: ['dcc:controlled-file:log:query'], component: DccLogs,
    description: '查询原始文控审计、提交、审批、发布、分发、修订、签出、作废、项目编号及培训记录。'
  },
  {
    id: 'certificate-history', label: '注册证履历', group: 'DCC 文控',
    permissions: ['dcc:registration-certificate:query-current'],
    fields: [field('certificateId', '注册证编号', true), field('versionId', '版本编号')],
    read: (params) => list(`/dcc/registration-certificates/${encodeURIComponent(params.certificateId)}/history`)(params)
  },
  ...(['published', 'obsoleted'] as const).map((kind): LogSource => ({
    id: `dcc-${kind}-time`, label: `DCC ${kind === 'published' ? '升版' : '作废'}时间审计`,
    group: 'DCC 文控',
    permissions: [`intern-user:time-maintenance:dcc-${kind}-time-audit:query`],
    description: '由实习用户时间维护功能提供，未启用该服务时请求会明确报错。',
    fields: [field('controlledFileId', '受控文件编号', true)],
    read: list(`/intern-user/time-maintenance/dcc/${kind}-time/audits`)
  })),
  {
    id: 'signature-authorization', label: '电子签名授权审计', group: 'DCC 文控',
    permissions: ['dcc:controlled-file:signature:manage'],
    description: '还需电子签名管理员或租户管理员角色，由原服务校验；保留原始授权审计。',
    fields: [field('userId', '用户编号', true)],
    read: (params) => page(`/dcc/electronic-signature-authorizations/${encodeURIComponent(params.userId)}/audits/page`)(params)
  }
]
