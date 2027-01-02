<template>
  <el-drawer
    :model-value="visible"
    title="反查关联批次"
    :size="drawerWidth"
    append-to-body
    destroy-on-close
    class="reverse-trace-drawer"
    data-edhr-reverse-trace-panel
    @close="close"
    @opened="restoreScroll"
    @scroll.capture="rememberScroll"
  >
    <template #header="{ titleId, titleClass }">
      <div class="batch-reverse-trace-panel__heading">
        <h2 :id="titleId" :class="titleClass">反查关联批次</h2>
      </div>
    </template>
    <div ref="panelBody" class="batch-reverse-trace-panel">
      <el-alert v-if="catalogError" :title="catalogError" type="error" :closable="false" show-icon />
      <el-button v-if="catalogError" @click="loadCatalog()">重新加载目录</el-button>
      <el-alert v-if="blockedReason" :title="blockedReason" type="warning" :closable="false" show-icon />

      <div class="batch-reverse-trace-panel__anchor">
        <div class="batch-reverse-trace-panel__anchor-info">
          <span>当前批次</span>
          <strong>{{ catalog?.chainContext?.batchExecutionCode || '批次信息加载中' }}</strong>
        </div>
      </div>

      <section class="batch-reverse-trace-panel__filters" aria-label="反查搜索设置">
      <div class="batch-reverse-trace-panel__scope">
        <div class="batch-reverse-trace-panel__scope-label">
          <span class="batch-reverse-trace-panel__section-title">加入活跃订单时间</span>
        </div>
        <el-date-picker
          v-model="joinedDateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          aria-label="加入活跃订单时间"
          data-edhr-reverse-trace-joined-scope
        />
        <div class="batch-reverse-trace-panel__scope-label">
          <span class="batch-reverse-trace-panel__section-title">上市放行时间</span>
        </div>
        <el-date-picker
          v-model="releaseApprovedTime"
          aria-label="上市放行时间"
          type="datetimerange"
          value-format="YYYY-MM-DD HH:mm:ss"
          range-separator="至"
          start-placeholder="开始放行时间"
          end-placeholder="结束放行时间"
          data-edhr-reverse-trace-release-scope
        />
      </div>

      <el-radio-group v-model="matchMode" aria-label="匹配范围">
        <el-radio-button value="SAME_BATCH">同一批次</el-radio-button>
        <el-radio-button value="SAME_OPERATION">同一次生产操作</el-radio-button>
      </el-radio-group>
      <div class="batch-reverse-trace-panel__search">
        <div class="batch-reverse-trace-panel__search-heading">
          <label class="batch-reverse-trace-panel__section-title" for="reverse-trace-search">搜索反查条件</label>
          <span class="batch-reverse-trace-panel__count">已选 {{ conditions.length }} / 10</span>
        </div>
        <el-radio-group v-model="searchCategory" aria-label="条件类型" class="batch-reverse-trace-panel__categories" @change="filterCatalog('')">
          <el-radio-button v-for="category in categories" :key="category" :value="category">{{ categoryLabels[category] }}</el-radio-button>
        </el-radio-group>
        <el-select
          :key="searchCategory"
          id="reverse-trace-search"
          :model-value="selectedItemKeys"
          multiple
          filterable
          :reserve-keyword="false"
          :multiple-limit="10"
          :disabled="!!catalogError || !authorized"
          :filter-method="filterCatalog"
          :placeholder="searchPlaceholder"
          :no-match-text="searchHint"
          :no-data-text="searchHint"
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
                <div :ref="(element) => setDateLayer(condition.conditionId, element)"></div>
                <div v-if="dateLayers[condition.conditionId]" class="batch-reverse-trace-panel__editor" :data-edhr-reverse-trace-condition="index">
                  <strong>{{ categoryLabels[condition.category] }} · {{ condition.item.label || condition.item.evidenceKey }}</strong>
                  <small class="batch-reverse-trace-panel__context">{{ itemContext(condition.item) }}</small>
                  <small v-if="conditionErrors[index]" role="alert">{{ conditionErrors[index] }}</small>
                  <label v-if="condition.category === 'PARAMETER'">参数匹配范围</label>
                  <el-select :append-to="dateLayers[condition.conditionId]" v-if="condition.category === 'PARAMETER'" v-model="condition.identityScope" aria-label="参数匹配范围">
                    <el-option value="EXACT" label="当前工艺定义" />
                    <el-option value="PROCESS_PARAMETER" label="同工序同参数（跨版本）" />
                  </el-select>
                  <label v-if="condition.category !== 'PARAMETER' && conditionProcessOptions(condition).length">工序</label>
                  <el-select :append-to="dateLayers[condition.conditionId]" v-if="condition.category !== 'PARAMETER' && conditionProcessOptions(condition).length" v-model="condition.processId" clearable placeholder="不限工序" aria-label="工序">
                    <el-option v-for="process in conditionProcessOptions(condition)" :key="process.id" :value="process.id" :label="process.name" />
                  </el-select>
                  <label>记录时间</label>
                  <el-date-picker v-if="dateLayers[condition.conditionId]" :append-to="dateLayers[condition.conditionId]" v-model="condition.occurredTime" type="datetimerange" value-format="YYYY-MM-DD HH:mm:ss" start-placeholder="记录开始时间" end-placeholder="记录结束时间" aria-label="记录时间" />
                  <label>比较方式</label>
                  <el-select :append-to="dateLayers[condition.conditionId]" v-model="condition.operator" aria-label="比较方式" data-edhr-reverse-trace-operator>
                    <el-option v-for="operator in condition.item.allowedOperators" :key="operator" :label="operatorLabel(operator)" :value="operator" />
                  </el-select>
                  <label v-if="condition.operator !== 'OUT_OF_LIMIT'">比较值</label>
                  <el-input v-if="isIdentityItem(condition.item)" :model-value="displayConditionValue(condition.item, condition.value)" readonly aria-label="比较值" />
                  <el-select :append-to="dateLayers[condition.conditionId]" v-else-if="condition.operator !== 'OUT_OF_LIMIT' && condition.item.allowedValues?.length" v-model="condition.value" aria-label="比较值" data-edhr-reverse-trace-value>
                    <el-option v-for="value in condition.item.allowedValues" :key="value" :label="value" :value="value" />
                  </el-select>
                  <div v-else-if="condition.operator === 'BETWEEN'" class="batch-reverse-trace-panel__range">
                    <el-input :model-value="rangeBound(condition, 0)" aria-label="最小值" placeholder="最小值" @update:model-value="setRangeBound(condition, 0, $event)" />
                    <span>至</span>
                    <el-input :model-value="rangeBound(condition, 1)" aria-label="最大值" placeholder="最大值" @update:model-value="setRangeBound(condition, 1, $event)" />
                    <span v-if="condition.item.unit">{{ condition.item.unit }}</span>
                  </div>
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
        <small v-if="catalogLoading" role="status">正在读取搜索条件…</small>
        <template v-for="category in categories" :key="category">
          <el-alert v-if="categoryStatus(category)?.status === 'BLOCKED'" :title="categoryLabels[category] + '：' + (categoryStatus(category)?.reason || '来源不可用')" type="error" :closable="false" show-icon />
        </template>
      </div>

      <el-alert
        v-if="dirty && conditions.length && !querying && !blockedReason"
        title="条件已修改，请重新查询。"
        type="info"
        :closable="false"
        show-icon
      />

      <div class="batch-reverse-trace-panel__actions">
        <el-button data-edhr-reverse-trace-reset @click="resetConditions">重置</el-button>
        <el-button type="primary" :disabled="!conditions.length || querying || !catalog?.catalogVersion || !!catalogError || conditionErrors.some(Boolean) || !authorized" data-edhr-reverse-trace-query @click="runQuery()">
          {{ querying ? '正在核对批次…' : '查询' }}
        </el-button>
      </div>

      </section>

      <div v-if="!queryResponse && !querying && !catalogError && !blockedReason" class="batch-reverse-trace-panel__empty">
        <svg width="44" height="44" viewBox="0 0 44 44" fill="none" aria-hidden="true">
          <rect x="6" y="5" width="24" height="31" rx="4" stroke="currentColor" stroke-width="1.5" />
          <path d="M12 13h12M12 19h7M12 25h5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
          <circle cx="29" cy="28" r="7" fill="var(--el-bg-color)" stroke="currentColor" stroke-width="1.5" />
          <path d="m34 33 5 5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
        </svg>
        <strong>{{ catalogLoading ? '正在读取可用条件' : '从一个条件开始追溯' }}</strong>
        <p>{{ catalogLoading ? '读取完成后，即可选择并组合搜索条件' : '添加人员、设备或工艺参数等条件，查询关联批次' }}</p>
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
        <p v-if="queryResponse.coverageStatus === 'COMPLETE' && queryResponse.total != null" role="status" data-edhr-reverse-trace-batch-count>
          共命中 {{ queryResponse.batchCount }} 个生产批次，涉及 {{ queryResponse.orderCount }} 个订单（{{ queryResponse.total }} 条批次执行记录）。
        </p>
        <el-table v-if="queryResponse.list?.length" :data="queryResponse.list" border stripe data-edhr-reverse-trace-result-table>
          <el-table-column prop="batchExecutionCode" label="批次执行" min-width="150" />
          <el-table-column prop="batchCode" label="生产批号" min-width="150" />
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
  getReverseTraceSearchCatalog,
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

