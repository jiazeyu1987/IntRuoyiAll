<template>
  <ContentWrap class="in-process-order-viewport">
    <el-alert v-if="loadError" :title="loadError" type="error" :closable="false" show-icon />
    <UnifiedListTemplate
      table-key="mes.pro.in-process-order"
      single-line-toolbar
      :query-model="queryParams"
      :filter-definitions="filterDefinitions"
      :quick-filter-state="quickFilter.state"
      :selected-filter-definition="quickFilter.selectedDefinition.value"
      :operator-options="quickFilter.operatorOptions.value"
      :columns="columns"
      :column-filter-definitions="statusColumnFilter"
      :column-saving="columnSaving || columnLoading"
      reorderable-columns
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @update:quick-filter-state="updateQuickFilterState"
      @quick-filter-query="quickFilter.applyQuickFilter"
      @column-change="saveColumnConfig"
      @pagination="getList"
      server-filter
      :server-filter-query="getList"
    >
      <template #table="{ resolveRows }">
        <el-table
          v-loading="loading || columnLoading"
          :data="resolveRows(list)"
          height="100%"
          border
          stripe
          row-key="id"
          show-overflow-tooltip
          data-user-table-column-explicit
          data-user-table-key="mes.pro.in-process-order"
          @header-dragend="handleHeaderDragend"
        >
          <el-table-column
            v-for="column in visibleColumns"
            :key="column.key"
            :column-key="column.key"
            :prop="column.key"
            :label="column.label"
            :width="getColumnWidthString(column.key, column.width)"
            :fixed="column.key === 'workOrderCode' ? 'left' : false"
            align="center"
          >
            <template #default="{ row }">
              <template
                v-if="
                  column.key === 'productionProgressPercent' ||
                  column.key === 'inspectionProgressPercent'
                "
              >
                <span v-if="row[column.key] == null" :title="row.readBlockReason"
                  >无法读取</span
                >
                <span v-else>{{ formatProgress(row[column.key]) }}%</span>
              </template>
              <template v-else-if="column.key === 'status'">
                <el-tag
                  :type="resolveInProcessOrderStatus(row).type"
                  :title="resolveInProcessOrderStatus(row).reason"
                  >{{ resolveInProcessOrderStatus(row).label }}</el-tag
                >
              </template>
              <span v-else-if="column.key === 'joinedAt'">{{ formatDate(row.joinedAt) }}</span>
              <WorkOrderCodeLink :code="row.workOrderCode" v-else-if="column.key === 'workOrderCode'" />
              <ProductCodeLink v-else-if="column.key === 'productCode'" :code="row.productCode" />
              <span v-else-if="column.key === 'quantity'" :title="row.quantityUnit?.trim()">
                {{ displayDecimal(row.quantity) }} {{ productQuantityUnit(row.quantityUnit) }}
              </span>
              <span v-else>{{ row[column.key] }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" :width="canMapInspection ? 158 : 100" fixed="right" align="center">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row)">详情</el-button>
              <el-button
                v-if="canMapInspection && row.businessStatus === 'ACTIVE'"
                link
                type="primary"
                @click="openInspectionMapping(row)"
              >检验关联</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty :description="loadError ? '查询失败，请重试' : '暂无符合条件的在制工单'" />
          </template>
        </el-table>
      </template>
    </UnifiedListTemplate>
    <RoutePqcMapping v-if="canMapInspection" ref="inspectionMapping" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { displayDecimal } from '@/utils/decimalDisplay'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import { computed, onActivated, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { parsePositiveRouteQueryId } from '@/utils/routeQueryId'
import { requireExactJavaLong } from '@/utils/exactJavaLong'
import { checkPermi } from '@/utils/permission'
import RoutePqcMapping from '../route/RoutePqcMapping.vue'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import {
  useTableQuickFilter,
  type TableQuickFilterState,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'
import {
  useUserTableColumns,
  type UserTableColumnDefinition
} from '@/hooks/web/useUserTableColumns'
import { getInProcessOrderPage, type InProcessOrder } from '@/api/mes/pro/inProcessOrder'
import { resolveInProcessOrderStatus } from './inProcessOrderStatus'
import { productQuantityUnit } from './productQuantityUnit'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'MesInProcessOrder' })
const formatProgress = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 2 }).format
const router = useRouter()
const canMapInspection = computed(() =>
  checkPermi(['mes:pro-route:update']) && checkPermi(['mes:qc-template:query'])
)
const inspectionMapping = ref<InstanceType<typeof RoutePqcMapping>>()
const openInspectionMapping = (row: InProcessOrder) => {
  const id = requireExactJavaLong(row.id, '活跃订单编号')
  return inspectionMapping.value?.openOrder(id, row.workOrderCode, row.routeName)
}
const openDetail = (row: InProcessOrder) => {
  const activeOrderId = parsePositiveRouteQueryId(row.id)
  if (!activeOrderId) throw new Error('未关联有效的活跃订单')
  return router.push({
    name: 'MesInProcessOrderDetail',
    params: { activeOrderId }
  })
}
const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  listFilters: undefined as string | undefined
})
const list = ref<InProcessOrder[]>([])
const total = ref(0)
const loading = ref(false)
const loadError = ref('')
let requestSequence = 0
const getList = async () => {
  const sequence = ++requestSequence
  loading.value = true
  loadError.value = ''
  try {
    const result = await getInProcessOrderPage({ ...queryParams })
    if (sequence !== requestSequence) return false
    list.value = result.list
    total.value = result.total
    return true
  } catch (error) {
    if (sequence !== requestSequence) return false
    list.value = []
    total.value = 0
    loadError.value = error instanceof Error ? error.message : '在制工单查询失败，请重试'
    throw error
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}
const filterDefinitions: TableQuickFilterDefinition[] = [
  {
    key: 'productName',
    label: '名称',
    placeholder: '产品名称或工单名称',
    type: 'text',
    queryParamKey: 'productName',
    operators: ['contains']
  },
  {
    key: 'equipment',
    label: '设备',
    placeholder: '已复核生产、检验设备名称或编码',
    type: 'text',
    queryParamKey: 'equipment',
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
    key: 'workOrderCode',
    label: '生产订单号',
    type: 'text',
    queryParamKey: 'workOrderCode',
    operators: ['contains']
  }
]
const defaultColumns: UserTableColumnDefinition[] = [
  { key: 'workOrderCode', label: '生产订单号', width: 200, movable: false },
  { key: 'productName', label: '产品名称', width: 220 },
  { key: 'productCode', label: '产品编码', width: 170 },
  { key: 'batchCode', label: '生产批号', width: 180 },
  { key: 'leaderName', label: '生产组长', width: 120 },
  { key: 'routeName', label: '工艺路线', width: 180 },
  { key: 'quantity', label: '生产数量', width: 120 },
  { key: 'productionProgressPercent', label: '生产进度', width: 120 },
  { key: 'inspectionProgressPercent', label: '检验进度', width: 120 },
  { key: 'status', label: '状态', width: 120 },
  { key: 'responsibleName', label: '责任人', width: 180 },
  { key: 'joinedAt', label: '加入时间', width: 180 }
]
const {
  columns,
  loading: columnLoading,
  saving: columnSaving,
  isColumnVisible,
  getColumnWidthString,
  handleHeaderDragend,
  saveConfig: saveColumnConfig
} = useUserTableColumns('mes.pro.in-process-order', defaultColumns, { reorderable: true })
const visibleColumns = computed(() => columns.value.filter((column) => isColumnVisible(column.key)))
const quickFilter = useTableQuickFilter(
  'mes.pro.in-process-order',
  filterDefinitions,
  queryParams,
  getList
)
const updateQuickFilterState = async (next: Partial<TableQuickFilterState>) => {
  const previousCount = quickFilter.state.conditions?.length ?? 0
  quickFilter.updateState(next)
  if (next.conditions && next.conditions.length < previousCount) {
    await quickFilter.applyQuickFilter()
  }
}

let activated = false
onMounted(getList)
onActivated(() => {
  if (activated) getList()
  activated = true
})

const statusColumnFilter: ListColumnFilterDefinition[] = [
  {
    key: 'status',
    label: '状态',
    type: 'text',
    getValue: (row) => resolveInProcessOrderStatus(row).label
  }
]
</script>

<style scoped>
.in-process-order-viewport {
  height: calc(
    100dvh - var(--top-tool-height) - var(--tags-view-height) - var(--app-content-padding)
  );
  min-height: 0;
  margin-bottom: 0;
}
.in-process-order-viewport :deep(> .el-card__body) {
  display: flex;
  height: 100%;
  min-height: 0;
  flex-direction: column;
}
.in-process-order-viewport :deep(.unified-list-template) {
  flex: 1;
  min-height: 0;
}
.in-process-order-viewport :deep(.unified-list-template__table-shell) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.in-process-order-viewport :deep(.el-pagination) {
  flex-shrink: 0;
  margin-bottom: 0;
}
</style>
