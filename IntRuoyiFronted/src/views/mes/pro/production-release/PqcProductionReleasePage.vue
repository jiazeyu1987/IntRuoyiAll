<template>
  <ContentWrap>
    <ActiveOrderDetailLayout v-if="detailVisible" data-pqc-production-release-order-detail>
      <el-tabs v-if="rejectedDecision" :key="rejectedDecision.applicationId">
        <el-tab-pane label="生产放行驳回回执">
          <el-descriptions :column="1" border data-pqc-production-release-rejection-receipt>
            <el-descriptions-item label="处理结果">已驳回</el-descriptions-item>
            <el-descriptions-item label="申请编号">{{ rejectedDecision.applicationId }}</el-descriptions-item>
            <el-descriptions-item label="工作任务编号">{{ rejectedDecision.pqcReleaseWorkTaskId }}</el-descriptions-item>
            <el-descriptions-item v-if="rejectedDecision.batchExecutionId" label="批次执行编号">{{ rejectedDecision.batchExecutionId }}</el-descriptions-item>
            <el-descriptions-item label="处理人编号">{{ rejectedDecision.decidedBy }}</el-descriptions-item>
            <el-descriptions-item label="处理时间">{{ formatDateTime(rejectedDecision.decidedAt) }}</el-descriptions-item>
            <el-descriptions-item label="驳回原因">{{ rejectedDecision.rejectReason }}</el-descriptions-item>
          </el-descriptions>
        </el-tab-pane>
        <el-tab-pane
          v-if="rejectedDecision.orderExceptions?.length"
          :label="`异常（${rejectedDecision.orderExceptions.length}）`"
          lazy
        >
          <ReleaseOrderExceptions :order-exceptions="rejectedDecision.orderExceptions" />
        </el-tab-pane>
      </el-tabs>
      <ActiveOrderSubmissionDetailPanel
        v-else
        :detail="orderDetail?.detail"
        :order-exceptions="orderDetail?.orderExceptions"
        :production-material-lists="orderDetail?.productionMaterialLists || []"
        :loading="detailLoading"
        :error="detailError"
        :pqc-release-application-id="detailApplicationId"
        :read-only="detailReadOnly"
        @retry="retryOrderDetail"
      >
        <template #inspection-regulations>
          <div v-if="detailApplicationId && orderDetail" class="pqc-regulations">
            <span>检验依据</span>
            <span v-if="!orderDetail.inspectionRegulations?.length">未找到本次检验的规程记录</span>
            <div v-for="(link, index) in orderDetail.inspectionRegulations" :key="link.taskId">
              <el-button
                v-if="link.available"
                link
                type="primary"
                class="pqc-regulations__link"
                @click="regulationViewer?.openPqcRegulation(detailApplicationId, link.taskId)"
              >
                检验规程{{ orderDetail.inspectionRegulations.length > 1 ? index + 1 : '' }}
              </el-button>
              <span v-else>未找到关联的检验规程原件</span>
              <span v-if="orderDetail.inspectionRegulations.length > 1">
                （{{ link.processNames.join('、') }}）
              </span>
            </div>
            <RouteSopPreviewDialog :key="detailApplicationId" ref="regulationViewer" />
            <span>工艺文件</span>
            <span v-if="!orderDetail.processSops?.length">未找到本次生产的工序执行记录</span>
            <div v-for="(link, index) in orderDetail.processSops" :key="link.eventId || `missing-${index}`">
              <el-button
                v-if="link.available && link.eventId"
                link
                type="primary"
                class="pqc-regulations__link"
                @click="regulationViewer?.openPqcSop(detailApplicationId, link.eventId)"
              >
                工艺文件{{ orderDetail.processSops.length > 1 ? index + 1 : '' }}
              </el-button>
              <span v-else>{{ link.missingReason }}</span>
              <span>（{{ link.processNames.join('、') }}）</span>
            </div>
          </div>
        </template>
      </ActiveOrderSubmissionDetailPanel>
      <el-button data-pqc-production-release-detail-back @click="handleDetailBack">
        返回
      </el-button>
    </ActiveOrderDetailLayout>
    <div v-show="!detailVisible" class="pqc-release-page" data-pqc-production-release-page>
      <el-tabs v-model="activeView" @update:model-value="rememberPreference('record.releaseView', String($event))" class="pqc-release-page__tabs" @tab-change="handleTabChange">
        <el-tab-pane :label="pendingCount == null ? '待放行' : `待放行（${pendingCount}）`" :name="PQC_RELEASE_VIEW_PENDING" />
        <el-tab-pane label="已放行" :name="PQC_RELEASE_VIEW_PRODUCTION_RELEASED" />
        <el-tab-pane label="已处理" :name="PQC_RELEASE_VIEW_COMPLETED" />
      </el-tabs>

      <UnifiedListTemplate
        class="pqc-release-page__list"
        show-filter-actions
        @query="handleQuery"
        @reset="resetQuery"
        :query-button-attrs="{ 'data-pqc-production-release-query': '' }"
        table-key="mes.pro.productionRelease.main"
        :query-model="queryParams"
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList()"
        server-filter
        :server-filter-query="() => getList()"
        :server-filter-reset="() => { queryParams.workOrderCode = ''; queryParams.batchCode = '' }"
        :columns="listFilterColumns0"
        :show-column-settings="false"
        :column-filter-definitions="[...listColumnFilterDefinitions0, ...allColumnDisplayFilters0]"
      >
        <template #table="{ resolveRows }">
          <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" show-icon />

          <el-table
            border
            v-loading="loading"
            :data="resolveRows(list)"
            data-pqc-production-release-list
            stripe
            row-key="applicationId"
            empty-text="当前状态暂无生产放行记录"
          >
            <el-table-column label="生产对象" min-width="240">
              <template #default="{ row }">
                <div class="pqc-release-page__primary" data-pqc-production-release-work-order-code>
                  <WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" />
                </div>
                <div class="pqc-release-page__secondary">批次：<ProductionBatchCodeLink :code="row.batchCode" /></div>
              </template>
            </el-table-column>
            <el-table-column label="申请" min-width="180">
              <template #default="{ row }">
                <div>申请编号：{{ row.applicationId }}</div>
                <div class="pqc-release-page__secondary">{{ formatDateTime(row.appliedAt) }}</div>
              </template>
            </el-table-column>
            <el-table-column
              :label="activeView !== PQC_RELEASE_VIEW_PENDING ? '放行结果' : '状态'"
              width="150"
            >
              <template #default="{ row }">
                <el-tag :type="resolveStatusTagType(row)">{{ resolveStatusLabel(row) }}</el-tag>
                <div
                  v-if="activeView === PQC_RELEASE_VIEW_PRODUCTION_RELEASED && row.decidedAt != null"
                  class="pqc-release-page__secondary"
                >
                  放行时间 {{ formatDateTime(row.decidedAt) }}
                </div>
                <div v-if="row.underReview" class="pqc-release-page__secondary">QA评审中</div>
              </template>
            </el-table-column>
            <el-table-column label="处置信息" min-width="240">
              <template #default="{ row }">
                <template v-if="row.nonconformanceReason">
                  <div>{{ row.nonconformanceReason }}</div>
                  <div class="pqc-release-page__secondary">
                    {{ formatDateTime(row.nonconformanceClosedAt) }}
                  </div>
                </template>
                <template v-else-if="row.approvalReady === false">
                  <div>{{ row.approvalBlockerReason || '放行资料尚未就绪' }}</div>
                  <div v-if="row.approvalBlockerSuggestion" class="pqc-release-page__secondary">
                    {{ row.approvalBlockerSuggestion }}
                  </div>
                </template>
                <span v-else class="pqc-release-page__secondary">--</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="320" fixed="right">
              <template #default="{ row }">
                <div class="pqc-release-page__actions">
                  <el-button
                    link
                    type="primary"
                    :disabled="!hasActiveOrderDetail(row)"
                    :title="
                      hasActiveOrderDetail(row) ? '查看订单详情' : '缺少正式活跃订单来源，无法查看详情'
                    "
                    data-pqc-production-release-detail
                    @click="openActiveOrderDetail(row)"
                  >
                    详情
                  </el-button>
                  <el-button
                    v-if="canRevoke(row)"
                    v-hasPermi="['mes:pro-production-release:pqc-approve']"
                    link
                    type="danger"
                    data-pqc-production-release-revoke
                    :disabled="revoking"
                    @click="openRevocation(row)"
                  >
                    撤销生产放行
                  </el-button>
                  <template v-if="activeView === PQC_RELEASE_VIEW_PENDING">
                    <el-button
                      v-hasPermi="['mes:pro-production-release:pqc-approve']"
                      link
                      type="success"
                      :disabled="row.underReview || row.approvalReady === false"
                      :title="row.approvalBlockerReason || '放行'"
                      data-pqc-production-release-approve
                      @click="selectReleaseForApproval(row)"
                    >
                      放行
                    </el-button>
                    <el-button
                      v-hasPermi="['mes:pro-edhr-nonconformance-review:create']"
                      link
                      type="danger"
                      :disabled="row.underReview || Boolean(row.nonconformanceDisposition)"
                      data-pqc-production-release-nonconformance
                      :data-pqc-production-release-application-id="String(row.applicationId)"
                      @click="openNonconformanceReview(row)"
                    >
                      不合格审查
                    </el-button>
                  </template>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </UnifiedListTemplate>

    </div>

    <el-dialog
      v-model="revokeVisible"
      title="撤销生产放行"
      width="480px"
      :close-on-click-modal="false"
      :close-on-press-escape="!revoking"
      :show-close="!revoking"
      destroy-on-close
    >
      <p>订单 {{ revokeRow?.workOrderCode }}，批次 {{ revokeRow?.batchCode }}</p>
      <p>撤销后将取消本轮上市放行和未完成的放行资料待办，订单回到待生产放行。原签名和已上传资料将保留。</p>
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="撤销原因" required :error="revokeError">
          <el-input v-model="revokeReason" type="textarea" :rows="3" :maxlength="200"
            placeholder="请填写撤销原因" show-word-limit :disabled="revoking" @input="revokeError = ''" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="revoking" @click="revokeVisible = false">取消</el-button>
        <el-button type="danger" :loading="revoking" @click="submitRevocation">确认撤销</el-button>
      </template>
    </el-dialog>

    <ElectronicSignatureDialog
      v-model="releaseDialogVisible"
      data-pqc-production-release-dialog
      title="确认生产放行"
      width="540px"
      :before-close="beforeReleaseDialogClose"
      v-model:credential="releaseForm.signaturePassword"
      :signature="releaseFields"
      :confirm-action="submitRelease"
      :loading="releaseSubmitting"
      :blocked="releaseOutcomeUncertain"
      :input-attrs="{ 'data-pqc-production-release-signature-password': true }"
      :signing="!!selectedRow && !releaseResult && !releaseOutcomeUncertain"
    >
      <div v-if="selectedRow" class="pqc-release-dialog">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="订单号"><WorkOrderCodeLink :code="selectedRow.workOrderCode" :work-order-id="selectedRow.workOrderId" /></el-descriptions-item>
          <el-descriptions-item label="批次号"><ProductionBatchCodeLink :code="selectedRow.batchCode" /></el-descriptions-item>
        </el-descriptions>

        <el-alert
          v-if="releaseError"
          :title="releaseError.split('\n诊断信息：')[0]"
          type="error"
          :closable="false"
          show-icon
        >
          <template v-if="releaseError.includes('\n诊断信息：')" #default>
            <details class="pqc-release-error-details">
              <summary>查看诊断信息</summary>
              <div style="white-space: pre-wrap; overflow-wrap: anywhere">{{ releaseError.split('\n诊断信息：').slice(1).join('\n诊断信息：') }}</div>
            </details>
          </template>
        </el-alert>

        <el-result v-if="releaseResult" icon="success" title="生产放行完成">
          <template #sub-title>
            <span data-pqc-production-release-success>已提交上市放行。</span>
          </template>
        </el-result>

        <el-form v-else label-width="118px" class="pqc-release-dialog__form">
          <el-form-item label="放行意见">
            <el-input
              v-model="releaseForm.approvalOpinion"
              type="textarea"
              data-pqc-production-release-approval-opinion
              :rows="3"
              maxlength="500"
              show-word-limit
            />
          </el-form-item>
        </el-form>
      </div>
      <template #footer="{ confirm }">
        <el-button :disabled="releaseSubmitting" @click="releaseDialogVisible = false">{{
          releaseResult ? '关闭' : '取消'
        }}</el-button>
        <el-button
          v-if="!releaseResult"
          type="primary"
          :loading="releaseSubmitting"
          :disabled="releaseOutcomeUncertain"
          data-pqc-production-release-confirm
          @click="confirm"
        >
          {{ selectedRow?.signatureFlow ? '确认流程签名' : '确认放行' }}
        </el-button>
      </template>
    </ElectronicSignatureDialog>
  </ContentWrap>
