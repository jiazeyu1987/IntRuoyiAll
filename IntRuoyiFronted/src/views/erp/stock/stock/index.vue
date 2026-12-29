<!-- ERP 产品库存列表 -->
<template>
  <doc-alert title="【库存】产品库存、库存明细" url="https://doc.iocoder.cn/erp/stock/" />

  <ContentWrap class="erp-viewport-list">
    <UnifiedListTemplate
      table-key="erp.stock.stock.main"
      single-line-toolbar
      :query-model="queryParams"
      :filter-definitions="filterDefinitions"
      :quick-filter-state="quickFilter.state"
      :selected-filter-definition="quickFilter.selectedDefinition.value"
      :operator-options="quickFilter.operatorOptions.value"
      :columns="columns"
      :column-saving="columnSaving"
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @update:quick-filter-state="quickFilter.updateState"
      @quick-filter-query="quickFilter.applyQuickFilter"
      @column-change="saveColumnConfig"
      @pagination="getList"
      server-filter
      :server-filter-query="getList"

    >
      <template #actions>
        <el-button
          type="primary"
          plain
          @click="openForm"
          v-hasPermi="['erp:data-stock:operate']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新建
        </el-button>
        <el-button
          v-show="false"
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['erp:stock:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
      </template>
      <template #table="{ resolveRows }">
        <el-table
          v-loading="loading || columnLoading"
          :data="resolveRows(list)"
          :stripe="true"
          :show-overflow-tooltip="true"
          border
          row-key="id"
          data-user-table-column-explicit
          data-user-table-key="erp.stock.stock.main"
          @header-dragend="handleHeaderDragend"
         height="100%">
          <el-table-column
            v-if="isColumnVisible('productBarCode')"
            column-key="productBarCode" label="物料编码" prop="productBarCode" fixed="left"
            :min-width="getColumnWidthString('productBarCode', 160)"><template #default="{ row }"><ProductCodeLink :code="row.productBarCode" /></template></el-table-column>
          <el-table-column
            v-if="isColumnVisible('productName')"
            column-key="productName"
            label="产品名称"
            align="center"
            prop="productName"
            :min-width="getColumnWidthString('productName', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('unitName')"
            column-key="unitName"
            label="产品单位"
            align="center"
            prop="unitName"
            :min-width="getColumnWidthString('unitName', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('categoryName')"
            column-key="categoryName"
            label="产品分类"
            align="center"
            prop="categoryName"
            :min-width="getColumnWidthString('categoryName', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('count')"
            column-key="count"
            label="库存量"
            align="center"
            prop="count"
            :min-width="getColumnWidthString('count', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('warehouseName')"
            column-key="warehouseName"
            label="仓库"
            align="center"
            prop="warehouseName"
            :min-width="getColumnWidthString('warehouseName', 140)"
          />
          <el-table-column label="操作" fixed="right" width="230" align="center">
            <template #default="{ row }">
              <el-button type="primary" link v-hasPermi="['erp:data-stock:operate']" @click="openEditForm(row)">修改</el-button>
              <DataSyncEditHistory resource="stock" :record-id="row.id" />
              <DataSyncDelete
                permission="erp:data-stock:operate"
                :label="`库存 ${row.productBarCode} / ${row.warehouseName}（${row.id}）`"
                description="仅可删除数量为零的库存。调整流水和修改记录会保留。后续 ERP 同步可能重新生成该库存。"
                :remove="() => StockApi.deleteStock(row.id)"
                @success="handleDeleted"
              />
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
  </ContentWrap>
  <StockCreateForm ref="formRef" @success="handleCreated" />
  <StockEditForm ref="editFormRef" @success="getList" />
</template>
<script setup lang="ts">
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import StockCreateForm from './StockCreateForm.vue'
import StockEditForm from './StockEditForm.vue'
import DataSyncEditHistory from '@/views/erp/components/DataSyncEditHistory.vue'
import DataSyncDelete from '@/views/erp/components/DataSyncDelete.vue'
import { useLatestListRequest } from '@/hooks/web/useServerListFilter'

import '@/views/erp/components/viewport-list.css'

import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'
import {
  useUserTableColumns,
  type UserTableColumnDefinition
} from '@/hooks/web/useUserTableColumns'
import download from '@/utils/download'
import { StockApi, StockVO } from '@/api/erp/stock/stock'
import { markRaw } from 'vue'
import RemoteProductSelect from '@/views/erp/components/RemoteProductSelect.vue'
import { WarehouseApi, WarehouseVO } from '@/api/erp/stock/warehouse'

/** ERP 产品库存列表 */
defineOptions({ name: 'ErpStock' })

const message = useMessage() // 消息弹窗

const listRequest = useLatestListRequest()
const loading = listRequest.loading // 列表的加载中
const list = ref<StockVO[]>([]) // 列表的数据
const total = ref(0) // 列表的总页数
const queryParams = reactive({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  productId: undefined,
  warehouseId: undefined
})

const exportLoading = ref(false) // 导出的加载中
const warehouseList = ref<WarehouseVO[]>([]) // 仓库列表

/** 查询列表 */

const getList = () => listRequest.run(
  () => StockApi.getStockPage({ ...queryParams }),
  (data) => {
    list.value = data.list
    total.value = data.total
  }
)

const handleDeleted = async () => {
  if (list.value.length === 1 && queryParams.pageNo > 1
      && total.value <= queryParams.pageNo * queryParams.pageSize) {
    queryParams.pageNo -= 1
  }
  await getList()
}

/** 搜索按钮操作 */

/** 重置按钮操作 */

/** 添加/修改操作 */
const formRef = ref<InstanceType<typeof StockCreateForm>>()
const editFormRef = ref<InstanceType<typeof StockEditForm>>()
const openEditForm = (row: StockVO) => {
  editFormRef.value!.open(row)
}
const openForm = () => {
  formRef.value!.open()
}
const handleCreated = async () => {
  queryParams.pageNo = 1
  await getList()
}

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    // 导出的二次确认
    await message.exportConfirm()
    // 发起导出
    exportLoading.value = true
    const data = await StockApi.exportStock(queryParams)
    download.excel(data, '产品库存.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

const filterDefinitions = computed<TableQuickFilterDefinition[]>(() => [
  {
    key: 'productId',
    label: '产品',
    type: 'select',
    virtualized: true,
    queryParamKey: 'productId',
    valueComponent: markRaw(RemoteProductSelect)
  },
  {
    key: 'warehouseId',
    label: '仓库',
    type: 'select',
    queryParamKey: 'warehouseId',
    options: warehouseList.value.map((item) => ({ label: item.name, value: item.id }))
  }
])
const defaultColumns: UserTableColumnDefinition[] = [
  { key: 'productBarCode', label: '物料编码', sortable: false, minWidth: 160 },
  {
    key: 'productName',
    label: '产品名称',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'unitName',
    label: '产品单位',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'categoryName',
    label: '产品分类',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'count',
    label: '库存量',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'warehouseName',
    label: '仓库',
    sortable: false,
    minWidth: 140
  }
]
const {
  columns,
  loading: columnLoading,
  saving: columnSaving,
  isColumnVisible,
  getColumnWidthString,
  handleHeaderDragend,
  saveConfig: saveColumnConfig
} = useUserTableColumns('erp.stock.stock.main', defaultColumns)
const quickFilter = useTableQuickFilter(
  'erp.stock.stock.main',
  filterDefinitions,
  queryParams,
  getList
)

onMounted(async () => {
  await getList()
  // 加载产品、仓库列表
  warehouseList.value = await WarehouseApi.getWarehouseSimpleList()
})

</script>
