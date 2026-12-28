export type ReviewProblem = { message: string; blocked: boolean }

// 只展示已知业务原因。服务端原文可能含签名内容、内部事件编号和请求参数。
const refusals = new Map<string, string>([
  ['1002003034', '电子签名已锁定，请联系管理员解锁。'],
  ['1002003035', '请先修改首次登录或重置后的密码。'],
  ['1002003036', '签名凭据已过期，请先更新凭据。'],
  ['1002003037', '电子签名账号已禁用，请联系管理员。'],
  ['1040750206', '当前账号未开通电子签名，请联系管理员。'],
  ['1040750474', '订单正在不合格评审中，请等评审结束后刷新核对。'],
  ['1040760329', '已有复核结果，请刷新核对原记录，勿重复提交。'],
  ['1040760330', '复核签名信息不完整，请联系管理员核对原复核记录和签名，勿重复提交。'],
  ['1040760331', '检验记录缺失、不完整或状态有误，请联系检验人员核对。'],
  ['1040760338', '只有 PQC 组长可以复核这条检验记录，请联系所属组长。'],
  ['1040760357', '报工数量或分配已变化，请刷新核对原记录。'],
  ['1040760358', '订单已经放行，无法调整，请核对放行记录。'],
  ['1040760416', '复核内容不完整或已变化，请刷新核对原记录。'],
  ['1040760344', '该记录不在你的负责范围内，请联系所属组长。'],
  ['1047000001', '签名信息未通过核验。请勿重复提交，请联系管理员核对原签名。'],
  ['1047000003', '当前记录不可签名，请刷新核对记录状态。'],
  ['1047000004', '本次签名与原记录不一致，请核对原签名和实际完成时间。'],
  ['403', '当前账号没有操作权限，请联系管理员。']
])

type ReviewAttempt = {
  action: '撤回' | '批准' | '驳回' | '结束整改'
  production: boolean
  canReplayApproval?: boolean
  batch?: { completed: number; total: number }
  record?: { workOrderCode?: string; processName?: string }
}

function errorCode(error: unknown): string {
  const detail = error as { code?: unknown; response?: { status?: number } } | null
  return String(detail?.response?.status ?? detail?.code ?? '')
}

function failureReason(code: string, text: string): string {
  if (['ERR_NETWORK', 'ECONNRESET', 'ECONNREFUSED'].includes(code)) return '网络连接中断。'
  if (['ECONNABORTED', 'ETIMEDOUT', '408', '504'].includes(code)) return '等待处理结果超时。'
  if (code === '401') return '登录状态已变化。'
  if (/^5\d\d$/.test(code) || text === '系统异常') return '系统处理时发生异常。'
  return '未收到有效的处理结果。'
}

// TimelineReviewEvidenceReader 的原因中包含提交、复核、签名的内部编号，只取业务订单号定位。
export function submissionListProblem(error: unknown, listName: string): string {
  const text = error instanceof Error ? error.message : ''
  const prefix = `${listName}读取失败。`
  const code = errorCode(error)
  if (code === '1047000001' || text.startsWith('读取驳回复核签名失败') || text.includes('签名事实未通过完整核验')) {
    const order = /^读取驳回复核签名失败（订单号=([\w./-]+)，提交记录=/.exec(text)?.[1]
    const location = order && order !== 'null' ? `订单 ${order} 的` : ''
    const signature = text.startsWith('读取驳回复核签名失败') ? '驳回复核签名' : '签名'
    return `${prefix}${location}${signature}未通过核验。请勿重复提交，请联系管理员核对原签名。`
  }
  if (text === '报工物料缺少真实名称，不能展示明细，请核对物料主数据') return prefix + text
  return `${prefix}${refusals.get(code) ?? failureReason(code, text)}请刷新核对原记录，勿重复提交。`
}

export function submissionReviewProblem(error: unknown, { action, production, canReplayApproval, batch, record }: ReviewAttempt): ReviewProblem {
  const code = errorCode(error)
  const text = error instanceof Error ? error.message : ''
  const label = production ? '报工' : '检验记录'
  const progress = batch ? `已确认${action} ${batch.completed} 条。` : ''
  const location = [record?.workOrderCode, record?.processName].filter(Boolean).join(' / ')
  const current = batch
    ? `本次第 ${batch.completed + 1} 条${label}（下表首行）`
    : `本条${label}${location ? `（${location}）` : ''}`
  const remaining = batch ? `后续 ${batch.total - batch.completed - 1} 条未发送。` : ''

  const credentialsRejected = ['1002003033', '1040750207'].includes(code)
  const refusal = credentialsRejected
    ? '签名验证失败，请核对本人签名方式和凭据后重新输入。'
    : refusals.get(code)
  if (refusal) {
    return {
      message: `${progress}${current}未能${action}。${remaining}${refusal}`,
      blocked: !credentialsRejected
    }
  }

  // 超时、系统异常及无效回执都不能证明该笔未生效。
  const reason = failureReason(code, text)
  const approval = production && action === '批准' && canReplayApproval
  const history = production ? '“报工历史”' : action === '批准' ? '“历史表单”' : '“PQC管理”的待办和原检验记录'
  const next = approval
    ? `请勿另起申请。保留原实际完成时间，在本窗口签名可核对原请求${batch && batch.completed + 1 < batch.total ? '，确认后继续批准剩余报工' : ''}。也可关闭窗口，刷新“报工历史”核对。`
    : `请勿重复提交。请关闭窗口，刷新后核对${history}。仍无法确认时请联系管理员。`
  return { message: `${progress}${current}的${action}结果未确认。${remaining}${reason}${next}`, blocked: !approval }
}
