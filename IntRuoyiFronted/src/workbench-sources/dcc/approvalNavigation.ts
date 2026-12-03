import { requireExactJavaLong } from '../../utils/exactJavaLong'

const approvalDefinitions = new Set([
  'dcc-controlled-file-upload',
  'dcc-controlled-file-revision',
  'dcc-controlled-file-approval',
  'dcc-controlled-file-obsolete',
  'dcc-controlled-file-obsolete-approval',
  'dcc-external-file-review'
])

export const dccApprovalTaskLocation = (payload: Record<string, string>) => {
  const fields = ['controlledFileId', 'processDefinitionKey', 'processInstanceId', 'taskId']
  if (!payload || Object.keys(payload).sort().join(',') !== fields.join(',')
    || Object.values(payload).some(value => typeof value !== 'string')) {
    throw new Error('文控审批任务信息不完整，请刷新工作台。')
  }
  const fileId = requireExactJavaLong(payload.controlledFileId, '受控文件编号')
  for (const value of [payload.taskId, payload.processInstanceId]) {
    if (!value || value !== value.trim() || value.length > 64 || /[\u0000-\u001f\u007f]/.test(value)) {
      throw new Error('文控审批任务或流程标识无效，请刷新工作台。')
    }
  }
  if (!approvalDefinitions.has(payload.processDefinitionKey)) {
    throw new Error('文控审批流程不受支持，请核对任务来源。')
  }
  return {
    path: `/dcc/controlled-file/detail/${fileId}`,
    query: {
      handling: 'approval', from: 'approval-center',
      processInstanceId: payload.processInstanceId, taskId: payload.taskId
    }
  }
}
