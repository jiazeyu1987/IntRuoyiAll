<template>
  <ContentWrap class="dcc-workbench-toolbar">
    <div class="dcc-workbench-header">
      <div class="dcc-workbench-header__main">
        <div class="dcc-workbench-updated">更新时间：{{ lastLoadedAt || '-' }}</div>
      </div>
      <div class="dcc-workbench-actions">
        <el-button :loading="loading || impactLoading || pendingDistributionState.loading" @click="refreshWorkbench">
          <Icon icon="ep:refresh-right" class="mr-5px" />
          刷新
        </el-button>
        <el-button type="primary" @click="openPath('/dcc/controlled-file/upload')">
          <Icon icon="ep:upload" class="mr-5px" />
          上传文件
        </el-button>
        <el-button v-hasPermi="['dcc:controlled-file:import']" plain type="primary" @click="openPath('/dcc/controlled-file/controlled-upload')">
          已受控文件上传
        </el-button>
        <el-button plain type="primary" @click="openPath('/dcc/controlled-file/browser')">
          <Icon icon="ep:folder-opened" class="mr-5px" />
          受控浏览
        </el-button>
      </div>
    </div>
  </ContentWrap>

  <ContentWrap class="dcc-workbench-overview">
    <el-alert
      v-if="loadErrorMessage"
      class="mb-12px"
      :closable="false"
      data-testid="dcc-workbench-load-error"
      show-icon
      title="DCC 工作台加载失败"
      type="error"
    >
      <template #default>
        {{ loadErrorMessage }}
      </template>
    </el-alert>

    <div v-loading="loading" class="dcc-workbench-metric-grid">
      <button
        v-for="metric in visibleMetricItems"
        :key="metric.key"
        class="dcc-workbench-metric"
        :class="`dcc-workbench-metric--${metric.tone}`"
        type="button"
        @click="openWorkbenchMetric(metric)"
      >
        <span class="dcc-workbench-metric__label">{{ metric.key === 'pendingDistributionTotal' && pendingDistributionState.remindersOnly ? `${metric.label}（提醒）` : metric.label }}</span>
        <span class="dcc-workbench-metric__count">{{ metric.key === 'pendingDistributionTotal' ? pendingDistributionState.total ?? '—' : metric.count ?? '—' }}</span>
      </button>
    </div>
  </ContentWrap>

  <div class="dcc-workbench-panel-grid">
    <ContentWrap v-if="canReadOfflineTrainingTodos" class="dcc-workbench-panel" data-testid="dcc-workbench-offline-training-records">
      <div class="dcc-workbench-panel__header">
        <div class="dcc-workbench-panel__title">待本次上传人上传线下培训记录（{{ offlineTrainingLoading || offlineTrainingError ? '—' : offlineTrainingRows.length }}）</div>
        <el-button :loading="offlineTrainingLoading" link @click="loadOfflineTrainingTodos">刷新</el-button>
      </div>
      <el-alert v-if="offlineTrainingError" :title="offlineTrainingError" type="error" :closable="false" />
      <el-table v-else v-loading="offlineTrainingLoading" :data="offlineTrainingRows" row-key="id" empty-text="暂无待上传线下培训记录">
        <el-table-column prop="fileName" label="文件" min-width="160" />
        <el-table-column prop="fileNumber" label="文件编号" min-width="130" />
        <el-table-column prop="versionNo" label="本次版本" width="100" />
        <el-table-column label="操作" min-width="150"><template #default="{ row }"><el-button data-testid="dcc-offline-training-open" link type="primary" @click="openOfflineTrainingRecord(row)">上传线下培训记录</el-button></template></el-table-column>
      </el-table>
    </ContentWrap>
    <ContentWrap v-if="canReadLegacyApprovalTodos" class="dcc-workbench-panel">
      <div class="dcc-workbench-panel__header">
        <div class="dcc-workbench-panel__title">我的审批待办</div>
        <el-button link type="primary" @click="openPath('/approval-center?moduleCode=DCC&viewType=TODO')">
          全部
        </el-button>
      </div>
      <el-table
        v-if="!legacySectionState.approval.error"
        v-loading="legacySectionState.approval.loading"
        :data="approvalTodoRows"
        empty-text="暂无审批待办"
        size="small"
      >
        <el-table-column label="文件" min-width="240">
          <template #default="{ row }">
            <div class="dcc-workbench-file-context" data-testid="dcc-workbench-approval-file-context">
              <div
                class="dcc-workbench-file-context__title"
                :title="row.controlledFile?.title || row.name || '-'"
              >
                {{ row.controlledFile?.title || row.name || '-' }}
              </div>
              <div class="dcc-workbench-file-context__meta">
                <span>编号：{{ row.controlledFile?.fileNumber || '-' }}</span>
                <span>版本：{{ row.controlledFile?.versionNo || '-' }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="阶段" width="130">
          <template #default="{ row }">{{ row.currentStageLabel }}</template>
        </el-table-column>
        <el-table-column label="处理提示" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.handlingHint }}</template>
        </el-table-column>
        <el-table-column label="操作" align="center" width="90">
          <template #default="{ row }">
            <el-button link type="primary" @click="openApproval(row)">处理</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-alert v-else :title="legacySectionState.approval.error" type="error" :closable="false" />
    </ContentWrap>

    <ContentWrap v-if="canHandleWorkflowDistribution" id="dcc-workbench-pending-distribution" class="dcc-workbench-panel dcc-workbench-panel--wide">
      <div class="dcc-workbench-panel__header">
        <div class="dcc-workbench-panel__title">待文控下发</div>
      </div>
      <PendingWorkflowDistributionList
        ref="pendingDistributionPanel"
        :context-key="workflowDistributionContextKey"
        :can-handle="canHandleWorkflowDistribution"
        :load="loadPendingWorkflowDistribution"
        @state="capturePendingDistributionState"
        @open="openPendingWorkflowDistribution"
      />
    </ContentWrap>

    <ContentWrap v-if="canReadLegacyTrainingTodos" class="dcc-workbench-panel">
      <div class="dcc-workbench-panel__header">
        <div class="dcc-workbench-panel__title">待培训确认</div>
        <el-button link type="primary" @click="openPath('/dcc/controlled-file/training-mine')">
          全部
        </el-button>
      </div>
      <el-table
        v-if="!legacySectionState.training.error"
        v-loading="legacySectionState.training.loading"
        :data="trainingTodoRows"
        empty-text="暂无培训任务"
        size="small"
      >
        <el-table-column label="文件" min-width="240">
          <template #default="{ row }">
            <div class="dcc-workbench-file-context" data-testid="dcc-workbench-training-file-context">
              <div class="dcc-workbench-file-context__title" :title="row.title">{{ row.title }}</div>
              <div class="dcc-workbench-file-context__meta">
                <span>编号：{{ row.fileNumber }}</span>
                <span>版本：{{ row.versionNo }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'READY_TO_ACKNOWLEDGE' ? 'success' : 'warning'" size="small">
              {{ row.statusLabel }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="130" prop="progressText" />
        <el-table-column label="操作" align="center" width="150">
          <template #default="{ row }">
            <div class="dcc-workbench-row-actions">
              <el-button
                link
                type="primary"
                data-testid="dcc-workbench-training-file-detail-link"
                @click="openFileDetail(row.controlledFileId)"
              >
                文件详情
              </el-button>
              <el-button link type="primary" @click="openTrainingTask(row.progressId)">进入</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <el-alert v-else :title="legacySectionState.training.error" type="error" :closable="false" />
    </ContentWrap>

    <ContentWrap v-if="canReadLegacyFinalizationFailed" class="dcc-workbench-panel dcc-workbench-panel--wide">
      <div class="dcc-workbench-panel__header">
        <div class="dcc-workbench-panel__title">生效失败</div>
        <el-button link type="primary" @click="openPath('/dcc/controlled-file/browser')">全部</el-button>
      </div>
      <el-table
        v-if="!legacySectionState.finalization.error"
        v-loading="legacySectionState.finalization.loading"
        :data="finalizationFailedRows"
        empty-text="暂无生效失败"
        size="small"
      >
        <el-table-column label="文件" min-width="260" prop="title" show-overflow-tooltip />
        <el-table-column label="编号" min-width="160" prop="fileNumber" show-overflow-tooltip />
        <el-table-column label="阻塞提示" min-width="240" prop="responsibilityHint" show-overflow-tooltip />
        <el-table-column label="操作" align="center" width="90">
          <template #default="{ row }">
            <el-button link type="primary" :title="row.actionBlockReason" @click="openFileDetail(row.id)">
              {{ row.primaryActionText }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-alert v-else :title="legacySectionState.finalization.error" type="error" :closable="false" />
    </ContentWrap>

    <ContentWrap
      class="dcc-workbench-panel dcc-workbench-panel--wide"
      data-testid="dcc-workbench-impact-assessments"
    >
      <div class="dcc-workbench-panel__header">
        <div class="dcc-workbench-panel__title">我的影响评估</div>
        <el-button link type="primary" :loading="impactLoading" @click="loadImpactTasks">刷新</el-button>
      </div>
      <el-alert
        v-if="impactLoadError"
        role="alert"
        type="error"
        :closable="false"
        show-icon
        title="影响评估加载失败"
        :description="impactLoadError"
      />
      <el-alert
        v-if="impactActionError"
        role="alert"
        type="error"
        :closable="false"
        show-icon
        title="影响评估操作失败"
        :description="impactActionError"
      />
      <el-table
        v-loading="impactLoading"
        :data="impactRows"
        empty-text="暂无待处理影响评估"
        size="small"
      >
        <el-table-column label="相关文件" min-width="230">
          <template #default="{ row }">
            {{ row.relatedFileName || '-' }}（{{ row.relatedFileNumber || '-' }} / {{ row.relatedVersionNo || '-' }}）
          </template>
        </el-table-column>
        <el-table-column label="关系方向" width="150">
          <template #default="{ row }">{{ row.relationDirections.map(relationDirectionLabel).join(' / ') }}</template>
        </el-table-column>
        <el-table-column label="任务状态" width="120">
          <template #default="{ row }">{{ impactTaskStatusLabel(row.taskStatus) }}</template>
        </el-table-column>
        <el-table-column label="评估结论" min-width="140">
          <template #default="{ row }">{{ row.decision ? impactDecisionLabel(row.decision) : '尚未提交' }}</template>
        </el-table-column>
        <el-table-column label="升版跟踪" width="150">
          <template #default="{ row }">{{ revisionTrackingStatusLabel(row.revisionTrackingStatus) }}</template>
        </el-table-column>
        <el-table-column label="操作" align="center" min-width="230">
          <template #default="{ row }">
            <el-button
              v-if="row.taskStatus === 'PENDING'"
              link
              type="primary"
              :loading="impactActionTaskId === row.id"
              :disabled="Boolean(impactActionTaskId)"
              @click="handleStartImpact(row)"
            >开始处理</el-button>
            <template v-else-if="row.taskStatus === 'IN_REVIEW'">
              <el-button link type="success" :loading="impactActionTaskId === row.id" :disabled="Boolean(impactActionTaskId)" @click="handleImpactDecision(row, 'NO_REVISION_REQUIRED')">
                无需升版
              </el-button>
              <el-button link type="warning" :loading="impactActionTaskId === row.id" :disabled="Boolean(impactActionTaskId)" @click="handleImpactDecision(row, 'REVISION_REQUIRED')">
                需要升版
              </el-button>
            </template>
            <el-button
              v-else-if="row.decision === 'REVISION_REQUIRED' && row.revisionTrackingStatus === 'NOT_STARTED'"
              link
              type="primary"
              :loading="impactActionTaskId === row.id"
              :disabled="Boolean(impactActionTaskId)"
              @click="openImpactRevisionDialog(row)"
            >开始升版</el-button>
            <el-button
              v-if="row.relatedActiveControlledFileId"
              link
              @click="openFileDetail(row.relatedActiveControlledFileId)"
            >文件详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <Pagination
        v-model:page="impactPageNo"
        v-model:limit="impactPageSize"
        :total="impactTotal"
        @pagination="loadImpactTasks"
      />
    </ContentWrap>
  </div>

  <el-dialog
    v-model="revisionDialog.visible"
    data-testid="dcc-impact-revision-dialog"
    title="关联文件升版"
    width="min(560px, 92vw)"
    :close-on-click-modal="false"
  >
    <el-alert v-if="revisionDialog.error" role="alert" type="error" :closable="false" :title="revisionDialog.error" />
    <div v-loading="revisionDialog.loading" class="revision-dialog-body">
      <template v-if="revisionDialog.options?.sourceIterations?.length">
        <el-alert type="info" :closable="false" show-icon title="请选择需要关联的现有升版版本" />
        <el-radio-group v-model="revisionDialog.selectedRevisionControlledFileId" class="revision-existing-list">
          <el-radio
            v-for="(item, index) in revisionDialog.options.sourceIterations"
            :key="item.controlledFileId"
            :label="item.controlledFileId"
            border
          >
            {{ getWorkbenchImpactVersionLabel(item, index) }} / {{ controlledFileStatusLabel(item.status) }}
            <el-tag v-if="item.controlledFileId === revisionDialog.options.openMajorRevision?.controlledFileId" size="small" type="success">
              当前开放大版本
            </el-tag>
          </el-radio>
        </el-radio-group>
      </template>
      <el-alert
        v-else type="warning" :closable="false" show-icon
        title="尚无开放大版本。请先到文件浏览中检出该文件，并在检入时选择“大版本”，再返回此处关联。"
      />
      <el-form label-position="top">
        <el-form-item label="升版或关联原因" required>
          <el-input v-model="revisionDialog.reason" type="textarea" :rows="3" maxlength="1000" show-word-limit />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button :disabled="revisionDialog.submitting" @click="revisionDialog.visible = false">取消</el-button>
      <el-button
        type="primary" :loading="revisionDialog.submitting"
        :disabled="revisionDialog.loading || !revisionDialog.selectedRevisionControlledFileId" @click="submitImpactRevision"
      >
        关联现有版本
      </el-button>
    </template>
  </el-dialog>
</template>

<script lang="ts" setup>
import PendingWorkflowDistributionList from '../workflow/PendingWorkflowDistributionList.vue'
import { isWorkflowId, type PendingWorkflowDistributionFile } from '../workflow/workflow-actions'
import { getPendingWorkflowDistribution } from '@/api/dcc/controlledFile/workflowLifecycle'
import { useUserStore } from '@/store/modules/user'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import { ElMessageBox } from 'element-plus'
import * as TaskApi from '@/api/bpm/task'
import { getProcessInstance, type ProcessInstanceVO } from '@/api/bpm/processInstance'
import {
  CONTROLLED_FILE_OBSOLETE_PROCESS_DEFINITION_KEY,
  CONTROLLED_FILE_PROCESS_DEFINITION_KEY,
  CONTROLLED_FILE_REVISION_PROCESS_DEFINITION_KEY,
  CONTROLLED_FILE_UPLOAD_PROCESS_DEFINITION_KEY,
  EXTERNAL_FILE_REVIEW_PROCESS_DEFINITION_KEY,
  getControlledFile,
  getControlledFileBrowserPage,
  type ControlledFileVO
} from '@/api/dcc/controlledFile/workflow'
import { getMyTrainingTaskPage, type TrainingTaskProgressVO } from '@/api/dcc/controlledFile/training'
import { formatDateTimeValue } from '@/utils/formatTime'
import {
  decideImpactTask,
  getImpactRevisionOptions,
  getMyImpactTaskPage,
  linkImpactRevision,
  startImpactTask,
  type DccPublicationImpactRevisionOptionsVO,
  type DccPublicationImpactTaskVO
} from '@/api/dcc/controlledFile/publicationFollowup'
import { buildDccTaskCenterRowView, type DccTaskLike } from '../shared/approval'
import { openControlledFileViewer } from '../shared/viewer-navigation'
import {
  controlledFileStatusLabel,
  impactDecisionLabel,
  impactTaskStatusLabel,
  relationDirectionLabel,
  revisionTrackingStatusLabel
} from '../shared/publicationFollowupPresentation'
import {
  buildDccWorkbenchMetricItems,
  getWorkbenchImpactVersionLabel,
  resolveWorkbenchErrorMessage,
  toWorkbenchFileRow,
  toWorkbenchTrainingRow,
  type DccWorkbenchFileRow,
  type DccWorkbenchMetricItem,
  type DccWorkbenchTrainingRow
} from './presentation'

import { watch, onBeforeUnmount } from 'vue'
import { getApprovalTaskPage } from '@/api/approval-center'
import { DCC_WORKBENCH_PATH, loadOfflineTrainingRecordTodos, resolveOfflineTrainingRecordLocation, type OfflineTrainingRecordTodo } from '@/utils/dccOfflineTrainingRecord'

defineOptions({ name: 'DccControlledFileWorkbench' })

interface DccWorkbenchTaskRow {
  id: string
  name: string
  createTime?: string
  processInstanceId: string
  processInstance?: {
    id: string
    businessKey?: string
    startUser?: {
      nickname?: string
    }
  }
  controlledFile?: ControlledFileVO
  taskList?: DccTaskLike[]
  currentStageLabel: string
  sameLayerProgressText: string
  sameLayerHint: string
  handlingHint: string
  responsibilityHint: string
  primaryActionText: string
  secondaryActionText: string
}

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const offlineTrainingRows = ref<OfflineTrainingRecordTodo[]>([])
const offlineTrainingLoadedContext = ref('')
const offlineTrainingLoading = ref(false), offlineTrainingError = ref('')
let offlineTrainingSequence = 0
const canReadOfflineTrainingTodos = computed(() => userStore.getIsSetUser
  && (userStore.getPermissions.has('bpm:task:query') || userStore.getPermissions.has('*:*:*')))
const readOfflineTrainingContext = () => {
  const tenant = getVisitTenantId() || getTenantId(), actor = userStore.getUser.id
  return canReadOfflineTrainingTodos.value && route.path === DCC_WORKBENCH_PATH && isWorkflowId(tenant) && isWorkflowId(actor)
    ? JSON.stringify([String(tenant), String(actor), route.fullPath]) : ''
}
const loadOfflineTrainingTodos = async () => {
  const sequence = ++offlineTrainingSequence, context = readOfflineTrainingContext()
  offlineTrainingRows.value = []; offlineTrainingLoadedContext.value = ''; offlineTrainingError.value = ''; offlineTrainingLoading.value = false
  if (!canReadOfflineTrainingTodos.value || !context) return
  const current = () => sequence === offlineTrainingSequence && context === readOfflineTrainingContext()
  offlineTrainingLoading.value = true
  try {
    const rows = await loadOfflineTrainingRecordTodos(getApprovalTaskPage, current)
    if (current()) { offlineTrainingRows.value = rows; offlineTrainingLoadedContext.value = context }
  } catch (cause) {
    if (current()) offlineTrainingError.value = cause instanceof Error ? cause.message : '线下培训记录待办读取失败，请查看接口错误'
  } finally { if (sequence === offlineTrainingSequence) offlineTrainingLoading.value = false }
}
const openOfflineTrainingRecord = (row: OfflineTrainingRecordTodo) => {
  const selected = offlineTrainingRows.value.find(item => item.id === row.id)
  const context = readOfflineTrainingContext()
  if (!selected || !context || offlineTrainingLoadedContext.value !== context || offlineTrainingLoading.value || offlineTrainingError.value) return
  return router.push(resolveOfflineTrainingRecordLocation(selected.summary))
}
watch(() => [route.fullPath, String(userStore.getUser.id), canReadOfflineTrainingTodos.value], () => { void loadOfflineTrainingTodos() })
onBeforeUnmount(() => { offlineTrainingSequence++; offlineTrainingRows.value = []; offlineTrainingLoadedContext.value = '' })
const readWorkflowDistributionContext = () => {
  const tenantId = getVisitTenantId() || getTenantId()
  const userId = userStore.getUser.id
  return isWorkflowId(tenantId) && isWorkflowId(userId) ? JSON.stringify([String(tenantId), String(userId)]) : ''
}
const workflowDistributionContextKey = computed(readWorkflowDistributionContext)
const canHandleWorkflowDistribution = computed(() => userStore.getIsSetUser
  && (userStore.getPermissions.has('dcc:controlled-file:distribute') || userStore.getPermissions.has('dcc:controlled-file:edit') || userStore.getPermissions.has('*:*:*'))
  && Boolean(workflowDistributionContextKey.value))
const pendingDistributionPanel = ref<{ refresh: () => Promise<void> }>()
const pendingDistributionState = reactive<{ total: number | null; loading: boolean; error: string; remindersOnly: boolean }>({
  total: null, loading: false, error: '', remindersOnly: false
})
const capturePendingDistributionState = (state: typeof pendingDistributionState) => Object.assign(pendingDistributionState, state)
const loadPendingWorkflowDistribution = async (remindersOnly: boolean) => {
  if (!canHandleWorkflowDistribution.value) throw new Error('当前账号无文控下发办理资格')
  const context = readWorkflowDistributionContext()
  if (!context || context !== workflowDistributionContextKey.value)
    throw new Error('文控待处置上下文已变化，请重新进入工作台')
  const result = await getPendingWorkflowDistribution(remindersOnly)
  if (!canHandleWorkflowDistribution.value || context !== readWorkflowDistributionContext())
    throw new Error('文控待处置上下文已变化，请重新进入工作台')
  return result
}
const openPendingWorkflowDistribution = (file: PendingWorkflowDistributionFile) => {
  if (!canHandleWorkflowDistribution.value || readWorkflowDistributionContext() !== workflowDistributionContextKey.value
    || !isWorkflowId(file.id) || file.distributedTime)
    throw new Error('当前账号或文件不具备文控下发办理条件')
  router.push({ path: `/dcc/controlled-file/detail/${String(file.id)}`,
    query: { mode: 'manage', from: 'workbench', returnTo: route.fullPath } })
}
const loading = ref(false)
const loadErrorMessage = ref('')
const lastLoadedAt = ref('')
const metricItems = ref<DccWorkbenchMetricItem[]>(buildDccWorkbenchMetricItems({
  approvalTodoTotal: null,
  pendingDistributionTotal: null,
  trainingTodoTotal: null,
  finalizationFailedTotal: null
}))
const hasLegacyWorkbenchPermission = (permission: string) => userStore.getIsSetUser
  && (userStore.getPermissions.has(permission) || userStore.getPermissions.has('*:*:*'))
const canReadLegacyApprovalTodos = computed(() => hasLegacyWorkbenchPermission('bpm:task:query') && hasLegacyWorkbenchPermission('bpm:process-instance:query'))
const canReadLegacyTrainingTodos = computed(() => hasLegacyWorkbenchPermission('dcc:controlled-file:training:mine'))
const canReadLegacyFinalizationFailed = computed(() => hasLegacyWorkbenchPermission('dcc:controlled-file:query'))
const legacySectionState = reactive<{ [key in 'approval' | 'training' | 'finalization']: { loading: boolean; error: string; total: number | null } }>({
  approval: { loading: false, error: '', total: null },
  training: { loading: false, error: '', total: null },
  finalization: { loading: false, error: '', total: null }
})
let legacyWorkbenchSequence = 0
const readLegacyWorkbenchContext = () => {
  const tenant = getVisitTenantId() || getTenantId(), actor = userStore.getUser.id
  return userStore.getIsSetUser && route.path === DCC_WORKBENCH_PATH && isWorkflowId(tenant) && isWorkflowId(actor)
    ? JSON.stringify([String(tenant), String(actor), route.fullPath, canReadLegacyApprovalTodos.value, canReadLegacyTrainingTodos.value, canReadLegacyFinalizationFailed.value]) : ''
}
const approvalTodoRows = ref<DccWorkbenchTaskRow[]>([])
const visibleMetricItems = computed(() => metricItems.value.filter(metric => {
  if (metric.key === 'pendingDistributionTotal') return canHandleWorkflowDistribution.value
  if (metric.key === 'approvalTodoTotal') return canReadLegacyApprovalTodos.value
  if (metric.key === 'trainingTodoTotal') return canReadLegacyTrainingTodos.value
  if (metric.key === 'finalizationFailedTotal') return canReadLegacyFinalizationFailed.value
  return false
}))
const trainingTodoRows = ref<DccWorkbenchTrainingRow[]>([])
const finalizationFailedRows = ref<DccWorkbenchFileRow[]>([])
const impactLoading = ref(false)
const impactLoadError = ref('')
const impactRows = ref<DccPublicationImpactTaskVO[]>([])
const impactTotal = ref(0)
const impactPageNo = ref(1)
const impactPageSize = ref(10)
const impactActionError = ref('')
const impactActionTaskId = ref('')
const revisionDialog = reactive<{
  visible: boolean
  loading: boolean
  submitting: boolean
  error: string
  task: DccPublicationImpactTaskVO | null
  options: DccPublicationImpactRevisionOptionsVO | null
  selectedRevisionControlledFileId: string
  reason: string
}>({ visible: false, loading: false, submitting: false, error: '', task: null,
  options: null, selectedRevisionControlledFileId: '', reason: '' })
const message = useMessage()

const DCC_APPROVAL_PROCESS_DEFINITION_KEYS = [
  CONTROLLED_FILE_PROCESS_DEFINITION_KEY,
  CONTROLLED_FILE_UPLOAD_PROCESS_DEFINITION_KEY,
  CONTROLLED_FILE_REVISION_PROCESS_DEFINITION_KEY,
  CONTROLLED_FILE_OBSOLETE_PROCESS_DEFINITION_KEY,
  EXTERNAL_FILE_REVIEW_PROCESS_DEFINITION_KEY
]

const openPath = (path: string) => {
  router.push(path)
}

const openWorkbenchMetric = (metric: DccWorkbenchMetricItem) => {
  if (metric.key === 'pendingDistributionTotal') {
    if (canHandleWorkflowDistribution.value)
      document.getElementById('dcc-workbench-pending-distribution')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
    return
  }
  openPath(metric.routePath)
}

const openFileDetail = (id: number | string) => {
  openControlledFileViewer(router, route, id, 'workbench')
}

const openTrainingTask = (progressId: number | string) => {
  router.push({
    name: 'DccTrainingTask',
    params: { progressId }
  })
}

const openApproval = (row: DccWorkbenchTaskRow) => {
  const fileId = String(row.controlledFile?.id || ''), processInstanceId = String(row.processInstanceId || ''), taskId = String(row.id || '')
  if (!isWorkflowId(fileId) || !processInstanceId || processInstanceId !== processInstanceId.trim() || processInstanceId.length > 64
    || !taskId || taskId !== taskId.trim() || taskId.length > 64) {
    throw new Error('DCC 工作台审批待办缺少精确文件、流程轮次或任务身份')
  }
  return router.push({ path: `/dcc/controlled-file/detail/${fileId}`,
    query: { handling: 'approval', from: 'approval-center', processInstanceId, taskId } })
}

const resolveControlledFileIdFromProcessInstance = (processInstance: ProcessInstanceVO) => {
  const businessObjectId = String(processInstance.businessObjectId || '').trim()
  if (/^\d+$/.test(businessObjectId)) {
    return businessObjectId
  }
  const businessKey = String(processInstance.businessKey || '').trim()
  if (/^\d+$/.test(businessKey)) {
    return businessKey
  }
  return ''
}

const buildTaskRows = async () => {
  const pages = await Promise.all(
    DCC_APPROVAL_PROCESS_DEFINITION_KEYS.map((processDefinitionKey) =>
      TaskApi.getTaskTodoPage({
        pageNo: 1,
        pageSize: 5,
        processDefinitionKey
      })
    )
  )
  const taskRows = pages
    .flatMap((page) => (page.list || []) as DccWorkbenchTaskRow[])
    .sort((left, right) => String(right.createTime || '').localeCompare(String(left.createTime || '')))
    .slice(0, 5)
  if (taskRows.length === 0) {
    return {
      rows: [],
      total: pages.reduce((sum, page) => sum + Number(page.total || 0), 0)
    }
  }

  const processInstances = await Promise.all(
    taskRows.map((item) => getProcessInstance(item.processInstanceId))
  )
  const controlledFileIds = processInstances.map((item: ProcessInstanceVO) =>
    resolveControlledFileIdFromProcessInstance(item)
  )
  if (controlledFileIds.some((item) => !item)) {
    throw new Error('DCC 工作台审批待办未关联受控文件，无法定位受控文件')
  }
  const [files, taskLists] = await Promise.all([
    Promise.all(controlledFileIds.map((id) => getControlledFile(id))),
    Promise.all(taskRows.map((item) => TaskApi.getTaskListByProcessInstanceId(item.processInstanceId)))
  ])

  return {
    rows: taskRows.map((item, index) => {
      const controlledFile = files[index]
      const rowView = buildDccTaskCenterRowView({
        fileStatus: controlledFile?.status,
        routeSnapshots: controlledFile?.routeSnapshots,
        taskList: taskLists[index] as DccTaskLike[],
        taskName: item.name,
        processInstanceId: item.processInstanceId
      })
      return {
        ...item,
        processInstance: {
          ...item.processInstance,
          id: item.processInstance?.id ?? item.processInstanceId,
          businessKey: processInstances[index].businessKey,
          startUser: processInstances[index].startUser
        },
        controlledFile,
        taskList: taskLists[index] as DccTaskLike[],
        ...rowView
      }
    }),
    total: pages.reduce((sum, page) => sum + Number(page.total || 0), 0)
  }
}

const loadFilePageByStatus = async (status: string) => {
  const data = await getControlledFileBrowserPage({
    pageNo: 1,
    pageSize: 5,
    status
  })
  return {
    rows: data.list.map(toWorkbenchFileRow),
    total: data.total
  }
}

const loadTrainingTodos = async () => {
  const [pendingView, readyToAcknowledge] = await Promise.all([
    getMyTrainingTaskPage({ pageNo: 1, pageSize: 5, status: 'PENDING_VIEW' }),
    getMyTrainingTaskPage({ pageNo: 1, pageSize: 5, status: 'READY_TO_ACKNOWLEDGE' })
  ])
  const rows = [
    ...(readyToAcknowledge.list || []),
    ...(pendingView.list || [])
  ] as TrainingTaskProgressVO[]
  return {
    rows: rows.slice(0, 5).map(toWorkbenchTrainingRow),
    total: Number(pendingView.total || 0) + Number(readyToAcknowledge.total || 0)
  }
}

const syncLegacyWorkbenchMetrics = () => {
  metricItems.value = buildDccWorkbenchMetricItems({ approvalTodoTotal: legacySectionState.approval.total,
    pendingDistributionTotal: null, trainingTodoTotal: legacySectionState.training.total,
    finalizationFailedTotal: legacySectionState.finalization.total })
  loadErrorMessage.value = Object.values(legacySectionState).map(section => section.error).filter(Boolean).join('；')
}
const loadWorkbench = async () => {
  const token = ++legacyWorkbenchSequence, context = readLegacyWorkbenchContext()
  const current = () => token === legacyWorkbenchSequence && context === readLegacyWorkbenchContext()
  approvalTodoRows.value = []; trainingTodoRows.value = []; finalizationFailedRows.value = []
  Object.values(legacySectionState).forEach(section => { section.loading = false; section.error = ''; section.total = null })
  lastLoadedAt.value = ''; syncLegacyWorkbenchMetrics()
  loading.value = false
  if (!context || ![canReadLegacyApprovalTodos.value, canReadLegacyTrainingTodos.value, canReadLegacyFinalizationFailed.value].some(Boolean)) return
  loading.value = true
  const readSection = async <T,>(key: 'approval' | 'training' | 'finalization', allowed: boolean,
    read: () => Promise<{ rows: T[]; total: number }>, apply: (rows: T[]) => void) => {
    if (!allowed || !current()) return
    legacySectionState[key].loading = true
    try {
      const result = await read()
      if (!current()) return
      if (!Number.isSafeInteger(result.total) || result.total < 0 || !Array.isArray(result.rows)) throw new Error('工作台分区读取结果无有效数量或列表')
      apply(result.rows); legacySectionState[key].total = result.total
    } catch (cause) {
      if (current()) legacySectionState[key].error = resolveWorkbenchErrorMessage(cause, 'DCC 工作台加载失败，请查看接口错误后重试。')
    } finally { if (current()) { legacySectionState[key].loading = false; syncLegacyWorkbenchMetrics() } }
  }
  await Promise.all([
    readSection('approval', canReadLegacyApprovalTodos.value, buildTaskRows, rows => { approvalTodoRows.value = rows }),
    readSection('training', canReadLegacyTrainingTodos.value, loadTrainingTodos, rows => { trainingTodoRows.value = rows }),
    readSection('finalization', canReadLegacyFinalizationFailed.value, () => loadFilePageByStatus('FINALIZATION_FAILED'), rows => { finalizationFailedRows.value = rows })
  ])
  if (current()) { loading.value = false; lastLoadedAt.value = formatDateTimeValue(new Date()) }
  else if (token === legacyWorkbenchSequence) {
    approvalTodoRows.value = []; trainingTodoRows.value = []; finalizationFailedRows.value = []
    Object.values(legacySectionState).forEach(section => { section.loading = false; section.total = null; section.error = '' })
    syncLegacyWorkbenchMetrics(); loading.value = false; lastLoadedAt.value = ''
    loadErrorMessage.value = '工作台用户或租户上下文已变化，请刷新后重试。'
  }
}
watch(() => readLegacyWorkbenchContext(), () => { void loadWorkbench() }, { flush: 'sync' })
onBeforeUnmount(() => { legacyWorkbenchSequence++ })

const resolveImpactError = (error: unknown) => {
  const value = (error as any)?.response?.data?.msg || (error as any)?.message
  return typeof value === 'string' && value.trim() ? value : '影响评估加载失败，请稍后重试'
}

const loadImpactTasks = async () => {
  impactLoading.value = true
  impactLoadError.value = ''
  try {
    const page = await getMyImpactTaskPage({ pageNo: impactPageNo.value, pageSize: impactPageSize.value })
    impactRows.value = page.list || []
    impactTotal.value = page.total || 0
  } catch (error) {
    impactLoadError.value = resolveImpactError(error)
  } finally {
    impactLoading.value = false
  }
}

const handleStartImpact = async (row: DccPublicationImpactTaskVO) => {
  impactActionTaskId.value = row.id
  impactActionError.value = ''
  try {
    await startImpactTask(row.id, row.rowVersion)
    message.success('影响评估已开始')
    await loadImpactTasks()
  } catch (error) {
    impactActionError.value = resolveImpactError(error)
  } finally {
    impactActionTaskId.value = ''
  }
}

const isMessageBoxCancel = (error: unknown) =>
  error === 'cancel' || error === 'close' ||
  (Boolean(error) && typeof error === 'object' && ['cancel', 'close'].includes(String((error as any).action)))

const promptReason = async (title: string) => {
  const result = await ElMessageBox.prompt('请填写可追溯的处理原因', title, {
    confirmButtonText: '确认', cancelButtonText: '取消', inputValidator: (value) => Boolean(value?.trim()),
    inputErrorMessage: '原因不能为空'
  })
  return result.value.trim()
}

const handleImpactDecision = async (
  row: DccPublicationImpactTaskVO,
  decision: 'NO_REVISION_REQUIRED' | 'REVISION_REQUIRED'
) => {
  impactActionError.value = ''
  impactActionTaskId.value = row.id
  try {
    const reason = await promptReason(decision === 'NO_REVISION_REQUIRED' ? '确认无需升版' : '确认需要升版')
    await decideImpactTask(row.id, { expectedVersion: row.rowVersion, decision, reason })
    message.success('影响评估结论已保存')
    await loadImpactTasks()
  } catch (error) {
    if (!isMessageBoxCancel(error)) impactActionError.value = resolveImpactError(error)
  } finally {
    impactActionTaskId.value = ''
  }
}

const openImpactRevisionDialog = async (row: DccPublicationImpactTaskVO) => {
  revisionDialog.visible = true
  revisionDialog.loading = true
  revisionDialog.error = ''
  revisionDialog.task = row
  revisionDialog.options = null
  revisionDialog.selectedRevisionControlledFileId = ''
  revisionDialog.reason = ''
  impactActionTaskId.value = row.id
  try {
    revisionDialog.options = await getImpactRevisionOptions(row.id)
    revisionDialog.selectedRevisionControlledFileId =
      revisionDialog.options.openMajorRevision?.controlledFileId ||
      revisionDialog.options.sourceIterations?.[0]?.controlledFileId ||
      ''
  } catch (error) {
    revisionDialog.error = resolveImpactError(error)
  } finally {
    revisionDialog.loading = false
    impactActionTaskId.value = ''
  }
}

const submitImpactRevision = async () => {
  const task = revisionDialog.task
  const options = revisionDialog.options
  const reason = revisionDialog.reason.trim()
  if (!task || !options) {
    revisionDialog.error = '升版选项尚未加载完成'
    return
  }
  if (!reason) {
    revisionDialog.error = '升版或关联原因不能为空'
    return
  }
  if (!revisionDialog.selectedRevisionControlledFileId) {
    revisionDialog.error = '请选择需要关联的现有升版版本'
    return
  }
  revisionDialog.submitting = true
  revisionDialog.error = ''
  impactActionTaskId.value = task.id
  try {
    await linkImpactRevision(task.id, {
      expectedVersion: task.rowVersion,
      revisionControlledFileId: revisionDialog.selectedRevisionControlledFileId,
      reason
    })
    message.success('已关联现有开放大版本')
    revisionDialog.visible = false
    await loadImpactTasks()
  } catch (error) {
    revisionDialog.error = resolveImpactError(error)
  } finally {
    revisionDialog.submitting = false
    impactActionTaskId.value = ''
  }
}

const refreshWorkbench = async () => {
  await Promise.all([loadWorkbench(), loadImpactTasks(), pendingDistributionPanel.value?.refresh(), loadOfflineTrainingTodos()])
}

onMounted(() => { void Promise.all([loadWorkbench(), loadImpactTasks(), loadOfflineTrainingTodos()]) })
let activatedOnce = false
onActivated(() => {
  if (activatedOnce) void refreshWorkbench()
  activatedOnce = true
})
</script>

<style scoped>
.dcc-workbench-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.dcc-workbench-updated {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.dcc-workbench-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
}

.dcc-workbench-metric-grid {
  display: grid;
  gap: 8px;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
}

.dcc-workbench-metric {
  display: flex;
  min-height: 56px;
  cursor: pointer;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid #dbe3e7;
  border-radius: 5px;
  background: #fff;
  color: #172033;
  text-align: left;
}

.dcc-workbench-metric:hover,
.dcc-workbench-metric:focus-visible {
  border-color: var(--el-color-primary);
  outline: none;
}

.dcc-workbench-metric__label {
  font-size: 13px;
  font-weight: 600;
}

.dcc-workbench-metric__count {
  font-variant-numeric: tabular-nums;
  font-size: 24px;
  font-weight: 700;
  line-height: 1;
}

.dcc-workbench-metric--primary .dcc-workbench-metric__count {
  color: var(--el-color-primary);
}

.dcc-workbench-metric--warning .dcc-workbench-metric__count {
  color: var(--el-color-warning);
}

.dcc-workbench-metric--danger .dcc-workbench-metric__count {
  color: var(--el-color-danger);
}

.dcc-workbench-metric--success .dcc-workbench-metric__count {
  color: var(--el-color-success);
}

.dcc-workbench-panel-grid {
  display: grid;
  gap: 8px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.dcc-workbench-panel {
  min-width: 0;
  margin-bottom: 0;
  border-color: #dbe3e7;
  border-radius: 5px;
}

.dcc-workbench-panel--wide {
  grid-column: 1 / -1;
}

.dcc-workbench-panel__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
  min-height: 28px;
}

.dcc-workbench-panel__title {
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
}

.dcc-workbench-panel :deep(.el-table) {
  font-size: 13px;
  --el-table-header-bg-color: #f5f8f9;
  --el-table-border-color: #eaf0f2;
  --el-table-header-text-color: #52646e;
  --el-table-row-hover-bg-color: #f4faf9;
}

.dcc-workbench-toolbar,
.dcc-workbench-overview,
.dcc-workbench-panel-grid {
  --el-color-primary: #008f86;
  --el-color-primary-light-3: #4db1aa;
  --el-color-primary-light-5: #80c7c3;
  --el-color-primary-light-7: #b3ddda;
  --el-color-primary-light-8: #cce9e7;
  --el-color-primary-light-9: #e6f5f2;
  --el-color-primary-dark-2: #00726b;
  min-width: 0;
}

.dcc-workbench-toolbar,
.dcc-workbench-overview {
  margin-bottom: 8px;
  border-color: #dbe3e7;
  border-radius: 5px;
}

.dcc-workbench-toolbar :deep(.el-card__body),
.dcc-workbench-overview :deep(.el-card__body),
.dcc-workbench-panel :deep(.el-card__body) {
  padding: 12px !important;
  min-width: 0;
}

.dcc-workbench-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.dcc-workbench-toolbar :deep(.el-button),
.dcc-workbench-panel :deep(.el-button:not(.is-link)) {
  height: 32px;
  border-radius: 5px;
}

.dcc-workbench-panel :deep(.el-table__cell) {
  padding-top: 6px;
  padding-bottom: 6px;
}

.dcc-workbench-panel :deep(th.el-table__cell) {
  font-size: 12px;
  font-weight: 600;
}

.dcc-workbench-panel :deep(.el-alert) {
  margin-bottom: 8px;
}

.dcc-workbench-panel :deep(.el-pagination) {
  flex-wrap: wrap;
  gap: 4px;
}

.dcc-workbench-file-context {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.dcc-workbench-file-context__title {
  overflow: hidden;
  color: #172033;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dcc-workbench-file-context__meta {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  gap: 4px 10px;
  color: #6b7280;
  font-size: 12px;
  line-height: 1.3;
}

.dcc-workbench-row-actions {
  display: inline-flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 2px 8px;
}

.dcc-workbench-row-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.revision-dialog-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.revision-existing-list {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 8px;
}

.revision-existing-list :deep(.el-radio.is-bordered) {
  display: flex;
  width: 100%;
  height: auto;
  min-height: 40px;
  margin-right: 0;
  white-space: normal;
}

@media (max-width: 1180px) {
  .dcc-workbench-panel-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 760px) {
  .dcc-workbench-metric-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .dcc-workbench-metric {
    gap: 6px;
    padding: 10px;
    flex-wrap: wrap;
  }

  .dcc-workbench-header {
    flex-direction: column;
    align-items: flex-start;
  }

  .dcc-workbench-panel__header {
    flex-wrap: wrap;
  }

  .dcc-workbench-panel__title {
    overflow-wrap: anywhere;
  }

  .dcc-workbench-actions {
    justify-content: flex-start;
  }
}
</style>