</template>

<script setup lang="ts">
import { preferredOption, rememberPreference } from '@/hooks/web/useOperationPreferences'
import { toChineseErrorMessage } from '@/utils/errorMessage'

import ProductionBatchCodeLink from '@/components/ProductionBatchCodeLink.vue'
import { productionRehearsal, signRehearsal } from '@/api/mes/pro/productionRelease/rehearsal'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import {useWorkflowInteractionLog} from '@/views/mes/pro/processpool/workflowInteractionLog'
const workflowLog=useWorkflowInteractionLog('PQC_RELEASE')
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import CryptoJS from 'crypto-js'
import { createSecureUuid } from '@/utils/uuid'
import ActiveOrderSubmissionDetailPanel from '../processpool/components/ActiveOrderSubmissionDetailPanel.vue'
import RouteSopPreviewDialog from '../route/components/RouteSopPreviewDialog.vue'
import ReleaseOrderExceptions from './components/ReleaseOrderExceptions.vue'
import ActiveOrderDetailLayout from '../processpool/components/ActiveOrderDetailLayout.vue'
import {
  PQC_RELEASE_VIEW_CONCESSION_RELEASED,
  PQC_RELEASE_VIEW_COMPLETED,
  PQC_RELEASE_VIEW_PENDING,
  PQC_RELEASE_VIEW_PRODUCTION_RELEASED,
  PQC_RELEASE_VIEW_RELEASED,
  PQC_RELEASE_VIEW_REWORKED,
  PQC_RELEASE_VIEW_VOIDED,
  approvePqcProductionRelease,
  revokePqcProductionRelease,
  getPqcProductionRelease,
  getPqcProductionReleaseOrderDetail,
  getPqcProductionReleasePage,
  type MesPqcProductionReleaseDecisionRespVO,
  type MesPqcProductionReleasePageItemRespVO,
  type MesPqcProductionReleasePageReqVO
} from '@/api/mes/pro/productionRelease'
import { formatEdhrDateTime } from '@/views/mes/pro/edhr/shared/dateTime'
import { useUserStore } from '@/store/modules/user'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
const releaseFields = createSignature()
const approvalInvalidation = useApprovalCenterInvalidationStore()

defineOptions({ name: 'MesPqcProductionRelease' })

