import { computed, reactive, ref, watch } from 'vue'
import { useUserStore } from '@/store/modules/user'
import { getDccElectronicSignaturePage, getDccElectronicSignatureEvidence, type DccElectronicSignatureVO } from '@/api/dcc/controlledFile/signatures'

const PAGE_SIZE = 20

const validId = (id: unknown) =>
  typeof id === 'number' ? Number.isSafeInteger(id) && id > 0 : typeof id === 'string' && /^[1-9]\d*$/.test(id)

export const sampleError = (record: DccElectronicSignatureVO) => {
  if (!validId(record.id) || !validId(record.controlledFileId)) return '签名或受控文件编号无效'
  if (!record.fileNumber?.trim() || !record.versionNo?.trim()) return '缺少签署时文件编号或版本'
  if (record.signedAt == null || record.signedAt === '') return '缺少服务器签名时间'
  if (record.evidenceStatus !== 'VALID') return '签名证据未通过核验'
  if (!record.evidenceHash?.trim()) return '缺少签名证据校验码'
  return ''
}

export const useDccSignatureSamples = (
  resolveError: (error: unknown, defaultMessage: string) => string
) => {
  const userStore = useUserStore()
  const hasDccSignatureManagePermission = computed(() =>
    userStore.getPermissions.has('*:*:*') ||
    userStore.getPermissions.has('dcc:controlled-file:signature:manage')
  )
  const loading = ref(false)
  const error = ref('')
  const fileNumber = ref('')
  const pageNo = ref(1)
  const total = ref(0)
  const candidates = ref<DccElectronicSignatureVO[]>([])
  const selectedId = ref<number>()
  const checking = ref(false)
  const verified = ref<DccElectronicSignatureVO>()
  const selected = computed(() => {
    if (loading.value || checking.value || !hasDccSignatureManagePermission.value) return
    return verified.value
  })

  let requestId = 0
  const reset = () => {
    requestId++
    selectedId.value = undefined
    verified.value = undefined
    checking.value = false
    candidates.value = []
    total.value = 0
    pageNo.value = 1
    error.value = ''
    loading.value = false
  }
  watch([fileNumber, hasDccSignatureManagePermission], reset, { flush: 'sync' })

  const loadDccSignatureCandidates = async (page = 1) => {
    reset()
    if (!hasDccSignatureManagePermission.value) {
      error.value = '当前账号没有DCC电子签名管理权限，不能加载文件签名样本。'
      return
    }
    const current = requestId
    loading.value = true
    try {
      const result = await getDccElectronicSignaturePage({
        pageNo: page, pageSize: PAGE_SIZE, fileNumber: fileNumber.value.trim() || undefined
      })
      if (current !== requestId) return
      if (!Array.isArray(result?.list) || !Number.isSafeInteger(result.total) || result.total < 0) {
        throw new Error('签名样本列表或总数无效')
      }
      pageNo.value = page
      total.value = result.total
      candidates.value = result.list
      if (!result.list.length) error.value = '没有符合条件的文件签名样本'
    } catch (cause) {
      if (current === requestId) error.value = resolveError(cause, '文件签名样本加载失败')
    } finally {
      if (current === requestId) loading.value = false
    }
  }

  // A list row carries the creation status. Verify the selected evidence again before enabling any use.
  const select = async (id?: number) => {
    if (loading.value || !hasDccSignatureManagePermission.value) return
    const current = ++requestId
    verified.value = undefined
    checking.value = false
    error.value = ''
    selectedId.value = id
    if (id == null) return
    const row = candidates.value.find(candidate => candidate.id === id)
    if (!row || sampleError(row)) {
      error.value = row ? sampleError(row) : '所选签名不在当前列表'
      return
    }
    checking.value = true
    try {
      const proof = await getDccElectronicSignatureEvidence(id)
      if (current !== requestId) return
      if (proof.verificationStatus !== 'VALID' || sampleError(proof)) {
        error.value = '所选签名未通过证据核验，请检查签名记录'
        return
      }
      if (proof.signatureId !== id || proof.id !== id || proof.controlledFileId !== row.controlledFileId
        || proof.fileNumber !== row.fileNumber || proof.versionNo !== row.versionNo
        || proof.evidenceHash !== row.evidenceHash || proof.signerUserId !== row.signerUserId
        || proof.signedAt !== row.signedAt || proof.businessOccurredAt !== row.businessOccurredAt) {
        error.value = '签名证据与列表不一致，请重新查询'
        return
      }
      verified.value = proof
    } catch (cause) {
      if (current === requestId) error.value = resolveError(cause, '签名证据核验失败')
    } finally {
      if (current === requestId) checking.value = false
    }
  }

  return reactive({
    loading, error, fileNumber, pageNo, pageSize: PAGE_SIZE, total, candidates, selectedId, selected,
    setFileNumber: (value: string) => { fileNumber.value = value },
    checking, select,
    loadDccSignatureCandidates
  })
}
