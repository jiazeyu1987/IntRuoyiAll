<template>
  <template v-if="releaseTransactionId && pending">
    <el-button
      v-hasPermi="['mes:pro-edhr-release:reject']"
      :disabled="submitting || uncertain"
      link
      type="danger"
      @click="open('reject')"
      >不予上市放行</el-button
    >
    <el-button
      v-hasPermi="['mes:pro-edhr-release:withdraw']"
      :disabled="submitting || uncertain"
      link
      type="warning"
      @click="open('withdraw')"
      >撤回申请</el-button
    >
  </template>
  <el-button v-if="uncertain" link type="warning" :loading="loading" @click="verifyLatest">核对最新状态</el-button>
  <el-alert v-if="uncertain && error" :title="error" type="warning" :closable="false" />
  <ElectronicSignatureDialog
    v-model="visible"
    :title="action === 'reject' ? '不予上市放行并转交QA' : '撤回上市放行申请'"
    width="580px"
    :before-close="beforeClose"
    :close-on-click-modal="false"
    :close-on-press-escape="false"
    v-model:credential="password"
    :signature="signatureFields"
    :confirm-action="submit"
    :loading="submitting"
    :blocked="uncertain || loading || !receipt || !reason.trim() || (action === 'reject' && (!qaReviewerUserId || !password))"
    :signing="action === 'reject'"
  >
    <div v-loading="loading">
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-alert
        :title="
          action === 'reject'
            ? '原上市审批将结束，批次冻结并转交指定QA进行正式质量处置。'
            : '仅原申请人可撤回尚未决定的申请。撤回后请在个人工作台补正并重新提交正式审查。'
        "
        type="warning"
        :closable="false"
      />
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="原因" required
          ><el-input v-model="reason" type="textarea" :rows="3" maxlength="500"
        /></el-form-item>
        <template v-if="action === 'reject'">
          <el-form-item label="QA评审责任人" required
            ><QaReviewerSelect v-model="qaReviewerUserId" placeholder="请选择具备QA处置权限的责任人"
          /></el-form-item>
        </template>
      </el-form>
    </div>
    <template #footer="{ confirm }">
      <el-button :disabled="submitting" @click="visible = false">取消</el-button>
      <el-button
        type="danger"
        :loading="submitting"
        :disabled="
          uncertain ||
          loading ||
          !receipt ||
          !reason.trim() ||
          (action === 'reject' && (!qaReviewerUserId || !password))
        "
        @click="confirm"
        >{{ action === 'reject' ? '签名确认不予放行' : '确认撤回' }}</el-button
      >
    </template>
  </ElectronicSignatureDialog>
</template>
<script setup lang="ts">
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import { ref, watch, computed, onBeforeUnmount } from 'vue'
import { generateUUID } from '@/utils'
import QaReviewerSelect from '@/views/mes/pro/edhr-nonconformance/QaReviewerSelect.vue'
import {
  getEdhrRelease,
  rejectEdhrRelease,
  withdrawEdhrRelease,
  type EdhrReleaseRowVO
} from '@/api/mes/pro/edhr/release'

const signatureFields = createSignature()
const props = defineProps<{ releaseTransactionId?: string | number; pending: boolean; batchExecutionId?: string | number; workTaskId?: string | number; expectedVersion?: number; active?: boolean; scopeUncertain?: boolean }>()
const emit = defineEmits<{ changed: [status?: string]; busy: [value: boolean]; uncertain: [scopeKey: string]; verified: [scopeKey: string] }>()
const localUncertain = ref(false)
const uncertain = computed({ get: () => props.scopeUncertain === undefined ? localUncertain.value : props.scopeUncertain, set: (value: boolean) => { localUncertain.value = value } })
const uncertainScopes = new Set<string>()
const scope = () => JSON.stringify([String(props.releaseTransactionId), String(props.workTaskId), props.expectedVersion])
const definitiveFailure = (failure: unknown) => {
  const code = (failure as { code?: unknown })?.code
  return typeof code === 'number' && ([400, 401, 403, 404, 422].includes(code) || code >= 1_000_000_000)
}
const beforeClose = (done: () => void) => { if (!submitting.value) done() }
const visible = ref(false),
  loading = ref(false),
  submitting = ref(false),
  error = ref('')
const reason = ref(''),
  password = ref(''),
  qaReviewerUserId = ref<string | number>()
const action = ref<'reject' | 'withdraw'>('reject'),
  receipt = ref<EdhrReleaseRowVO>()
let generation = 0,
  key = ''
