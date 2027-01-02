<template>
  <ContentWrap class="edhr-record-viewport">
    <div
      class="edhr-history-standard-list"
      data-edhr-batch-history-page
      data-edhr-history-standard-list
    >
      <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" show-icon />
      <UnifiedListTemplate
        table-key="mes.pro.edhr-batch-history"
        single-line-toolbar
        :query-model="queryParams"
        :filter-definitions="filterDefinitions"
        :quick-filter-state="quickFilter.state"
        :selected-filter-definition="quickFilter.selectedDefinition.value"
        :operator-options="quickFilter.operatorOptions.value"
        :columns="columns"
        :column-saving="columnSaving || columnLoading"
        reorderable-columns
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @update:quick-filter-state="updateQuickFilterState"
        @quick-filter-query="quickFilter.applyQuickFilter"
        @column-change="saveColumnConfig"
        @pagination="getBatchList"
      >
        <template #actions>
          <el-button type="primary" plain @click="statisticsVisible = true">物料映射统计</el-button>
        </template>
        <template #table="{ resolveRows }">
          <el-table
            v-loading="loading || columnLoading"
            :data="resolveRows(batchList)"
            height="100%"
            row-key="key"
            border
            stripe
            show-overflow-tooltip
            data-edhr-history-table
            data-edhr-history-batch-list
            data-user-table-column-explicit
            data-user-table-key="mes.pro.edhr-batch-history"
            @header-dragend="handleHeaderDragend"
          >
            <el-table-column
              v-for="column in visibleColumns"
              :key="column.key"
              :column-key="column.key"
              :prop="column.key"
              :label="column.label"
              :width="getColumnWidthString(column.key, column.width)"
              :fixed="column.key === 'operation' ? 'right' : false"
              align="center"
            >
              <template #default="{ row }">
                <template v-if="column.key === 'operation'">
                  <el-button
                    link
                    type="primary"
                    data-edhr-history-detail-action
                    @click="openActiveOrderDetail(row)"
                  >详情</el-button>
                  <el-button
                    v-if="reverseTraceAllowed && row.batchExecutionId"
                    link
                    type="primary"
                    data-edhr-history-reverse-trace
                    @click="openReverseTrace(row)"
                  >反查</el-button>
                </template>
                <el-tag v-else-if="column.key === 'statusLabel'" :type="row.statusLabel === '已作废' ? 'danger' : 'primary'" data-edhr-history-batch-status>{{
                  row.statusLabel
                }}</el-tag>
                <span
                  v-else-if="
                    ['startedAt', 'pqcReleasedAt', 'releaseApprovedAt'].includes(column.key)
                  "
                  >{{ formatTime(row[column.key]) }}</span
                >
                <WorkOrderCodeLink :code="row.workOrderCode" v-else-if="column.key === 'workOrderCode'" />
                <span v-else>{{ row[column.key] }}</span>
              </template>
            </el-table-column>
            <template #empty>
              <span v-if="loading || columnLoading" aria-hidden="true"></span>
              <el-empty v-else :description="loadError ? '加载失败，请重试' : '暂无追溯记录'" />
            </template>
          </el-table>
        </template>
      </UnifiedListTemplate>
      <ReplacementStatisticsDialog v-if="statisticsVisible" @closed="statisticsVisible = false" />
      <el-alert
        v-if="reverseTraceNotice"
        :title="reverseTraceNotice"
        type="info"
        :closable="false"
        show-icon
      />
      <BatchReverseTracePanel
        @operation-blocked="workflowLog.blocked"
        v-model:visible="reverseTraceVisible"
        :anchor-batch-execution-id="reverseTraceBatchExecutionId"
        :restore-key="reverseTraceRestoreKey"
        :history-list-state="queryParams"
      />
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import '@/views/mes/pro/edhr-batch/record-viewport.css'
import dayjs from 'dayjs'
import { ElMessage } from 'element-plus'
import { computed, onActivated, onDeactivated, onMounted, reactive, ref, watch } from 'vue'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition,
  type TableQuickFilterState
} from '@/hooks/web/useTableQuickFilter'
import {
  useUserTableColumns,
  type UserTableColumnDefinition
} from '@/hooks/web/useUserTableColumns'
import { useRoute, useRouter } from 'vue-router'

