<template>
  <ElectronicSignatureDialog
    v-model="visible"
    :title="isWithdrawal ? '批量撤回批准' : isRejection ? '批量驳回' : '批量批准'"
    width="min(960px, calc(100vw - 32px))"
    :close-on-click-modal="!submitting"
    :close-on-press-escape="!submitting"
    :show-close="!submitting"
    data-team-leader-batch-approval-dialog
    v-model:credential="signaturePassword"
    :signature="signatureFields"
    :confirm-action="submit"
    :loading="submitting"
    :blocked="blocked"
    :input-attrs="{ 'data-team-leader-batch-approval-signature': true }"
    :input-disabled="submitting || problem?.blocked || !allClearanceConfirmed || !allPqcReviewed"
  >
    <el-alert
      v-if="problem"
      type="error"
      :closable="false"
      show-icon
      class="mb-12px"
      data-team-leader-batch-review-problem
      :title="problem.message"
    />
    <el-alert v-else-if="isWithdrawal" type="warning" :closable="false" show-icon class="mb-12px">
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
            :disabled="submitting || problem?.blocked"
            :aria-label="`${row.actualEmployeeUserName}的${row.processName || row.processCode}报工确认清场`"
            data-team-leader-batch-clearance-confirmed
          />
        </template>
      </el-table-column>
    </el-table>
    <section v-if="leaderType === 'PQC'" v-loading="pqcDetailsLoading" class="mt-20px" data-pqc-batch-full-review>
      <el-alert v-if="pqcDetailsError" :title="pqcDetailsError" type="error" :closable="false" />
      <div v-for="detail in pqcOrderDetails" :key="String(detail.activeOrderId) + ':' + String(detail.workOrderId)" class="mb-20px">
        <h3>{{ detail.workOrderCode }}</h3>
        <template v-if="detail.pqcOrderContext">
          <PqcReviewOrderContext :order="detail.pqcOrderContext" />
          <el-collapse class="mt-12px">
            <el-collapse-item name="production" :title="`生产全况 · ${detail.pqcOrderContext.processes.length} 道工序及生产参数`">
              <PqcReviewProductionOverview :detail="detail.pqcOrderContext" />
            </el-collapse-item>
          </el-collapse>
        </template>
      </div>
      <div v-for="detail in pqcDetails.filter(item => pendingRows.some(row => String(row.id) === String(item.id)))" :key="detail.id" class="mb-20px">
        <strong>{{ detail.workOrderCode }} · {{ detail.processName }} · 提交 {{ detail.id }}</strong>
        <PqcInspectionReviewTable :detail="detail" :disabled="submitting || problem?.blocked"
          @reviewed="pqcChecked[String(detail.id)] = $event" />
      </div>
    </section>
    <el-form label-width="92px" class="mt-20px" @submit.prevent>
      <el-form-item v-if="isRejection || isWithdrawal" :label="isWithdrawal ? '撤回原因' : '驳回原因'" required>
        <el-input
          v-model="reviewRemark"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          :placeholder="isWithdrawal ? '请说明这些报工需要修改的内容' : `请填写这 ${pendingRows.length} 条检验记录的共同驳回原因`"
          :disabled="submitting || problem?.blocked"
          data-team-leader-batch-reject-reason
        />
      </el-form-item>
    </el-form>
    <template #footer="{ confirm }">
      <el-button :disabled="submitting" @click="visible = false">取消</el-button>
      <el-button
        :type="isRejection || isWithdrawal ? 'danger' : 'success'"
        :loading="submitting"
        :disabled="blocked"
        data-team-leader-batch-approval-submit
        @click="confirm"
      >{{ isWithdrawal ? '签名并撤回批准' : isRejection ? '签名并驳回' : '签名并批准' }}</el-button>
    </template>
  </ElectronicSignatureDialog>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onDeactivated, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import type { ProcessPoolTimelineDetailVO, ProcessPoolTimelineEventVO } from '@/api/mes/pro/processpool'