const router = useRouter()
const route = useRoute()
const message = useMessage()
const userStore = useUserStore()
const loading = ref(false)
const loadError = ref('')
const list = ref<MesPqcProductionReleasePageItemRespVO[]>([])
const total = ref(0)
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detailRow = ref<MesPqcProductionReleasePageItemRespVO>()
const detailApplicationId = ref<string>()
const regulationViewer = ref<InstanceType<typeof RouteSopPreviewDialog>>()
const detailReadOnly = ref(false)
const rejectedDecision = ref<MesPqcProductionReleaseDecisionRespVO>()
const orderDetail = ref<Awaited<ReturnType<typeof getPqcProductionReleaseOrderDetail>>>()
let detailRequestSequence = 0
const activeView = ref<MesPqcProductionReleasePageReqVO['viewStatus']>(Object.keys(route.query).length
  ? PQC_RELEASE_VIEW_PENDING
  : preferredOption('record.releaseView', [PQC_RELEASE_VIEW_PENDING, PQC_RELEASE_VIEW_PRODUCTION_RELEASED, PQC_RELEASE_VIEW_COMPLETED] as const, PQC_RELEASE_VIEW_PENDING))
const pendingCount = ref<number>()
const revokeVisible = ref(false)
const revokeRow = ref<MesPqcProductionReleasePageItemRespVO>()
const revokeReason = ref('')
const revokeError = ref('')
const revoking = ref(false)
const releaseDialogVisible = ref(false)
const releaseSubmitting = ref(false)
const releaseError = ref('')
watch(releaseError,value=>{if(value)workflowLog.blocked()})
const selectedRow = ref<MesPqcProductionReleasePageItemRespVO>()
const releaseResult = ref<MesPqcProductionReleaseDecisionRespVO>()
const releaseOutcomeUncertain = ref(false)
// The Pinia owner survives page instances; every entry is keyed by the exact session/application/task.
const releaseRequestOwner = approvalInvalidation as typeof approvalInvalidation & {
  pqcReleaseRequests?: {
    keys: Map<string, string>
    states: Map<string, 'WRITING' | 'UNCERTAIN' | 'CONFIRMED'>
    requests: Map<string, Readonly<{
      applicationId: string
      pqcReleaseWorkTaskId: string
      expectedVersion: number
      actorId: string
      scopeKey: string
      session: ReturnType<typeof approvalInvalidation.syncSession>
      idempotencyKey: string
      approvalOpinion: string | undefined
      payloadHash: string
      event: ReturnType<typeof approvalInvalidation.captureEdhrSuccess>
    }>>
  }
}
if (!releaseRequestOwner.pqcReleaseRequests) {
  releaseRequestOwner.pqcReleaseRequests = {
    keys: new Map(), states: new Map(), requests: new Map()
  }
}
const releaseIdempotencyKeys = releaseRequestOwner.pqcReleaseRequests.keys
const releaseRequestStates = releaseRequestOwner.pqcReleaseRequests.states
let listRequestSequence = 0

const queryParams = reactive({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  workOrderCode: typeof route.query.workOrderCode === 'string' ? route.query.workOrderCode : '',
  batchCode: ''
})

const releaseForm = reactive({
  signaturePassword: '',
  approvalOpinion: ''
})

const formatDateTime = (value?: string | number) => formatEdhrDateTime(value)

const resolveErrorMessage = (error: unknown, fallback: string) => {
  const responseMessage =
    (error as any)?.response?.data?.msg || (error as any)?.response?.data?.message
  if (typeof responseMessage === 'string' && responseMessage.trim()) return toChineseErrorMessage(responseMessage)
  if (error instanceof Error && error.message.trim()) return toChineseErrorMessage(error.message)
  return fallback
}

const getList = async (
  isCurrent: () => boolean = () => true,
  exactContext?: PqcReleaseRouteContext
) => {
  const requestId = ++listRequestSequence
  pendingCount.value = undefined
  const contextKey = JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath])
  const current = () => requestId === listRequestSequence && isCurrent() && contextKey === JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath])
  loading.value = true
  loadError.value = ''
  try {
    const data = await getPqcProductionReleasePage({
      includeReleaseRehearsals: activeView.value === PQC_RELEASE_VIEW_PENDING,
      listFilters: queryParams.listFilters,
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize,
      viewStatus: activeView.value,
      applicationId: exactContext?.applicationId,
      pqcReleaseWorkTaskId: exactContext?.pqcReleaseWorkTaskId,
      workOrderCode: queryParams.workOrderCode.trim() || undefined,
      batchCode: queryParams.batchCode.trim() || undefined
    }, { ignoreErrorMessage: true, isRequestContextCurrent: current })
    if (!current()) return false
    // Exact identity is required when opening a task, not when browsing another list tab.
    if (exactContext && (
      data.list?.length !== 1 || data.total !== 1 ||
      String(data.list[0].applicationId) !== exactContext.applicationId ||
      String(data.list[0].pqcReleaseWorkTaskId) !== exactContext.pqcReleaseWorkTaskId
    )) {
      throw new Error('未查询到唯一匹配当前申请和工作任务的生产放行记录。')
    }
    if (exactContext && data.list[0].viewStatus === 'SIGNATURE_FLOW_COMPLETED') {
      await handleDetailBack()
      return false
    }
    list.value = data.list || []
    total.value = data.total || 0
    if (!exactContext && activeView.value !== PQC_RELEASE_VIEW_PENDING) {
      void getPqcProductionReleasePage({ pageNo: 1, pageSize: 1, viewStatus: PQC_RELEASE_VIEW_PENDING, includeReleaseRehearsals: true },
        { ignoreErrorMessage: true, isRequestContextCurrent: current }).then(page => {
          if (current()) pendingCount.value = page.total
        }).catch(error => {
          if (current()) message.error(resolveErrorMessage(error, '待放行数量加载失败'))
        })
    }
    return true
  } catch (error) {
    if (!current()) return false
    list.value = []
    total.value = 0
    loadError.value = resolveErrorMessage(error, 'PQC生产放行列表加载失败。')
    throw error
  } finally {
    if (current()) loading.value = false
  }
}

type PqcReleaseRouteContext = { applicationId: string; pqcReleaseWorkTaskId: string }
let pqcReleaseRouteGeneration = 0
let listReturnState: { session: string; query: typeof queryParams; view: typeof activeView.value } | undefined

const readPqcReleaseRouteContext = (): PqcReleaseRouteContext | undefined => {
  const mode = route.query.releaseMode
  if (mode !== undefined && mode !== 'detail' && mode !== 'approval') {
    throw new Error('生产放行展示模式必须为唯一的 detail 或 approval。')
  }
  const applicationId = route.query.applicationId
  const workTaskId = route.query.workTaskId
  if (applicationId === undefined && workTaskId === undefined && mode === undefined) return undefined
  if (typeof applicationId !== 'string' || !/^[1-9]\d*$/.test(applicationId) ||
    typeof workTaskId !== 'string' || !/^[1-9]\d*$/.test(workTaskId)) {
    throw new Error('生产放行入口必须提供唯一且精确的申请和工作任务编号。')
  }
  return { applicationId, pqcReleaseWorkTaskId: workTaskId }
}

const clearOrderDetail = () => {
  detailRequestSequence++
  detailVisible.value = false
  detailLoading.value = false
  detailError.value = ''
  detailRow.value = undefined
  detailApplicationId.value = undefined
  detailReadOnly.value = false
  rejectedDecision.value = undefined
  orderDetail.value = undefined
}

const isExactPositiveId = (value: unknown) =>
  (typeof value === 'string' && /^[1-9]\d*$/.test(value)) ||
  (typeof value === 'number' && Number.isSafeInteger(value) && value > 0)

const isFormalSignedTime = (value: unknown) =>
  (typeof value === 'number' && Number.isSafeInteger(value) && value > 0) ||
  (typeof value === 'string' && value.trim() !== '' && Number.isFinite(Date.parse(value)))

