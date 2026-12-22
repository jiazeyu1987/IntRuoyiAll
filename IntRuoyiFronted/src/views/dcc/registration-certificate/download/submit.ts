import {
  findRegistrationDownloadSubmission, submitRegistrationCertificateAccessRequest
} from '@/api/dcc/registrationCertificate'
import type { Id } from '@/api/dcc/registrationCertificate/archive'
import { generateUUID } from '@/utils'
import { formatRegistrationCertificateWorkflowStatus } from '../shared/state'
import type { DownloadReceipt, DownloadSubmission } from './types'

export function createDownloadSubmitter(certificateId: Id, projectCodeId?: Id) {
  let attempt: { key: string; input: string; requestId?: Id } | undefined
  let busy = false

  const verify = async (sent: NonNullable<typeof attempt>): Promise<DownloadReceipt | undefined> => {
    const result = await findRegistrationDownloadSubmission(sent.key).catch((cause) => {
      throw new Error('暂时无法核实申请结果，请先在“我发起的”中核对，避免重复提交。', { cause })
    })
    if (!result.requestId && !sent.requestId) return
    if (!result.requestId || !result.status || (sent.requestId && String(sent.requestId) !== String(result.requestId))) {
      throw new Error('申请已提交，暂未核实审批状态，请在“我发起的”中查看。')
    }
    return { requestId: result.requestId, status: formatRegistrationCertificateWorkflowStatus(result.status) }
  }

  return async (selection: DownloadSubmission, revisions: Map<string, string>): Promise<DownloadReceipt> => {
    if (busy) throw new Error('正在提交，请勿重复操作')
    const purpose = selection.purpose.trim()
    const businessFileIds = [...new Map(selection.businessFileIds.map(id => [String(id), id])).values()]
    if (!businessFileIds.length || !purpose || purpose.length > 512) throw new Error('请选择文件并填写 1 至 512 字的用途')
    const fileRevisions: Record<string, string> = {}
    for (const id of businessFileIds) {
      const revision = revisions.get(String(id))
      if (!revision) throw new Error('部分文件已不可申请，请刷新后重新确认')
      fileRevisions[String(id)] = revision
    }
    const data = { certificateId, projectCodeId: projectCodeId || undefined, requestType: 'DOWNLOAD_FILE' as const,
      businessFileIds, fileRevisions, purpose }
    const input = JSON.stringify(data)
    busy = true
    try {
      if (attempt) {
        const found = await verify(attempt)
        if (found) {
          if (attempt.input !== input) throw new Error('上一次申请已提交，请在“我发起的”中核对后重新打开申请。')
          return found
        }
      }
      if (attempt?.input !== input) attempt = { key: generateUUID(), input }
      const sent = attempt
      try {
        sent.requestId = await submitRegistrationCertificateAccessRequest(data, sent.key)
      } catch (error) {
        // A lost response does not mean the transaction rolled back.
        const found = await verify(sent)
        if (found) return found
        if (['ECONNABORTED', 'ETIMEDOUT'].includes((error as { code?: string })?.code ?? '')) {
          throw new Error('提交超时，暂未查到申请单，请在“我发起的”中核实后再重试。', { cause: error })
        }
        throw error
      }
      const receipt = await verify(sent)
      if (!receipt) throw new Error('未能核实申请结果，请先查看“我发起的”。')
      return receipt
    } finally {
      busy = false
    }
  }
}
