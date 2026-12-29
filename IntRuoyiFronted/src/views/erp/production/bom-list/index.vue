<!-- ERP 物料清单列表 -->
<template>
  <ContentWrap class="erp-viewport-list">
    <UnifiedListTemplate
      table-key="erp.production.bom-list.main"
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
      :query-loading="loading"
    >
      <template #actions>
        <el-button
          v-hasPermi="['erp:data-bom:operate']"
          type="primary"
          plain
          @click="formRef?.open()"
        >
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
          row-key="parentMaterialCode"
          :expand-row-keys="expandedCodes"
          @expand-change="handleExpansion"
          data-user-table-column-explicit
          data-user-table-key="erp.production.bom-list.main"
          @header-dragend="handleHeaderDragend"
          height="100%"
        >
          <el-table-column type="expand" width="48">
            <template #default="{ row: parent }">
              <div class="bom-details" v-loading="parent.detailLoading">
                <el-table
                  v-if="parent.details"
                  :data="parent.details"
                  row-key="id"
                  max-height="420"
                  stripe
                  border
                  show-overflow-tooltip
                  data-user-table-column-explicit
                  @header-dragend="handleHeaderDragend"
                  empty-text="当前父项已无匹配明细，请刷新列表"
                >
                  <el-table-column
                    v-if="isColumnVisible('bomNumber')"
                    column-key="bomNumber"
                    label="BOM编号"
                    align="center"
                    prop="bomNumber"
                    :width="getColumnWidthString('bomNumber', 245)"
                  />
                  <el-table-column
                    v-if="isColumnVisible('bomType')"
                    column-key="bomType"
                    label="BOM类型"
                    align="center"
                    prop="bomType"
                    :width="getColumnWidthString('bomType', 110)"
                  />
                  <el-table-column
                    v-if="isColumnVisible('documentStatus')"
                    column-key="documentStatus"
                    label="审核状态"
                    align="center"
                    prop="documentStatus"
                    :width="getColumnWidthString('documentStatus', 110)"
                  />
                  <el-table-column
                    :formatter="erpListIntegerColumnFormatter"
                    v-if="isColumnVisible('lineNo')"
                    column-key="lineNo"
                    label="行号"
                    align="center"
                    prop="lineNo"
                    :width="getColumnWidthString('lineNo', 80)"
                  />
                  <el-table-column
                    v-if="isColumnVisible('childMaterialCode')"
                    column-key="childMaterialCode"
                    label="子项物料编码"
                    align="center"
                    prop="childMaterialCode"
                    :width="getColumnWidthString('childMaterialCode', 210)"
                  />
                  <el-table-column
                    v-if="isColumnVisible('childMaterialName')"
                    column-key="childMaterialName"
                    label="子项物料名称"
                    align="center"
                    prop="childMaterialName"
                    :width="getColumnWidthString('childMaterialName', 180)"
                  />
                  <el-table-column
                    v-if="isColumnVisible('childMaterialSpecification')"
                    column-key="childMaterialSpecification"
                    label="规格型号"
                    align="center"
                    prop="childMaterialSpecification"
                    :width="getColumnWidthString('childMaterialSpecification', 200)"
                  />
                  <el-table-column
                    v-if="isColumnVisible('childUnitName')"
                    column-key="childUnitName"
                    label="单位"
                    align="center"
                    prop="childUnitName"
                    :width="getColumnWidthString('childUnitName', 90)"
                  />
                  <el-table-column
                    v-if="isColumnVisible('numerator')"
                    column-key="numerator"
                    label="分子"
                    align="center"
                    prop="numerator"
                    :width="getColumnWidthString('numerator', 100)"
                  />
                  <el-table-column
                    v-if="isColumnVisible('denominator')"
                    column-key="denominator"
                    label="分母"
                    align="center"
                    prop="denominator"
                    :width="getColumnWidthString('denominator', 100)"
                  />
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
                      <el-button
                        v-hasPermi="['erp:data-bom:operate']"
                        type="primary"
                        link
                        @click="editFormRef?.open(row.id)"
                        >修改</el-button
                      >
                      <DataSyncEditHistory resource="bom" :record-id="row.historyKey" :label="row.bomNumber" />
                      <DataSyncDelete
                        permission="erp:data-bom:operate"
                        :label="`物料清单 ${row.bomNumber} 的子项 ${row.childMaterialCode}（行 ${row.lineNo}）`"
                        :remove="() => ErpBomListApi.delete(row.id)"
                        @success="handleDeleted"
                      />
                    </template>
                  </el-table-column>
                </el-table>
                <el-button
                  v-else-if="!parent.detailLoading"
                  type="primary"
                  link
                  @click="loadDetails(parent)"
                >
                  明细加载失败，点击重试
                </el-button>
              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isColumnVisible('parentMaterialCode')"
            column-key="parentMaterialCode"
            label="父项物料编码"
            align="left"
            prop="parentMaterialCode"
            :min-width="getColumnWidthString('parentMaterialCode', 260)"
          />
          <el-table-column
            v-if="isColumnVisible('parentMaterialName')"
            column-key="parentMaterialName"
            label="父项物料名称"
            align="left"
            prop="parentMaterialName"
            :min-width="getColumnWidthString('parentMaterialName', 320)"
          />
          <el-table-column label="明细数量" prop="lineCount" width="150" align="center" />
        </el-table>
      </template>
    </UnifiedListTemplate>
    <BomListForm ref="formRef" @success="handleCreated" />
    <BomListEditForm ref="editFormRef" @success="getList" />
  </ContentWrap>