const requirePqcReleaseAuthority = (
  result: MesPqcProductionReleaseDecisionRespVO,
  context: PqcReleaseRouteContext
) => {
  if (!result || !isExactPositiveId(result.applicationId) || !isExactPositiveId(result.pqcReleaseWorkTaskId) ||
    String(result.applicationId) !== context.applicationId || String(result.pqcReleaseWorkTaskId) !== context.pqcReleaseWorkTaskId) {
    throw new Error('正式生产放行回执与当前申请或工作任务不一致。')
  }
  if (result.status === 'PQC_RELEASE_WITHDRAWN') {
    throw new Error('该订单已撤销完工，本次放行申请已取消。请刷新待放行列表。')
  }
  if (result.status === 'PQC_RELEASE_PENDING' && result.decision == null) return 'PENDING'
  // The persisted rejection receipt has no production approval signature.
  if (result.decision === 'REJECT') {
    if (result.status !== 'PQC_RELEASE_REJECTED' || !result.rejectReason?.trim() ||
      !isExactPositiveId(result.decidedBy) ||
      (result.batchExecutionId != null && !isExactPositiveId(result.batchExecutionId)) ||
      !isFormalSignedTime(result.decidedAt) || !Number.isSafeInteger(result.version) || result.version <= 0) {
      throw new Error('当前任务缺少完整且一致的生产放行驳回回执。')
    }
    return 'REJECTED'
  }
  if (result.decision !== 'APPROVE' || !['REPORT_UPLOAD_PENDING', 'MANAGER_RELEASE_PENDING', 'RELEASED', 'PQC_APPROVAL_REVOKED'].includes(result.status) ||
    !isExactPositiveId(result.signatureId) || !isExactPositiveId(result.decidedBy) || !isExactPositiveId(result.batchExecutionId) ||
    !isFormalSignedTime(result.decidedAt) || !Number.isSafeInteger(result.version) || result.version <= 0 ||
    !/^[a-f0-9]{64}$/.test(result.sourceSnapshotHash)) {
    throw new Error('当前任务缺少完整且已签署的生产放行批准回执。')
  }
  return 'APPROVED'
}

const requireCompletedPqcReleaseDetail = (
  result: Awaited<ReturnType<typeof getPqcProductionReleaseOrderDetail>>,
  decision: MesPqcProductionReleaseDecisionRespVO
) => {
  const summary = result?.detail?.pqcProductionRelease
  const signature = summary?.signature
  const verification = signature?.verification
  const exactId = (value: unknown) => isExactPositiveId(value) && BigInt(String(value)) <= 9223372036854775807n
  if (!exactId(result?.detail?.activeOrderId) || !exactId(result?.detail?.workOrderId) ||
    summary?.status !== decision.status || !exactId(signature?.signatureId) ||
    String(signature?.signatureId) !== String(decision.signatureId) || signature?.role !== 'PQC_RELEASE' ||
    !verification || !exactId(verification.signatureId) ||
    String(verification.signatureId) !== String(signature.signatureId)) {
    throw new Error('放行详情中的签名与放行结果记录不一致，无法展示详情。请联系管理员核查。')
  }
  const dimensions = [verification.digestStatus, verification.timeConsistencyStatus, verification.auditBindingStatus]
  const auditDisabled = verification.auditBindingStatus === 'DEVELOPMENT_DISABLED'
  // Match ElectronicSignatureVerificationDTO.overallStatus for all supported evidence versions.
  const overall = dimensions.includes('MISMATCH') ? 'MISMATCH'
    : verification.digestStatus === 'CONSISTENT' && verification.timeConsistencyStatus === 'CONSISTENT' &&
      (verification.auditBindingStatus === 'CONSISTENT' || auditDisabled) ? 'VALID' : 'INCOMPLETE'
  if ([verification.digestStatus, verification.timeConsistencyStatus].some((status) => !['CONSISTENT', 'MISSING', 'MISMATCH'].includes(status)) ||
    !['CONSISTENT', 'MISSING', 'MISMATCH', 'DEVELOPMENT_DISABLED'].includes(verification.auditBindingStatus) ||
    !Array.isArray(verification.reasonCodes) ||
    (auditDisabled && !verification.reasonCodes.includes('GXP_AUDIT_DEVELOPMENT_DISABLED')) ||
    overall !== verification.verificationStatus || verification.verificationScope !== 'LOCAL_DIGEST_TIME_AND_CREATION_AUDIT' ||
    verification.timeTrustStatus !== 'NOT_BOUND' || !['SERVER_CLOCK', 'UNKNOWN'].includes(verification.timeSource) ||
    !['V1', 'V2', 'UNSUPPORTED'].includes(verification.evidenceFormatVersion) ||
    !isFormalSignedTime(verification.verifiedAt) ||
    (verification.digestStatus === 'CONSISTENT' && (!verification.storedContentHash || !verification.storedEvidenceHash ||
      verification.storedContentHash !== verification.calculatedContentHash || verification.storedEvidenceHash !== verification.calculatedEvidenceHash)) ||
    (verification.timeConsistencyStatus === 'CONSISTENT' && verification.timeSource !== 'SERVER_CLOCK') ||
    (verification.timeConsistencyStatus === 'CONSISTENT' && !isFormalSignedTime(signature.signedAt)) ||
    (verification.evidenceFormatVersion === 'UNSUPPORTED' && verification.digestStatus !== 'MISMATCH') ||
    !['VERIFIED_SNAPSHOT', 'NOT_RECORDED', 'UNVERIFIED_SNAPSHOT'].includes(signature.signerNameStatus || '') ||
    (signature.signerNameStatus === 'VERIFIED_SNAPSHOT' && (overall !== 'VALID' || !signature.signerName?.trim())) ||
    (signature.signerNameStatus === 'UNVERIFIED_SNAPSHOT' && (overall === 'VALID' || signature.signerName !== '签时姓名未核验')) ||
    (signature.signerNameStatus === 'NOT_RECORDED' && signature.signerName !== '未记录')) {
    throw new Error('放行详情中的签名核验信息或签署人姓名不一致，无法展示可信的签名结果。请联系管理员核查。')
  }
}

