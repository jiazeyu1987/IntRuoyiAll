<!-- ERP 产品列表 -->
<template>
  <doc-alert title="【产品】产品信息、分类、单位" url="https://doc.iocoder.cn/erp/product/" />

  <ContentWrap class="erp-viewport-list">
    <UnifiedListTemplate
      ref="listTemplate"
      table-key="erp.product.product.main"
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

      :column-filter-definitions="listColumnFilterDefinitions0"
    >
      <template #actions>
        <el-button
          type="primary"
          plain
          @click="openForm('create')"
          v-hasPermi="['erp:product:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新建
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
          data-user-table-key="erp.product.product.main"
          @header-dragend="handleHeaderDragend"
         height="100%">
          <el-table-column
            v-if="isColumnVisible('barCode')"
            column-key="barCode"
            label="条码"
            align="center"
            prop="barCode"
            :min-width="getColumnWidthString('barCode', 140)"><template #default="{ row }"><ProductCodeLink :code="row.barCode" /></template></el-table-column>
          <el-table-column
            v-if="isColumnVisible('name')"
            column-key="name"
            label="名称"
            align="center"
            prop="name"
            :min-width="getColumnWidthString('name', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('standard')"
            column-key="standard"
            label="规格"
            align="center"
            prop="standard"
            :min-width="getColumnWidthString('standard', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('categoryName')"
            column-key="categoryName"
            label="分类"
            align="center"
            prop="categoryName"
            :min-width="getColumnWidthString('categoryName', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('unitName')"
            column-key="unitName"
            label="单位"
            align="center"
            prop="unitName"
            :min-width="getColumnWidthString('unitName', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('purchasePrice')"
            column-key="purchasePrice"
            label="采购价格"
            align="center"
            prop="purchasePrice"
            :min-width="getColumnWidthString('purchasePrice', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('salePrice')"
            column-key="salePrice"
            label="销售价格"
            align="center"
            prop="salePrice"
            :min-width="getColumnWidthString('salePrice', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('minPrice')"
            column-key="minPrice"
            label="最低价格"
            align="center"
            prop="minPrice"
            :min-width="getColumnWidthString('minPrice', 140)"
          />
          <el-table-column
            v-if="isColumnVisible('status')"
            column-key="status"
            label="状态"
            align="center"
            prop="status"
            :min-width="getColumnWidthString('status', 140)"
          >
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.COMMON_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column
            v-if="isColumnVisible('createTime')"
            column-key="createTime"
            label="创建时间"
            align="center"
            prop="sourceCreateTime"
            :formatter="dateFormatter"
            :width="getColumnWidthString('createTime', 180)"
          />
          <el-table-column label="操作" fixed="right" width="230" align="center">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="openForm('update', row.id)"
                v-hasPermi="['erp:product:update']"
              >
                修改
              </el-button>
              <DataSyncEditHistory resource="product" :record-id="row.id" />
              <DataSyncDelete
                permission="erp:product:delete"
                :label="`物料 ${row.barCode} ${row.name}`"
                :remove="() => ProductApi.deleteProduct(row.id)"
                @success="handleDeleted"
              />
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
  </ContentWrap>

  <ProductForm ref="formRef" @success="handleFormSuccess" />
</template>
<script setup lang="ts">
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import DataSyncEditHistory from '@/views/erp/components/DataSyncEditHistory.vue'
import DataSyncDelete from '@/views/erp/components/DataSyncDelete.vue'
import { useLatestListRequest } from '@/hooks/web/useServerListFilter'

import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'
import { getDictOptions as listColumnDictOptions } from '@/utils/dict'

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
import { ProductApi, ProductVO } from '@/api/erp/product/product'
import { ProductCategoryApi, ProductCategoryVO } from '@/api/erp/product/category'
import ProductForm from './ProductForm.vue'
import { DICT_TYPE } from '@/utils/dict'

defineOptions({ name: 'ErpProduct' })

const route = useRoute()

const listRequest = useLatestListRequest()
const loading = listRequest.loading
const list = ref<ProductVO[]>([])
const total = ref(0)
const queryParams = reactive({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  name: undefined,
  barCode: undefined as string | undefined,
  categoryId: undefined
})

const categoryList = ref<ProductCategoryVO[]>([])

const getList = () => listRequest.run(
  () => ProductApi.getProductPage({ ...queryParams }),
  (data) => {
    list.value = data.list
    total.value = data.total
  }
)

const formRef = ref()
const openForm = (type: string, id?: number) => {
  formRef.value.open(type, id)
}

const handleFormSuccess = async ({ created }: { created: boolean }) => {
  if (created) queryParams.pageNo = 1
  await getList()
}

const handleDeleted = async () => {
  await getList()
  if (queryParams.pageNo > 1 && list.value.length === 0) {
    queryParams.pageNo = Math.max(1, Math.ceil(total.value / queryParams.pageSize))
    await getList()
  }
}

const loadCategoryList = async () => {
  const categoryData = await ProductCategoryApi.getProductCategorySimpleList()
  categoryList.value = categoryData
}

const filterDefinitions = computed<TableQuickFilterDefinition[]>(() => [
  {
    key: 'name',
    label: '名称',
    type: 'text',
    queryParamKey: 'name',
    operators: ['contains']
  },
  {
    key: 'barCode',
    label: '产品编码/条码',
    type: 'text',
    queryParamKey: 'barCode',
    operators: ['contains']
  },
  {
    key: 'categoryId',
    label: '分类',
    type: 'select',
    queryParamKey: 'categoryId',
    options: categoryList.value.map((item) => ({ label: item.name, value: item.id }))
  }
])

const defaultColumns: UserTableColumnDefinition[] = [
  {
    key: 'barCode',
    label: '条码',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'name',
    label: '名称',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'standard',
    label: '规格',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'categoryName',
    label: '分类',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'unitName',
    label: '单位',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'purchasePrice',
    label: '采购价格',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'salePrice',
    label: '销售价格',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'minPrice',
    label: '最低价格',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'status',
    label: '状态',
    sortable: false,
    minWidth: 140
  },
  {
    key: 'createTime',
    label: '创建时间',
    sortable: false,
    width: 180
  },
]
const {
  columns,
  loading: columnLoading,
  saving: columnSaving,
  isColumnVisible,
  getColumnWidthString,
  handleHeaderDragend,
  saveConfig: saveColumnConfig
} = useUserTableColumns('erp.product.product.main', defaultColumns)
const quickFilter = useTableQuickFilter(
  'erp.product.product.main',
  filterDefinitions,
  queryParams,
  getList
)

const loadListFromRoute = async () => {
  const barCode = typeof route.query.barCode === 'string' ? route.query.barCode.trim() : undefined
  if (!barCode) {
    listTemplate.value!.resetColumnFilters()
    await quickFilter.resetQuickFilter()
    return
  }
  listTemplate.value!.resetColumnFilters()
  quickFilter.updateState({
    conditions: [{ id: 'route-bar-code', key: 'barCode', operator: 'contains', value: barCode }],
    activeConditionId: 'route-bar-code'
  })
  await quickFilter.applyQuickFilter()
}

watch(
  () => [route.path, route.query.barCode, route.query.codeLinkVisit],
  async () => {
    if (route.path === '/mes/md/erp-product') await loadListFromRoute()
    else listRequest.invalidate()
  }
)

onMounted(async () => {
  await loadListFromRoute()
  await loadCategoryList()
})

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'status',
    label: '状态',
    type: 'select',
    options: listColumnDictOptions(DICT_TYPE.COMMON_STATUS)
  }
])

const listTemplate = ref<InstanceType<typeof UnifiedListTemplate>>()
</script>
