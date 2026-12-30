<template>
  <ContentWrap>
    <div v-loading="loading" class="edhr-domain-trace-detail">
      <div class="edhr-domain-trace-detail__header">
        <div>
          <div class="edhr-domain-trace-detail__title">主数据追溯详情</div>
        </div>
        <div class="edhr-domain-trace-detail__actions">
          <el-button @click="backToPage">
            <Icon icon="ep:arrow-left" class="mr-5px" />
            返回
          </el-button>
          <el-button v-if="checkPermi(['mes:pro-batch-record-execution:query'])" @click="openExecution">执行表单</el-button>
          <span v-else>执行表单</span>
          <el-button
            v-hasPermi="[EDHR_DOMAIN_TRACE_VERIFY_PERMISSION]"
            type="primary"
            :loading="verifyLoading"
            :disabled="!detail"
            @click="handleVerify"
          >
            校验
          </el-button>
        </div>
      </div>

      <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" show-icon />
      <el-alert v-if="verifyError" :title="verifyError" type="error" :closable="false" show-icon />

      <template v-if="detail">
        <el-alert
          v-if="blockedMessage"
          :title="blockedMessage"
          type="error"
          :closable="false"
          show-icon
        />

        <div class="edhr-domain-trace-detail__section">
          <div class="edhr-domain-trace-detail__section-title">追溯摘要</div>
          <div class="edhr-domain-trace-detail__summary-grid">
            <div class="edhr-domain-trace-detail__summary-item">
              <div class="edhr-domain-trace-detail__label">执行记录</div>
              <div class="edhr-domain-trace-detail__value">
                {{ detail.executionCode || detail.executionId || '--' }}
              </div>
            </div>
            <div class="edhr-domain-trace-detail__summary-item">
              <div class="edhr-domain-trace-detail__label">生产信息</div>
              <div class="edhr-domain-trace-detail__value">
                <WorkOrderCodeLink :code="detail.workOrderCode" /> / <ProductionBatchCodeLink :code="detail.batchCode" />
              </div>
            </div>
            <div class="edhr-domain-trace-detail__summary-item">
              <div class="edhr-domain-trace-detail__label">追溯状态</div>
              <div class="edhr-domain-trace-detail__value">
                <el-tag :type="resolveTraceStatusType(detail.status)">
                  {{ resolveTraceStatusLabel(detail.status) }}
                </el-tag>
              </div>
            </div>
            <div class="edhr-domain-trace-detail__summary-item">
              <div class="edhr-domain-trace-detail__label">填写方式</div>
              <div class="edhr-domain-trace-detail__value">
                <el-tag :type="resolveFillCarrierTagType(route.query.fillCarrier)">
                  {{ resolveFillCarrierLabel(route.query.fillCarrier) }}
                </el-tag>
              </div>
            </div>
            <div class="edhr-domain-trace-detail__summary-item">
              <div class="edhr-domain-trace-detail__label">最近校验</div>
              <div class="edhr-domain-trace-detail__value">
                {{ formatEdhrDateTime(detail.verifiedAt, '未校验') }}
              </div>
            </div>
            <div class="edhr-domain-trace-detail__summary-item">
              <div class="edhr-domain-trace-detail__label">阻塞数量</div>
              <div class="edhr-domain-trace-detail__value"
                >{{ resolveBlockerCount(detail) }} 项</div
              >
            </div>
            <div class="edhr-domain-trace-detail__summary-item">
              <div class="edhr-domain-trace-detail__label">追溯项数量</div>
              <div class="edhr-domain-trace-detail__value">{{ resolveItemCount(detail) }} 项</div>
            </div>
            <div class="edhr-domain-trace-detail__summary-item">
              <div class="edhr-domain-trace-detail__label">校验人</div>
              <div class="edhr-domain-trace-detail__value">
                {{ detail.verifiedByName || detail.verifiedBy || '--' }}
              </div>
            </div>
          </div>
        </div>

        <div v-if="detail.nonconformanceReviews?.length" class="edhr-domain-trace-detail__section">
          <div class="edhr-domain-trace-detail__section-title">不合格评审</div>
          <el-table
            :data="detail.nonconformanceReviews"
            border
            :show-overflow-tooltip="true"
            empty-text="暂无不合格评审"
          >
            <el-table-column label="评审单" min-width="210">
              <template #default="{ row }">
                <div class="edhr-domain-trace-detail__strong">{{ row.reviewCode || '--' }}</div>
                <div class="edhr-domain-trace-detail__muted">
                  {{ row.nonconformanceReason || '--' }}
                </div>
              </template>
            </el-table-column>
            <el-table-column label="处置结论" width="150">
              <template #default="{ row }">
                <el-tag :type="resolveNonconformanceDispositionTagType(row.disposition)">
                  {{ resolveNonconformanceDispositionLabel(row.disposition) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="评审信息" min-width="260">
              <template #default="{ row }">
                <div>评审材料：{{ row.reviewMaterialUrl || '--' }}</div>
                <div class="edhr-domain-trace-detail__muted"
                  >评审意见：{{ row.reviewOpinion || '--' }}</div
                >
                <div class="edhr-domain-trace-detail__muted"
                >
                  <SignatureTimeLink v-if="row.qaDispositionSignatureId" :signature-id="row.qaDispositionSignatureId"
                    :completed-at="row.qaCompletedAt" :signed-at="row.qaSignedAt" />
                  <span v-else>{{ row.qaSignature || '--' }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="时间" min-width="220">
              <template #default="{ row }">
                <div>冻结：{{ formatEdhrDateTime(row.frozenAt, '--') }}</div>
                <div
                  v-if="row.disposition === 'concession_release'"
                  class="edhr-domain-trace-detail__muted"
                >
                  解冻：{{ formatEdhrDateTime(row.unfrozenAt, '--') }}
                </div>
                <div v-if="row.disposition === 'rework'" class="edhr-domain-trace-detail__muted">
                  返工：{{ formatEdhrDateTime(row.unfrozenAt, '--') }}
                </div>
                <div v-if="row.disposition === 'void'" class="edhr-domain-trace-detail__muted">
                  作废：{{ formatEdhrDateTime(row.voidedAt, '--') }}
                </div>
              </template>
            </el-table-column>
            <el-table-column label="结果" min-width="220">
              <template #default="{ row }">
                {{ resolveNonconformanceDispositionNote(row.disposition) }}
              </template>
            </el-table-column>
          </el-table>
        </div>

        <el-collapse
          v-model="domainTraceDetailTechnicalEvidenceNames"
          class="edhr-domain-trace-detail__technical-evidence"
        >
          <el-collapse-item title="技术证据" name="technical-evidence">
            <div class="edhr-domain-trace-detail__technical-content">
              <div class="edhr-domain-trace-detail__technical-title">追溯证据</div>
              <div class="edhr-domain-trace-detail__evidence-grid">
                <div class="edhr-domain-trace-detail__evidence-item">
                  <div class="edhr-domain-trace-detail__label">追溯哈希</div>
                  <div class="edhr-domain-trace-detail__value">{{
                    detail.domainTraceHash || '--'
                  }}</div>
                </div>
                <div class="edhr-domain-trace-detail__evidence-item">
                  <div class="edhr-domain-trace-detail__label">快照编号</div>
                  <div class="edhr-domain-trace-detail__value">
                    {{ detail.domainTraceSnapshotId || '--' }}
                  </div>
                </div>
              </div>
            </div>
          </el-collapse-item>
        </el-collapse>

        <div class="edhr-domain-trace-detail__section">
          <div class="edhr-domain-trace-detail__section-title">阻塞原因</div>
          <el-table
            :data="detail.blockers"
            border
            :show-overflow-tooltip="true"
            empty-text="暂无阻塞项"
          >
            <el-table-column label="追溯对象" min-width="220">
              <template #default="{ row }">
                <div class="edhr-domain-trace-detail__strong">{{ traceItemLabel(row.itemType) }}</div>
                <div class="edhr-domain-trace-detail__muted">对象标识：{{ row.itemKey || '未记录' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="技术详情" width="180"><template #default="{ row }"><details style="overflow-wrap: anywhere"><summary>查看原始编码</summary><p>对象类型：{{ row.itemType }}</p><p>阻塞编码：{{ row.blockerCode || '未记录' }}</p><p>原始说明：{{ row.blockerMessage || '未记录' }}</p></details></template></el-table-column>
            <el-table-column label="阻塞说明" min-width="260"><template #default="{ row }">{{ traceBlockerMessage(row) }}</template></el-table-column>
          </el-table>
        </div>

        <div class="edhr-domain-trace-detail__section">
          <div class="edhr-domain-trace-detail__section-title">追溯明细</div>
          <el-table
            :data="detail.items"
            border
            :show-overflow-tooltip="true"
            empty-text="暂无追溯项"
          >
            <el-table-column type="expand" width="44">
              <template #default="{ row }">
                <div class="edhr-domain-trace-detail__evidence">
                  <div class="edhr-domain-trace-detail__evidence-title">追溯项证据</div>
                  <div class="edhr-domain-trace-detail__evidence-grid">
                    <div class="edhr-domain-trace-detail__evidence-item">
                      <div class="edhr-domain-trace-detail__label">对象类型</div>
                      <div class="edhr-domain-trace-detail__value">{{ traceItemLabel(row.itemType) }}</div>
                    </div>
                    <div class="edhr-domain-trace-detail__evidence-item">
                      <div class="edhr-domain-trace-detail__label">对象标识</div>
                      <div class="edhr-domain-trace-detail__value">{{ row.itemKey || '--' }}</div>
                    </div>
                    <div class="edhr-domain-trace-detail__evidence-item">
                      <div class="edhr-domain-trace-detail__label">来源编号</div>
                      <div class="edhr-domain-trace-detail__value">{{ row.sourceId || '--' }}</div>
                    </div>
                    <div class="edhr-domain-trace-detail__evidence-item">
                      <div class="edhr-domain-trace-detail__label">来源版本</div>
                      <div class="edhr-domain-trace-detail__value">{{
                        row.sourceVersion || '--'
                      }}</div>
                    </div>
                    <div
                      class="edhr-domain-trace-detail__evidence-item"
                      style="grid-column: 1 / -1"
                    >
                      <ReadableData
                        title="追溯资料"
                        :source="row.snapshotJson"
                        :checksum="row.snapshotHash"
                      />
                    </div>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="追溯对象" min-width="220">
              <template #default="{ row }">
                <div class="edhr-domain-trace-detail__strong">{{
                  row.itemName || row.itemKey || '--'
                }}</div>
                <div class="edhr-domain-trace-detail__muted">{{ traceItemLabel(row.itemType) }}</div>
              </template>
            </el-table-column>
            <el-table-column label="来源" min-width="220">
              <template #default="{ row }">
                <div>{{ row.sourceCode || row.sourceId || '--' }}</div>
                <div class="edhr-domain-trace-detail__muted">{{ row.sourceVersion || '--' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="130">
              <template #default="{ row }">
                <el-tag :type="resolveItemStatusType(row.status)">
                  {{ resolveItemStatusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="处理结果" min-width="260">
              <template #default="{ row }">
                {{ row.blockerReason || '已匹配主数据来源' }}
              </template>
            </el-table-column>
          </el-table>
        </div>
      </template>

      <el-empty v-else-if="!loadError && !loading" description="暂无主数据追溯详情" />
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import { toChineseErrorMessage } from '@/utils/errorMessage'

import { checkPermi } from '@/utils/permission'
import ProductionBatchCodeLink from '@/components/ProductionBatchCodeLink.vue'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import { traceItemLabel, traceBlockerMessage } from './traceDisplay'
import ReadableData from '@/components/BusinessData/ReadableData.vue'
import {
  EDHR_DOMAIN_TRACE_QUERY_PERMISSION,
  EDHR_DOMAIN_TRACE_STATUS_LABEL_MAP,
  EDHR_DOMAIN_TRACE_STATUS_TAG_TYPE_MAP,
  EDHR_DOMAIN_TRACE_VERIFY_PERMISSION,
  getEdhrDomainTraceDetail,
  verifyEdhrDomainTrace,
  type EdhrDomainTraceDetailRespVO,
  type EdhrDomainTraceItemVO,
  type EdhrDomainTraceStatus
} from '@/api/mes/pro/edhr/domainTrace'
import { hasPermission } from '@/directives/permission/hasPermi'
import { parsePositiveRouteQueryId, sameRouteQueryId } from '@/utils/routeQueryId'
import { formatEdhrDateTime } from '@/views/mes/pro/edhr/shared/dateTime'

defineOptions({ name: 'MesProFeedbackEdhrDomainTraceDetail' })

const route = useRoute()
const router = useRouter()
const message = useMessage()
const loading = ref(false)
const verifyLoading = ref(false)
const loadError = ref('')
const verifyError = ref('')
const detail = ref<EdhrDomainTraceDetailRespVO>()
const domainTraceDetailTechnicalEvidenceNames = ref<string[]>([])

const ITEM_STATUS_LABEL_MAP: Record<string, string> = {
  VERIFIED: '已校验',
  BLOCKED: '已阻塞',
  MISSING: '缺少主数据',
  NOT_APPLICABLE: '不适用'
}

const resolveErrorMessage = (error: unknown, defaultMessage: string) => {
  const responseMessage =
    (error as any)?.response?.data?.msg || (error as any)?.response?.data?.message
  if (typeof responseMessage === 'string' && responseMessage.trim()) return toChineseErrorMessage(responseMessage)
  if (error instanceof Error && error.message.trim()) return toChineseErrorMessage(error.message)
  return defaultMessage
}

const parseExecutionId = () => {
  const executionId = parsePositiveRouteQueryId(route.query.executionId)
  if (!executionId) {
    loadError.value = '缺少执行记录编号，无法加载主数据追溯详情。'
    return undefined
  }
  return executionId
}

const resolveTraceStatusLabel = (status?: string) => {
  return status && status in EDHR_DOMAIN_TRACE_STATUS_LABEL_MAP
    ? EDHR_DOMAIN_TRACE_STATUS_LABEL_MAP[status as EdhrDomainTraceStatus]
    : status || '未知'
}

const resolveTraceStatusType = (status?: string) => {
  return status && status in EDHR_DOMAIN_TRACE_STATUS_TAG_TYPE_MAP
    ? EDHR_DOMAIN_TRACE_STATUS_TAG_TYPE_MAP[status as EdhrDomainTraceStatus]
    : 'warning'
}

const normalizeRouteQueryValue = (value: unknown) => {
  const rawValue = Array.isArray(value) ? value[0] : value
  return typeof rawValue === 'string' ? rawValue : ''
}

const resolveFillCarrierLabel = (value: unknown) => {
  const fillCarrier = normalizeRouteQueryValue(value)
  if (fillCarrier === 'FORM') return '表单'
  if (fillCarrier === 'RECORDBOOK') return '记录本'
  if (fillCarrier === 'UNCONFIGURED') return '未配置'
  return '未指定'
}

const resolveFillCarrierTagType = (value: unknown) => {
  const fillCarrier = normalizeRouteQueryValue(value)
  if (fillCarrier === 'FORM') return 'primary'
  if (fillCarrier === 'RECORDBOOK') return 'success'
  return 'warning'
}

const resolveItemStatusType = (status?: string) => {
  if (status === 'VERIFIED') return 'success'
  if (status === 'BLOCKED' || status === 'MISSING') return 'danger'
  if (status === 'NOT_APPLICABLE') return 'info'
  return 'warning'
}

const resolveItemStatusLabel = (status?: EdhrDomainTraceItemVO['status']) => {
  const rawStatus = status ? String(status) : ''
  return ITEM_STATUS_LABEL_MAP[rawStatus] || rawStatus || '--'
}

const resolveNonconformanceDispositionLabel = (disposition?: string) => {
  if (disposition === 'concession_release') return '让步放行'
  if (disposition === 'rework') return '返工'
  if (disposition === 'void') return '作废'
  return '待评审'
}

const resolveNonconformanceDispositionTagType = (disposition?: string) => {
  if (disposition === 'concession_release') return 'success'
  if (disposition === 'rework') return 'warning'
  if (disposition === 'void') return 'danger'
  return 'info'
}

const resolveNonconformanceDispositionNote = (disposition?: string) => {
  if (disposition === 'concession_release') return '批次解冻并继续主流程。'
  if (disposition === 'rework') return 'MVP返工确认后直接回到主流程。'
  if (disposition === 'void') return '批次已作废，只允许只读追溯。'
  return 'QA尚未完成处置。'
}

const resolveBlockerCount = (current: EdhrDomainTraceDetailRespVO) => {
  return current.blockers?.length || 0
}

const resolveItemCount = (current: EdhrDomainTraceDetailRespVO) => {
  return current.items?.length || 0
}

const blockedMessage = computed(() => {
  if (!detail.value || detail.value.status !== 'BLOCKED') return ''
  const firstBlocker = detail.value.blockers?.[0]
  if (firstBlocker) return `主数据追溯校验未通过。追溯对象：${traceItemLabel(firstBlocker.itemType)}。问题：${traceBlockerMessage(firstBlocker)}`
  return '主数据追溯校验未通过，但未返回具体阻塞原因，请核查追溯记录。' 
})

const loadDetail = async () => {
  if (!hasPermission([EDHR_DOMAIN_TRACE_QUERY_PERMISSION])) {
    detail.value = undefined
    loadError.value = '当前账号没有主数据追溯查询权限。'
    return
  }
  const executionId = parseExecutionId()
  if (!executionId) {
    detail.value = undefined
    return
  }
  loading.value = true
  loadError.value = ''
  verifyError.value = ''
  try {
    const data = await getEdhrDomainTraceDetail({ executionId })
    if (!data?.executionId) {
      throw new Error('主数据追溯详情未返回有效执行记录编号。')
    }
    detail.value = data
  } catch (error) {
    detail.value = undefined
    loadError.value = resolveErrorMessage(error, '主数据追溯详情加载失败，请联系管理员。')
  } finally {
    loading.value = false
  }
}

const handleVerify = async () => {
  if (!hasPermission([EDHR_DOMAIN_TRACE_VERIFY_PERMISSION])) {
    message.error('当前账号没有主数据追溯校验权限。')
    return
  }
  if (!detail.value?.executionId) {
    message.error('当前主数据追溯详情不存在，无法校验。')
    return
  }
  verifyLoading.value = true
  verifyError.value = ''
  try {
    const result = await verifyEdhrDomainTrace({
      executionId: detail.value.executionId,
      expectedDomainTraceHash: detail.value.domainTraceHash
    })
    detail.value = result
    if (result.status !== 'VERIFIED') {
      message.error(blockedMessage.value || '主数据追溯校验未通过。')
      return
    }
    message.success('主数据追溯校验通过')
  } catch (error) {
    verifyError.value = resolveErrorMessage(error, '主数据追溯校验失败，请联系管理员。')
    message.error(verifyError.value)
  } finally {
    verifyLoading.value = false
  }
}

const backToPage = async () => {
  await router.push({
    path: '/mes/pro/feedback/edhr-domain-trace',
    query: detail.value?.executionId ? { executionId: String(detail.value.executionId) } : undefined
  })
}

const openExecution = async () => {
  if (!checkPermi(['mes:pro-batch-record-execution:query'])) return
  const executionId = detail.value?.executionId || parseExecutionId()
  if (!executionId) {
    message.error('未关联执行记录，无法打开执行表单。')
    return
  }
  await router.push({
    path: '/mes/pro/feedback/edhr-execution/form',
    query: { id: String(executionId) }
  })
}

watch(
  () => [route.name, route.query.executionId] as const,
  ([routeName, routeExecutionId]) => {
    if (routeName !== 'MesProFeedbackEdhrDomainTraceDetail') {
      return
    }
    const nextExecutionId = parsePositiveRouteQueryId(routeExecutionId)
    if (!nextExecutionId || sameRouteQueryId(nextExecutionId, detail.value?.executionId)) {
      return
    }
    loadDetail()
  }
)

onMounted(() => loadDetail())
</script>

<style scoped>
.edhr-domain-trace-detail {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.edhr-domain-trace-detail__header,
.edhr-domain-trace-detail__section {
  padding: 16px;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #ffffff;
}

.edhr-domain-trace-detail__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.edhr-domain-trace-detail__title {
  color: #172033;
  font-size: 18px;
  font-weight: 600;
}

.edhr-domain-trace-detail__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.edhr-domain-trace-detail__section-title {
  margin-bottom: 12px;
  color: #172033;
  font-weight: 600;
}

.edhr-domain-trace-detail__technical-evidence {
  padding: 0 16px 12px;
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  background: #ffffff;
}

.edhr-domain-trace-detail__technical-evidence :deep(.el-collapse-item__header) {
  min-height: 48px;
  color: #172033;
  font-weight: 600;
}

.edhr-domain-trace-detail__technical-evidence :deep(.el-collapse-item__wrap) {
  border-bottom: 0;
}

.edhr-domain-trace-detail__technical-evidence :deep(.el-collapse-item__content) {
  padding-bottom: 4px;
}

.edhr-domain-trace-detail__technical-content {
  display: grid;
  gap: 16px;
}

.edhr-domain-trace-detail__technical-title {
  margin-bottom: 12px;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
}

.edhr-domain-trace-detail__summary-grid,
.edhr-domain-trace-detail__evidence-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 12px;
}

.edhr-domain-trace-detail__summary-item,
.edhr-domain-trace-detail__evidence-item {
  min-width: 0;
}

.edhr-domain-trace-detail__label {
  color: #4b5563;
  font-size: 12px;
}

.edhr-domain-trace-detail__value {
  margin-top: 4px;
  color: #172033;
  font-size: 13px;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.edhr-domain-trace-detail__evidence {
  padding: 12px 16px;
  border: 1px solid #e5ebf3;
  border-radius: 8px;
  background: #fafcff;
}

.edhr-domain-trace-detail__evidence-title {
  margin-bottom: 10px;
  color: #172033;
  font-size: 13px;
  font-weight: 600;
}

.edhr-domain-trace-detail__section :deep(.el-table__header th) {
  height: 46px;
  background: #f7f9fc;
}

.edhr-domain-trace-detail__section :deep(.el-table__row) {
  height: 52px;
}

.edhr-domain-trace-detail__strong {
  color: #172033;
  font-weight: 600;
}

.edhr-domain-trace-detail__muted {
  margin-top: 4px;
  color: #4b5563;
  font-size: 12px;
  line-height: 1.45;
}
</style>