const openCompletedPqcReleaseDetail = async (
  context: PqcReleaseRouteContext,
  decision: MesPqcProductionReleaseDecisionRespVO,
  isCurrent: () => boolean,
  readOnly = true
) => {
  detailApplicationId.value = context.applicationId
  detailReadOnly.value = readOnly
  detailVisible.value = true
  detailLoading.value = true
  detailError.value = ''
  try {
    const result = await getPqcProductionReleaseOrderDetail(context.applicationId, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return
    requireCompletedPqcReleaseDetail(result, decision)
    orderDetail.value = result
  } catch (error) {
    if (!isCurrent()) return
    detailError.value = resolveErrorMessage(error, '已办生产放行详情加载失败。')
  } finally {
    if (isCurrent()) detailLoading.value = false
  }
}

const openPqcReleaseFromRoute = async () => {
  const generation = ++pqcReleaseRouteGeneration
  clearOrderDetail()
  const pageContext = JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath])
  const detailSequence = detailRequestSequence
  listRequestSequence++
  let entryListRequestSequence = listRequestSequence
  loading.value = false
  list.value = []
  total.value = 0
  loadError.value = ''
  releaseDialogVisible.value = false
  resetReleaseDialog()
  const dialogGeneration = releaseDialogGeneration
  const isCurrent = () => pageContext === JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath]) && generation === pqcReleaseRouteGeneration && dialogGeneration === releaseDialogGeneration && detailSequence === detailRequestSequence && entryListRequestSequence === listRequestSequence
  queryParams.workOrderCode = typeof route.query.workOrderCode === 'string' ? route.query.workOrderCode : ''
  queryParams.pageNo = 1
  try {
    const context = readPqcReleaseRouteContext()
    if (!context && listReturnState) {
      if (listReturnState.session === approvalInvalidation.syncSession().key) {
        Object.assign(queryParams, listReturnState.query)
        activeView.value = listReturnState.view
      }
      listReturnState = undefined
    }
    if (context) {
      if (!userStore.permissions.has('mes:pro-production-release:query') && !userStore.permissions.has('*:*:*')) {
        throw new Error('当前账号没有生产放行查询权限。')
      }
      loading.value = true
      const canPrepare = route.query.releaseMode !== 'detail' &&
        (userStore.permissions.has('mes:pro-production-release:pqc-approve') || userStore.permissions.has('*:*:*'))
      const decision = await getPqcProductionRelease(context.applicationId, {
        prepareWorkTaskId: canPrepare ? context.pqcReleaseWorkTaskId : undefined,
        ignoreErrorMessage: true, isRequestContextCurrent: isCurrent
      })
      if (!isCurrent()) return
      const state = requirePqcReleaseAuthority(decision, context)
      if (state === 'REJECTED') {
        detailApplicationId.value = context.applicationId
        detailReadOnly.value = true
        rejectedDecision.value = decision
        detailVisible.value = true
        return
      }
      if (state === 'APPROVED') {
        loading.value = false
        await openCompletedPqcReleaseDetail(context, decision, isCurrent,
          decision.status === 'PQC_APPROVAL_REVOKED' || route.query.releaseMode !== 'detail')
        return
      }
      if (route.query.releaseMode === 'detail') {
        await loadActiveOrderDetail(context.applicationId)
        return
      }
      activeView.value = PQC_RELEASE_VIEW_PENDING
    }
    // A subsequent user query cancels this automatic task entry, including late failures.
    entryListRequestSequence = listRequestSequence + 1
    if (!await getList(isCurrent, context)) return
    if (!isCurrent() || loadError.value || !context) return
    const row = list.value[0]
    if (!row || row.viewStatus !== PQC_RELEASE_VIEW_PENDING ||
      row.applicationStatus !== 'PQC_RELEASE_PENDING') {
      throw new Error(row?.approvalBlockerReason || '当前生产放行申请不符合待放行任务状态。')
    }
    // QA review is a valid pending display state, but cannot open ordinary approval.
    if (row.underReview) return
    // A configuration blocker keeps the real pending record visible with its disabled action.
    if (row.approvalReady === false) return
    if (!userStore.permissions.has('mes:pro-production-release:pqc-approve') && !userStore.permissions.has('*:*:*')) {
      return
    }
    if (row.signatureFlow) {
      const flow = productionRehearsal([row.signatureFlow], row)
      if (!flow) throw new Error('签署对象与当前申请不一致，请刷新。')
      if (flow.productionSignatureId) {
        await handleDetailBack()
        return
      }
    }
    openReleaseDialog({ ...row })
  } catch (error) {
    if (!isCurrent()) return
    list.value = []
    total.value = 0
    loadError.value = resolveErrorMessage(error, '生产放行待办加载失败。')
  } finally {
    if (isCurrent()) loading.value = false
  }
}

watch(
  () => route.fullPath,
  () => { invalidatePqcReleasePage(); void openPqcReleaseFromRoute() },
  { flush: 'sync' }
)

const handleDetailBack = async () => {
  const query = { ...route.query }
  const hasSelection = ['applicationId', 'workTaskId', 'releaseMode'].some(key => key in query)
  delete query.applicationId
  delete query.workTaskId
  delete query.releaseMode
  if (hasSelection) {
    try {
      // The route watcher invalidates outstanding detail requests and reloads the list.
      const failure = await router.replace({ query })
      if (failure) message.error('返回列表未完成，请重试。')
    } catch (error) {
      message.error(resolveErrorMessage(error, '返回列表失败。'))
    }
    return
  }
  clearOrderDetail()
  await openPqcReleaseFromRoute()
}
const canRevoke = (row: MesPqcProductionReleasePageItemRespVO) =>
  !row.signatureFlow && !row.underReview && isExactPositiveId(row.decidedBy) &&
  String(row.decidedBy) === String(userStore.getUser.id) &&
  ['REPORT_UPLOAD_PENDING', 'MANAGER_RELEASE_PENDING'].includes(row.applicationStatus)

const openRevocation = (row: MesPqcProductionReleasePageItemRespVO) => {
  revokeRow.value = row
  revokeReason.value = ''
  revokeError.value = ''
  revokeVisible.value = true
}

const submitRevocation = async () => {
  const row = revokeRow.value
  if (!row || !canRevoke(row) || revoking.value) return
  const reason = revokeReason.value.trim()
  if (!reason || revokeReason.value.length > 200) {
    revokeError.value = '请填写撤销原因，最多200字'
    return
  }
  const session = approvalInvalidation.syncSession()
  const current = () => revokeRow.value === row && approvalInvalidation.isCurrent(session.key)
  const event = approvalInvalidation.captureEdhrSuccess({
    sourceTaskType: 'EDHR_WORK_TASK', sourceTaskId: String(row.pqcReleaseWorkTaskId)
  })
  revoking.value = true
  try {
    const nextId = await revokePqcProductionRelease({
      applicationId: String(row.applicationId),
      pqcReleaseWorkTaskId: String(row.pqcReleaseWorkTaskId),
      expectedVersion: row.version,
      reason
    }, current)
    if (!current()) return
    if (!isExactPositiveId(nextId) || String(nextId) === String(row.applicationId)) {
      throw new Error('未确认新的待放行申请，请刷新列表核对')
    }
    approvalInvalidation.publishEdhrSuccess(event)
    revokeVisible.value = false
    message.success(`已撤销生产放行，新申请 ${nextId} 已转入待放行`)
    activeView.value = PQC_RELEASE_VIEW_PENDING
    queryParams.pageNo = 1
    await getList()
  } catch (error) {
    if (current()) revokeError.value = resolveErrorMessage(error, '未确认撤销结果，请刷新列表核对')
  } finally {
    if (current()) revoking.value = false
  }
}

const handleTabChange = () => {
  queryParams.pageNo = 1
  getList()
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.pageNo = 1
  queryParams.workOrderCode = ''
  queryParams.batchCode = ''
  getList()
}

const resolveStatusLabel = (row: MesPqcProductionReleasePageItemRespVO) => {
  if (row.underReview && row.viewStatus === PQC_RELEASE_VIEW_PENDING) return '评审中'
  if (
    row.viewStatus === PQC_RELEASE_VIEW_PENDING &&
    row.nonconformanceDisposition === 'concession_release'
  ) {
    return '待让步签字'
  }
  return {
    PQC_APPROVAL_REVOKED: '已撤销生产放行',
    SIGNATURE_FLOW_COMPLETED: '流程结束',
    [PQC_RELEASE_VIEW_PENDING]: '待放行',
    [PQC_RELEASE_VIEW_RELEASED]: '已放行',
    [PQC_RELEASE_VIEW_VOIDED]: '已作废',
    [PQC_RELEASE_VIEW_REWORKED]: '已返工',
    [PQC_RELEASE_VIEW_CONCESSION_RELEASED]: '已让步放行'
  }[row.viewStatus]
}

const resolveStatusTagType = (row: MesPqcProductionReleasePageItemRespVO) => {
  if (row.underReview && row.viewStatus === PQC_RELEASE_VIEW_PENDING) return 'warning'
  if (
    row.viewStatus === PQC_RELEASE_VIEW_RELEASED ||
    row.viewStatus === PQC_RELEASE_VIEW_CONCESSION_RELEASED
  ) {
    return 'success'
  }
  if (row.viewStatus === PQC_RELEASE_VIEW_VOIDED || row.viewStatus === 'PQC_APPROVAL_REVOKED') return 'info'
  if (row.viewStatus === PQC_RELEASE_VIEW_REWORKED) return 'warning'
  return 'primary'
}

let releaseDialogGeneration = 0
const beforeReleaseDialogClose = (done: () => void) => {
  if (!releaseSubmitting.value) done()
}
const releaseRequestScopeKey = (row: MesPqcProductionReleasePageItemRespVO) =>
  JSON.stringify([approvalInvalidation.syncSession().key, row.applicationId, row.pqcReleaseWorkTaskId])

