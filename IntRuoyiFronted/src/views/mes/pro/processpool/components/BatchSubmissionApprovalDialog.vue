<template>
  <el-dialog
    v-model="visible"
    :title="isWithdrawal ? '批量撤回批准' : isRejection ? '批量驳回' : '批量批准'"
    width="min(960px, calc(100vw - 32px))"
    :close-on-click-modal="!submitting"
    :close-on-press-escape="!submitting"
    :show-close="!submitting"
    destroy-on-close
    data-team-leader-batch-approval-dialog
  >
    <el-alert v-if="isWithdrawal" type="warning" :closable="false" show-icon class="mb-12px">
      将逐条撤回以下 {{ pendingRows.length }} 条报工，扣回对应的生产进度，保留原批准记录。
      一线生产需分别修改并签名重提，再由你审批。遇到失败时停止，已完成的撤回不会自动取消。
    </el-alert>
    <p v-if="leaderType === 'PQC' && hasPqcRanges">
      检验范围：{{ allPqcRanges ? '全部' : pendingRows[0].batchRangeName }}（{{ pendingRows.length }} 条提交）
    </p>
    <el-table :data="pendingRows" border max-height="360" row-key="id">
      <el-table-column v-if="isWithdrawal" label="提交时间" width="170">
        <template #default="{ row }">{{ formatDateTimeValue(row.submittedAt) }}</template>
      </el-table-column>
      <el-table-column label="提交人" prop="actualEmployeeUserName" min-width="140" />
      <el-table-column label="提交的工序" min-width="220">
        <template #default="{ row }">{{ row.processName || row.processCode }}</template>
      </el-table-column>
      <el-table-column label="生产订单号" prop="workOrderCode" min-width="200" show-overflow-tooltip />
      <el-table-column v-if="leaderType === 'PQC' && allPqcRanges && hasPqcRanges" label="检验范围" min-width="120">
        <template #default="{ row }">{{ row.batchRangeName || '不分段' }}</template>
      </el-table-column>
      <el-table-column :label="leaderType === 'PQC' ? '检验数量' : '数量'" min-width="100">
        <template #default="{ row }">{{ formatQuantity(row) }}</template>
      </el-table-column>
      <el-table-column label="损耗数量" min-width="100">
        <template #default="{ row }">{{ formatLossQuantity(row) }}</template>
      </el-table-column>
      <el-table-column v-if="leaderType === 'PRODUCTION' && !isWithdrawal" label="确认清场" width="110" align="center">
        <template #default="{ row }">
          <el-checkbox
            v-model="row.clearanceConfirmed"
            :disabled="submitting"
            :aria-label="`${row.actualEmployeeUserName}的${row.processName || row.processCode}报工确认清场`"
            data-team-leader-batch-clearance-confirmed
          />
        </template>
      </el-table-column>
    </el-table>
    <el-form label-width="92px" class="mt-20px" @submit.prevent>
      <el-form-item v-if="isRejection || isWithdrawal" :label="isWithdrawal ? '撤回原因' : '驳回原因'" required>
        <el-input
          v-model="reviewRemark"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          :placeholder="isWithdrawal ? '请说明这些报工需要修改的内容' : `请填写这 ${pendingRows.length} 条检验记录的共同驳回原因`"
          :disabled="submitting"
          data-team-leader-batch-reject-reason
        />
      </el-form-item>
      <el-form-item label="电子签名" required>
        <SignatureCredentialInput :signature="signatureFields"
          v-if="visible"
          v-model="signaturePassword"
          :disabled="submitting || !allClearanceConfirmed"
          data-team-leader-batch-approval-signature
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="submitting" @click="visible = false">取消</el-button>
      <el-button
        :type="isRejection || isWithdrawal ? 'danger' : 'success'"
        :loading="submitting"
        :disabled="!pendingRows.length || !signaturePassword.trim() || !allClearanceConfirmed || missingReason"
        data-team-leader-batch-approval-submit
        @click="submit"
      >{{ isWithdrawal ? '签名并撤回批准' : isRejection ? '签名并驳回' : '签名并批准' }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onDeactivated, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import SignatureCredentialInput from '@/components/SignatureCredentialInput/SignatureCredentialInput.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import type { ProcessPoolTimelineEventVO } from '@/api/mes/pro/processpool'
import {
  approveTeamLeaderProductionReport,
  reviewTeamLeaderSubmission,
  type SubmissionReviewStatus,
  type TeamLeaderProductionReportApproveReqVO,
  type TeamLeaderType
} from '@/api/mes/pro/processpool/teamLeader'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { createFormalActionGuard } from '@/store/modules/approvalCenterInvalidationState'
import { createSecureUuid } from '@/utils/uuid'
import { formatDateTimeValue } from '@/utils/formatTime'
const signatureFields = createSignature()

const props = defineProps<{
  modelValue: boolean
  reviewStatus: SubmissionReviewStatus | 'WITHDRAWAL'
  rows: ProcessPoolTimelineEventVO[]
  leaderType: TeamLeaderType
  allPqcRanges: boolean
  formatQuantity: (row: ProcessPoolTimelineEventVO) => string | number | undefined
  formatLossQuantity: (row: ProcessPoolTimelineEventVO) => string
}>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  approved: []
  withdrawn: []
  rejected: []
}>()
const visible = computed({ get: () => props.modelValue, set: value => emit('update:modelValue', value) })
const route = useRoute()
const invalidation = useApprovalCenterInvalidationStore()
const pendingRows = ref<(ProcessPoolTimelineEventVO & { clearanceConfirmed: boolean })[]>([])
const hasPqcRanges = computed(() => pendingRows.value.some(row => row.batchRangeName))
const isWithdrawal = computed(() => props.reviewStatus === 'WITHDRAWAL')
const allClearanceConfirmed = computed(() =>
  props.leaderType !== 'PRODUCTION' || isWithdrawal.value || pendingRows.value.every(row => row.clearanceConfirmed)
)
const isRejection = computed(() => props.reviewStatus === 'REJECTED')
const reviewRemark = ref('')
const missingReason = computed(() => (isRejection.value || isWithdrawal.value) && !reviewRemark.value.trim())
const signaturePassword = ref('')
const submitting = ref(false)
const guard = createFormalActionGuard(() => JSON.stringify([
  route.fullPath, invalidation.syncSession().key, props.leaderType, props.reviewStatus
]))
const reset = () => {
  guard.invalidate()
  reviewRemark.value = ''
  signaturePassword.value = ''
}
watch(visible, value => {
  reset()
  if (value) pendingRows.value = (JSON.parse(JSON.stringify(props.rows)) as ProcessPoolTimelineEventVO[])
    .map(row => ({ ...row, clearanceConfirmed: true }))
}, { flush: 'sync' })
watch(() => [route.fullPath, invalidation.syncSession().key, props.leaderType], () => {
  reset()
  visible.value = false
}, { flush: 'sync' })
onBeforeUnmount(reset)
onDeactivated(() => { reset(); visible.value = false })

