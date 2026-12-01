<template>
  <el-drawer
    :model-value="visible"
    title="反查关联批次"
    :size="drawerWidth"
    append-to-body
    destroy-on-close
    data-edhr-reverse-trace-panel
    @close="close"
    @opened="restoreScroll"
    @scroll.capture="rememberScroll"
  >
    <div ref="panelBody" class="batch-reverse-trace-panel">
      <el-alert v-if="catalogError" :title="catalogError" type="error" :closable="false" show-icon />
      <el-button v-if="catalogError" @click="loadCatalog()">重新加载目录</el-button>
      <el-alert v-if="blockedReason" :title="blockedReason" type="warning" :closable="false" show-icon />

      <div class="batch-reverse-trace-panel__anchor">
        <span>锚点批次执行编号</span>
        <el-tag>{{ anchorBatchExecutionId }}</el-tag>
      </div>

      <div class="batch-reverse-trace-panel__scope">
        <span class="batch-reverse-trace-panel__section-title">查询范围</span>
        <el-date-picker
          v-model="releaseApprovedTime"
          type="datetimerange"
          value-format="YYYY-MM-DD HH:mm:ss"
          range-separator="至"
          start-placeholder="开始放行时间"
          end-placeholder="结束放行时间"
          data-edhr-reverse-trace-release-scope
        />
      </div>

      <div class="batch-reverse-trace-panel__search">
        <label class="batch-reverse-trace-panel__section-title" for="reverse-trace-search">搜索反查条件</label>
        <el-select
          id="reverse-trace-search"
          :model-value="selectedItemKeys"
          multiple
          filterable
          :reserve-keyword="false"
          :multiple-limit="10"
          :disabled="!!catalogError || !authorized"
          :filter-method="filterCatalog"
          placeholder="搜索字段、工艺参数、设备、人员、检验结果或物料批次"
          no-match-text="没有匹配的条件，请尝试名称、编号或记录值"
          :no-data-text="catalogLoading ? '正在读取全部条件…' : searchText ? '没有匹配的条件，请尝试名称、编号或记录值' : '当前批次没有可用条件'"
          class="batch-reverse-trace-panel__search-input"
          data-edhr-reverse-trace-search
          data-edhr-reverse-trace-add-condition
          @change="updateSelectedItems"
          @visible-change="(open) => { if (!open) searchText = '' }"
        >
          <template #tag>
            <span v-for="(condition, index) in conditions" :key="condition.conditionId" class="batch-reverse-trace-panel__token">
              <span v-if="index" class="batch-reverse-trace-panel__and">&amp;</span>
              <el-popover trigger="click" :width="editorWidth" placement="bottom-start">
                <template #reference>
                  <el-tag closable :type="conditionErrors[index] ? 'danger' : 'info'" @close.stop="removeCondition(index)" @click.stop>
                    <button type="button" class="batch-reverse-trace-panel__token-button" :aria-label="'编辑条件：' + conditionSummary(condition)">
                      {{ conditionSummary(condition) }}
                    </button>
                  </el-tag>
                </template>
                <div class="batch-reverse-trace-panel__editor" :data-edhr-reverse-trace-condition="index">
                  <strong>{{ categoryLabels[condition.category] }} · {{ condition.item.label || condition.item.evidenceKey }}</strong>
                  <small class="batch-reverse-trace-panel__context">{{ itemContext(condition.item) }}</small>
                  <small v-if="conditionErrors[index]" role="alert">{{ conditionErrors[index] }}</small>
                  <el-select v-model="condition.operator" aria-label="比较方式" data-edhr-reverse-trace-operator>
                    <el-option v-for="operator in condition.item.allowedOperators" :key="operator" :label="operatorLabel(operator)" :value="operator" />
                  </el-select>
                  <el-select v-if="condition.operator !== 'OUT_OF_LIMIT' && condition.item.allowedValues?.length" v-model="condition.value" aria-label="比较值" data-edhr-reverse-trace-value>
                    <el-option v-for="value in condition.item.allowedValues" :key="value" :label="value" :value="value" />
                  </el-select>
                  <el-input v-else-if="condition.operator !== 'OUT_OF_LIMIT'" v-model="condition.value" :placeholder="conditionPlaceholder(condition)" aria-label="比较值" data-edhr-reverse-trace-value />
                  <el-button link type="danger" data-edhr-reverse-trace-remove-condition @click="removeCondition(index)">删除条件</el-button>
                </div>
              </el-popover>
            </span>
          </template>
          <el-option v-for="item in searchItems" :key="itemKey(item)" :value="itemKey(item)" :label="catalogItemLabel(item)" :disabled="!item.allowedOperators?.length">
            <span :data-edhr-reverse-trace-catalog-item="item.evidenceKey">{{ catalogItemLabel(item) }}</span>
            <small class="batch-reverse-trace-panel__context">{{ itemContext(item) }}</small>
          </el-option>
        </el-select>
        <small class="batch-reverse-trace-panel__context">所有条件在此搜索；多个条件同时满足（&amp;）。点击已选标签可修改比较方式和值，最多 10 条。</small>
        <small v-if="catalogLoading" role="status">正在读取全部类别，已读取 {{ loadedCategoryCount }}/6 类…</small>
        <template v-for="category in categories" :key="category">
          <el-alert v-if="categoryErrors[category] || categoryStatus(category)?.status === 'BLOCKED'" :title="categoryLabels[category] + '：' + (categoryErrors[category] || categoryStatus(category)?.reason || '来源不可用')" type="error" :closable="false" show-icon />
          <el-button v-if="categoryErrors[category]" @click="loadCategory(category)">重试加载{{ categoryLabels[category] }}</el-button>
        </template>
      </div>

      <el-alert
        v-if="dirty"
        title="条件已修改，请重新查询。"
        type="info"
        :closable="false"
        show-icon
      />

      <div class="batch-reverse-trace-panel__actions">
        <el-button data-edhr-reverse-trace-reset @click="resetConditions">重置</el-button>
        <el-button type="primary" :disabled="!conditions.length || querying || !catalog?.catalogVersion || !!catalogError || conditionErrors.some(Boolean) || !authorized" data-edhr-reverse-trace-query @click="runQuery()">
          查询
        </el-button>
      </div>

      <div v-if="queryResponse || querying" v-loading="querying" class="batch-reverse-trace-panel__results" data-edhr-reverse-trace-results>
        <template v-if="queryResponse">
        <div class="batch-reverse-trace-panel__results-header">
          <span class="batch-reverse-trace-panel__section-title">查询结果</span>
          <el-tag :type="statusTagType(queryResponse.queryStatus)">
            {{ statusLabel(queryResponse.queryStatus) }}
          </el-tag>
        </div>
        <el-alert
          v-if="queryResponse.reason"
          :title="queryResponse.reason"
          :type="queryResponse.queryStatus === 'BLOCKED' ? 'warning' : 'info'"
          :closable="false"
          show-icon
        />
        <el-table v-if="queryResponse.list?.length" :data="queryResponse.list" border stripe data-edhr-reverse-trace-result-table>
          <el-table-column prop="batchExecutionCode" label="批次执行" min-width="150" />
          <el-table-column prop="workOrderCode" label="工单号" min-width="130" ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column>
          <el-table-column prop="productName" label="产品" min-width="120" show-overflow-tooltip />
          <el-table-column label="命中条件" min-width="90">
            <template #default="{ row }">{{ row.matchCount || 0 }}</template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openTargetDetail(row.batchExecutionId)">详情</el-button>
              <el-button link type="primary" @click="loadEvidence(row.batchExecutionId)">命中记录</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty
          v-else-if="queryResponse.queryStatus === 'NO_MATCH'"
          description="所选范围内未找到匹配批次"
          :image-size="70"
        />
        <el-pagination
          v-if="queryResponse.coverageStatus === 'COMPLETE' && queryResponse.total != null"
          :current-page="resultPage" :page-size="resultPageSize" :total="queryResponse.total"
          :page-sizes="[20, 50, 100]" layout="total, sizes, prev, pager, next, jumper"
          :disabled="querying" aria-label="反查批次分页"
          @current-change="changeResultPage" @size-change="changeResultPageSize"
        />
        </template>
      </div>

      <el-collapse v-if="evidenceResponse || loadingEvidence" v-model="evidenceOpen" v-loading="loadingEvidence" class="batch-reverse-trace-panel__evidence">
        <el-collapse-item name="evidence" title="命中记录">
          <template v-if="evidenceResponse">
          <el-alert
            v-if="evidenceResponse.reason"
            :title="evidenceResponse.reason"
            type="warning"
            :closable="false"
            show-icon
          />
          <p v-if="evidenceResponse.chainContext">来源状态：{{ resolveReverseSourceStatus(evidenceResponse.chainContext.sourceStatus) }}</p>
          <details v-if="evidenceResponse.chainContext">
            <summary>技术关联详情</summary>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="活跃订单">{{ evidenceResponse.chainContext.activeOrderId || '--' }}</el-descriptions-item>
            <el-descriptions-item label="工单">{{ evidenceResponse.chainContext.workOrderId || '--' }}</el-descriptions-item>
            <el-descriptions-item label="完工回执">{{ evidenceResponse.chainContext.completionReceiptId || '--' }}</el-descriptions-item>
            <el-descriptions-item label="PQC申请">{{ evidenceResponse.chainContext.releaseApplicationId || '--' }}</el-descriptions-item>
            <el-descriptions-item label="上市放行事务">{{ evidenceResponse.chainContext.releaseTransactionId || '--' }}</el-descriptions-item>
            <el-descriptions-item label="来源状态">{{ evidenceResponse.chainContext.sourceStatus || '--' }}</el-descriptions-item>
          </el-descriptions>
          </details>
          <el-table v-if="evidenceResponse.items?.length" :data="evidenceResponse.items" border>
            <el-table-column prop="conditionId" label="条件" width="80" />
            <el-table-column prop="sourceAction" label="来源动作" width="150">
              <template #default="{ row }">{{ formatReverseTraceAction(row.sourceAction) }}</template>
            </el-table-column>
            <el-table-column prop="sourceIdentity" label="来源身份" min-width="150" show-overflow-tooltip />
            <el-table-column label="技术详情" min-width="150">
              <template #default="{ row }"><details><summary>查看技术详情</summary>
                <p>来源引用：{{ row.sourceRef || '未记录' }}</p>
                <p>来源环节编码：{{ row.sourceStage || '未记录' }}</p>
                <p>记录状态编码：{{ row.recordStatus || '未记录' }}</p>
              </details></template>
            </el-table-column>
            <el-table-column label="记录上下文" min-width="220" show-overflow-tooltip>
              <template #default="{ row }">{{ formatEvidenceContext(row.sourceContext) || '--' }}</template>
            </el-table-column>
            <el-table-column prop="actualValue" label="实际值" min-width="120" />
            <el-table-column prop="recordedStandard" label="当时标准" min-width="150" show-overflow-tooltip />
            <el-table-column label="记录状态" width="140"><template #default="{ row }">{{ row.recordStatus === 'RECORDED' ? '已记录' : row.recordStatus ? '状态未识别，请查看技术详情' : '未记录状态' }}</template></el-table-column>
            <el-table-column prop="occurredAt" label="发生时间" width="170">
              <template #default="{ row }">{{ formatDateTimeValue(row.occurredAt) }}</template>
            </el-table-column>
            <el-table-column prop="recordedAt" label="记录时间" width="170">
              <template #default="{ row }">{{ formatDateTimeValue(row.recordedAt) }}</template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="没有可展示的命中凭证" :image-size="60" />
          <el-pagination
            v-if="evidenceResponse.evidenceStatus === 'MATCHED' && evidenceResponse.total != null"
            :current-page="evidencePage" :page-size="evidencePageSize" :total="evidenceResponse.total"
            :page-sizes="[20, 50, 100]" layout="total, sizes, prev, pager, next, jumper"
            :disabled="loadingEvidence" aria-label="命中记录分页"
            @current-change="changeEvidencePage" @size-change="changeEvidencePageSize"
          />
          </template>
        </el-collapse-item>
      </el-collapse>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useWindowSize } from '@vueuse/core'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { formatDateTimeValue } from '@/utils/formatTime'