type CatalogResponse = Awaited<ReturnType<typeof getReverseTraceSearchCatalog>>
const categoryCatalogs = ref<Partial<Record<ReverseTraceCategory, CatalogResponse>>>({})
const categoryLoading = ref<Partial<Record<ReverseTraceCategory, boolean>>>({})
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
// Keep date popups inside the parent popover, but outside its scrolling editor.
const dateLayers = ref<Record<string, HTMLElement>>({})
const setDateLayer = (conditionId: string, element: unknown) => {
  if (element && dateLayers.value[conditionId] !== element) dateLayers.value[conditionId] = element as HTMLElement
  else if (!element && dateLayers.value[conditionId]) delete dateLayers.value[conditionId]
}
const matchMode = ref<'SAME_BATCH' | 'SAME_OPERATION'>('SAME_BATCH')
const releaseApprovedTime = ref<string[] | undefined>()
const joinedDateRange = ref<string[] | undefined>()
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

const drawerBody = () => panelBody.value?.closest<HTMLElement>('.el-drawer__body')
const rememberScroll = () => { scrollTop.value = drawerBody()?.scrollTop ?? 0 }
const restoreScroll = () => { const body = drawerBody(); if (body) body.scrollTop = scrollTop.value }

const targetScope = computed<ReverseTraceTargetScope>(() => ({
  kind: 'RELEASED_HISTORY',
  joinedDateRange: joinedDateRange.value?.length ? [...joinedDateRange.value] : undefined,
  releaseApprovedFrom: releaseApprovedTime.value?.[0],
  releaseApprovedTo: releaseApprovedTime.value?.[1]
}))