import {
  approveTeamLeaderProductionReport,
  getTeamLeaderPqcProcessDetail,
  reviewTeamLeaderSubmission,
  type SubmissionReviewStatus,
  type TeamLeaderProductionReportApproveReqVO,
  type TeamLeaderType
} from '@/api/mes/pro/processpool/teamLeader'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { createFormalActionGuard } from '@/store/modules/approvalCenterInvalidationState'
import { createSecureUuid } from '@/utils/uuid'
import { formatDateTimeValue } from '@/utils/formatTime'
import PqcInspectionReviewTable from './PqcInspectionReviewTable.vue'
import PqcReviewOrderContext from './PqcReviewOrderContext.vue'
import PqcReviewProductionOverview from './PqcReviewProductionOverview.vue'
import { pqcReviewContextKey } from './pqcInspectionReview'
import { submissionReviewProblem, type ReviewProblem } from './submissionReviewProblem'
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
const productionApprovalKeys = new Map<number, string>()
const problem = ref<ReviewProblem>()
const pqcDetails = ref<ProcessPoolTimelineDetailVO[]>([])
const pqcOrderDetails = computed(() => {
  const orders = new Map<string, ProcessPoolTimelineDetailVO>()
  for (const detail of pqcDetails.value) {
    if (!pendingRows.value.some(row => String(row.id) === String(detail.id))) continue
    const key = JSON.stringify([String(detail.activeOrderId), String(detail.workOrderId)])
    if (!orders.has(key)) orders.set(key, detail)
  }
  return [...orders.values()]
})
const pqcDetailsLoading = ref(false)
const pqcDetailsError = ref('')
const pqcChecked = ref<Record<string, boolean>>({})
const allPqcReviewed = computed(() => props.leaderType !== 'PQC' ||
  (!pqcDetailsLoading.value && !pqcDetailsError.value && pendingRows.value.every(row => pqcChecked.value[String(row.id)])))
const loadPqcDetails = async () => {
  const isCurrent = guard.capture()
  pqcDetailsLoading.value = true
  try {
    const details = await Promise.all(pendingRows.value.map(row => getTeamLeaderPqcProcessDetail(row.id, false)))
    if (!isCurrent()) return
    for (const detail of details) {
      const row = pendingRows.value.find(item => String(item.id) === String(detail.id))
      if (!row || row.activeOrderId == null || row.workOrderId == null ||
          String(row.activeOrderId) !== String(detail.activeOrderId) ||
          String(row.workOrderId) !== String(detail.workOrderId) || !detail.pqcOrderContext) {
        throw new Error('检验记录的订单或生产上下文不完整，请刷新后重新选择')
      }
      if (pqcReviewContextKey(row.expectedReviews) !== pqcReviewContextKey(detail.expectedReviews)) {
        throw new Error('检验记录或签名范围已变化，请关闭后刷新列表重新选择')
      }
    }
    pqcDetails.value = details
  } catch (error) {
    if (isCurrent()) pqcDetailsError.value = error instanceof Error ? error.message : String(error)
  } finally {
    if (isCurrent()) pqcDetailsLoading.value = false
  }
}
const blocked = computed(() => !!problem.value?.blocked || !pendingRows.value.length ||
  !signaturePassword.value.trim() || !allClearanceConfirmed.value || !allPqcReviewed.value || missingReason.value)
const guard = createFormalActionGuard(() => JSON.stringify([
  route.fullPath, invalidation.syncSession().key, props.leaderType, props.reviewStatus
]))
const reset = () => {
  guard.invalidate()
  reviewRemark.value = ''
  signaturePassword.value = ''
  productionApprovalKeys.clear()
  problem.value = undefined
  pqcDetails.value = []
  pqcDetailsLoading.value = false
  pqcDetailsError.value = ''
  pqcChecked.value = {}
}
watch(visible, value => {
  reset()
  if (value) pendingRows.value = (JSON.parse(JSON.stringify(props.rows)) as ProcessPoolTimelineEventVO[])
    .map(row => ({ ...row, clearanceConfirmed: true }))
  if (value && props.leaderType === 'PQC') void loadPqcDetails()
}, { flush: 'sync' })
watch(() => [route.fullPath, invalidation.syncSession().key, props.leaderType], () => {
  reset()
  visible.value = false
}, { flush: 'sync' })
onBeforeUnmount(reset)
onDeactivated(() => { reset(); visible.value = false })