const captureReleaseContext = () => {
  const generation = releaseDialogGeneration
  const key = JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath, selectedRow.value?.applicationId, selectedRow.value?.pqcReleaseWorkTaskId, selectedRow.value?.version])
  return () => releaseDialogVisible.value && generation === releaseDialogGeneration &&
    key === JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath, selectedRow.value?.applicationId, selectedRow.value?.pqcReleaseWorkTaskId, selectedRow.value?.version])
}
const invalidatePqcReleasePage = () => {
  revokeVisible.value = false
  revokeRow.value = undefined
  revoking.value = false
  selectionNavigationGeneration++
  selectionNavigationPending = false
  pqcReleaseRouteGeneration++
  listRequestSequence++
  loading.value = false
  loadError.value = ''
  list.value = []
  total.value = 0
  releaseDialogVisible.value = false
  resetReleaseDialog()
  clearOrderDetail()
}
watch(releaseDialogVisible, (visible) => {
  if (!visible) resetReleaseDialog()
}, { flush: 'sync' })
watch(() => approvalInvalidation.syncSession().key, () => {
  invalidatePqcReleasePage()
  void openPqcReleaseFromRoute()
}, { flush: 'sync' })
onBeforeUnmount(invalidatePqcReleasePage)
onDeactivated(invalidatePqcReleasePage)

let selectionNavigationGeneration = 0
let selectionNavigationPending = false
const navigatePqcReleaseSelection = (row: MesPqcProductionReleasePageItemRespVO, mode: 'detail' | 'approval') => {
  const sameSelection = String(route.query.applicationId) === String(row.applicationId) &&
    String(route.query.workTaskId) === String(row.pqcReleaseWorkTaskId) &&
    (route.query.releaseMode === 'detail' ? 'detail' : 'approval') === mode
  if (sameSelection && !selectionNavigationPending) return false
  if (!route.query.applicationId && !route.query.workTaskId && !selectionNavigationPending) {
    listReturnState = { session: approvalInvalidation.syncSession().key, query: { ...queryParams }, view: activeView.value }
  }
  const generation = ++selectionNavigationGeneration
  const origin = JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath])
  const current = () => generation === selectionNavigationGeneration && origin === JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath])
  selectionNavigationPending = true
  void router.replace({ query: sameSelection ? { ...route.query } : { ...route.query, applicationId: String(row.applicationId),
    workTaskId: String(row.pqcReleaseWorkTaskId), releaseMode: mode } }).then(failure => {
    if (failure && failure.type !== 16 && current()) message.error('页面定位切换未完成，请重新选择。')
  }).catch(error => { if (current()) message.error(resolveErrorMessage(error, '页面定位切换失败。')) }).finally(() => {
    if (generation === selectionNavigationGeneration) selectionNavigationPending = false
  })
  return !sameSelection
}

const selectReleaseForApproval = (row: MesPqcProductionReleasePageItemRespVO) => {
  // Reopening the same route still needs a fresh, task-bound decision, not the list row.
  if (!navigatePqcReleaseSelection(row, 'approval')) void openPqcReleaseFromRoute()
}

const openReleaseDialog = (row: MesPqcProductionReleasePageItemRespVO) => {
  resetReleaseDialog()
  selectedRow.value = row
  releaseError.value = ''
  releaseResult.value = undefined
  releaseOutcomeUncertain.value = releaseRequestStates.has(releaseRequestScopeKey(row))
  if (releaseOutcomeUncertain.value) releaseError.value = '本次申请已提交或结果尚未确认，请勿重复提交。请刷新查看放行结果；仍无法确认时，请联系管理员。'
  releaseForm.signaturePassword = ''
  releaseForm.approvalOpinion = ''
  releaseDialogVisible.value = true
}

const resetReleaseDialog = () => {
  releaseDialogGeneration++
  releaseSubmitting.value = false
  releaseForm.signaturePassword = ''
  releaseForm.approvalOpinion = ''
  releaseError.value = ''
  releaseResult.value = undefined
  releaseOutcomeUncertain.value = false
  selectedRow.value = undefined
}

const getOrCreateReleaseIdempotencyKey = (scopeKey: string, applicationId: string) => {
  const existingKey = releaseIdempotencyKeys.get(scopeKey)
  if (existingKey) return existingKey
  const key = `pqc-release-${applicationId}-${createSecureUuid()}`
  releaseIdempotencyKeys.set(scopeKey, key)
  return key
}

const isReleaseTransportTimeout = (error: unknown) => {
  if (!error || typeof error !== 'object') return false
  const candidate = error as { isAxiosError?: unknown; code?: unknown; request?: unknown; response?: unknown }
  return candidate.isAxiosError === true && candidate.request != null && candidate.response == null &&
    (candidate.code === 'ECONNABORTED' || candidate.code === 'ETIMEDOUT')
}

// Matches MesReleaseFlowIdempotency.payloadHash: signed big-endian length + UTF-8, null length -1.
const pqcReleasePayloadHash = async (parts: ReadonlyArray<string | null>) => {
  const encoder = new TextEncoder()
  const encoded = parts.map(part => part === null ? null : encoder.encode(part))
  const bytes = new Uint8Array(encoded.reduce((total, part) => total + 4 + (part?.length ?? 0), 0))
  const view = new DataView(bytes.buffer)
  let offset = 0
  for (const part of encoded) {
    view.setInt32(offset, part === null ? -1 : part.length, false)
    offset += 4
    if (part !== null) { bytes.set(part, offset); offset += part.length }
  }
  return CryptoJS.SHA256(CryptoJS.lib.WordArray.create(bytes)).toString(CryptoJS.enc.Hex)
}

const signedDecisionHash = (request: ReturnType<typeof freezeReleaseRequest>, completedAt?: string) =>
  pqcReleasePayloadHash(['APPROVE', request.applicationId, request.pqcReleaseWorkTaskId,
    String(request.expectedVersion), request.actorId, request.approvalOpinion ?? null,
    ...(completedAt === undefined ? [] : [completedAt, 'Asia/Shanghai'])])

const freezeReleaseRequest = (row: MesPqcProductionReleasePageItemRespVO) => {
  const session = approvalInvalidation.syncSession()
  if (!isExactPositiveId(row.applicationId) || !isExactPositiveId(row.pqcReleaseWorkTaskId) ||
    !isExactPositiveId(session.loginUserId) || !Number.isSafeInteger(row.version) || row.version <= 0) {
    throw new Error('生产放行缺少精确申请、任务、账号或正式版本身份。')
  }
  const scopeKey = releaseRequestScopeKey(row)
  return Object.freeze({
    applicationId: String(row.applicationId), pqcReleaseWorkTaskId: String(row.pqcReleaseWorkTaskId),
    expectedVersion: row.version, actorId: session.loginUserId, scopeKey, session,
    idempotencyKey: getOrCreateReleaseIdempotencyKey(scopeKey, row.applicationId),
    signaturePassword: releaseForm.signaturePassword,
    approvalOpinion: releaseForm.approvalOpinion.trim() || undefined,
    event: approvalInvalidation.captureEdhrSuccess({ sourceTaskType: 'EDHR_WORK_TASK', sourceTaskId: String(row.pqcReleaseWorkTaskId) })
  })
}

type FrozenPqcReleaseRequest = ReturnType<typeof freezeReleaseRequest> & { payloadHash: string }