import { useWorkflowInteractionLog } from '@/views/mes/pro/processpool/workflowInteractionLog'
const workflowLog = useWorkflowInteractionLog('MARKET_RELEASE')
import BatchReverseTracePanel from './components/BatchReverseTracePanel.vue'
import ReplacementStatisticsDialog from './components/ReplacementStatisticsDialog.vue'
import { canReverseTrace, readReverseTraceState } from './reverseTraceState'
import { hasPermission } from '@/directives/permission/hasPermi'
import { loadHistoryPage } from './historyPagination'
import { buildHistorySources, type HistoryRow, type HistoryFilters } from './historySources'
const router = useRouter()
const route = useRoute()
const loading = ref(true)
const loadError = ref('')
const batchList = ref<HistoryRow[]>([])
const total = ref(0)
let listRequestSequence = 0
const reverseTraceVisible = ref(false)
const statisticsVisible = ref(false)
const reverseTraceBatchExecutionId = ref('')
const reverseTraceAllowed = computed(canReverseTrace)
const reverseTraceRestoreKey = ref<string>()
const reverseTraceNotice = computed(() =>
  route.query.reverseTraceExpired === '1'
    ? '原反查状态已丢失、过期或身份权限已变化，请选择原批次重新查询。'
    : ''
)
let historyMounted = false

const emptyHistoryQuery = (): HistoryFilters & { pageNo: number; pageSize: number } => ({
  pageNo: 1,
  pageSize: 20,
  workOrderCode: '',
  productName: '',
  materialSpecification: '',
  orderQuantity: undefined,
  exactBatchCode: '',
  exactMaterialLot: '',
  batchCode: '',
  releaseApprovedTime: undefined,
  joinedDateRange: undefined,
  tracePerson: '',
  traceEquipment: '',
  traceMaterial: '',
  traceMaterialLot: ''
})
const queryParams = reactive(emptyHistoryQuery())

const formatTime = (value?: string | number | null) => {
  if (value == null || value === '') return '--'
  const formatted = dayjs(value)
  return formatted.isValid() ? formatted.format('YYYY-MM-DD HH:mm:ss') : String(value)
}

const getBatchList = async () => {
  const sequence = ++listRequestSequence
  loading.value = true
  loadError.value = ''
  try {
    const data = await loadHistoryPage(
      buildHistorySources({ ...queryParams }, hasPermission),
      queryParams.pageNo,
      queryParams.pageSize
    )
    if (sequence !== listRequestSequence) return
    batchList.value = data.list
    total.value = data.total
  } catch (error) {
    if (sequence !== listRequestSequence) return
    batchList.value = []
    total.value = 0
    loadError.value = error instanceof Error ? error.message : '历史追溯列表加载失败。'
  } finally {
    if (sequence === listRequestSequence) loading.value = false
  }
}