import { formatReverseTraceAction } from '../reverseTraceActionLabels'
import type { EdhrBatchExecutionPageReqVO } from '@/api/mes/pro/edhr/batchExecution'
import {
  canReverseTrace, reverseTraceIdentity, copyReverseTraceState, revokeReverseTraceSnapshot, revokeReverseTraceStates,
  readReverseTraceState, saveReverseTraceState, reverseTraceHistoryPath, reverseTraceDetailPath,
  type ReverseTraceConditionRow as ConditionRow, type ReverseTraceSavedState
} from '../reverseTraceState'

import {
  getReverseTraceCatalog,
  getReverseTraceEvidence,
  queryReverseTrace,
  type ReverseTraceCatalogItem,
  type ReverseTraceCategory,
  type ReverseTraceCondition,
  type ReverseTraceEvidenceResponse,
  type ReverseTraceQueryResponse,
  type ReverseTraceQueryRequest,
  type ReverseTraceTargetScope
} from '@/api/mes/pro/edhr/reverseTrace'

const props = defineProps<{
  visible: boolean
  anchorBatchExecutionId: string
  restoreKey?: string
  historyListState?: EdhrBatchExecutionPageReqVO
}>()
const emit = defineEmits<{
  (event: 'update:visible', visible: boolean): void
  (event: 'operation-blocked', action: string): void
}>()
const router = useRouter()
const route = useRoute()
const permissionDenied = ref(false)
const authorized = computed(() => !permissionDenied.value && canReverseTrace())
const { width: viewportWidth } = useWindowSize()
const drawerWidth = computed(() => Math.min(viewportWidth.value, 960))
const editorWidth = computed(() => Math.min(viewportWidth.value - 48, 360))