const submit = async () => {
  if (submitting.value || problem.value?.blocked || !pendingRows.value.length || !signaturePassword.value.trim() || missingReason.value || !allPqcReviewed.value) return
  problem.value = undefined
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
  const credential = signaturePassword.value
  const fields = signatureFields.capture()
  let completedCount = 0
  let awaitingReceipt = false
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
        throw new Error(`${row.actualEmployeeUserName}的${recordLabel}缺少复核信息，请刷新后重新勾选`)
      }
      if (leaderType === 'PRODUCTION') {
        const context = contexts[0]
        if (contexts.length !== 1 || context.eventId !== row.id || !context.reviewStatus || context.allocationVersion == null) {
          throw new Error('生产报工复核信息不完整，请刷新后重新勾选')
        }
        if (reviewStatus === 'WITHDRAWAL') {
          if (row.submissionReviewStatus !== 'APPROVED' || context.reviewStatus !== 'APPROVED' || !(context.reviewId > 0)) {
            throw new Error('原批准记录已变化，请刷新后重新勾选')
          }
          continue
        }
        if (!productionApprovalKeys.has(row.id)) productionApprovalKeys.set(row.id, createSecureUuid())
        approvals.set(row.id, {
          eventId: row.id, leaderType, expectedReview: context,
          expectedVersion: context.allocationVersion, idempotencyKey: productionApprovalKeys.get(row.id)!,
          ...fields, signaturePassword: credential
        })
      }
    }
    // Stop immediately if a row changes or one signed command fails.
    for (const row of rows) {
      if (!isCurrent()) return
      const success = invalidation.captureHandoffSourceSuccess('PROCESS_POOL_EVENT', row.id)
      awaitingReceipt = true
      if (reviewStatus === 'WITHDRAWAL') {
        // 与单条撤回一致，每条报工只使用自身的原批准版本和签名凭据。
        await reviewTeamLeaderSubmission({
          eventId: row.id, leaderType, reviewStatus: 'REJECTED', reviewRemark: remark,
          expectedReview: row.expectedReviews![0], ...fields, signaturePassword: credential
        }, { ignoreErrorMessage: true })
      } else if (leaderType === 'PRODUCTION') {
        await approveTeamLeaderProductionReport(approvals.get(row.id)!)
      } else {
        await reviewTeamLeaderSubmission({
          eventId: row.id, leaderType, reviewStatus, reviewRemark: remark,
          expectedReviews: row.expectedReviews, ...fields, signaturePassword: credential
        }, { ignoreErrorMessage: true })
      }
      awaitingReceipt = false
      completedCount++
      if (isCurrent()) pendingRows.value = pendingRows.value.filter(item => item.id !== row.id)
      invalidation.publishEdhrSuccess(success)
      if (!isCurrent()) return
    }
    ElMessage.success(`已${action} ${completedCount} 条${recordLabel}`)
  } catch (error) {
    if (!isCurrent()) return
    if (awaitingReceipt) {
      problem.value = submissionReviewProblem(error, {
        action,
        production: leaderType === 'PRODUCTION',
        canReplayApproval: leaderType === 'PRODUCTION' && reviewStatus === 'APPROVED',
        batch: { completed: completedCount, total: rows.length }
      })
    } else if (completedCount) {
      ElMessage.error(`已确认${action} ${completedCount} 条，列表更新失败。请刷新核对，勿重复提交。`)
    } else {
      ElMessage.error(error instanceof Error ? error.message : '未能核对所选记录，尚未提交，请刷新后重新勾选。')
    }
  } finally {
    signaturePassword.value = ''
    submitting.value = false
    if (completedCount && isCurrent()) {
      if (reviewStatus === 'WITHDRAWAL') emit('withdrawn')
      else if (reviewStatus === 'REJECTED') emit('rejected')
      else emit('approved')
      if (completedCount === rows.length) visible.value = false
      else if (leaderType === 'PQC') {
        pqcDetails.value = []
        pqcChecked.value = {}
        pqcDetailsError.value = ''
        await loadPqcDetails()
      }
    }
  }
}
</script>