const filterDefinitions: TableQuickFilterDefinition[] = [
  { key: 'materialSpecification', label: '规格型号', type: 'text', queryParamKey: 'materialSpecification', operators: ['contains'] },
  { key: 'orderQuantity', label: '订单生产数量', type: 'text', placeholder: '输入订单生产数量', queryParamKey: 'orderQuantity', operators: ['eq'] },
  { key: 'exactBatchCode', label: '指定生产批号', type: 'text', queryParamKey: 'exactBatchCode', operators: ['eq'] },
  { key: 'exactMaterialLot', label: '指定来料批号', type: 'text', queryParamKey: 'exactMaterialLot', operators: ['eq'] },
  {
    key: 'workOrderCode',
    label: '工单号',
    type: 'text',
    queryParamKey: 'workOrderCode',
    operators: ['contains']
  },
  {
    key: 'productName',
    label: '产品名称',
    type: 'text',
    queryParamKey: 'productName',
    operators: ['contains']
  },
  {
    key: 'batchCode',
    label: '生产批号',
    type: 'text',
    queryParamKey: 'batchCode',
    operators: ['contains']
  },
  {
    key: 'tracePerson',
    label: '人员',
    placeholder: '姓名或工号/账号',
    type: 'text',
    queryParamKey: 'tracePerson',
    operators: ['contains']
  },
  {
    key: 'traceEquipment',
    label: '设备',
    placeholder: '设备编码或名称',
    type: 'text',
    queryParamKey: 'traceEquipment',
    operators: ['contains']
  },
  {
    key: 'traceMaterial',
    label: '物料',
    placeholder: '物料编码或名称',
    type: 'text',
    queryParamKey: 'traceMaterial',
    operators: ['contains']
  },
  {
    key: 'traceMaterialLot',
    label: '物料批号',
    type: 'text',
    queryParamKey: 'traceMaterialLot',
    operators: ['contains']
  },
  {
    key: 'joinedDateRange',
    label: '加入活跃订单时间',
    type: 'dateRange',
    queryParamKey: 'joinedDateRange',
    operators: ['between']
  },
  {
    key: 'releaseApprovedTime',
    label: '上市放行时间',
    type: 'dateRange',
    queryParamKey: 'releaseApprovedTime',
    operators: ['between']
  }
]
const defaultColumns: UserTableColumnDefinition[] = [
  { key: 'recordCode', label: '记录编号', width: 200 },
  { key: 'batchExecutionCode', label: '批次执行编码', width: 210 },
  { key: 'workOrderCode', label: '工单号', width: 220 },
  { key: 'productName', label: '产品名称', width: 200 },
  { key: 'materialSpecification', label: '规格型号', width: 180 },
  { key: 'orderQuantity', label: '订单生产数量（支）', width: 160 },
  { key: 'batchCode', label: '生产批号', width: 210 },
  { key: 'startedAt', label: '开始时间', width: 180 },
  { key: 'pqcReleasedAt', label: 'PQC放行时间', width: 180 },
  { key: 'releaseApprovedAt', label: '上市放行时间', width: 180 },
  { key: 'statusLabel', label: '状态', width: 100 },
  { key: 'operation', label: '操作', width: 190, movable: false, business: false, hideable: false }
]
const {
  columns,
  loading: columnLoading,
  saving: columnSaving,
  isColumnVisible,
  getColumnWidthString,
  handleHeaderDragend,
  saveConfig: saveColumnConfig
} = useUserTableColumns('mes.pro.edhr-batch-history', defaultColumns, { reorderable: true })
const visibleColumns = computed(() => columns.value.filter((column) => isColumnVisible(column.key)))
const quickFilter = useTableQuickFilter(
  'mes.pro.edhr-batch-history',
  filterDefinitions,
  queryParams,
  getBatchList
)
const restoreHistoryFilterState = () => {
  const conditions = filterDefinitions.flatMap((definition) => {
    const value = queryParams[definition.key as keyof HistoryFilters]
    if (value === undefined || value === '' || (Array.isArray(value) && !value.length)) return []
    return [{
      id: `history-${definition.key}`,
      key: definition.key,
      operator: definition.operators![0],
      value: Array.isArray(value) ? value[0] : value,
      valueEnd: Array.isArray(value) ? value[1] : undefined
    }]
  })
  quickFilter.updateState({
    conditions,
    appliedConditions: conditions,
    activeConditionId: conditions[0]?.id
  })
}
const updateQuickFilterState = async (next: Partial<TableQuickFilterState>) => {
  const previousCount = quickFilter.state.conditions?.length ?? 0
  quickFilter.updateState(next)
  if (next.conditions && next.conditions.length < previousCount)
    await quickFilter.applyQuickFilter()
}

const openActiveOrderDetail = async (batch: HistoryRow) => {
  if (!batch.batchExecutionId && !batch.activeOrderId) {
    ElMessage.error('当前历史追溯记录缺少正式来源编号，无法查看详情。')
    return
  }
  const historyListState = JSON.stringify(queryParams)
  await router.replace({ query: { ...route.query, historyListState } })
  await router.push({
    path: '/mes/pro/feedback/edhr-batch-execution/active-order-detail',
    query: {
      ...(batch.batchExecutionId
        ? { batchExecutionId: String(batch.batchExecutionId), releaseTransactionId: batch.releaseTransactionId }
        : { activeOrderId: String(batch.activeOrderId) }),
      from: '/mes/pro/feedback/edhr-batch-history',
      historyListState
    }
  })
}