const categories: ReverseTraceCategory[] = ['FIELD', 'PARAMETER', 'EQUIPMENT', 'PERSON', 'INSPECTION', 'MATERIAL']
const categoryLabels: Record<ReverseTraceCategory, string> = {
  FIELD: '批记录字段',
  PARAMETER: '工艺参数',
  EQUIPMENT: '设备',
  PERSON: '人员',
  INSPECTION: '检验结果',
  MATERIAL: '物料批次'
}

type CatalogResponse = Awaited<ReturnType<typeof getReverseTraceCatalog>>
const categoryCatalogs = ref<Partial<Record<ReverseTraceCategory, CatalogResponse>>>({})
const categoryLoading = ref<Partial<Record<ReverseTraceCategory, boolean>>>({})
const categoryErrors = ref<Partial<Record<ReverseTraceCategory, string>>>({})
const catalogVersion = ref('')
const querying = ref(false)
const loadingEvidence = ref(false)
const catalogError = ref('')
const blockedReason = ref('')
const activeCategory = ref<ReverseTraceCategory>('FIELD')
// Only complete category responses enter this projection; it is not a full six-category catalog.
const catalog = computed(() => {
  const loaded = Object.values(categoryCatalogs.value)
  if (!loaded.length) return undefined
  return { ...loaded[0], catalogVersion: catalogVersion.value,
    items: loaded.flatMap(page => page.items), categories: loaded.flatMap(page => page.categories) }
})
const conditions = ref<ConditionRow[]>([])
const releaseApprovedTime = ref<string[] | undefined>()
const queryResponse = ref<ReverseTraceQueryResponse>()
const evidenceResponse = ref<ReverseTraceEvidenceResponse>()
const evidenceOpen = ref<string[]>([])
const dirty = ref(false)
const requestSequence = ref(0)
const conditionSequence = ref(0)
const resultPage = ref(1)
const resultPageSize = ref(20)
const evidencePage = ref(1)
const evidencePageSize = ref(100)
const evidenceTarget = ref('')
const successfulQuery = ref<ReverseTraceQueryRequest>()
const panelBody = ref<HTMLElement>()
const scrollTop = ref(0)
let querySequence = 0
let evidenceSequence = 0
let settingConditions = false
let rememberedKey: string | undefined
let catalogGeneration = 0
const categoryRequests = new Map<ReverseTraceCategory, Promise<boolean>>()
const drawerBody = () => panelBody.value?.closest<HTMLElement>('.el-drawer__body')
const rememberScroll = () => { scrollTop.value = drawerBody()?.scrollTop ?? 0 }
const restoreScroll = () => { const body = drawerBody(); if (body) body.scrollTop = scrollTop.value }

