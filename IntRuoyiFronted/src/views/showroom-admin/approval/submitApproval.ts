import { ShowroomAdminApi } from '@/api/showroom-admin'
import { signatureFieldsOf, type SignatureFields } from '@/components/SignatureCredentialInput/signatureTime'

export type ShowroomApprovalSignaturePayload = SignatureFields & { password: string; comment: string }

export const submitShowroomApproval = async (
  changeRequest: { changeRequestId: number; status: string },
  reviewerUserId: number,
  mode: 'approve' | 'reject',
  payload: ShowroomApprovalSignaturePayload
) => {
  if (changeRequest.status !== 'PENDING_SUPERVISOR_REVIEW' && changeRequest.status !== 'PENDING_GAOXIN_APPROVAL') {
    throw new Error('当前变更单不在待审批阶段，请刷新后重试')
  }
  const data = {
    id: changeRequest.changeRequestId,
    reviewerUserId,
    ...signatureFieldsOf(payload),
    password: payload.password
  }
  const isPublicityStage = changeRequest.status === 'PENDING_GAOXIN_APPROVAL'
  if (mode === 'reject') {
    const request = { ...data, reason: payload.comment }
    if (isPublicityStage) {
      await ShowroomAdminApi.gaoxinReject(request)
    } else {
      await ShowroomAdminApi.supervisorReject(request)
    }
    return '已驳回并退回发起人'
  }
  const request = { ...data, comment: payload.comment || undefined }
  if (isPublicityStage) {
    await ShowroomAdminApi.gaoxinApprove(request)
    return '企宣审批已完成'
  }
  await ShowroomAdminApi.supervisorApprove(request)
  return '主管审批已完成'
}