const openReverseTrace = (batch: HistoryRow) => {
  if (!batch.batchExecutionId || !reverseTraceAllowed.value) return
  reverseTraceBatchExecutionId.value = String(batch.batchExecutionId)
  reverseTraceRestoreKey.value = undefined
  reverseTraceVisible.value = true
}

watch(
  () => [route.query.reverseTraceRestore, reverseTraceAllowed.value],
  () => {
    reverseTraceVisible.value = false
    const key = route.query.reverseTraceRestore
    if (typeof key !== 'string') return
    if (!reverseTraceAllowed.value) {
      loadError.value = '反查权限已变化，请重新查询。'
      return
    }
    const saved = readReverseTraceState(key)
    if (saved?.historyListState) {
      Object.assign(queryParams, saved.historyListState)
      restoreHistoryFilterState()
      if (historyMounted) void getBatchList()
    }
    const anchor = saved?.anchorBatchExecutionId || route.query.reverseTraceAnchor
    if (typeof anchor !== 'string' || !/^[1-9]\d*$/.test(anchor)) {
      loadError.value = '原反查状态已丢失，请重新查询。'
      return
    }
    reverseTraceBatchExecutionId.value = anchor
    reverseTraceRestoreKey.value = key
    reverseTraceVisible.value = true
  },
  { immediate: true }
)

// 标签页按路径缓存。下一单签完再进入同一历史页时，不能沿用上一单的筛选或页码。
let historyDeactivated = false
onDeactivated(() => { historyDeactivated = true })
onActivated(() => {
  if (!historyDeactivated) return
  historyDeactivated = false
  const { batchExecutionId, workOrderCode, batchCode, historyListState, reverseTraceRestore } = route.query
  if (!batchExecutionId || historyListState || reverseTraceRestore ||
    typeof workOrderCode !== 'string' || typeof batchCode !== 'string') return
  Object.assign(queryParams, emptyHistoryQuery(), {
    pageSize: queryParams.pageSize, workOrderCode: workOrderCode.trim(), batchCode: batchCode.trim()
  })
  restoreHistoryFilterState()
  void getBatchList()
})

onMounted(() => {
  if (!readReverseTraceState(route.query.reverseTraceRestore)?.historyListState) {
    if (typeof route.query.historyListState === 'string') {
      try {
        const saved = JSON.parse(route.query.historyListState)
        if (!saved || typeof saved !== 'object' || Array.isArray(saved)) throw new Error('列表返回状态无效。')
        if (!Number.isInteger(saved.pageNo) || saved.pageNo < 1 ||
            !Number.isInteger(saved.pageSize) || saved.pageSize < 1) throw new Error('列表分页状态无效。')
        for (const [key, value] of Object.entries(saved)) {
          if (key === 'pageNo' || key === 'pageSize') continue
          if (!(key in queryParams)) throw new Error('列表筛选状态无效。')
          if (key === 'releaseApprovedTime' || key === 'joinedDateRange') {
            if (!Array.isArray(value) || (value.length !== 0 && value.length !== 2) || !value.every(item => typeof item === 'string')) throw new Error('日期筛选状态无效。')
          } else if (key === 'orderQuantity') {
            if (typeof value !== 'string' && typeof value !== 'number') throw new Error('数量筛选状态无效。')
          } else if (typeof value !== 'string') throw new Error('列表筛选状态无效。')
        }
        for (const key of Object.keys(queryParams)) {
          if (Object.prototype.hasOwnProperty.call(saved, key)) {
            ;(queryParams as Record<string, unknown>)[key] = saved[key]
          }
        }
      } catch {
        loading.value = false
        loadError.value = '列表返回状态无效，请重新进入历史列表。'
        return
      }
    } else {
      queryParams.workOrderCode = String(route.query.workOrderCode || '').trim()
      queryParams.batchCode = String(route.query.batchCode || '').trim()
    }
    restoreHistoryFilterState()
  }
  historyMounted = true
  void getBatchList()
})

</script>