const targetScope = computed<ReverseTraceTargetScope>(() => ({
  kind: 'RELEASED_HISTORY',
  releaseApprovedFrom: releaseApprovedTime.value?.[0],
  releaseApprovedTo: releaseApprovedTime.value?.[1]
}))

const searchText = ref('')
const catalogLoading = computed(() => categories.some(category => categoryLoading.value[category]))
const loadedCategoryCount = computed(() => Object.keys(categoryCatalogs.value).length)
const selectedItemKeys = computed(() => conditions.value.map(row => itemKey(row.item)))
const catalogItemLabel = (item: ReverseTraceCatalogItem) =>
  `${categoryLabels[item.category]} · ${item.label || item.evidenceKey}：${item.savedValue ?? '已记录'}${item.unit ? ' ' + item.unit : ''}`
const searchItems = computed(() => {
  const words = searchText.value.trim().toLocaleLowerCase().split(/\s+/).filter(Boolean)
  return (catalog.value?.items || []).filter(item => {
    const text = [catalogItemLabel(item), item.evidenceKey, itemContext(item), ...Object.values(item.qualifiers || {})].join(' ').toLocaleLowerCase()
    return words.every(word => text.includes(word))
  })
})
const filterCatalog = (value: string) => { searchText.value = value }
const updateSelectedItems = (keys: string[]) => {
  conditions.value = conditions.value.filter(row => keys.includes(itemKey(row.item)))
  for (const key of keys) {
    const item = catalog.value?.items.find(candidate => itemKey(candidate) === key)
    if (item) addConditionFromItem(item)
  }
  searchText.value = ''
}
const conditionSummary = (row: ConditionRow) =>
  `${categoryLabels[row.category]} · ${row.item.label || row.item.evidenceKey} ${operatorLabel(row.operator)}${row.operator === 'OUT_OF_LIMIT' ? '' : ' ' + row.value + (row.item.unit ? ' ' + row.item.unit : '')}`

const categoryStatus = (category: ReverseTraceCategory) =>
  categoryCatalogs.value[category]?.categories.find((item) => item.category === category)

const operatorLabel = (operator: string) =>
  ({ EQ: '等于', NE: '不等于', GT: '大于', GE: '大于等于', LT: '小于', LE: '小于等于', BETWEEN: '范围内', OUT_OF_LIMIT: '超出当时标准', JUDGEMENT_EQ: '判定等于' })[operator] || operator

const itemContext = (item: ReverseTraceCatalogItem) => {
  const identity = item.qualifiers || {}
  return [item.sourceView === 'FIELD_CHANGE' ? '字段修改记录' : item.category === 'FIELD' ? '已保存记录' : '',
    identity.templateVersionNo && `表单版本 ${identity.templateVersionNo}`,
    identity.templateVersionId && `表单版本 ${identity.templateVersionId}`,
    identity.regulationVersionId && `规程版本 ${identity.regulationVersionId}`,
    identity.sampleNo && `样本 ${identity.sampleNo}`, item.recordedStandard,
    item.parameterStatus && `记录状态 ${item.parameterStatus}`].filter(Boolean).join(' · ')
}

const formatEvidenceContext = (context?: Record<string, string>) => {
  const labels: Record<string, string> = {
    equipmentNamespace: '设备类型',
    deviceId: '设备ID',
    deviceCode: '设备编码',
    materialId: '物料',
    regulationVersionId: '规程版本',
    routeProcessId: '工序',
    sampleNo: '样本',
    itemCode: '检验项目',
    selectedEquipmentId: '设备ID',
    selectedEquipmentCode: '设备编码',
    selectedEquipmentNumber: '设备编号'
  }
  return Object.entries(context || {})
    .filter(([, value]) => value !== undefined && value !== null && String(value).trim() !== '')
    .map(([key, value]) => `${labels[key] || key}：${value}`)
    .join(' · ')
}

const statusLabel = (status?: string) =>
  ({ MATCHED: '已命中', NO_MATCH: '无命中', BLOCKED: '已阻断' })[status || ''] || status || '未知'

const statusTagType = (status?: string) => (status === 'MATCHED' ? 'success' : status === 'NO_MATCH' ? 'info' : 'warning')

const conditionPlaceholder = (condition: ConditionRow) =>
  condition.operator === 'BETWEEN' ? '输入范围，例如 10,20' : '输入比较值'

const hasConditionValue = (condition: ConditionRow) =>
  condition.operator === 'OUT_OF_LIMIT'
    || (condition.value !== null && condition.value !== undefined && String(condition.value).trim() !== '')

const validateConditions = () => {
  if (conditionErrors.value.some(Boolean)) {
    blockedReason.value = conditionErrors.value.filter(Boolean).join('；')
    return false
  }
  const invalid = conditions.value.find((condition) => !hasConditionValue(condition))
  if (!invalid) return true
  blockedReason.value = '除超出当时标准外的查询条件必须填写条件值。'
  return false
}

const toCondition = (row: ConditionRow): ReverseTraceCondition => {
  const isEquipment = row.category === 'EQUIPMENT' || row.item.category === 'EQUIPMENT'
  const qualifiers = isEquipment
    ? undefined
    : Object.fromEntries(Object.entries(row.item.qualifiers || {}).filter(([key]) =>
      row.category !== 'PARAMETER' && row.item.category !== 'PARAMETER' || !['parameterStatus', 'lowerLimit', 'upperLimit'].includes(key)))
  return {
    conditionId: row.conditionId,
    evidenceKey: row.item.evidenceKey,
    sourceView: row.item.sourceView,
    operator: row.operator,
    value: row.operator === 'OUT_OF_LIMIT' ? null : row.value,
    ...(qualifiers && Object.keys(qualifiers).length ? { qualifiers } : {})
  }
}

