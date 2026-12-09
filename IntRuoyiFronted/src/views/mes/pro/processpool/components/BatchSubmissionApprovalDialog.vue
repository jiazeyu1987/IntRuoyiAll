<template>
  <el-dialog
    v-model="visible"
    title="批量批准"
    width="min(960px, calc(100vw - 32px))"
    :close-on-click-modal="!submitting"
    :close-on-press-escape="!submitting"
    :show-close="!submitting"
    destroy-on-close
    data-team-leader-batch-approval-dialog
  >
    <el-table :data="pendingRows" border max-height="360" row-key="id">
      <el-table-column label="提交人" prop="actualEmployeeUserName" min-width="140" />
      <el-table-column label="提交的工序" min-width="220">
        <template #default="{ row }">{{ row.processName || row.processCode }}</template>
      </el-table-column>
      <el-table-column label="生产订单号" prop="workOrderCode" min-width="200" show-overflow-tooltip />
      <el-table-column :label="leaderType === 'PQC' ? '检验数量' : '数量'" min-width="100">
        <template #default="{ row }">{{ formatQuantity(row) }}</template>
      </el-table-column>
      <el-table-column label="损耗数量" min-width="100">
        <template #default="{ row }">{{ formatLossQuantity(row) }}</template>
      </el-table-column>
      <el-table-column v-if="leaderType === 'PRODUCTION'" label="确认清场" width="110" align="center">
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
      <el-form-item label="电子签名" required>
        <SignatureCredentialInput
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
        type="success"
        :loading="submitting"
        :disabled="!pendingRows.length || !signaturePassword.trim() || !allClearanceConfirmed"
        data-team-leader-batch-approval-submit
        @click="submit"
      >签名并批准</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onDeactivated, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import SignatureCredentialInput from '@/components/SignatureCredentialInput/SignatureCredentialInput.vue'
import type { ProcessPoolTimelineEventVO } from '@/api/mes/pro/processpool'
import {
  confirmTeamLeaderReportAllocation,
  getCurrentTeamLeaderReportAllocation,
  reviewTeamLeaderSubmission,
  type TeamLeaderReportAllocationConfirmReqVO,
  type TeamLeaderType
} from '@/api/mes/pro/processpool/teamLeader'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { createFormalActionGuard } from '@/store/modules/approvalCenterInvalidationState'
import { createSecureUuid } from '@/utils/uuid'

const props = defineProps<{
  modelValue: boolean
  rows: ProcessPoolTimelineEventVO[]
  leaderType: TeamLeaderType
  formatQuantity: (row: ProcessPoolTimelineEventVO) => string | number | undefined
  formatLossQuantity: (row: ProcessPoolTimelineEventVO) => string
}>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  approved: []
}>()
const visible = computed({ get: () => props.modelValue, set: value => emit('update:modelValue', value) })
const route = useRoute()
const invalidation = useApprovalCenterInvalidationStore()
const pendingRows = ref<(ProcessPoolTimelineEventVO & { clearanceConfirmed: boolean })[]>([])
const allClearanceConfirmed = computed(() =>
  props.leaderType !== 'PRODUCTION' || pendingRows.value.every(row => row.clearanceConfirmed)
)
const signaturePassword = ref('')
const submitting = ref(false)
const guard = createFormalActionGuard(() => JSON.stringify([
  route.fullPath, invalidation.syncSession().key, props.leaderType
]))
const reset = () => {
  guard.invalidate()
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
  if (submitting.value || !pendingRows.value.length || !signaturePassword.value.trim()) return
  if (!allClearanceConfirmed.value) {
    ElMessage.error('请确认每条生产报工均已清场后再签名批准')
    return
  }
  const isCurrent = guard.capture()
  const leaderType = props.leaderType
  const rows = [...pendingRows.value]
  const credential = signaturePassword.value.trim()
  let approvedCount = 0
  let allApproved = false
  submitting.value = true
  try {
    // Validate the complete selection before approving its first record. Keep the
    // displayed review context so concurrent changes are rejected by the server.
    const allocations = new Map<number, TeamLeaderReportAllocationConfirmReqVO>()
    for (const row of rows) {
      const contexts = row.expectedReviews
      if (!contexts?.length || contexts.some(context => !context.payloadHash ||
          context.revisionId == null || context.reviewId == null || context.reviewRound == null)) {
        throw new Error(`${row.actualEmployeeUserName}的报工缺少复核上下文，请刷新后重新勾选`)
      }
      if (leaderType === 'PRODUCTION') {
        const context = contexts[0]
        if (contexts.length !== 1 || context.eventId !== row.id || !context.reviewStatus || context.allocationVersion == null) {
          throw new Error('生产报工复核上下文无效，请刷新后重新勾选')
        }
        const snapshot = await getCurrentTeamLeaderReportAllocation(row.id, leaderType)
        if (!isCurrent()) return
        if (snapshot.eventId !== row.id || snapshot.version !== context.allocationVersion) {
          throw new Error('报工分配已变化，请刷新后重新勾选')
        }
        if (!snapshot.lines.some(line => line.editable && Number(line.allocatedQuantity) > 0)) {
          throw new Error(`${row.actualEmployeeUserName}的报工没有可批准的订单分配，请先确认分配`)
        }
        allocations.set(row.id, {
          eventId: row.id, leaderType, allocationMode: 'MANUAL', expectedReview: context,
          expectedVersion: snapshot.version, idempotencyKey: createSecureUuid(),
          signaturePassword: credential,
          allocations: snapshot.lines.map(line => ({ activeOrderId: line.activeOrderId, allocatedQuantity: line.allocatedQuantity }))
        })
      }
    }
    // Existing signed commands preserve permissions, per-record signature evidence,
    // allocation checks and PQC aggregation. Stop immediately on a failed command.
    for (const row of rows) {
      if (!isCurrent()) return
      const success = invalidation.captureHandoffSourceSuccess('PROCESS_POOL_EVENT', row.id)
      if (leaderType === 'PRODUCTION') {
        await confirmTeamLeaderReportAllocation(allocations.get(row.id)!)
      } else {
        await reviewTeamLeaderSubmission({
          eventId: row.id, leaderType, reviewStatus: 'APPROVED',
          expectedReviews: row.expectedReviews, signaturePassword: credential
        }, { ignoreErrorMessage: true })
      }
      invalidation.publishEdhrSuccess(success)
      approvedCount++
      if (!isCurrent()) return
      pendingRows.value = pendingRows.value.filter(item => item.id !== row.id)
    }
    ElMessage.success(`已批准 ${approvedCount} 条报工`)
    allApproved = true
  } catch (error) {
    if (isCurrent()) {
      // The freeze error includes internal review IDs; show only its business meaning.
      const isNonconformanceReview = error !== null && typeof error === 'object' &&
        'code' in error && String(error.code) === '1040750474'
      const message = isNonconformanceReview
        ? '该活跃订单正在不合格评审中'
        : error instanceof Error ? error.message : String(error)
      ElMessage.error(isNonconformanceReview && approvedCount === 0
        ? message
        : `已批准 ${approvedCount} 条，其余未批准：${message}`)
    }
  } finally {
    signaturePassword.value = ''
    submitting.value = false
    if (approvedCount && isCurrent()) emit('approved')
    if (allApproved && isCurrent()) visible.value = false
  }
}
</script>
