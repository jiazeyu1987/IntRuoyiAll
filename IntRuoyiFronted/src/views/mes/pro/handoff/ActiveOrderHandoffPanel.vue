<template>
  <div v-show="resultOnly ? Boolean(error || resultError) : !hideWhenEmpty || tasks.length > 0 || Boolean(error || resultError)" data-active-order-handoff-panel :class="{ 'handoff-list': !resultOnly }">
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-4" />
    <el-alert v-if="resultError" :title="resultError" type="error" :closable="false" class="mb-4" />
    <UnifiedListTemplate
      v-if="!resultOnly"
      table-key="mes.handoff.mine"
      :total="tasks.length"
      :page="page"
      :limit="handoffPageSize"
      @update:page="changePage"
      @update:limit="changePageSize"
      class="unified-list-template--contained"
      data-list-viewport="embedded"
      :filter-rows="tasks"
      :columns="listFilterColumns0"
      :show-column-settings="false"
      :column-filter-definitions="[...listColumnFilterDefinitions0, ...allColumnDisplayFilters0]"
    >
      <template #actions>
        <el-button class="ml-4" :loading="loading" @click="load">{{ historyOnly ? '刷新业务历史' : '刷新交接' }}</el-button>
      </template>
      <template #table="{ resolveRows }">
        <el-table
          stripe
          border
          ref="handoffTableRef"
          :data="resolveRows(pagedTasks)"
          v-loading="loading"
          row-key="id"
        >
          <el-table-column :label="historyOnly ? '任务编号' : '交接编号'" prop="id" width="190" />
          <el-table-column label="当轮订单" prop="activeOrderId" width="120" />
          <el-table-column :label="historyOnly ? '业务事项' : '交接事项'" width="150">
            <template #default="{ row }">{{ labels[row.taskType] }}</template>
          </el-table-column>
          <el-table-column :label="historyOnly ? '业务说明' : '交接说明'" prop="reason" min-width="400">
            <template #default="{ row }">
              <BusinessMessageContent :description="describeHandoffMessage(row.taskType, row.reason)" :show-context="false" :show-title="false" />
              <BusinessMessageContext :fields="describeHandoffMessage(row.taskType, row.reason).fields" />
            </template>
          </el-table-column>
          <el-table-column label="状态" width="95">
            <template #default="{ row }">{{ displayTaskStatus(row) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="225">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                :disabled="row.status === 'CANCELED' || (historyOnly && row.status === 'TODO')"
                @click="openTask(row)"
              >
                {{ isNcrNotice(row.taskType) ? '查看通知' : !historyOnly && row.status === 'TODO' ? '处理原轮次' : '查看原轮次' }}
              </el-button>
              <el-button v-if="row.notificationReceiptAvailable" link type="primary" @click="showReceipts(row)">通知回执</el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>

    <el-dialog v-model="resultOpen" :title="result && isNcrNotice(result.taskType) ? labels[result.taskType] : '原周期作废交接结果'" width="680px">
      <el-descriptions v-if="result" :column="1" border>
        <el-descriptions-item label="活跃周期">{{ result.activeOrderId }}</el-descriptions-item>
        <el-descriptions-item label="原评审 / 轮次">{{ result.sourceId }} / {{ result.roundId }}</el-descriptions-item>
        <el-descriptions-item :label="historyOnly ? '业务说明' : '交接说明'"><BusinessMessageContent :description="describeHandoffMessage(result.taskType, result.reason)" /></el-descriptions-item>
        <el-descriptions-item v-if="result.taskType !== 'NCR_FREEZE_NOTICE'" :label="result.taskType === 'NCR_DISPOSITION_NOTICE' ? 'QA处置人' : '完成者'">{{ result.completedBy }}</el-descriptions-item>
        <el-descriptions-item :label="isNcrNotice(result.taskType) ? '通知时间' : '完成时间'">{{ formatDateTimeValue(result.completedAt) }}</el-descriptions-item>
      </el-descriptions>
      <el-alert :title="result?.taskType === 'NCR_FREEZE_NOTICE' ? '这是交接发生时的冻结通知，仅供查看；当前冻结状态以正式业务页面为准。' : result?.taskType === 'NCR_DISPOSITION_NOTICE' ? '这是原不合格评审的QA处置结果，仅供查看；后续操作以正式业务任务为准，处置结果不替代上市批准。' : '这是原周期已正式完成的作废结果，只能查看。'" type="info" :closable="false" class="mt-4" />
    </el-dialog>
    <el-dialog v-model="completedResultOpen" title="原周期交接完成记录" width="760px" @update:model-value="completedResultVisibilityChanged">
      <section data-active-order-handoff-completed-result>
        <el-alert v-if="completedResultError" :title="completedResultError" type="error" :closable="false" show-icon />
        <el-skeleton v-else-if="completedResultLoading" :rows="6" animated />
        <el-descriptions v-else-if="completedResult && completionSnapshot" :column="1" border>
          <el-descriptions-item label="原交接任务"><span data-handoff-completed-task-id>{{ completedResult.id }}</span></el-descriptions-item>
          <el-descriptions-item label="原周期"><span data-handoff-completed-cycle-id>{{ completedResult.activeOrderId }}</span></el-descriptions-item>
          <el-descriptions-item label="冻结工单"><WorkOrderCodeLink :code="completionSnapshot.workOrderCode" :work-order-id="completedResult.workOrderId" /> / {{ completedResult.workOrderId }}</el-descriptions-item>
          <el-descriptions-item label="冻结工序">{{ completionSnapshot.processName }} / {{ completedResult.routeProcessId }}</el-descriptions-item>
          <el-descriptions-item :label="historyOnly ? '业务事项' : '交接事项'">{{ labels[completedResult.taskType] }}</el-descriptions-item>
          <el-descriptions-item label="原正式来源"><span data-handoff-completed-source>{{ completedResult.sourceType }} / {{ completedResult.sourceId }}</span></el-descriptions-item>
          <el-descriptions-item label="原轮次"><span data-handoff-completed-round-id>{{ completedResult.roundId }}</span></el-descriptions-item>
          <el-descriptions-item label="原交接说明"><BusinessMessageContent :description="describeHandoffMessage(completedResult.taskType, completedResult.reason)" /></el-descriptions-item>
          <el-descriptions-item label="实际完成者"><span data-handoff-completed-actor>{{ completedResult.completedBy }}</span></el-descriptions-item>
          <el-descriptions-item label="实际完成时间">{{ formatDateTimeValue(completedResult.completedAt) }}</el-descriptions-item>
          <el-descriptions-item label="完成来源编号"><span data-handoff-completed-completion-source>{{ completedResult.completionSourceId }}</span></el-descriptions-item>
          <el-descriptions-item label="交接状态">已完成，仅供查看</el-descriptions-item>
        </el-descriptions>
        <el-alert title="这是原交接任务的完成记录，仅供查看；不代表复核批准结论，也不替代正式签名或原业务结果。" type="info" :closable="false" class="mt-4" />
      </section>
    </el-dialog>
    <el-dialog v-model="receiptOpen" title="本人交接通知回执" width="680px" @close="closeReceipt">
      <el-alert v-if="receiptError" :title="receiptError" type="error" :closable="false" class="mb-4" />
      <el-alert v-if="receiptResponsibility.error" :title="receiptResponsibility.error" type="error" :closable="false" class="mb-4" />
      <el-descriptions v-else-if="selected" :column="1" border class="mb-4">
        <el-descriptions-item label="原任务候选用户编号"><span data-handoff-receipt-candidate-user-ids>{{ receiptResponsibility.ids.join('、') }}</span></el-descriptions-item>
      </el-descriptions>
      <el-table :data="receipts" v-loading="receiptLoading">
        <el-table-column label="投递状态"><template #default="{ row }">{{ deliveryStates[row.status] }}</template></el-table-column>
        <el-table-column label="尝试次数" prop="attemptCount" />
        <el-table-column label="失败原因" prop="lastErrorSummary" min-width="220">
          <template #default="{ row }">{{ row.lastErrorSummary ? toChineseErrorMessage(row.lastErrorSummary) : '' }}</template>
        </el-table-column>
        <el-table-column label="发送时间（北京时间）" min-width="210">
          <template #default="{ row }">{{ formatNotificationSentAt(row.sentAt) }}</template>
        </el-table-column>
      </el-table>
      <el-alert v-if="selected && !selected.notificationDeliveryEnabled" title="此类任务已停止发送站内信，仅供查看历史通知回执。" type="info" :closable="false" class="mt-4" />
      <el-input v-if="selected?.notificationDeliveryEnabled" v-model="retryReason" type="textarea" maxlength="1000" placeholder="填写通知重试原因" class="mt-4" />
      <template #footer>
        <el-button :loading="receiptLoading" @click="refreshReceipts">刷新回执</el-button>
        <el-button v-if="selected?.notificationDeliveryEnabled" type="primary" :loading="retrying" :disabled="!retryable || !retryReason.trim() || receiptLoading" @click="retry">重试本人通知</el-button>
      </template>
    </el-dialog>
  </div>