const clearResults = () => {
  queryResponse.value = undefined
  evidenceResponse.value = undefined
  evidenceOpen.value = []
  successfulQuery.value = undefined
  evidenceTarget.value = ''
  resultPage.value = 1
  evidencePage.value = 1
}

let conditionRevision = 0
const invalidateResults = () => {
  querySequence++
  evidenceSequence++
  querying.value = false
  loadingEvidence.value = false
  clearResults()
}
const invalidate = () => {
  requestSequence.value++
  catalogGeneration++
  categoryLoading.value = {}
  categoryRequests.clear()
  invalidateResults()
}
const current = (sequence: number, owner: string) => sequence === requestSequence.value && !!owner && owner === reverseTraceIdentity()

const rejectRevokedPermission = (error: unknown) => {
  if (!(error instanceof Error) || (error as Error & { code?: number }).code !== 403) return false
  revokeReverseTraceStates()
  rememberedKey = undefined
  permissionDenied.value = true
  invalidate()
  settingConditions = true
  conditions.value = []
  settingConditions = false
  categoryCatalogs.value = {}
  categoryErrors.value = {}
  catalogVersion.value = ''
  catalogError.value = '当前反查权限已失效，请重新登录后再查询。'
  blockedReason.value = catalogError.value
  dirty.value = true
  return true
}

const saveState = () => {
  if (!authorized.value || !reverseTraceIdentity()) return undefined
  return saveReverseTraceState({
    anchorBatchExecutionId: props.anchorBatchExecutionId,
    catalogVersion: catalog.value?.catalogVersion || '',
    releaseApprovedTime: releaseApprovedTime.value,
    activeCategory: activeCategory.value,
    conditions: conditions.value,
    queryResponse: queryResponse.value,
    evidenceResponse: evidenceResponse.value,
    evidenceOpen: evidenceOpen.value,
    evidenceTarget: evidenceTarget.value,
    successfulQuery: successfulQuery.value,
    resultPage: resultPage.value,
    resultPageSize: resultPageSize.value,
    evidencePage: evidencePage.value,
    evidencePageSize: evidencePageSize.value,
    scrollTop: scrollTop.value,
    dirty: dirty.value,
    origin: { path: route.path, query: route.query },
    historyListState: props.historyListState
  })
}

const restoreState = async (saved: ReverseTraceSavedState) => {
  if (saved.anchorBatchExecutionId !== props.anchorBatchExecutionId) return false
  settingConditions = true
  conditions.value = saved.conditions
  revalidateConditions()
  settingConditions = false
  conditionSequence.value = saved.conditions.reduce((max, condition) => {
    const numericId = Number(condition.conditionId.replace(/^C/, ''))
    return Number.isFinite(numericId) ? Math.max(max, numericId) : max
  }, conditionSequence.value)
  activeCategory.value = saved.activeCategory
  if (!saved.catalogVersion || saved.catalogVersion !== catalog.value?.catalogVersion || conditionErrors.value.some(Boolean)) {
    dirty.value = true
    blockedReason.value = conditionErrors.value.filter(Boolean).join('；') || '原反查结果已失效，请重新查询。'
    return true
  }
  queryResponse.value = saved.queryResponse
  evidenceResponse.value = saved.evidenceResponse
  evidenceOpen.value = saved.evidenceOpen
  dirty.value = saved.dirty
  if (saved.dirty && !saved.queryResponse) blockedReason.value = '原反查结果已失效，请重新查询。'
  successfulQuery.value = saved.successfulQuery
  evidenceTarget.value = saved.evidenceTarget
  resultPage.value = saved.resultPage
  resultPageSize.value = saved.resultPageSize
  evidencePage.value = saved.evidencePage
  evidencePageSize.value = saved.evidencePageSize
  scrollTop.value = saved.scrollTop
  await nextTick()
  restoreScroll()
  return true
}

const itemKey = (item: ReverseTraceCatalogItem) => [item.category, item.sourceView, item.evidenceKey, item.sourceRef || ''].join('|')

const sameConditionIdentity = (row: ConditionRow, item: ReverseTraceCatalogItem) => {
  const qualifiers = (candidate: ReverseTraceCatalogItem) => Object.entries(toCondition({ ...row, item: candidate }).qualifiers || {})
    .sort(([a], [b]) => a.localeCompare(b))
  const old = qualifiers(row.item), fresh = qualifiers(item)
  return row.category === item.category && itemKey(row.item) === itemKey(item)
    && row.item.semanticIdentity === item.semanticIdentity && row.item.valueType === item.valueType
    && row.item.unit === item.unit && old.length === fresh.length
    && old.every(([key, value], index) => key === fresh[index][0] && value === fresh[index][1])
}
const currentConditionItem = (row: ConditionRow) => catalog.value?.items.find(item => sameConditionIdentity(row, item))
const conditionErrors = computed(() => conditions.value.map(row => {
  const item = currentConditionItem(row)
  if (catalogError.value) return `条件 ${row.conditionId} 等待统一目录版本校验，请重新加载目录。`
  if (!categoryCatalogs.value[row.category] || categoryLoading.value[row.category]
    || categoryCatalogs.value[row.category]?.catalogVersion !== catalogVersion.value
    || !catalogVersion.value) return `条件 ${row.conditionId} 等待本类别完整目录校验，请重新加载本类别。`
  if (categoryStatus(row.category)?.status !== 'AVAILABLE' || !item) return `条件 ${row.conditionId} 的正式来源已失效，请删除后重新选择。`
  if (!item.allowedOperators?.includes(row.operator)) return `条件 ${row.conditionId} 的比较方式已失效，请修改或删除。`
  if (row.operator !== 'OUT_OF_LIMIT' && item.allowedValues?.length && !item.allowedValues.includes(row.value)) return `条件 ${row.conditionId} 的比较值已失效，请修改或删除。`
  return ''
}))
const revalidateConditions = () => {
  const previous = settingConditions
  settingConditions = true
  conditions.value = conditions.value.map(row => ({ ...row, item: currentConditionItem(row) || row.item }))
  settingConditions = previous
}

