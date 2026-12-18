import type { FrontlinePqcTaskOptionVO } from '@/api/mes/pro/feedback'
export const formatPqcReviewTime = (time: string | number) => {
  const date = new Date(time)
  if (!Number.isFinite(date.getTime())) throw new Error(`PQC复核时间无效：${time}`)
  return date.toLocaleString('zh-CN', { hour12: false })
}

export const formatPqcReviewStatus = (status: 'APPROVED' | 'REJECTED'): string => {
  switch (status) {
    case 'APPROVED': return '复核通过'
    case 'REJECTED': return '退回修改'
    default: throw new Error(`未知PQC复核状态：${status}`)
  }
}

const approvalTags = {
  APPROVED: { label: '通过', type: 'success' },
  REJECTED: { label: '驳回', type: 'danger' },
  PENDING: { label: '待复核', type: 'warning' }
} as const

export const getPqcRowApproval = (task?: FrontlinePqcTaskOptionVO) => {
  // 退回本人修改时，填报任务会变为可编辑的 PENDING，原复核仍然有效。
  if (!task || task.taskStatus === 'CANCELLED' || (task.taskStatus === 'PENDING' && !task.returnedSubmission)) return
  const status = task.currentReviewStatus
  if (!status || !approvalTags[status]) return { label: '复核状态缺失', type: 'info' as const }
  const tag = approvalTags[status]
  // 服务端按复核时间、复核编号升序返回本次提交的历史。
  const latest = task.reviewHistory?.at(-1)
  if (!latest) return status === 'PENDING' ? tag : { ...tag, error: '复核记录缺失' }
  if (latest.eventId !== task.submittedEventId || latest.reviewStatus !== (status === 'PENDING' ? 'REJECTED' : status)) {
    return { ...tag, error: '复核记录不一致' }
  }
  const rejectionReason = status === 'REJECTED' ? latest.reviewRemark?.trim() : undefined
  if (!latest.reviewSignatureName?.trim() || latest.reviewSignedAt == null) {
    return { ...tag, rejectionReason, error: '组长电子签名信息缺失' }
  }
  return {
    ...tag,
    rejectionReason,
    error: status === 'REJECTED' && !rejectionReason ? '驳回原因缺失' : undefined,
    signature: latest,
    previous: status === 'PENDING' ? '上次驳回：' : ''
  }
}

// A formal submission and an approved review are separate business facts.
export const getPqcReviewLabel = (task?: FrontlinePqcTaskOptionVO): string => {
  if (!task) return '未选择检验任务'
  if (task.returnedSubmission) return '退回待修改'
  switch (task.taskStatus) {
    case 'PENDING': return '待检验提交'
    case 'SUBMITTED':
    case 'CONFIRMED':
      switch (task.currentReviewStatus) {
        case 'PENDING': return '待复核'
        case 'APPROVED': return '复核通过'
        case 'REJECTED': return '退回待修改'
        case undefined: return '复核状态缺失，请刷新订单'
        default: throw new Error(`未知PQC当前复核状态：${task.currentReviewStatus}`)
      }
    case 'CANCELLED': return '已撤销'
    default: throw new Error(`未知PQC任务状态：${task.taskStatus}`)
  }
}

export const getPqcReviewCounts = (tasks: FrontlinePqcTaskOptionVO[]) => ({
  pending: tasks.filter(task => ['SUBMITTED', 'CONFIRMED'].includes(task.taskStatus) && task.currentReviewStatus === 'PENDING' && !task.returnedSubmission).length,
  confirmed: tasks.filter(task => task.taskStatus !== 'CANCELLED' && task.currentReviewStatus === 'APPROVED' && !task.returnedSubmission).length,
  returned: tasks.filter(task => task.taskStatus !== 'CANCELLED' && (task.currentReviewStatus === 'REJECTED' || Boolean(task.returnedSubmission))).length,
  unavailable: tasks.filter(task => ['SUBMITTED', 'CONFIRMED'].includes(task.taskStatus) && !task.currentReviewStatus && !task.returnedSubmission).length
})