</template>
<script setup lang="ts">
import { useLatestListRequest } from '@/hooks/web/useServerListFilter'
import BomListForm from './BomListForm.vue'
import BomListEditForm from './BomListEditForm.vue'
import DataSyncEditHistory from '@/views/erp/components/DataSyncEditHistory.vue'
import DataSyncDelete from '@/views/erp/components/DataSyncDelete.vue'
import '@/views/erp/components/viewport-list.css'

import { erpListIntegerColumnFormatter } from '@/views/erp/utils/integerDisplay'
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
import {
  ErpBomListApi,
  type ErpBomListQuery,
  type ErpBomListVO,
  type ErpBomParentVO
} from '@/api/erp/production/bom-list'

defineOptions({ name: 'ErpBomList' })

const listRequest = useLatestListRequest()
const loading = listRequest.loading
interface BomParentRow extends ErpBomParentVO {
  detailLoading?: boolean
  details?: ErpBomListVO[]
}

const list = ref<BomParentRow[]>([])
const expandedCodes = ref<string[]>([])
const total = ref(0)
const queryParams = reactive<ErpBomListQuery>({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 20,
  bomNumber: undefined,
  parentMaterialCode: undefined,
  parentMaterialName: undefined,
  childMaterialCode: undefined,
  childMaterialName: undefined
})

// 明细始终沿用当前已显示的父项查询，避免未提交或失败的筛选改变展开结果。
let appliedQuery: ErpBomListQuery
const loadDetails = async (parent: BomParentRow) => {
  if (parent.details || parent.detailLoading) return
  parent.detailLoading = true
  try {
    parent.details = await ErpBomListApi.getDetails(parent.parentMaterialCode, appliedQuery)
  } finally {
    parent.detailLoading = false
  }
}

const handleExpansion = (parent: BomParentRow, expanded: BomParentRow[]) => {
  expandedCodes.value = expanded.map((row) => row.parentMaterialCode)
  if (expandedCodes.value.includes(parent.parentMaterialCode)) return loadDetails(parent)
}

const getList = async () => {
  const query = { ...queryParams }
  const committed = await listRequest.run(
    () => ErpBomListApi.getPage(query),
    (data) => {
      appliedQuery = query
      list.value = data.list
      total.value = data.total
    }
  )
  if (!committed) return false
  // 修改或删除后，只刷新当前页仍存在且已展开的父项。
  const expanded = list.value.filter((row) => expandedCodes.value.includes(row.parentMaterialCode))
  expandedCodes.value = expanded.map((row) => row.parentMaterialCode)
  await Promise.all(expanded.map(loadDetails))
  return true
}

let initialActivation = true
onActivated(() => {
  // KeepAlive 首次激活时已由 onMounted 加载，切回页签时再查询。
  if (initialActivation) {
    initialActivation = false
    return
  }
  getList()
})

const filterDefinitions: TableQuickFilterDefinition[] = [
  {
    key: 'bomNumber',
    label: 'BOM编号',
    type: 'text',
    queryParamKey: 'bomNumber',
    operators: ['contains']
  },
  {
    key: 'parentMaterialCode',
    label: '父项编码',
    type: 'text',
    queryParamKey: 'parentMaterialCode',
    operators: ['contains']
  },
  {
    key: 'parentMaterialName',
    label: '父项名称',
    type: 'text',
    queryParamKey: 'parentMaterialName',
    operators: ['contains']
  },
  {
    key: 'childMaterialCode',
    label: '子项编码',
    type: 'text',
    queryParamKey: 'childMaterialCode',
    operators: ['contains']
  },
  {
    key: 'childMaterialName',
    label: '子项名称',
    type: 'text',
    queryParamKey: 'childMaterialName',
    operators: ['contains']
  }
]
const defaultColumns: UserTableColumnDefinition[] = [
  {
    key: 'parentMaterialCode',
    label: '父项物料编码',
    hideable: false,
    sortable: false,
    width: 260
  },
  {
    key: 'parentMaterialName',
    label: '父项物料名称',
    sortable: false,
    width: 320
  },
  {
    key: 'bomNumber',
    label: 'BOM编号',
    sortable: false,
    width: 245
  },
  {
    key: 'bomType',
    label: 'BOM类型',
    sortable: false,
    width: 110
  },
  {
    key: 'documentStatus',
    label: '审核状态',
    sortable: false,
    width: 110
  },
  {
    key: 'lineNo',
    label: '行号',
    sortable: false,
    width: 80
  },
  {
    key: 'childMaterialCode',
    label: '子项物料编码',
    sortable: false,
    width: 210
  },
  {
    key: 'childMaterialName',
    label: '子项物料名称',
    sortable: false,
    width: 180
  },
  {
    key: 'childMaterialSpecification',
    label: '规格型号',
    sortable: false,
    width: 200
  },
  {
    key: 'childUnitName',
    label: '单位',
    sortable: false,
    width: 90
  },
  {
    key: 'numerator',
    label: '分子',
    sortable: false,
    width: 100
  },
  {
    key: 'denominator',
    label: '分母',
    sortable: false,
    width: 100
  },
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
} = useUserTableColumns('erp.production.bom-list.main', defaultColumns)
const quickFilter = useTableQuickFilter(
  'erp.production.bom-list.main',
  filterDefinitions,
  queryParams,
  getList
)

onMounted(() => {
  getList()
})

const formRef = ref<InstanceType<typeof BomListForm>>()
const editFormRef = ref<InstanceType<typeof BomListEditForm>>()
const handleCreated = () => {
  queryParams.pageNo = 1
  getList()
}
const handleDeleted = async () => {
  await getList()
  if (list.value.length === 0 && queryParams.pageNo > 1) {
    queryParams.pageNo--
    await getList()
  }
}
</script>

<style scoped>
.bom-details {
  min-height: 64px;
  padding: 12px 16px 12px 48px;
  background: var(--el-fill-color-lighter);
}
</style>