const loadCategory = (category: ReverseTraceCategory): Promise<boolean> => {
  if (!authorized.value) return Promise.resolve(false)
  if (categoryRequests.has(category)) return categoryRequests.get(category)!
  if (categoryCatalogs.value[category]) return Promise.resolve(true)
  const generation = catalogGeneration
  const owner = reverseTraceIdentity()
  const anchor = props.anchorBatchExecutionId
  const scope = copyReverseTraceState(targetScope.value)
  const isCurrent = () => generation === catalogGeneration && !!owner && owner === reverseTraceIdentity()
    && anchor === props.anchorBatchExecutionId
  if (!owner || !anchor || !categories.includes(category)) return Promise.resolve(false)
  categoryLoading.value[category] = true
  delete categoryErrors.value[category]
  const running = (async () => {
    try {
      let firstPage: CatalogResponse | undefined
      const items: ReverseTraceCatalogItem[] = []
      const seen = new Set<string>()
      for (let pageNo = 1; ; pageNo++) {
        const page = await getReverseTraceCatalog({ anchorBatchExecutionId: anchor, targetScope: scope, category, pageNo, pageSize: 100 })
        if (!isCurrent()) return false
        if (page.anchorBatchExecutionId !== anchor || !Array.isArray(page.items) || !Array.isArray(page.categories)
          || page.categories.length !== 1 || page.categories[0].category !== category
          || page.items.some(item => item.category !== category)) throw new Error('反查目录缺少完整身份或本类别信息。')
        const status = page.categories[0]
        if (!['AVAILABLE', 'BLOCKED', 'NO_RECORDED_FACT', 'NOT_APPLICABLE'].includes(status.status)) throw new Error('反查目录类别状态无效。')
        if (page.catalogVersion) {
          if (catalogVersion.value && catalogVersion.value !== page.catalogVersion) {
            catalogError.value = '反查目录跨类别版本已变化，请重新加载全部所选类别。'
            invalidateResults()
            throw new Error(catalogError.value)
          }
          catalogVersion.value = page.catalogVersion
        }
        if (page.total == null && page.items.length === 0 && status.status === 'BLOCKED'
          && status.reasonCode?.trim() && status.reason?.trim()) {
          if (firstPage) throw new Error('反查目录分页来源已阻断，请重新加载本类别。')
          categoryCatalogs.value[category] = page
          revalidateConditions()
          return true
        }
        if (!page.catalogVersion || !Number.isSafeInteger(page.total) || page.total! < 0) throw new Error('反查目录缺少完整版本、身份或总数。')
        if (status.status !== 'AVAILABLE' && (page.items.length || page.total !== 0)) throw new Error('反查目录来源状态与记录不一致。')
        if (firstPage && (firstPage.catalogVersion !== page.catalogVersion || firstPage.total !== page.total
          || JSON.stringify(firstPage.categories) !== JSON.stringify(page.categories))) throw new Error('反查目录版本、状态或总数已变化，请重新加载本类别。')
        firstPage ||= page
        if (page.items.length !== Math.min(100, page.total! - items.length)) throw new Error('反查目录分页不完整，请重新加载本类别。')
        for (const item of page.items) {
          const key = itemKey(item)
          if (seen.has(key)) throw new Error('反查目录分页包含重复记录，请重新加载本类别。')
          seen.add(key)
        }
        items.push(...page.items)
        if (items.length === page.total) {
          categoryCatalogs.value[category] = { ...firstPage, items }
          revalidateConditions()
          return true
        }
      }
    } catch (errorValue) {
      if (!isCurrent()) return false
      if (rejectRevokedPermission(errorValue)) return false
      delete categoryCatalogs.value[category]
      categoryErrors.value[category] = errorValue instanceof Error ? errorValue.message : '反查目录加载失败，请检查接口和权限。'
      invalidateResults()
      return false
    } finally {
      if (isCurrent()) { categoryLoading.value[category] = false; categoryRequests.delete(category) }
    }
  })()
  categoryRequests.set(category, running)
  return running
}

const loadCatalog = async (saved?: ReverseTraceSavedState, preserve = true) => {
  if (!props.anchorBatchExecutionId || permissionDenied.value) return
  invalidate()
  const generation = catalogGeneration
  settingConditions = true
  if (saved?.anchorBatchExecutionId === props.anchorBatchExecutionId) conditions.value = copyReverseTraceState(saved.conditions)
  else if (!preserve) conditions.value = []
  settingConditions = false
  if (saved?.anchorBatchExecutionId === props.anchorBatchExecutionId) activeCategory.value = saved.activeCategory
  const draftRevision = conditionRevision
  const owner = reverseTraceIdentity()
  categoryCatalogs.value = {}
  categoryErrors.value = {}
  catalogVersion.value = ''
  catalogError.value = ''
  if (!owner) { blockedReason.value = '当前身份或权限不可用，请重新查询。'; return }
  const anchor = props.anchorBatchExecutionId
  querying.value = false
  catalogError.value = ''
  blockedReason.value = ''
  clearResults()
  dirty.value = preserve || !!saved
  await Promise.all(categories.map(loadCategory))
  if (generation !== catalogGeneration || owner !== reverseTraceIdentity()) return
    if (saved?.anchorBatchExecutionId === anchor && draftRevision === conditionRevision && conditions.value.every(row => !!categoryCatalogs.value[row.category]) && !catalogError.value) {
      await restoreState(saved)
    } else if (preserve || draftRevision !== conditionRevision) {
      revalidateConditions()
      blockedReason.value = conditionErrors.value.filter(Boolean).join('；')
    } else {
      dirty.value = false
      if (saved || props.restoreKey) blockedReason.value = '原反查状态已失效或目录发生变化，请重新查询。'
    }
}

