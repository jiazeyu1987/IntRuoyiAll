import type { DccSignatureEvidenceRespVO } from '@/api/dcc/controlledFile/signatures'

export const createDeletedSignatureEvidenceLoader = (
  fetchEvidence: (signatureId: number | string) => Promise<DccSignatureEvidenceRespVO>,
  state: { loading: boolean; error: string; selected?: DccSignatureEvidenceRespVO }
) => {
  let generation = 0
  const clear = () => {
    generation++
    state.loading = false
    state.error = ''
    state.selected = undefined
  }
  const open = async (signatureId: number | string) => {
    clear()
    const requestGeneration = generation
    state.loading = true
    try {
      const result = await fetchEvidence(signatureId)
      if (requestGeneration !== generation) return
      if (String(result.signatureId) !== String(signatureId) || String(result.id) !== String(signatureId)) {
        throw new Error('签名证据身份不一致，请刷新列表后重试')
      }
      if (result.controlledFileDeleted !== true) {
        throw new Error('原件状态已变化，请刷新列表后重新查看证据')
      }
      if (!result.sealedSignatureVerification) throw new Error('保留签名核验数据缺失')
      if (String(result.sealedSignatureVerification.signatureId) !== String(signatureId)) {
        throw new Error('签名证据身份不一致，请刷新列表后重试')
      }
      state.selected = result
    } catch (error) {
      if (requestGeneration !== generation) return
      state.error = error instanceof Error ? error.message : '保留签名证据读取失败'
    } finally {
      if (requestGeneration === generation) state.loading = false
    }
  }
  return { open, clear }
}
