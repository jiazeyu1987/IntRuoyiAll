export const RECORD_CHANGE_APPROVER_REQUIRED =
  '请选择本次变更审批人。若没有其他人可选，请联系管理员核对变更审批、变更查询和工作任务查询权限。'

// PRO_BATCH_RECORD_EXECUTION_STATUS_INVALID 也用于单张记录，只在批次重开时解释批次状态。
export const batchReopenErrorMessage = (error: unknown, message: string) => {
  if (String((error as { code?: number | string })?.code) !== '1040750202') return message
  return '只有已关闭但未归档的批次或质量拒收的批次可以重开。请核对批次 ID 和状态。'
}