const searchText = ref('')
const searchCategory = ref<ReverseTraceCategory>()
const searchResultLimit = 20
const searchPlaceholder = computed(() => searchCategory.value
  ? ({ PERSON: '输入姓名，如：张三', EQUIPMENT: '输入设备名称，如：气密测试仪', FIELD: '输入字段名称或记录值', PARAMETER: '输入工序和参数名称，如：粗洗 功率', INSPECTION: '输入检验项目名称或结果', MATERIAL: '输入物料名称或批号' })[searchCategory.value]
  : '请先选择上方的条件类型')
const catalogLoading = computed(() => categories.some(category => categoryLoading.value[category]))
const selectedItemKeys = computed(() => conditions.value.map(row => itemKey(row.item)))
const isIdentityItem = (item: ReverseTraceCatalogItem) => item.category === 'PERSON' || item.category === 'EQUIPMENT'
const displayConditionValue = (item: ReverseTraceCatalogItem, value: unknown) => {
  if (!isIdentityItem(item)) return String(value ?? '已记录')
  if (String(value) !== String(item.savedValue)) return '条件已失效，请重新选择'
  return item.displayValue?.trim() || '名称缺失，请补全来源记录'
}
const catalogItemLabel = (item: ReverseTraceCatalogItem) =>
  `${categoryLabels[item.category]} · ${item.label || item.evidenceKey}：${displayConditionValue(item, item.savedValue)}${item.unit ? ' ' + item.unit : ''}`
