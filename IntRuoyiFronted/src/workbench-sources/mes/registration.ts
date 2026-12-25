import type { ModuleRegistration } from '@/workbench/contracts'
import { requireExactJavaLong as requireIdentity } from '@/utils/exactJavaLong'
import { resolveActiveOrderHandoffTarget, navigateToActiveOrderHandoff } from '@/utils/activeOrderHandoffNavigation'
import { navigateToEdhrWorkTask } from '@/utils/edhrWorkTaskNavigation'

const openEdhrTask: ModuleRegistration['sources'][number]['open'] = async (router, payload, isCurrent) => {
  if (payload.blockedReason) throw new Error(payload.blockedReason)
  requireIdentity(payload.id, '工作任务编号')
  if (!payload.taskType) throw new Error('eDHR 工作任务缺少正式任务类型。')
  return navigateToEdhrWorkTask(router, payload, window.location.origin, isCurrent)
}

const registration: ModuleRegistration = {
  ownerModule: 'mes', contractVersion: 1,
  sources: [
    {
      descriptor: { sourceId: 'EDHR_WORK_TASK', ownerModule: 'mes', contractVersion: 1, sortRank: 2,
        label: 'eDHR工作任务', taskType: '批记录', policyId: 'mes.edhr.policy', actionKind: 'mes.edhr.open', payloadVersion: 1 },
      detailAction: {
        label: '详情',
        available: payload => payload.taskType === 'PQC_PRODUCTION_RELEASE',
        open: async (router, payload, isCurrent) => {
          if (payload.taskType !== 'PQC_PRODUCTION_RELEASE') throw new Error('当前待办不支持查看生产放行订单详情。')
          if (!payload.actionUrl) throw new Error('生产放行待办缺少正式处理入口。')
          const url = new URL(payload.actionUrl, window.location.origin)
          url.searchParams.set('releaseMode', 'detail')
          return openEdhrTask(router, { ...payload, actionUrl: url.href }, isCurrent)
        }
      },
      open: async (router, payload, isCurrent) => {
        if (payload.blockedReason) throw new Error(payload.blockedReason)
        if (payload.taskType === 'PRODUCTION_HANDOFF' || payload.taskType === 'PQC_HANDOFF') {
          throw new Error('普通填报已移至生产执行菜单，请刷新个人工作台。')
        }
        if (['PRODUCTION_REVIEW', 'PRODUCTION_RETURN', 'PQC_REVIEW', 'PQC_RETURN', 'QA_DECISION_HANDOFF', 'QA_REVIEW'].includes(payload.taskType)) {
          const id = payload.id?.match(/^handoff:([1-9][0-9]*)$/)?.[1]
          requireIdentity(id, '交接任务编号')
          const target = resolveActiveOrderHandoffTarget({ handoffTaskId: id, handoffType: payload.taskType,
            activeOrderId: payload.businessScopeId, actionUrl: payload.actionUrl })
          if (!target) throw new Error('任务缺少正式交接入口。')
          if (isCurrent && !isCurrent()) throw new Error('工作台导航上下文已变化。')
          return navigateToActiveOrderHandoff(router, target, isCurrent)
        }
        return openEdhrTask(router, payload, isCurrent)
      }
    },
    {
      descriptor: { sourceId: 'EDHR_DEVIATION_TASK', ownerModule: 'mes', contractVersion: 1, sortRank: 3,
        label: 'eDHR偏差任务', taskType: '偏差', policyId: 'mes.deviation.policy', actionKind: 'mes.deviation.open', payloadVersion: 1 },
      open: openEdhrTask
    }
  ]
}
export default registration