const addConditionFromItem = (item: ReverseTraceCatalogItem) => {
  if (!authorized.value) return
  if (conditions.value.length >= 10) { ElMessage.warning('最多添加10条查询条件。'); return }
  if (!item.allowedOperators?.length) { ElMessage.warning('该记录缺少正式比较方式，请重新加载目录。'); return }
  if (conditions.value.some(condition => itemKey(condition.item) === itemKey(item))) return
  conditionSequence.value += 1
  conditions.value.push({
    conditionId: 'C' + conditionSequence.value,
    category: item.category,
    item,
    operator: item.allowedOperators[0],
    value: item.savedValue ?? ''
  })
  activeCategory.value = item.category
  dirty.value = true
  clearResults()
}

const removeCondition = (index: number) => {
  conditions.value.splice(index, 1)
  dirty.value = true
  clearResults()
}

const resetConditions = () => {
  conditions.value = []
  clearResults()
  dirty.value = false
  searchText.value = ''
  blockedReason.value = ''
}

const runQuery = async (page = 1, reuse = false) => {
  if (!authorized.value || catalogError.value || !catalog.value?.catalogVersion || !conditions.value.length || !reverseTraceIdentity()) return
  if (!validateConditions()) { emit('operation-blocked','反查条件校验未通过'); return }
  const snapshot = successfulQuery.value
  const previousHash = queryResponse.value?.queryHash
  if (reuse && (!snapshot || !previousHash || dirty.value)) return
  const request = copyReverseTraceState(reuse ? { ...snapshot!, pageNo: page, pageSize: resultPageSize.value } : {
    anchorBatchExecutionId: props.anchorBatchExecutionId,
    catalogVersion: catalog.value.catalogVersion,
    targetScope: targetScope.value,
    logic: 'AND' as const,
    conditions: conditions.value.map(toCondition),
    pageNo: 1,
    pageSize: resultPageSize.value
  })
  // A fresh query owns a new generation; evidence from the previous query cannot revoke it.
  if (!reuse) requestSequence.value++
  const sequence = requestSequence.value
  const task = ++querySequence
  const owner = reverseTraceIdentity()
  evidenceSequence++
  loadingEvidence.value = false
  evidenceResponse.value = undefined
  evidenceOpen.value = []
  evidenceTarget.value = ''
  evidencePage.value = 1
  if (!reuse) { queryResponse.value = undefined; successfulQuery.value = undefined }
  querying.value = true
  blockedReason.value = ''
  try {
    const response = await queryReverseTrace(request)
    if (!current(sequence, owner) || task !== querySequence) return
    if (response.queryStatus !== 'BLOCKED') {
      if (response.coverageStatus !== 'COMPLETE' || !response.normalizedQuery || !response.queryHash
        || !Number.isSafeInteger(response.total) || response.total! < 0
        || response.catalogVersion !== request.catalogVersion
        || response.normalizedQuery.anchorBatchExecutionId !== request.anchorBatchExecutionId
        || (reuse && response.queryHash !== previousHash)) throw new Error('查询来源或结果快照已变化，请重新查询。')
      successfulQuery.value = copyReverseTraceState(response.normalizedQuery)
    } else {
      clearResults()
      emit('operation-blocked','反查来源校验未通过')
    }
    queryResponse.value = copyReverseTraceState(response)
    resultPage.value = request.pageNo
    dirty.value = false
    if (queryResponse.value.reason) blockedReason.value = queryResponse.value.reason
  } catch (errorValue) {
    if (!current(sequence, owner)) return
    if (rejectRevokedPermission(errorValue) || task !== querySequence) return
    clearResults()
    blockedReason.value = errorValue instanceof Error ? errorValue.message : '反查查询失败，请重试。'
    emit('operation-blocked','反查查询未完成')
  } finally {
    if (sequence === requestSequence.value && task === querySequence) querying.value = false
  }
}

const changeResultPage = (page: number) => runQuery(page, true)
const changeResultPageSize = (size: number) => { resultPageSize.value = size; return runQuery(1, true) }