</template>
<script setup lang="ts">
import { toChineseErrorMessage } from '@/utils/errorMessage'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import { formatNotificationSentAt } from '@/utils/notificationTime'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { ref, computed, nextTick, onMounted, onActivated, onDeactivated, onBeforeUnmount, watch } from 'vue'
import type { TableInstance } from 'element-plus'
const props = withDefaults(defineProps<{ historyOnly?: boolean; hideWhenEmpty?: boolean; initialTasks?: api.OwnHandoffTask[]; resultOnly?: boolean }>(), { hideWhenEmpty: false, resultOnly: false })
const emit = defineEmits<{ (e: 'loaded', rows: api.OwnHandoffTask[]): void; (e: 'history-navigated'): void }>()
import { useRouter, useRoute } from 'vue-router'
import * as api from '@/api/mes/pro/handoff'
import { resolveActiveOrderHandoffTarget, navigateToActiveOrderHandoff, isClosedHandoffCompletion } from '@/utils/activeOrderHandoffNavigation'
import { formatDateTimeValue } from '@/utils/formatTime'
import { readHandoffReceiptCandidates } from '@/utils/handoffReceiptResponsibility'
import BusinessMessageContent from '@/components/BusinessMessageContent/BusinessMessageContent.vue'
import BusinessMessageContext from '@/components/BusinessMessageContent/BusinessMessageContext.vue'
import { describeHandoffMessage, HANDOFF_TASK_LABELS } from '@/utils/businessMessagePresentation'
const router = useRouter(), route = useRoute()
const handoffTableRef = ref<TableInstance>()
const refreshLayout = async () => {
  await nextTick()
  handoffTableRef.value?.doLayout()
}
defineExpose({ refreshLayout })
const resultOpen = ref(false), result = ref<api.HandoffTask>()
let resultEpoch = 0
let pageActive = true
const ownsResultRoute = () => pageActive && route.path === '/user/profile'
const resultError = ref('')
const completedResultOpen = ref(false), completedResult = ref<api.HandoffTask>()
const completedResultLoading = ref(false), completedResultError = ref('')
const completionSnapshot = ref<{ workOrderCode: string; processName: string }>()
let completionEpoch = 0
const tasks = ref<api.OwnHandoffTask[]>([]), loading = ref(false), error = ref('')
const PAGE_SIZE = 100
const page = ref(1)
const handoffPageSize = ref(PAGE_SIZE)
const pagedTasks = computed(() => tasks.value.slice((page.value - 1) * handoffPageSize.value, page.value * handoffPageSize.value))
const changePage = (nextPage: number) => {
  page.value = Math.min(Math.max(1, nextPage), Math.max(1, Math.ceil(tasks.value.length / handoffPageSize.value)))
}
const changePageSize = (size: number) => {
  handoffPageSize.value = size
  changePage(1)
}
const selected = ref<api.OwnHandoffTask>(), receipts = ref<api.HandoffReceipt[]>([])
const receiptResponsibility = computed(() => {
  if (!selected.value) return { ids: [] as string[], error: '' }
  try { return { ids: readHandoffReceiptCandidates(selected.value), error: '' } }
  catch (error) { return { ids: [] as string[], error: error instanceof Error ? error.message : String(error) } }
})
const receiptOpen = ref(false), receiptLoading = ref(false), receiptError = ref(''), retryReason = ref(''), retrying = ref(false)
let listEpoch = 0, receiptEpoch = 0
const labels = HANDOFF_TASK_LABELS
const isNcrNotice = (type: string) => ['NCR_FREEZE_NOTICE', 'NCR_DISPOSITION_NOTICE'].includes(type)
const displayTaskStatus = (row: api.HandoffTask) => {
  if (row.notificationOnly || (isNcrNotice(row.taskType) && row.status === 'DONE')) return '仅告知'
  if (props.historyOnly && row.status === 'TODO') return '周期已关闭'
  return states[row.status]
}
const states: Record<string, string> = { TODO: '待处理', DONE: '已完成', CANCELED: '周期已关闭' }
const deliveryStates = { PENDING: '待投递', FAILED: '投递失败', SENT: '已发送' }
const failure = (e: unknown) => e instanceof Error ? e.message : String(e)
const load = async () => {
  const epoch = ++listEpoch; page.value = 1; loading.value = true; error.value = ''
  try { const rows = await api.myHandoffs(props.historyOnly); if (epoch === listEpoch) { tasks.value = rows; changePage(page.value); emit('loaded', rows) } }
  catch (e) { if (epoch === listEpoch) { tasks.value = []; page.value = 1; error.value = failure(e) } }
  finally { if (epoch === listEpoch) loading.value = false }
}
const openTask = async (task: api.HandoffTask) => {
  try {
    const target = resolveActiveOrderHandoffTarget({ actionUrl: task.actionUrl, handoffTaskId: task.id, handoffType: task.taskType, activeOrderId: task.activeOrderId })
    if (!target) throw new Error('该交接缺少真实页面入口')
    const previousPath = route.fullPath
    await navigateToActiveOrderHandoff(router, target)
    if (props.historyOnly) { emit('history-navigated'); return }
    // 同一路由不会触发监听，重复查看时需要重新打开原通知。
    if (route.fullPath === previousPath && route.path === '/user/profile') await loadHandoffResult()
  } catch (e) { error.value = failure(e) }
}
const closeReceipt = () => { ++receiptEpoch; selected.value = undefined; receipts.value = []; receiptLoading.value = false; retrying.value = false }
const refreshReceipts = async () => {
  const task = selected.value, epoch = ++receiptEpoch
  if (!task) return
  receiptLoading.value = true; receiptError.value = ''; receipts.value = []
  try { const rows = await api.handoffReceipts(task.id); if (epoch === receiptEpoch && selected.value?.id === task.id) receipts.value = rows }
  catch (e) { if (epoch === receiptEpoch) receiptError.value = failure(e) }
  finally { if (epoch === receiptEpoch) receiptLoading.value = false }
}
const showReceipts = async (task: api.OwnHandoffTask) => { selected.value = task; retryReason.value = ''; receiptOpen.value = true; await refreshReceipts() }
const retryable = computed(() => selected.value?.notificationDeliveryEnabled === true && selected.value.status !== 'CANCELED' && receipts.value.length === 1 && ['PENDING', 'FAILED'].includes(receipts.value[0].status))
const retry = async () => {
  if (!retryable.value || !retryReason.value.trim() || retrying.value) return
  const task = selected.value!, row = receipts.value[0], epoch = receiptEpoch
  retrying.value = true; receiptError.value = ''
  try {
    await api.retryHandoff({ id: row.id, rowVersion: row.rowVersion, reason: retryReason.value.trim() })
    if (epoch === receiptEpoch && selected.value?.id === task.id) { retryReason.value = ''; await refreshReceipts() }
  } catch (e) { if (epoch === receiptEpoch) receiptError.value = failure(e) }
  finally { if (selected.value?.id === task.id) retrying.value = false }
}
const openVoidResult = async () => {
  const epoch = ++resultEpoch; result.value = undefined; resultOpen.value = false; resultError.value = ''
  if (!ownsResultRoute()) return
  const query = route.query
  const isCurrent = () => epoch === resultEpoch && ownsResultRoute() && route.query === query
  if (query.handoffTaskId === undefined || query.handoffResult !== undefined) return
  try {
    const id = query.handoffTaskId
    if (typeof id !== 'string' || !/^[1-9][0-9]*$/.test(id)) throw new Error('交接任务身份无效')
    const context = await api.handoffNavigationContext(id)
    if (!isCurrent()) return
    const task = context.task
    const target = resolveActiveOrderHandoffTarget({ actionUrl: task.actionUrl, handoffTaskId: task.id, handoffType: task.taskType, activeOrderId: task.activeOrderId })
    const readOnlyResult = isNcrNotice(task.taskType)
      ? task.notificationOnly === true && (context.current || isClosedHandoffCompletion(context))
      : task.taskType === 'QA_DECISION_HANDOFF' && task.reason.startsWith('void：')
    if (!target || target.path !== '/user/profile' || !readOnlyResult || task.status !== 'DONE'
      || context.processable || query.handoffReadOnly !== '1'
      || Object.entries(target.query).some(([key, value]) => query[key] !== value)
      || Object.keys(query).some(key => !Object.hasOwn(target.query, key) && key !== 'handoffReadOnly'))
      throw new Error('交接通知入口与原任务、周期或轮次不一致')
    result.value = task; resultOpen.value = true
  } catch (e) { if (isCurrent()) resultError.value = failure(e) }
}
const closeCompletedResult = () => {
  ++completionEpoch; completedResultOpen.value = false; completedResult.value = undefined
  completionSnapshot.value = undefined; completedResultLoading.value = false; completedResultError.value = ''
}
const completedResultVisibilityChanged = (visible: boolean) => { if (!visible) closeCompletedResult() }
const openCompletedResult = async () => {
  if (!ownsResultRoute()) return
  const epoch = ++completionEpoch
  const query = route.query
  const isCurrent = () => epoch === completionEpoch && ownsResultRoute() && route.query === query
  completedResult.value = undefined; completionSnapshot.value = undefined; completedResultError.value = ''
  completedResultOpen.value = true; completedResultLoading.value = true
  try {
    const id = query.handoffTaskId
    if (query.handoffResult !== 'completed' || typeof id !== 'string' || !/^[1-9][0-9]*$/.test(id)) throw new Error('交接完成记录入口身份无效')
    const context = await api.handoffNavigationContext(id)
    if (!isCurrent()) return
    const task = context.task
    const target = resolveActiveOrderHandoffTarget({ actionUrl: task.actionUrl, handoffTaskId: task.id, handoffType: task.taskType, activeOrderId: task.activeOrderId })
    if (!target || target.path === '/user/profile' || !isClosedHandoffCompletion(context)) throw new Error('该交接不是已关闭周期的正式完成记录')
    const expectedQuery = { ...target.query, tab: 'notifyMessage', handoffReadOnly: '1', handoffResult: 'completed' }
    if (Object.entries(expectedQuery).some(([key, value]) => query[key] !== value)
      || Object.keys(query).length !== Object.keys(expectedQuery).length) throw new Error('完成记录入口与原任务、周期、来源或轮次不一致')
    if (typeof task.responsibilitySnapshotJson !== 'string') throw new Error('原交接冻结责任快照缺失')
    const snapshot = JSON.parse(task.responsibilitySnapshotJson)
    if (!snapshot || Array.isArray(snapshot) || snapshot.identityDomain !== 'SYSTEM_USER'
      || String(snapshot.activeOrderId) !== String(task.activeOrderId) || String(snapshot.workOrderId) !== String(task.workOrderId)
      || snapshot.sourceType !== task.sourceType || String(snapshot.sourceId) !== String(task.sourceId)
      || String(snapshot.roundId) !== String(task.roundId)
      || (task.routeProcessId != null && String(snapshot.routeProcessId) !== String(task.routeProcessId))
      || typeof snapshot.workOrderCode !== 'string' || !snapshot.workOrderCode.trim()
      || typeof snapshot.processName !== 'string' || !snapshot.processName.trim()) throw new Error('原交接冻结工单、工序或来源身份不匹配')
    completedResult.value = task; completionSnapshot.value = { workOrderCode: snapshot.workOrderCode, processName: snapshot.processName }
  } catch (e) { if (isCurrent()) completedResultError.value = failure(e) }
  finally { if (isCurrent()) completedResultLoading.value = false }
}
// KeepAlive 保留组件及 watch；离开个人中心时必须同步撤销原页面读取。
const resetHandoffResult = () => {
  ++resultEpoch; result.value = undefined; resultOpen.value = false; resultError.value = ''
  closeCompletedResult()
}
const loadHandoffResult = async () => {
  resetHandoffResult()
  if (props.historyOnly || !ownsResultRoute()) return
  if (route.query.handoffResult === undefined) await openVoidResult()
  else await openCompletedResult()
}
watch([() => route.path, () => route.query], loadHandoffResult, { immediate: true, deep: true, flush: 'sync' })
onDeactivated(() => {
  pageActive = false
  resetHandoffResult()
})
onActivated(() => {
  if (pageActive) return
  pageActive = true
  void loadHandoffResult()
})
onBeforeUnmount(() => {
  pageActive = false
  ++listEpoch
  resetHandoffResult()
})
watch(() => props.initialTasks, (rows) => {
  if (rows) { tasks.value = rows; changePage(page.value) }
}, { immediate: true })
onMounted(() => { if (props.initialTasks === undefined) void load() })

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'taskType',
    label: props.historyOnly ? '业务事项' : '交接事项',
    type: 'text',
    getValue: (row) => [labels[row.taskType]].join(' ')
  },
  {
    key: 'taskType',
    label: '状态',
    type: 'text',
    getValue: (row) =>
      [
        displayTaskStatus(row)
      ].join(' ')
  }
])

const listFilterColumns0 = [
  {
    key: 'id',
    label: props.historyOnly ? '任务编号' : '交接编号',
    visible: true
  },
  {
    key: 'activeOrderId',
    label: '当轮订单',
    visible: true
  },
  {
    key: 'taskType',
    label: props.historyOnly ? '业务事项' : '交接事项',
    visible: true
  },
  {
    key: 'reason',
    label: props.historyOnly ? '业务说明' : '交接说明',
    visible: true
  },
  {
    key: 'displayColumn4',
    label: '状态',
    visible: true
  }
]

const allColumnDisplayFilters0: ListColumnFilterDefinition[] = [
  {
    key: 'taskType',
    label: props.historyOnly ? '业务事项' : '交接事项',
    type: 'text',
    getValue: (row) => [labels[row.taskType]].join(' ')
  },
  {
    key: 'displayColumn4',
    label: '状态',
    type: 'text',
    getValue: (row) =>
      [
        displayTaskStatus(row)
      ].join(' ')
  }
]
</script>

<style scoped>
.handoff-list {
  display: flex;
  height: 100%;
  min-height: 0;
  flex-direction: column;
}

.handoff-list > .unified-list-template--contained {
  flex: 1;
}
</style>
