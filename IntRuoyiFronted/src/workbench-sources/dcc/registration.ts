import { dccDistributionReadLocation, readDccDistributionNotification } from '@/utils/dccDistributionNavigation'
import type { ModuleRegistration } from '@/workbench/contracts'
import { requireExactJavaLong as requireIdentity } from '@/utils/exactJavaLong'
import { dccApprovalTaskLocation } from './approvalNavigation'

const registration: ModuleRegistration = {
  ownerModule: 'dcc', contractVersion: 1,
  sources: [
    {
      descriptor: { sourceId: 'DCC_DISTRIBUTION', ownerModule: 'dcc', contractVersion: 1, sortRank: 0,
        label: '文控分发', taskType: '文控', policyId: 'dcc.distribution.policy', actionKind: 'dcc.distribution.open', payloadVersion: 1 },
      open: async (router, payload) => router.push(dccDistributionReadLocation(readDccDistributionNotification(payload)))
    },
    {
      descriptor: { sourceId: 'DCC_TRAINING', ownerModule: 'dcc', contractVersion: 1, sortRank: 1,
        label: '文控培训', taskType: '文控', policyId: 'dcc.training.policy', actionKind: 'dcc.training.open', payloadVersion: 1 },
      open: async (router, payload) => {
        requireIdentity(payload.controlledFileId, '受控文件编号')
        return router.push({ name: 'DccTrainingTask', params: { progressId: requireIdentity(payload.progressId, '培训进度编号') } })
      }
    },
    {
      descriptor: { sourceId: 'DCC_APPROVAL', ownerModule: 'dcc', contractVersion: 1, sortRank: 7,
        label: '文控审批', taskType: '文控', policyId: 'dcc.approval.policy', actionKind: 'dcc.approval.open', payloadVersion: 1 },
      open: async (router, payload, isCurrent) => {
        const location = dccApprovalTaskLocation(payload)
        if (isCurrent && !isCurrent()) throw new Error('工作台导航上下文已变化。')
        return router.push(location)
      }
    }
  ]
}
export default registration
