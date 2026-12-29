<!-- ERP 即时库存列表 -->
<template>
  <ContentWrap class="erp-viewport-list">
    <UnifiedListTemplate
      table-key="erp.production.inventory-list.main"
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
        <el-button v-hasPermi="['erp:data-inventory:operate']" type="primary" plain @click="formRef?.open()">
          <Icon icon="ep:plus" class="mr-5px" />新建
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
          data-user-table-key="erp.production.inventory-list.main"
          @header-dragend="handleHeaderDragend"
         height="100%">
          <el-table-column
            v-if="isColumnVisible('materialNumber')"
            column-key="materialNumber"
            label="物料编码"
            align="center"
            prop="materialNumber"
            fixed="left"
            :width="getColumnWidthString('materialNumber', 160)"
          />
          <el-table-column
            v-if="isColumnVisible('materialName')"
            column-key="materialName"
            label="物料名称"
            align="center"
            prop="materialName"
            :width="getColumnWidthString('materialName', 180)"
          />
          <el-table-column
            v-if="isColumnVisible('materialSpecification')"
            column-key="materialSpecification"
            label="规格型号"
            align="center"
            prop="materialSpecification"
            :width="getColumnWidthString('materialSpecification', 180)"
          />
          <el-table-column
            v-if="isColumnVisible('warehouseName')"
            column-key="warehouseName"
            label="仓库"
            align="center"
            prop="warehouseName"
            :width="getColumnWidthString('warehouseName', 180)"
          />
          <el-table-column
            v-if="isColumnVisible('lotNumber')"
            column-key="lotNumber"
            label="批号"
            align="center"
            prop="lotNumber"
            :width="getColumnWidthString('lotNumber', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('unitName')"
            column-key="unitName"
            label="单位"
            align="center"
            prop="unitName"
            :width="getColumnWidthString('unitName', 90)"
          />
          <el-table-column
            v-if="isColumnVisible('quantity')"
            column-key="quantity"
            label="库存数量"
            align="center"
            prop="quantity"
            :width="getColumnWidthString('quantity', 120)"
          >
            <template #default="{ row }">{{ row.quantityText }}</template>
          </el-table-column>
          <el-table-column
            v-if="isColumnVisible('stockOrgName')"
            column-key="stockOrgName"
            label="库存组织"
            align="center"
            prop="stockOrgName"
            :width="getColumnWidthString('stockOrgName', 180)"
          />
          <el-table-column v-if="isColumnVisible('sourceFormId')" column-key="sourceFormId" prop="sourceFormId" label="数据来源" align="center" :width="getColumnWidthString('sourceFormId', 110)">
            <template #default="{ row }">{{ row.sourceFormId === 'LOCAL_MANUAL' ? '手工录入' : 'ERP同步' }}</template>
          </el-table-column>
          <el-table-column
            v-if="isColumnVisible('sourceModifyTime')"
            column-key="sourceModifyTime"
            label="ERP修改时间"
            align="center"
            prop="sourceModifyTime"
            :formatter="dateFormatter"
            :width="getColumnWidthString('sourceModifyTime', 180)"
          />
          <el-table-column
            v-if="isColumnVisible('lastSyncTime')"
            column-key="lastSyncTime"
            label="最后同步时间"
            align="center"
            prop="lastSyncTime"
            :formatter="dateFormatter"
            :width="getColumnWidthString('lastSyncTime', 180)"
          />
          <el-table-column label="操作" fixed="right" width="230" align="center">
            <template #default="{ row }">
              <el-button v-hasPermi="['erp:data-inventory:operate']" type="primary" link @click="formRef?.open(row.id)">修改</el-button>
              <DataSyncEditHistory resource="inventory" :record-id="row.id" />
              <DataSyncDelete
                permission="erp:data-inventory:operate"
                :label="`即时库存 ${row.materialNumber}（仓库 ${row.warehouseNumber}，批号 ${row.lotNumber}，编号 ${row.id}）`"
                description="仅删除选中库存，保留修改记录。ERP同步来源的库存可能在后续同步时重新出现。"
                :remove="() => ErpInventoryListApi.delete(row.id)"
                @success="handleDeleted"
              />
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
    <InventoryListForm ref="formRef" @success="handleCreated" />
  </ContentWrap>
