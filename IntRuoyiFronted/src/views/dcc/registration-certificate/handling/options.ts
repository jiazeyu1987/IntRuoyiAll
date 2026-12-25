import { checkPermi, checkRole } from '@/utils/permission'
import { isFiling, parseFacts } from '../shared/facts'
import { isRegistrationCertificateExpired } from '../shared/state'

export type Action = 'renewal' | 'change' | 'modify' | 'void'
export type HandlingOption = { key: Action; label: string; hint: string; disabled: boolean; visible: boolean }

export function handlingOptions(
  row: { hasPendingChange?: boolean; hasPendingRenewal?: boolean; status?: string; factsJson?: string; expiryDate?: Parameters<typeof isRegistrationCertificateExpired>[0] },
  roles: string[]
): HandlingOption[] {
  const facts = parseFacts(row.factsJson)
  const filing = isFiling(facts)
  const current = row.status === 'CURRENT'
  const pending = row.status === 'PENDING_EFFECTIVE'
  const expired = !filing && (
    ['EXPIRED', 'REVOKED', 'SUSPENDED'].includes(facts.certificateStatus || '') ||
    (facts.certificateType === 'FDA' && facts.submissionType === 'PMA' && facts.approvalLetterStatus === 'REVOKED') ||
    isRegistrationCertificateExpired(row.expiryDate)
  )
  const uploader = checkRole(['dcc_registration_certificate_upload'])
  const admin = checkRole(['super_admin', 'tenant_admin'])
  // checkRole grants super_admin every role. Revocation requires an actual assignment.
  const revoker = roles.includes('dcc_project_code_admin') || roles.includes('dcc_registration_certificate_approver')
  const currentOnly = current ? '' : '仅适用于现行证'
  const option = (key: Action, label: string, hint: string, reason: string, pendingReason = ''): HandlingOption =>
    ({ key, label, hint: reason || pendingReason || hint, disabled: !!(reason || pendingReason), visible: !reason })
  return [
    option('renewal', '延续', '提交延续审批',
      filing ? '一类备案不办理延续' : facts.certificateType === 'FDA' ? 'FDA 不办理延续' :
        currentOnly || (uploader || checkPermi(['dcc:registration-certificate:renewal:upload']) ? '' : '无延续权限'),
      row.hasPendingRenewal ? '已有待审批或待生效的延续' : ''),
    option('change', '变更', '提交变更审批',
      currentOnly || (uploader || checkPermi(['dcc:registration-certificate:change:submit']) ? '' : '无变更权限'),
      row.hasPendingChange ? '已有待审批的变更' : ''),
    option('modify', '修改', '修正信息和附件',
      !admin ? '仅管理员可修改' : expired || !(current || pending) ? '该版本不可修改' : ''),
    option('void', '撤销', '需验证本人 PIN 码',
      currentOnly || (revoker ? '' : '仅项目代码管理员或注册部经理可撤销'))
  ]
}