watch(
  () => [props.releaseTransactionId, props.workTaskId, props.expectedVersion, props.active],
  () => {
    uncertain.value = uncertainScopes.has(scope())
    generation++
    visible.value = false
    receipt.value = undefined
    password.value = ''
  }
)
onBeforeUnmount(() => { generation++; password.value = ''; emit('busy', false) })
watch(visible, (value) => {
  emit('busy', value)
  if (!value) {
    generation++
    password.value = ''
    receipt.value = undefined
  }
})
const open = async (next: 'reject' | 'withdraw') => {
  if (submitting.value || uncertain.value || props.active === false) return
  action.value = next
  visible.value = true
  loading.value = true
  error.value = ''
  reason.value = ''
  password.value = ''
  qaReviewerUserId.value = undefined
  receipt.value = undefined
  key = generateUUID()
  const token = ++generation
  try {
    const value = await getEdhrRelease(String(props.releaseTransactionId))
    if (token !== generation) return
    if (String(value.releaseTransactionId) !== String(props.releaseTransactionId) ||
      (props.batchExecutionId !== undefined && String(value.batchExecutionId) !== String(props.batchExecutionId)))
      throw new Error('上市放行事务或批次身份不一致，请刷新待办')
    if (value.releaseStatus !== 'PENDING_APPROVAL' || !value.releaseApprovalWorkTaskId)
      throw new Error('当前申请不是正式待决定状态，请刷新列表')
    if (props.workTaskId !== undefined && String(value.releaseApprovalWorkTaskId) !== String(props.workTaskId))
      throw new Error('上市放行任务已变更，请刷新待办')
    if (value.version === undefined || (props.expectedVersion !== undefined && value.version !== props.expectedVersion))
      throw new Error('上市放行版本已变更或缺失，请刷新待办')
    receipt.value = value
  } catch (failure) {
    if (token === generation)
      error.value = failure instanceof Error ? failure.message : String(failure)
  } finally {
    if (token === generation) loading.value = false
  }
}
const statusLabel = (status: string) => ({ REJECTED: '不予上市', WITHDRAWN: '已撤回', RELEASED: '已上市放行', PENDING_APPROVAL: '待审批' }[status] || status)
const verifyLatest = async () => {
  if (loading.value || submitting.value || props.active === false) return
  const currentScope = scope(), token = generation
  loading.value = true
  try {
    const value = await getEdhrRelease(String(props.releaseTransactionId))
    if (token !== generation || currentScope !== scope()) return
    if (String(value.releaseTransactionId) !== String(props.releaseTransactionId) ||
      (props.workTaskId !== undefined && String(value.releaseApprovalWorkTaskId) !== String(props.workTaskId)) ||
      (props.batchExecutionId !== undefined && String(value.batchExecutionId) !== String(props.batchExecutionId)))
      throw new Error('正式事务、任务或批次身份不一致，无法确认决定结果')
    if (['REJECTED', 'WITHDRAWN', 'RELEASED'].includes(value.releaseStatus)) {
      error.value = `已核对正式状态：${statusLabel(value.releaseStatus)}`
      uncertainScopes.delete(currentScope)
      uncertain.value = false
      emit('verified', currentScope)
      emit('changed', statusLabel(value.releaseStatus))
    } else {
      error.value = `最新正式状态：${statusLabel(value.releaseStatus)}，决定结果仍未确认，请稍后再次核对。`
    }
  } catch (failure) {
    if (token === generation) error.value = failure instanceof Error ? failure.message : String(failure)
  } finally {
    if (token === generation) loading.value = false
  }
}
const submit = async () => {
  if (uncertain.value || props.active === false || submitting.value || !receipt.value || !props.releaseTransactionId) return
  submitting.value = true
  error.value = ''
  const token = generation
  const submittedScope = scope()
  const data = {
    releaseTransactionId: String(props.releaseTransactionId),
    workTaskId: String(receipt.value.releaseApprovalWorkTaskId),
    expectedVersion: receipt.value.version,
    idempotencyKey: key
  }
  try {
    if (action.value === 'reject')
      await rejectEdhrRelease(
        {
          ...data,
          rejectReason: reason.value.trim(),
          qaReviewerUserId: qaReviewerUserId.value,
          ...signatureFields.capture(), password: password.value
        },
        { ignoreErrorMessage: true }
      )
    else
      await withdrawEdhrRelease(
        { ...data, withdrawReason: reason.value.trim() },
        { ignoreErrorMessage: true }
      )
    if (token === generation) {
      visible.value = false
      emit('changed')
    }
  } catch (failure) {
    if (!definitiveFailure(failure)) {
      uncertainScopes.add(submittedScope)
      if (submittedScope === scope()) uncertain.value = true
      emit('uncertain', submittedScope)
    }
    if (token === generation)
      error.value = definitiveFailure(failure)
        ? (failure instanceof Error ? failure.message : String(failure))
        : '决定结果尚未核验，请刷新正式待办核对，勿重复签署。'
  } finally {
    password.value = ''
    submitting.value = false
  }
}
</script>