const submit = async () => {
  if (submitting.value || !pendingRows.value.length || !signaturePassword.value.trim() || missingReason.value) return
  if (isWithdrawal.value && props.leaderType !== 'PRODUCTION') {
    ElMessage.error('仅支持批量撤回生产报工批准')
    return
  }
  if (isRejection.value && props.leaderType !== 'PQC') {
    ElMessage.error('仅支持批量驳回 PQC 检验记录')
    return
  }
  if (!allClearanceConfirmed.value) {
    ElMessage.error('请确认每条生产报工均已清场后再签名批准')
    return
  }
  const isCurrent = guard.capture()
  const { leaderType, reviewStatus } = props
  const action = isWithdrawal.value ? '撤回' : isRejection.value ? '驳回' : '批准'
  const recordLabel = leaderType === 'PQC' ? '检验记录' : '报工'
  const remark = reviewStatus === 'APPROVED' ? undefined : reviewRemark.value.trim()
  const rows = [...pendingRows.value]
  const credential = signaturePassword.value.trim()
  const fields = signatureFields.capture()
  let completedCount = 0
  submitting.value = true
  try {
    if (leaderType === 'PQC' && !props.allPqcRanges && hasPqcRanges.value && rows.some(row =>
      row.activeOrderId !== rows[0].activeOrderId || row.batchRangeName !== rows[0].batchRangeName)) {
      throw new Error('所选提交不属于同一订单和检验范围，请重新勾选')
    }
    // Check the entire selection before sending the first signed review.
    const approvals = new Map<number, TeamLeaderProductionReportApproveReqVO>()
    for (const row of rows) {
      const contexts = row.expectedReviews
      if (!contexts?.length || contexts.some(context => !context.payloadHash ||
          context.revisionId == null || context.reviewId == null || context.reviewRound == null)) {
        throw new Error(`${row.actualEmployeeUserName}的${recordLabel}缺少复核上下文，请刷新后重新勾选`)
      }
      if (leaderType === 'PRODUCTION') {
        const context = contexts[0]
        if (contexts.length !== 1 || context.eventId !== row.id || !context.reviewStatus || context.allocationVersion == null) {
          throw new Error('生产报工复核上下文无效，请刷新后重新勾选')
        }
        if (reviewStatus === 'WITHDRAWAL') {
          if (row.submissionReviewStatus !== 'APPROVED' || context.reviewStatus !== 'APPROVED' || !(context.reviewId > 0)) {
            throw new Error('原批准记录已变化，请刷新后重新勾选')
          }
          continue
        }
        approvals.set(row.id, {
          eventId: row.id, leaderType, expectedReview: context,
          expectedVersion: context.allocationVersion, idempotencyKey: createSecureUuid(),
          ...fields, signaturePassword: credential
        })
      }
    }
    // Stop immediately if a row changes or one signed command fails.
    for (const row of rows) {
      if (!isCurrent()) return
      const success = invalidation.captureHandoffSourceSuccess('PROCESS_POOL_EVENT', row.id)
      if (reviewStatus === 'WITHDRAWAL') {
        // 与单条撤回一致，每条报工只使用自身的原批准版本和签名凭据。
        const reviewId = await reviewTeamLeaderSubmission({
          eventId: row.id, leaderType, reviewStatus: 'REJECTED', reviewRemark: remark,
          expectedReview: row.expectedReviews![0], ...fields, signaturePassword: credential
        }, { ignoreErrorMessage: true })
        if (!(reviewId > 0)) throw new Error('未确认撤回结果，请刷新报工历史核对')
      } else if (leaderType === 'PRODUCTION') {
        await approveTeamLeaderProductionReport(approvals.get(row.id)!)
      } else {
        await reviewTeamLeaderSubmission({
          eventId: row.id, leaderType, reviewStatus, reviewRemark: remark,
          expectedReviews: row.expectedReviews, ...fields, signaturePassword: credential
        }, { ignoreErrorMessage: true })
      }
      invalidation.publishEdhrSuccess(success)
      completedCount++
      if (!isCurrent()) return
      pendingRows.value = pendingRows.value.filter(item => item.id !== row.id)
    }
    ElMessage.success(`已${action} ${completedCount} 条${recordLabel}`)
  } catch (error) {
    if (isCurrent()) {
      // The freeze error includes internal review IDs; show only its business meaning.
      const isNonconformanceReview = error !== null && typeof error === 'object' &&
        'code' in error && String(error.code) === '1040750474'
      const message = isNonconformanceReview
        ? '该活跃订单正在不合格评审中'
        : error instanceof Error ? error.message : String(error)
      ElMessage.error(isNonconformanceReview && completedCount === 0
        ? message
        : `已${action} ${completedCount} 条，其余未${action}：${message}`)
    }
  } finally {
    signaturePassword.value = ''
    submitting.value = false
    if (completedCount && isCurrent()) {
      if (reviewStatus === 'WITHDRAWAL') emit('withdrawn')
      else if (reviewStatus === 'REJECTED') emit('rejected')
      else emit('approved')
      if (completedCount === rows.length) visible.value = false
    }
  }
}
</script>