const confirmedReleaseRejection = (error: unknown, request: FrozenPqcReleaseRequest): string | undefined => {
  const failure = (error as any)?.details
  const receipt = failure?.rejectedDecision
  const blockers = failure?.blockers
  if (!receipt || !['NOT_STARTED', 'ROLLED_BACK'].includes(receipt.outcome) || receipt.applicationId !== request.applicationId ||
    receipt.workTaskId !== request.pqcReleaseWorkTaskId || receipt.actorId !== request.actorId ||
    receipt.expectedVersion !== request.expectedVersion || receipt.idempotencyKey !== request.idempotencyKey ||
    receipt.payloadHash !== request.payloadHash || !Array.isArray(blockers) || blockers.length !== 1 ||
    typeof blockers[0]?.blockerType !== 'string' || !blockers[0].blockerType.trim() ||
    typeof blockers[0]?.reason !== 'string' || !blockers[0].reason.trim()) return
  if (receipt.outcome === 'NOT_STARTED') {
    if (blockers[0].blockerType !== 'SIGNATURE_AUTHENTICATION_FAILED') return
    return `${blockers[0].reason}。本次未提交放行，请更正后重新签名提交。`
  }
  if (blockers[0].blockerType === 'PQC_RELEASE_LOCK_CONFLICT') {
    return `${blockers[0].reason}。本次放行已回滚，请刷新列表，确认仍待放行后重新签名。`
  }
  return blockers[0].blockerType === 'MANAGEMENT_REPRESENTATIVE_ROLE_REQUIRED'
    ? `${blockers[0].reason}。请为管理者代表角色分配启用账号后重新放行。`
    : `${blockers[0].reason}。本次放行已回滚，请更正后重新签名提交。`
}

const assertReleasedReceipt = (result: MesPqcProductionReleaseDecisionRespVO, request: FrozenPqcReleaseRequest) => {
  if (result.status === 'PQC_APPROVAL_REVOKED' || requirePqcReleaseAuthority(result, request) !== 'APPROVED' ||
    result.decisionIdempotencyKey !== request.idempotencyKey ||
    !/^[a-f0-9]{64}$/.test(result.decisionPayloadHash ?? '') || result.decisionPayloadHash !== request.payloadHash ||
    String(result.decidedBy) !== request.actorId) {
    throw new Error('正式决策回执缺少本次申请、任务、操作者、请求键或载荷关联；不能确认本次放行成功。')
  }
  const decisionVersion = request.expectedVersion + 2
  if (!Number.isSafeInteger(decisionVersion) || result.version !== decisionVersion) {
    throw new Error('正式决策回执版本与本次申请的生产放行版本不一致；不能确认本次放行成功。')
  }
}

const confirmReleasedReceipt = (result: MesPqcProductionReleaseDecisionRespVO, request: FrozenPqcReleaseRequest) => {
  assertReleasedReceipt(result, request)
  if (releaseRequestStates.get(request.scopeKey) === 'CONFIRMED') return
  releaseRequestStates.set(request.scopeKey, 'CONFIRMED')
  releaseIdempotencyKeys.delete(request.scopeKey)
  // Formal success belongs to the verified original request, even after this UI leaves.
  approvalInvalidation.publishEdhrSuccess(request.event)
}

const applyReleaseSuccess = async (
  _row: MesPqcProductionReleasePageItemRespVO,
  result: MesPqcProductionReleaseDecisionRespVO,
  request: FrozenPqcReleaseRequest,
  recovered: boolean,
  isCurrent: () => boolean
) => {
  if (!isCurrent()) return
  releaseIdempotencyKeys.delete(request.scopeKey)
  releaseForm.signaturePassword = ''
  releaseOutcomeUncertain.value = false
  releaseResult.value = result
  activeView.value = PQC_RELEASE_VIEW_COMPLETED
  queryParams.pageNo = 1
  recovered ? message.warning('正式回执已确认本次生产放行完成') : message.success('生产放行完成')
  try {
    await getList(isCurrent)
  } catch (error) {
    if (!isCurrent()) return
    releaseError.value = `生产放行已成功，列表刷新失败：${resolveErrorMessage(error, '请刷新查看最新放行结果。')}`
    message.warning(releaseError.value.split('\n诊断信息：')[0])
  }
}

const recoverUncertainRelease = async (
  request: FrozenPqcReleaseRequest,
  writeError: unknown,
  isCurrent: () => boolean
): Promise<MesPqcProductionReleaseDecisionRespVO | undefined> => {
  if (!isReleaseTransportTimeout(writeError)) {
    throw new Error('当前错误不符合无服务端响应的传输超时回执恢复条件。')
  }
  try {
    const receipt = await getPqcProductionRelease(request.applicationId, {
      ignoreErrorMessage: true,
      isRequestContextCurrent: isCurrent,
      isSuccessReceiptContextCurrent: () => approvalInvalidation.isCurrent(request.session.key)
    })
    confirmReleasedReceipt(receipt, request)
    return receipt
  } catch (receiptError) {
    if (!isCurrent()) return
    releaseForm.signaturePassword = ''
    releaseOutcomeUncertain.value = true
    releaseError.value = `暂时无法确认生产放行结果，请勿重复提交。请刷新查看放行结果；仍无法确认时，请联系管理员核查。\n诊断信息：` +
      `提交请求：${resolveErrorMessage(writeError, '响应异常')}\n结果查询：${resolveErrorMessage(receiptError, '查询失败')}`
    return
  }
}

const submitRelease = async () => {
  const row = selectedRow.value
  if (!row || !releaseDialogVisible.value || releaseSubmitting.value || releaseOutcomeUncertain.value ||
    releaseRequestStates.has(releaseRequestScopeKey(row))) return
  const isCurrent = captureReleaseContext()
  const signaturePassword = releaseForm.signaturePassword
  if (!signaturePassword) {
    releaseError.value = '电子签名凭据不能为空。'
    return
  }
  if (row.signatureFlow) {
    releaseSubmitting.value = true
    releaseError.value = ''
    try {
      await signRehearsal('pqc', row.signatureFlow, signaturePassword, releaseForm.approvalOpinion.trim(), isCurrent, releaseFields.capture())
    } catch (error) {
      if (isCurrent()) {
        releaseForm.signaturePassword = ''
        releaseSubmitting.value = false
        releaseOutcomeUncertain.value = true
        releaseError.value = resolveErrorMessage(error, '未确认生产签名。') + ' 请刷新列表核对后再操作。'
      }
      return
    }
    if (!isCurrent()) return
    releaseForm.signaturePassword = ''
    releaseSubmitting.value = false
    releaseDialogVisible.value = false
    message.success('生产签名完成，已转入上市放行')
    await handleDetailBack()
    return
  }
  const scopeKey = releaseRequestScopeKey(row)
  releaseRequestStates.set(scopeKey, 'WRITING')
  let frozen: ReturnType<typeof freezeReleaseRequest>
  let fields: ReturnType<typeof releaseFields.capture>
  try {
    fields = releaseFields.capture()
    frozen = freezeReleaseRequest(row)
  }
  catch (error) {
    releaseRequestStates.delete(scopeKey)
    if (isCurrent()) releaseError.value = resolveErrorMessage(error, '正式来源身份无效。')
    return
  }
  releaseSubmitting.value = true
  releaseError.value = ''
  let request: FrozenPqcReleaseRequest
  try {
    const payloadHash = await signedDecisionHash(frozen, fields.signatureBusinessOccurredAt)
    if (!isCurrent()) { releaseRequestStates.delete(frozen.scopeKey); return }
    request = Object.freeze({ ...frozen, payloadHash })
    // Preserve receipt identity across remounts without retaining the signature password.
    const { signaturePassword: _signaturePassword, ...receiptIdentity } = request
    releaseRequestOwner.pqcReleaseRequests!.requests.set(request.scopeKey, Object.freeze(receiptIdentity))
  } catch (error) {
    releaseRequestStates.delete(frozen.scopeKey)
    if (isCurrent()) { releaseSubmitting.value = false; releaseError.value = resolveErrorMessage(error, '请求载荷计算失败。') }
    return
  }
  let result: MesPqcProductionReleaseDecisionRespVO
  let recovered = false
  try {
    result = await approvePqcProductionRelease({
      applicationId: request.applicationId, pqcReleaseWorkTaskId: request.pqcReleaseWorkTaskId,
      expectedVersion: request.expectedVersion, idempotencyKey: request.idempotencyKey,
      ...fields, signaturePassword: request.signaturePassword,
      approvalOpinion: request.approvalOpinion
    }, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent , isSuccessReceiptContextCurrent: (() => { const receiptSessionKey = approvalInvalidation.syncSession().key; return () => approvalInvalidation.isCurrent(receiptSessionKey) })()})
    confirmReleasedReceipt(result, request)
  } catch (error) {
    const rejection = confirmedReleaseRejection(error, request)
    if (rejection) {
      releaseRequestStates.delete(request.scopeKey)
      releaseIdempotencyKeys.delete(request.scopeKey)
      releaseRequestOwner.pqcReleaseRequests!.requests.delete(request.scopeKey)
      if (!isCurrent()) return
      releaseForm.signaturePassword = ''
      releaseOutcomeUncertain.value = false
      releaseError.value = rejection
      releaseSubmitting.value = false
      return
    } else if (isReleaseTransportTimeout(error)) {
      releaseRequestStates.set(request.scopeKey, 'UNCERTAIN')
      const receipt = await recoverUncertainRelease(request, error, isCurrent)
      if (!isCurrent()) return
      if (!receipt) { releaseSubmitting.value = false; return }
      result = receipt
      recovered = true
    } else {
      // A response/status/error code is not an authoritative pre-commit rejection receipt.
      releaseRequestStates.set(request.scopeKey, 'UNCERTAIN')
      if (!isCurrent()) return
      releaseForm.signaturePassword = ''
      releaseOutcomeUncertain.value = true
      releaseError.value =
        `暂时无法确认生产放行结果，请勿重复提交。请查看放行结果记录，并联系管理员核查。\n诊断信息：${resolveErrorMessage(error, '响应异常')}`
      releaseSubmitting.value = false
      return
    }
  }
  try {
    await applyReleaseSuccess(row, result, request, recovered, isCurrent)
  } finally {
    if (isCurrent()) releaseSubmitting.value = false
  }
}