// Personnel/equipment conditions match identity across records; sourceRef is not a query condition.
// Keep the full catalog for formal validation and evidence; collapse only equivalent choices.
const searchChoiceKey = (item: ReverseTraceCatalogItem) => isIdentityItem(item)
  ? [item.category, item.sourceView, item.evidenceKey, item.savedValue].map(value => encodeURIComponent(value ?? '')).join('|')
  : itemKey(item)
const matchingSearchItems = computed(() => {
  const words = searchText.value.trim().toLocaleLowerCase().split(/\s+/).filter(Boolean)
  if (!searchCategory.value || !words.length) return []
  const choices = new Map<string, ReverseTraceCatalogItem>()
  for (const item of catalog.value?.items || []) {
    if (item.category !== searchCategory.value) continue
    const text = [catalogItemLabel(item), item.evidenceKey, itemContext(item), ...Object.values(item.qualifiers || {})].join(' ').toLocaleLowerCase()
    if (!words.every(word => text.includes(word))) continue
    const key = searchChoiceKey(item)
    if (!choices.has(key) || selectedItemKeys.value.includes(itemKey(item))) choices.set(key, item)
  }
  return [...choices.values()]
})
const searchItems = computed(() => matchingSearchItems.value.slice(0, searchResultLimit))
const searchHint = computed(() => {
  if (catalogError.value) return '条件加载失败，请重新加载目录'
  if (catalogLoading.value) return '正在读取搜索条件…'
  if (!searchCategory.value) return '请选择条件类型，例如人员或设备'
  if (categoryStatus(searchCategory.value)?.status === 'BLOCKED') return '此类条件来源不可用，请查看错误提示'
  if (!catalog.value?.items.some(item => item.category === searchCategory.value)) return '当前批次没有此类可用条件'
  if (!searchText.value.trim()) return searchPlaceholder.value
  const count = matchingSearchItems.value.length
  if (!count) return '没有匹配的条件，请调整名称或关键词'
  if (count > searchResultLimit) return `匹配 ${count} 项，仅显示前 ${searchResultLimit} 项；请补充关键词缩小范围`
  return `匹配 ${count} 项，请选择要添加的条件`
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
const conditionScopeSummary = (row: ConditionRow) => [
  row.processId && (conditionProcessOptions(row).find(process => process.id === row.processId)?.name || row.processId),
  row.identityScope === 'PROCESS_PARAMETER' && '跨版本',
  row.occurredTime?.length === 2 && `记录 ${row.occurredTime[0]} 至 ${row.occurredTime[1]}`
].filter(Boolean).join(' · ')
const conditionSummary = (row: ConditionRow) =>
  `${categoryLabels[row.category]} · ${row.item.label || row.item.evidenceKey} ${operatorLabel(row.operator)}${row.operator === 'OUT_OF_LIMIT' ? '' : ' ' + (row.operator === 'BETWEEN' ? String(row.value).split(',').map(value => value.trim()).join(' 至 ') : displayConditionValue(row.item, row.value)) + (row.item.unit ? ' ' + row.item.unit : '')}${conditionScopeSummary(row) ? ' · ' + conditionScopeSummary(row) : ''}`

const categoryStatus = (category: ReverseTraceCategory) =>
  categoryCatalogs.value[category]?.categories.find((item) => item.category === category)

const operatorLabel = (operator: string) =>
  ({ EQ: '等于', NE: '不等于', GT: '大于', GE: '大于等于', LT: '小于', LE: '小于等于', BETWEEN: '范围内', OUT_OF_LIMIT: '超出当时标准', JUDGEMENT_EQ: '判定等于' })[operator] || operator

const conditionProcessOptions = (row: ConditionRow) => {
  if (row.category === 'PARAMETER') {
    const processId = row.item.qualifiers?.processId || row.item.sourceContext?.processId
    return processId ? [{ id: processId, name: row.item.sourceContext?.processName || row.item.qualifiers?.processName || processId }] : []
  }
  const processes = new Map<string, string>()
  for (const catalog of Object.values(categoryCatalogs.value)) {
    for (const item of catalog?.items || []) {
      if (item.evidenceKey !== row.item.evidenceKey || item.sourceView !== row.item.sourceView) continue
      const processId = item.sourceContext?.processId
      if (processId) processes.set(processId, item.sourceContext?.processName || item.qualifiers?.processName || processId)
    }
  }
  return [...processes].map(([id, name]) => ({ id, name }))
}

const itemContext = (item: ReverseTraceCatalogItem) => {
  const identity = { ...item.qualifiers, ...item.sourceContext }
  return [identity.processName, item.sourceView === 'FIELD_CHANGE' ? '字段修改记录' : item.category === 'FIELD' ? '已保存记录' : '',
    identity.templateVersionNo && `表单版本 ${identity.templateVersionNo}`,
    identity.templateVersionId && `表单版本 ${identity.templateVersionId}`,
    identity.regulationVersionId && `规程版本 ${identity.regulationVersionId}`,
    identity.sampleNo && `样本 ${identity.sampleNo}`, item.recordedStandard,
    item.parameterStatus && `记录状态 ${item.parameterStatus}`].filter(Boolean).join(' · ')
}

const formatEvidenceContext = (context?: Record<string, string>) => {
  const labels: Record<string, string> = {
    processName: '工序',
    processId: '工序ID',
    sourceProcessId: '来源工序ID',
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
    .filter(([key, value]) => key !== 'operationKey' && value !== undefined && value !== null && String(value).trim() !== '')
    .map(([key, value]) => `${labels[key] || key}：${value}`)
    .join(' · ')
}

const statusLabel = (status?: string) =>
  ({ MATCHED: '已命中', NO_MATCH: '无命中', BLOCKED: '已阻断' })[status || ''] || status || '未知'

const statusTagType = (status?: string) => (status === 'MATCHED' ? 'success' : status === 'NO_MATCH' ? 'info' : 'warning')

const rangeBound = (row: ConditionRow, index: number) => String(row.value ?? '').split(',')[index]?.trim() || ''
const setRangeBound = (row: ConditionRow, index: number, value: string) => {
  const bounds = [rangeBound(row, 0), rangeBound(row, 1)]
  bounds[index] = value
  row.value = bounds.join(',')
}
const rangeError = (row: ConditionRow) => {
  if (row.operator !== 'BETWEEN') return ''
  const bounds = String(row.value ?? '').split(',').map(value => value.trim())
  if (bounds.length !== 2 || bounds.some(value => !/^[+-]?(?:\d+(?:\.\d*)?|\.\d+)$/.test(value) || !Number.isFinite(Number(value)))) return '请填写有效的最小值和最大值。'
  return Number(bounds[0]) > Number(bounds[1]) ? '最小值不能大于最大值。' : ''
}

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
    identityScope: row.identityScope || 'EXACT',
    processId: row.processId?.trim() || undefined,
    occurredFrom: row.occurredTime?.[0],
    occurredTo: row.occurredTime?.[1],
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
    matchMode: matchMode.value,
    releaseApprovedTime: releaseApprovedTime.value,
    joinedDateRange: joinedDateRange.value,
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
  if (rangeError(row)) return rangeError(row)
  if (catalogError.value) return `条件 ${row.conditionId} 等待统一目录版本校验，请重新加载目录。`
  if (!categoryCatalogs.value[row.category] || categoryLoading.value[row.category]
    || categoryCatalogs.value[row.category]?.catalogVersion !== catalogVersion.value
    || !catalogVersion.value) return `条件 ${row.conditionId} 等待本类别完整目录校验，请重新加载本类别。`
  if (categoryStatus(row.category)?.status !== 'AVAILABLE' || !item) return `条件 ${row.conditionId} 的正式来源已失效，请删除后重新选择。`
  if (isIdentityItem(item) && (!item.displayValue?.trim() || String(row.value) !== String(item.savedValue))) return '人员或设备名称缺失或条件已失效，请重新加载并选择。'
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

const loadCategories = async (): Promise<boolean> => {
  const generation = catalogGeneration
  const owner = reverseTraceIdentity()
  const anchor = props.anchorBatchExecutionId
  const scope = copyReverseTraceState(targetScope.value)
  const isCurrent = () => generation === catalogGeneration && !!owner && owner === reverseTraceIdentity()
    && anchor === props.anchorBatchExecutionId
  if (!authorized.value || !owner || !anchor) return false
  categories.forEach(category => { categoryLoading.value[category] = true })
  try {
    const response = await getReverseTraceSearchCatalog({ anchorBatchExecutionId: anchor, targetScope: scope })
    if (!isCurrent()) return false
    if (response.anchorBatchExecutionId !== anchor || !Array.isArray(response.items) || !Array.isArray(response.categories)
      || response.categories.length !== categories.length
      || new Set(response.categories.map(status => status.category)).size !== categories.length
      || response.categories.some(status => !categories.includes(status.category)
        || !['AVAILABLE', 'BLOCKED', 'NO_RECORDED_FACT', 'NOT_APPLICABLE'].includes(status.status))
      || response.items.some(item => !categories.includes(item.category))) throw new Error('反查目录缺少完整身份或类别信息。')
    const allBlocked = response.categories.every(status => status.status === 'BLOCKED')
    if (allBlocked) {
      if (response.total !== null || response.items.length || response.categories.some(status => !status.reasonCode?.trim() || !status.reason?.trim())) {
        throw new Error('反查目录阻断信息不完整。')
      }
    } else if (!response.catalogVersion || !Number.isSafeInteger(response.total) || response.total! < 0
      || response.items.length !== response.total) throw new Error('反查目录未完整读取，请重新加载。')
    const seen = new Set<string>()
    for (const item of response.items) {
      const key = itemKey(item)
      if (seen.has(key)) throw new Error('反查目录包含重复记录，请重新加载。')
      seen.add(key)
    }
    const loaded: Partial<Record<ReverseTraceCategory, CatalogResponse>> = {}
    for (const status of response.categories) {
      const items = response.items.filter(item => item.category === status.category)
      if (status.status !== 'AVAILABLE' && items.length) throw new Error('反查目录来源状态与记录不一致。')
      if (status.status === 'BLOCKED' && (!status.reasonCode?.trim() || !status.reason?.trim())) throw new Error('反查目录阻断信息不完整。')
      loaded[status.category] = { ...response, categories: [status], items, total: status.status === 'BLOCKED' ? null : items.length }
    }
    catalogVersion.value = response.catalogVersion || ''
    categoryCatalogs.value = loaded
    revalidateConditions()
    return true
  } catch (errorValue) {
    if (!isCurrent()) return false
    if (rejectRevokedPermission(errorValue)) return false
    catalogError.value = errorValue instanceof Error ? errorValue.message : '反查目录加载失败，请检查接口和权限。'
    invalidateResults()
    return false
  } finally {
    if (isCurrent()) categories.forEach(category => { categoryLoading.value[category] = false })
  }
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
  catalogVersion.value = ''
  catalogError.value = ''
  if (!owner) { blockedReason.value = '当前身份或权限不可用，请重新查询。'; return }
  const anchor = props.anchorBatchExecutionId
  querying.value = false
  catalogError.value = ''
  blockedReason.value = ''
  clearResults()
  dirty.value = preserve || !!saved
  await loadCategories()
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
  if (conditions.value.some(condition => searchChoiceKey(condition.item) === searchChoiceKey(item))) return
  conditionSequence.value += 1
  conditions.value.push({
    conditionId: 'C' + conditionSequence.value,
    category: item.category,
    item,
    identityScope: 'EXACT',
    processId: item.category === 'PARAMETER' ? (item.qualifiers?.processId || item.sourceContext?.processId) : undefined,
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
  matchMode.value = 'SAME_BATCH'
  clearResults()
  dirty.value = false
  searchText.value = ''
  searchCategory.value = undefined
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
    matchMode: matchMode.value,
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
        || !Number.isSafeInteger(response.batchCount) || response.batchCount! < 0 || response.batchCount! > response.total!
        || !Number.isSafeInteger(response.orderCount) || response.orderCount! < 0 || response.orderCount! > response.total!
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

watch(matchMode, () => {
  if (settingConditions) return
  conditionRevision++
  invalidateResults()
  dirty.value = true
}, { flush: 'sync' })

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
  searchCategory.value = undefined
  if (!props.visible) return
  const saved = readReverseTraceState(rememberedKey || props.restoreKey)
  settingConditions = true
  matchMode.value = saved?.anchorBatchExecutionId === props.anchorBatchExecutionId ? saved.matchMode || 'SAME_BATCH' : 'SAME_BATCH'
  releaseApprovedTime.value = saved?.anchorBatchExecutionId === props.anchorBatchExecutionId ? saved.releaseApprovedTime : undefined
  joinedDateRange.value = saved?.anchorBatchExecutionId === props.anchorBatchExecutionId ? saved.joinedDateRange : undefined
  settingConditions = false
  void loadCatalog(saved, false)
}, { immediate: true })

watch([releaseApprovedTime, joinedDateRange], () => {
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
.batch-reverse-trace-panel__editor { max-height: min(540px, 65vh); overflow-y: auto; overscroll-behavior: contain; padding-right: 4px; }
.batch-reverse-trace-panel__editor label { font-size: 12px; color: var(--el-text-color-regular); margin-bottom: -6px; }
.batch-reverse-trace-panel__editor :deep(.el-date-editor) { width: 100%; min-width: 0; box-sizing: border-box; }
.batch-reverse-trace-panel__editor [role="alert"] { color: var(--el-color-danger); }
.batch-reverse-trace-panel__range { display: flex; align-items: center; gap: 8px; }
.batch-reverse-trace-panel__range > span { flex-shrink: 0; }
:global(.reverse-trace-drawer .el-drawer__header) { margin-bottom: 0; padding: 24px 28px 22px; border-bottom: 1px solid var(--el-border-color-lighter); align-items: flex-start; }
:global(.reverse-trace-drawer .el-drawer__body) { padding: 24px 28px; background: var(--el-fill-color-extra-light); }
.batch-reverse-trace-panel__heading h2 { margin: 0; color: var(--el-text-color-primary); font-size: 20px; font-weight: 600; line-height: 1.4; }
.batch-reverse-trace-panel { display: grid; gap: 20px; min-width: 0; color: var(--el-text-color-primary); }
.batch-reverse-trace-panel > * { min-width: 0; }
.batch-reverse-trace-panel__context { display: block; color: var(--el-text-color-secondary); white-space: normal; line-height: 1.7; }
.batch-reverse-trace-panel__anchor { display: flex; justify-content: space-between; align-items: center; gap: 16px; padding: 16px 20px; border: 1px solid var(--el-color-primary-light-8); border-left: 3px solid var(--el-color-primary); border-radius: 8px; background: var(--el-color-primary-light-9); }
.batch-reverse-trace-panel__anchor-info { display: grid; gap: 6px; min-width: 0; }
.batch-reverse-trace-panel__anchor-info span { font-size: 12px; color: var(--el-text-color-regular); }
.batch-reverse-trace-panel__anchor-info strong { font-size: 16px; font-weight: 600; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.batch-reverse-trace-panel__filters { display: grid; gap: 20px; padding: 24px; border: 1px solid var(--el-border-color-lighter); border-radius: 10px; background: var(--el-bg-color); }
.batch-reverse-trace-panel__scope { display: grid; grid-template-columns: 210px minmax(0, 1fr); align-items: center; gap: 16px; padding-bottom: 20px; border-bottom: 1px solid var(--el-border-color-lighter); }
.batch-reverse-trace-panel__scope-label { display: grid; gap: 6px; }
.batch-reverse-trace-panel__scope :deep(.el-date-editor) { width: 100%; min-width: 0; height: 38px; box-sizing: border-box; }
.batch-reverse-trace-panel__search-heading, .batch-reverse-trace-panel__results-header { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.batch-reverse-trace-panel__section-title { font-size: 14px; font-weight: 600; color: var(--el-text-color-primary); }
.batch-reverse-trace-panel__count { color: var(--el-text-color-secondary); font-size: 12px; font-variant-numeric: tabular-nums; }
.batch-reverse-trace-panel__search, .batch-reverse-trace-panel__editor { display: grid; gap: 12px; min-width: 0; }
.batch-reverse-trace-panel__categories { display: flex; flex-wrap: wrap; gap: 6px; padding: 5px; border-radius: 8px; background: var(--el-fill-color-light); width: fit-content; max-width: 100%; }
.batch-reverse-trace-panel__categories :deep(.el-radio-button__inner) { border: 0; border-radius: 5px; background: transparent; box-shadow: none; padding: 10px 14px; color: var(--el-text-color-regular); }
.batch-reverse-trace-panel__categories :deep(.is-active .el-radio-button__inner) { background: var(--el-color-primary); color: var(--el-color-white); box-shadow: none; }
.batch-reverse-trace-panel__categories :deep(.el-radio-button__original-radio:focus-visible + .el-radio-button__inner) { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.batch-reverse-trace-panel__search-input { width: 100%; min-width: 0; }
.batch-reverse-trace-panel__search-input :deep(.el-select__wrapper) { min-height: 56px; padding: 12px; border-radius: 7px; }
.batch-reverse-trace-panel__token { display: inline-flex; align-items: center; gap: 8px; max-width: 100%; }
.batch-reverse-trace-panel__token :deep(.el-tag) { height: auto; min-height: 30px; max-width: 100%; white-space: normal; border-radius: 5px; }
.batch-reverse-trace-panel__token :deep(.el-tag--info) { color: var(--el-color-primary-dark-2); background: var(--el-color-primary-light-9); border-color: var(--el-color-primary-light-8); }
.batch-reverse-trace-panel__token :deep(.el-tag__content) { min-width: 0; }
.batch-reverse-trace-panel__token-button { border: 0; padding: 3px 0; background: transparent; color: inherit; font: inherit; text-align: left; cursor: pointer; overflow-wrap: anywhere; }
.batch-reverse-trace-panel__and { color: var(--el-text-color-secondary); }
.batch-reverse-trace-panel__actions { display: flex; align-items: center; justify-content: flex-end; gap: 10px; border-top: 1px solid var(--el-border-color-lighter); padding-top: 18px; }
.batch-reverse-trace-panel__actions :deep(.el-button) { margin: 0; min-width: 76px; height: 36px; border-radius: 6px; }
.batch-reverse-trace-panel__empty { display: grid; justify-items: center; align-content: center; gap: 12px; min-height: 210px; padding: 28px 12px; text-align: center; }
.batch-reverse-trace-panel__empty svg { color: var(--el-color-primary-light-3); }
.batch-reverse-trace-panel__empty strong { font-size: 14px; font-weight: 500; color: var(--el-text-color-regular); }
.batch-reverse-trace-panel__empty p { margin: 0; font-size: 13px; color: var(--el-text-color-secondary); line-height: 1.7; }
.batch-reverse-trace-panel__results { display: grid; gap: 16px; padding: 20px; min-height: 140px; background: var(--el-bg-color); border: 1px solid var(--el-border-color-lighter); border-radius: 10px; }
.batch-reverse-trace-panel__results :deep(.el-table th.el-table__cell) { background: var(--el-fill-color-light); color: var(--el-text-color-regular); font-weight: 500; }
.batch-reverse-trace-panel__evidence { padding: 0 20px; background: var(--el-bg-color); border-radius: 8px; }
@media (max-width: 720px) {
  :global(.reverse-trace-drawer .el-drawer__header) { padding: 20px 16px; }
  :global(.reverse-trace-drawer .el-drawer__body) { padding: 16px; }
  .batch-reverse-trace-panel { gap: 16px; }
  .batch-reverse-trace-panel__filters, .batch-reverse-trace-panel__results { padding: 16px; }
  .batch-reverse-trace-panel__scope { grid-template-columns: minmax(0, 1fr); gap: 12px; }
  .batch-reverse-trace-panel__anchor { padding: 14px 16px; }
  .batch-reverse-trace-panel__categories { width: 100%; box-sizing: border-box; }
  .batch-reverse-trace-panel__categories :deep(.el-radio-button) { flex: 1 0 28%; }
  .batch-reverse-trace-panel__categories :deep(.el-radio-button__inner) { width: 100%; padding: 10px 6px; }
  .batch-reverse-trace-panel__actions { flex-wrap: wrap; }
  .batch-reverse-trace-panel :deep(.el-pagination) { flex-wrap: wrap; }
}
</style>