</template>
<script setup lang="ts">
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
import { dateFormatter } from '@/utils/formatTime'
import InventoryListForm from './InventoryListForm.vue'
import DataSyncEditHistory from '@/views/erp/components/DataSyncEditHistory.vue'
import DataSyncDelete from '@/views/erp/components/DataSyncDelete.vue'
import { ErpInventoryListApi, ErpInventoryListVO } from '@/api/erp/production/inventory-list'

defineOptions({ name: 'ErpInventoryList' })

const listRequest = useLatestListRequest()
const loading = listRequest.loading
const list = ref<ErpInventoryListVO[]>([])
const total = ref(0)
const queryParams = reactive({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  materialNumber: undefined,
  materialName: undefined,
  warehouseName: undefined,
  lotNumber: undefined
})

const getList = () => listRequest.run(
  () => ErpInventoryListApi.getPage({ ...queryParams }),
  (data) => {
    list.value = data.list
    total.value = data.total
  }
)

let initialActivation = true
onActivated(() => {
  if (initialActivation) {
    initialActivation = false
    return
  }
  getList()
})

const filterDefinitions: TableQuickFilterDefinition[] = [
  {
    key: 'materialNumber',
    label: '物料编码',
    type: 'text',
    queryParamKey: 'materialNumber',
    operators: ['contains']
  },
  {
    key: 'materialName',
    label: '物料名称',
    type: 'text',
    queryParamKey: 'materialName',
    operators: ['contains']
  },
  {
    key: 'warehouseName',
    label: '仓库',
    type: 'text',
    queryParamKey: 'warehouseName',
    operators: ['contains']
  },
  {
    key: 'lotNumber',
    label: '批号',
    type: 'text',
    queryParamKey: 'lotNumber',
    operators: ['contains']
  }
]
const defaultColumns: UserTableColumnDefinition[] = [
  {
    key: 'materialNumber',
    label: '物料编码',
    sortable: false,
    width: 160
  },
  {
    key: 'materialName',
    label: '物料名称',
    sortable: false,
    width: 180
  },
  {
    key: 'materialSpecification',
    label: '规格型号',
    sortable: false,
    width: 180
  },
  {
    key: 'warehouseName',
    label: '仓库',
    sortable: false,
    width: 180
  },
  {
    key: 'lotNumber',
    label: '批号',
    sortable: false,
    width: 140
  },
  {
    key: 'unitName',
    label: '单位',
    sortable: false,
    width: 90
  },
  {
    key: 'quantity',
    label: '库存数量',
    sortable: false,
    width: 120
  },
  {
    key: 'stockOrgName',
    label: '库存组织',
    sortable: false,
    width: 180
  },
  { key: 'sourceFormId', label: '数据来源', sortable: false, width: 110 },
  {
    key: 'sourceModifyTime',
    label: 'ERP修改时间',
    sortable: false,
    width: 180
  },
  {
    key: 'lastSyncTime',
    label: '最后同步时间',
    sortable: false,
    width: 180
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
} = useUserTableColumns('erp.production.inventory-list.main', defaultColumns)
const quickFilter = useTableQuickFilter(
  'erp.production.inventory-list.main',
  filterDefinitions,
  queryParams,
  getList
)

onMounted(() => {
  getList()
})

const formRef = ref<InstanceType<typeof InventoryListForm>>()
const handleDeleted = async () => {
  if (queryParams.pageNo > 1 && list.value.length === 1) queryParams.pageNo--
  await getList()
}
const handleCreated = async (updated: boolean) => {
  if (!updated) queryParams.pageNo = 1
  await getList()
}
</script>