const openNonconformanceReview = (row: MesPqcProductionReleasePageItemRespVO) => {
  if (!hasActiveOrderDetail(row)) {
    message.error('缺少正式活跃订单来源，无法发起不合格审查')
    return
  }
  router.push({
    name: 'MesProFeedbackEdhrNonconformanceReview',
    query: {
      activeOrderId: row.activeOrderId,
      autoCreate: '1'
    }
  })
}

const hasActiveOrderDetail = (row: MesPqcProductionReleasePageItemRespVO) =>
  isExactPositiveId(row.activeOrderId) && BigInt(String(row.activeOrderId)) <= 9223372036854775807n

const openActiveOrderDetail = async (row: MesPqcProductionReleasePageItemRespVO) => {
  if (!hasActiveOrderDetail(row)) {
    message.error('缺少正式活跃订单来源，无法查看详情')
    return
  }
  if (navigatePqcReleaseSelection(row, 'detail')) return
  await openPqcReleaseFromRoute()
}

const loadActiveOrderDetail = async (applicationId: string, row?: MesPqcProductionReleasePageItemRespVO) => {
  clearOrderDetail()
  const sequence = detailRequestSequence
  const pageContext = JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath])
  const current = () => sequence === detailRequestSequence && pageContext === JSON.stringify([approvalInvalidation.syncSession().key, route.fullPath])
  listRequestSequence++
  loading.value = false
  detailRow.value = row
  detailApplicationId.value = applicationId
  detailVisible.value = true
  detailLoading.value = true
  detailError.value = ''
  orderDetail.value = undefined
  try {
    const result = await getPqcProductionReleaseOrderDetail(applicationId, { ignoreErrorMessage: true, isRequestContextCurrent: current })
    if (!current()) return
    orderDetail.value = result
  } catch (error) {
    if (!current()) return
    detailError.value = resolveErrorMessage(error, '订单详情加载失败')
  } finally {
    if (current()) detailLoading.value = false
  }
}

const retryOrderDetail = () => {
  if (detailReadOnly.value) void openPqcReleaseFromRoute()
  else if (detailRow.value) void openActiveOrderDetail(detailRow.value)
  else if (route.query.releaseMode === 'detail') void openPqcReleaseFromRoute()
}

onMounted(() => openPqcReleaseFromRoute())

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'releaseStatusDisplay',
    label: activeView.value !== PQC_RELEASE_VIEW_PENDING ? '放行结果' : '状态',
    type: 'text',
    getValue: (row) => [resolveStatusLabel(row), row.underReview ? 'QA评审中' : ''].join(' ')
  },
  {
    key: 'workOrderCode',
    label: '生产对象',
    type: 'text',
    getValue: (row) => [row.workOrderCode || '--', row.batchCode || '--'].join(' ')
  },
  {
    key: 'applicationId',
    label: '申请',
    type: 'text',
    getValue: (row) => [row.applicationId, formatDateTime(row.appliedAt)].join(' ')
  },
  {
    key: 'nonconformanceReason',
    label: '处置信息',
    type: 'text',
    getValue: (row) =>
      [
        row.nonconformanceReason,
        formatDateTime(row.nonconformanceClosedAt),
        row.approvalBlockerReason || '放行资料尚未就绪',
        row.approvalBlockerSuggestion
      ].join(' ')
  }
])

const listFilterColumns0 = [
  {
    key: 'workOrderCode',
    label: '生产对象',
    visible: true
  },
  {
    key: 'applicationId',
    label: '申请',
    visible: true
  },
  {
    key: 'nonconformanceReason',
    label: '处置信息',
    visible: true
  }
]

const allColumnDisplayFilters0: ListColumnFilterDefinition[] = [
  {
    key: 'workOrderCode',
    label: '生产对象',
    type: 'text',
    getValue: (row) => [row.workOrderCode || '--', row.batchCode || '--'].join(' ')
  },
  {
    key: 'applicationId',
    label: '申请',
    type: 'text',
    getValue: (row) => [row.applicationId, formatDateTime(row.appliedAt)].join(' ')
  },
  {
    key: 'nonconformanceReason',
    label: '处置信息',
    type: 'text',
    getValue: (row) =>
      [
        row.nonconformanceReason,
        formatDateTime(row.nonconformanceClosedAt),
        row.approvalBlockerReason || '放行资料尚未就绪',
        row.approvalBlockerSuggestion
      ].join(' ')
  }
]
</script>

<style scoped>
.pqc-regulations {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 16px;
  padding: 6px 0 10px;
  color: var(--el-text-color-regular);
}

.pqc-regulations__link {
  text-decoration: underline;
  text-underline-offset: 3px;
}

.pqc-release-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.pqc-release-page__tabs {
  margin-bottom: 0;
}

.pqc-release-page__list :deep(.unified-list-template__filter-panel) {
  flex-direction: row;
  align-items: center;
  overflow-x: auto;
}

.pqc-release-page__list :deep(.unified-list-template__multi-filter) {
  flex: 1 0 280px;
  min-width: 0;
}

.pqc-release-page__list :deep(.table-multi-filter) {
  flex-direction: row;
  align-items: center;
  flex-wrap: nowrap;
}

.pqc-release-page__list :deep(.table-multi-filter__tabs-row) {
  flex: 1 0 240px;
  min-width: 0;
}

.pqc-release-page__list :deep(.table-multi-filter__condition-row),
.pqc-release-page__list :deep(.list-filter-actions) {
  flex-shrink: 0;
  flex-wrap: nowrap;
}

.pqc-release-page__primary {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.pqc-release-page__secondary {
  margin-top: 3px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pqc-release-page__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 16px;
  align-items: center;
  min-height: 32px;
}

.pqc-release-page__actions :deep(.el-button) {
  margin: 0;
}

.pqc-release-dialog {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.pqc-release-dialog__form {
  padding-top: 4px;
}
</style>