const loadEvidence = async (targetBatchExecutionId: string, page = 1) => {
  if (!authorized.value || !queryResponse.value?.queryHash || !successfulQuery.value || dirty.value || querying.value || !reverseTraceIdentity()) return
  const sequence = requestSequence.value
  const task = ++evidenceSequence
  const owner = reverseTraceIdentity()
  const request = copyReverseTraceState({ ...successfulQuery.value,
    queryHash: queryResponse.value.queryHash, targetBatchExecutionId,
    pageNo: page, pageSize: evidencePageSize.value })
  evidenceResponse.value = undefined
  evidenceTarget.value = targetBatchExecutionId
  evidenceOpen.value = ['evidence']
  loadingEvidence.value = true
  blockedReason.value = ''
  try {
    const response = await getReverseTraceEvidence(request)
    if (!current(sequence, owner)) return
    const snapshotInvalid = response.queryHash !== request.queryHash
      || response.catalogVersion !== request.catalogVersion || response.targetBatchExecutionId !== targetBatchExecutionId
      || !Number.isSafeInteger(response.total) || response.total! < 0
    // A formal rejection invalidates the shared snapshot even if a newer page request is pending.
    if (response.evidenceStatus === 'BLOCKED' || snapshotInvalid) {
      emit('operation-blocked','反查命中记录校验未通过')
      revokeReverseTraceSnapshot(request, request.queryHash)
      rememberedKey = undefined
      invalidate()
      dirty.value = true
      blockedReason.value = `${response.evidenceStatus === 'BLOCKED' && response.reason
        ? response.reason : '命中记录来源或快照已失效'}，请重新查询。`
      return
    }
    if (task !== evidenceSequence) return
    evidenceResponse.value = copyReverseTraceState(response)
    evidencePage.value = page
  } catch (errorValue) {
    if (!current(sequence, owner)) return
    if (rejectRevokedPermission(errorValue) || task !== evidenceSequence) return
    evidenceResponse.value = undefined
    blockedReason.value = errorValue instanceof Error ? errorValue.message : '命中记录加载失败，请重试。'
    emit('operation-blocked','反查命中记录未读取完成')
  } finally {
    if (sequence === requestSequence.value && task === evidenceSequence) loadingEvidence.value = false
  }
}
const changeEvidencePage = (page: number) => loadEvidence(evidenceTarget.value, page)
const changeEvidencePageSize = (size: number) => { evidencePageSize.value = size; return changeEvidencePage(1) }

const openTargetDetail = async (targetBatchExecutionId: string) => {
  if (dirty.value || !successfulQuery.value || !queryResponse.value?.list.some((row) => row.batchExecutionId === targetBatchExecutionId)) return
  const key = saveState()
  if (!key) return
  invalidate()
  emit('update:visible', false)
  await router.push({
    path: reverseTraceDetailPath,
    query: {
      batchExecutionId: String(targetBatchExecutionId),
      from: reverseTraceHistoryPath,
      reverseTraceReturn: key
    }
  })
}

const close = () => {
  rememberedKey = saveState()
  invalidate()
  emit('update:visible', false)
}

watch(conditions, () => {
  if (settingConditions) return
  conditionRevision++
  invalidateResults()
  dirty.value = true
}, { deep: true, flush: 'sync' })

watch(() => [props.visible, props.anchorBatchExecutionId, props.restoreKey, reverseTraceIdentity()], (values, previous) => {
  if (previous && values[3] !== previous[3]) permissionDenied.value = false
  if (previous && (values[1] !== previous[1] || values[2] !== previous[2] || values[3] !== previous[3])) rememberedKey = undefined
  invalidate()
  searchText.value = ''
  if (!props.visible) return
  const saved = readReverseTraceState(rememberedKey || props.restoreKey)
  settingConditions = true
  releaseApprovedTime.value = saved?.anchorBatchExecutionId === props.anchorBatchExecutionId ? saved.releaseApprovedTime : undefined
  settingConditions = false
  void loadCatalog(saved, false)
}, { immediate: true })

watch(releaseApprovedTime, () => {
  if (settingConditions) return
  if (successfulQuery.value && queryResponse.value?.queryHash) revokeReverseTraceSnapshot(successfulQuery.value, queryResponse.value.queryHash)
  rememberedKey = undefined
  if (props.visible) void loadCatalog()
}, { deep: true, flush: 'sync' })

onBeforeUnmount(invalidate)

const resolveReverseSourceStatus = (status?: string) => status === 'RELEASED_HISTORY'
  ? '已放行历史记录' : status ? '来源状态未识别，请查看技术详情' : '未记录来源状态'

</script>

<style scoped>
.batch-reverse-trace-panel { display: grid; gap: 14px; min-width: 0; }
.batch-reverse-trace-panel > * { min-width: 0; }
.batch-reverse-trace-panel__context { display: block; color: #64748b; white-space: normal; }
.batch-reverse-trace-panel__anchor,
.batch-reverse-trace-panel__scope,
.batch-reverse-trace-panel__logic,
.batch-reverse-trace-panel__conditions-header,
.batch-reverse-trace-panel__results-header { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.batch-reverse-trace-panel__section-title { color: #1f2d3d; font-weight: 600; }
.batch-reverse-trace-panel__search, .batch-reverse-trace-panel__editor { display: grid; gap: 10px; }
.batch-reverse-trace-panel__search-input { width: 100%; min-width: 0; }
.batch-reverse-trace-panel__search-input :deep(.el-select__wrapper) { min-height: 52px; padding: 10px; }
.batch-reverse-trace-panel__token { display: inline-flex; align-items: center; gap: 8px; max-width: 100%; }
.batch-reverse-trace-panel__token :deep(.el-tag) { height: auto; min-height: 28px; max-width: 100%; white-space: normal; }
.batch-reverse-trace-panel__token-button { border: 0; padding: 2px 0; background: transparent; color: inherit; font: inherit; text-align: left; cursor: pointer; overflow-wrap: anywhere; }
.batch-reverse-trace-panel__and { color: #64748b; }
.batch-reverse-trace-panel__actions { display: flex; justify-content: flex-end; gap: 8px; }
@media (max-width: 720px) {
  .batch-reverse-trace-panel__scope { flex-wrap: wrap; }
  .batch-reverse-trace-panel__scope :deep(.el-date-editor) { width: 100%; min-width: 0; flex: 1 1 100%; }
  .batch-reverse-trace-panel__token :deep(.el-tag__content) { min-width: 0; }
  .batch-reverse-trace-panel :deep(.el-pagination) { flex-wrap: wrap; }
}
</style>
