<!-- MES 设备台账列表 -->
<template>
  <doc-alert title="【设备】设备类型、设备台账" url="https://doc.iocoder.cn/mes/dv/device/" />

  <ContentWrap>
    <UnifiedListTemplate
      ref="codeLinkListTemplate"
      single-line-toolbar
      table-key="mes.dv.machinery.main"
      :query-model="queryParams"
      label-width="100px"
      :filter-definitions="machineryQuickFilterDefinitions"
      :show-quick-filter-label="false"
      :quick-filter-state="machineryQuickFilter.state"
      :selected-filter-definition="machineryQuickFilter.selectedDefinition.value"
      :operator-options="machineryQuickFilter.operatorOptions.value"
      :columns="machineryColumns"
      :column-saving="machineryColumnSaving"
      :show-column-reset="false"
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @update:quick-filter-state="machineryQuickFilter.updateState"
      @quick-filter-query="handleQuery"
      @column-change="saveMachineryColumnConfig"
      @column-reset="resetMachineryColumnConfig"
      @pagination="getList"
      server-filter
      :server-filter-query="getList"
      :column-filter-definitions="listColumnFilterDefinitions0"
    >
      <template #actions>
        <el-button
          v-hasPermi="['mes:dv-machinery:create']"
          type="primary"
          plain
          @click="openForm('create')"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-dropdown
          v-if="canShowAdvanced"
          trigger="click"
          :disabled="deleteAllLoading || exportLoading"
        >
          <el-button :loading="deleteAllLoading || exportLoading">
            高级 <Icon icon="ep:arrow-down" class="ml-5px" />
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item
                v-if="checkPermi(['mes:dv-machinery:import'])"
                @click="handleImport"
                >导入</el-dropdown-item
              >
              <el-dropdown-item
                v-if="checkPermi(['mes:dv-machinery:export'])"
                @click="handleExport"
                >导出</el-dropdown-item
              >
              <el-dropdown-item
                v-if="canDeleteAll"
                divided
                :disabled="deleteAllLoading"
                @click="handleDeleteAll"
              >
                <span class="text-red-500">删除全部设备台账、车间和设备类型</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </template>

      <template #table="{ resolveRows }">
        <el-table
          v-loading="loading"
          class="machinery-main-table"
          data-user-table-column-explicit
          data-user-table-key="mes.dv.machinery.main"
          :data="resolveRows(list)"
          border
          :stripe="true"
          :show-overflow-tooltip="true"
          row-key="id"
          @header-dragend="handleMachineryHeaderDragend"
        >
          <el-table-column
            v-if="isMachineryColumnVisible('code')"
            label="设备编码"
            align="center"
            prop="code"
            :width="getMachineryColumnWidthString('code', 120)"
          >
            <template #default="scope">
              <el-link v-if="checkPermi(['mes:dv-machinery:query'])" type="primary" @click="openForm('detail', scope.row.id)">
                {{ scope.row.code }}
              </el-link>
          <span v-else>{{ scope.row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isMachineryColumnVisible('name')"
            label="设备名称"
            align="center"
            prop="name"
            :min-width="getMachineryColumnMinWidthString('name', 150)"
          />
          <el-table-column
            v-if="isMachineryColumnVisible('brand')"
            label="品牌"
            align="center"
            prop="brand"
            :width="getMachineryColumnWidthString('brand', 100)"
          />
          <el-table-column
            v-if="isMachineryColumnVisible('specification')"
            label="规格型号"
            align="center"
            prop="specification"
            :width="getMachineryColumnWidthString('specification', 120)"
          />
          <el-table-column
            v-if="isMachineryColumnVisible('machineryTypeName')"
            label="设备类型"
            align="center"
            prop="machineryTypeName"
            :width="getMachineryColumnWidthString('machineryTypeName', 120)"
          />
          <el-table-column
            v-if="isMachineryColumnVisible('workshopName')"
            label="所属车间"
            align="center"
            prop="workshopName"
            :width="getMachineryColumnWidthString('workshopName', 120)"
          />
          <el-table-column
            v-if="isMachineryColumnVisible('processName')"
            label="工序名称"
            align="center"
            prop="processName"
            :min-width="getMachineryColumnMinWidthString('processName', 160)"
          />
          <el-table-column
            v-if="isMachineryColumnVisible('standardHourlyCapacity')"
            label="设备标准小时产能"
            align="center"
            prop="standardHourlyCapacity"
            :formatter="decimalColumn"
            :width="getMachineryColumnWidthString('standardHourlyCapacity', 140)"
          />
          <el-table-column
            v-if="isMachineryColumnVisible('status')"
            label="设备状态"
            align="center"
            prop="status"
            :width="getMachineryColumnWidthString('status', 100)"
          >
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.MES_DV_MACHINERY_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column
            v-if="isMachineryColumnVisible('createTime')"
            label="创建时间"
            align="center"
            prop="createTime"
            :formatter="dateFormatter"
            :width="getMachineryColumnWidthString('createTime', 180)"
          />
          <el-table-column
            v-if="isMachineryColumnVisible('operation')"
            label="操作"
            align="center"
            prop="operation"
            :width="getMachineryColumnWidthString('operation', 285)"
          >
            <template #default="scope">
              <el-button
                v-hasPermi="['mes:dv-machinery:update']"
                link
                type="primary"
                @click="openForm('update', scope.row.id)"
              >
                编辑
              </el-button>
              <el-button
                v-if="Number(scope.row.status) === producingStatus"
                v-hasPermi="['mes:dv-machinery:update']"
                link
                type="primary"
                :loading="linkingId === scope.row.id"
                :disabled="linkingId !== undefined"
                @click="linkExecutionDevice(scope.row)"
              >
                关联执行设备
              </el-button>
              <el-button
                v-hasPermi="['mes:dv-machinery:delete']"
                link
                type="danger"
                @click="handleDelete(scope.row.id)"
              >
                删除
              </el-button>
              <el-button
                v-hasPermi="['mes:dv-machinery:query']"
                link
                type="primary"
                @click="handleBarcode(scope.row)"
              >
                条码
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
  </ContentWrap>

  <MachineryForm ref="formRef" @success="getList" />
  <MachineryImportForm ref="importFormRef" @success="getList" />
  <BarcodeDetail ref="barcodeDetailRef" />
</template>

<script setup lang="ts">
import { decimalColumn } from '@/utils/decimalDisplay'
import { parsePositiveRouteQueryId } from '@/utils/routeQueryId'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'
import { getDictOptions as listColumnDictOptions } from '@/utils/dict'

import { ElMessageBox } from 'element-plus'
import { checkPermi } from '@/utils/permission'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import { DvMachineryApi, DvMachineryVO } from '@/api/mes/dv/machinery'
import MachineryForm from './MachineryForm.vue'
import MachineryImportForm from './MachineryImportForm.vue'
import { DICT_TYPE, getIntDictOptions } from '@/utils/dict'
import { BarcodeDetail } from '@/views/mes/wm/barcode/components'
import { BarcodeBizTypeEnum } from '@/views/mes/utils/constants'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import {
  useUserTableColumns,
  type UserTableColumnDefinition
} from '@/hooks/web/useUserTableColumns'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'

defineOptions({ name: 'MesDvMachinery' })

const message = useMessage()
const { t } = useI18n()
const route = useRoute()
const codeLinkListTemplate = ref()

const MACHINERY_TABLE_KEY = 'mes.dv.machinery.main'

const machineryDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'code', label: '设备编码', width: 120 },
  { key: 'name', label: '设备名称', minWidth: 150 },
  { key: 'brand', label: '品牌', width: 100 },
  { key: 'specification', label: '规格型号', width: 120 },
  { key: 'machineryTypeName', label: '设备类型', width: 120 },
  { key: 'workshopName', label: '所属车间', width: 120 },
  { key: 'processName', label: '工序名称', minWidth: 160 },
  { key: 'standardHourlyCapacity', label: '设备标准小时产能', width: 140 },
  { key: 'status', label: '设备状态', width: 100 },
  { key: 'createTime', label: '创建时间', width: 180 },
  { key: 'operation', label: '操作', width: 285, hideable: false, business: false }
]
const {
  columns: machineryColumns,
  saving: machineryColumnSaving,
  isColumnVisible: isMachineryColumnVisible,
  getColumnWidthString: getMachineryColumnWidthString,
  getColumnMinWidthString: getMachineryColumnMinWidthString,
  handleHeaderDragend: handleMachineryHeaderDragend,
  saveConfig: saveMachineryColumnConfig,
  resetConfig: resetMachineryColumnConfig
} = useUserTableColumns(MACHINERY_TABLE_KEY, machineryDefaultColumns)

const loading = ref(true)
const list = ref<DvMachineryVO[]>([])
const total = ref(0)
const queryParams = reactive({
  code: undefined as string | undefined,
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  status: undefined as number | string | undefined
})
const exportLoading = ref(false)
const deleteAllLoading = ref(false)
const producingStatus = 2 // MesDvMachineryStatusEnum.PRODUCING
const linkingId = ref<DvMachineryVO['id']>()
const linkExecutionDevice = async (row: DvMachineryVO) => {
  if (linkingId.value !== undefined) return
  linkingId.value = row.id
  try {
    try {
      await ElMessageBox.confirm(
        `为 ${row.code}（${row.name}）关联执行设备？如尚未关联，将以当前账号创建并启用，供工艺路线选择。不会修改现有路线、工作站或产能。`,
        '关联执行设备',
        { confirmButtonText: '确认关联', cancelButtonText: '取消', type: 'warning' }
      )
    } catch (error) {
      if (error === 'cancel' || error === 'close') return
      throw error
    }
    const result = await DvMachineryApi.linkExecutionDevice(row)
    message.success(
      result.created
        ? `${row.code} 已关联执行设备，可在工艺路线中选择`
        : `${row.code} 已有关联，无需重复创建`
    )
  } finally {
    linkingId.value = undefined
  }
}
const canDeleteAll = computed(
  () =>
    checkPermi(['mes:dv-machinery:delete']) &&
    checkPermi(['mes:md-workshop:delete']) &&
    checkPermi(['mes:dv-machinery-type:delete'])
)
const canShowAdvanced = computed(
  () => canDeleteAll.value || checkPermi(['mes:dv-machinery:import', 'mes:dv-machinery:export'])
)
const handleDeleteAll = async () => {
  if (deleteAllLoading.value) return
  deleteAllLoading.value = true
  try {
    try {
      await ElMessageBox.confirm(
        '将删除当前租户全部设备台账、车间设置和设备类型数据，不受当前筛选和分页限制。存在点检计划、点检、保养、维修或工作站关联时，整次删除取消。是否继续？',
        '删除全部数据',
        { type: 'warning', confirmButtonText: '继续', cancelButtonText: '取消' }
      )
      await ElMessageBox.confirm(
        '再次确认：删除后无法在页面恢复，确定删除全部设备台账、车间设置和设备类型数据？',
        '最终确认',
        { type: 'error', confirmButtonText: '确认删除全部', cancelButtonText: '取消' }
      )
    } catch (error) {
      if (error === 'cancel' || error === 'close') return
      throw error
    }
    await DvMachineryApi.deleteAllWithWorkshops()
    message.success('设备台账、车间设置和设备类型数据已全部删除')
    queryParams.pageNo = 1
    await getList()
  } finally {
    deleteAllLoading.value = false
  }
}

const machineryQuickFilterDefinitions = computed<TableQuickFilterDefinition[]>(() => [
  {
    key: 'code',
    label: '设备编号',
    type: 'text',
    queryParamKey: 'code',
    operators: ['contains']
  },
  {
    key: 'status',
    label: '设备状态',
    type: 'select',
    queryParamKey: 'status',
    options: getIntDictOptions(DICT_TYPE.MES_DV_MACHINERY_STATUS).map((dict) => ({
      label: dict.label,
      value: dict.value as string | number | boolean
    }))
  }
])

let getListRequestSequence = 0
const getList = async () => {
  const requestRoute = route.fullPath
  const requestId = ++getListRequestSequence
  loading.value = true
  try {
    const data = await DvMachineryApi.getMachineryPage(queryParams)
    if (requestId !== getListRequestSequence || route.fullPath !== requestRoute) return false
    list.value = data.list
    total.value = data.total
    return true
  } finally {
    if (requestId === getListRequestSequence)     loading.value = false
  }
}
const machineryQuickFilter = useTableQuickFilter(
  MACHINERY_TABLE_KEY,
  machineryQuickFilterDefinitions,
  queryParams,
  getList
)

const handleQuery = async () => {
  queryParams.pageNo = 1
  await machineryQuickFilter.applyQuickFilter()
}

const formRef = ref()
const openForm = (type: string, id?: number | string) => {
  formRef.value.open(type, id)
}

const openedMachineryDetailId = ref('')
const tryOpenDetailFromRoute = () => {
  const openId = Array.isArray(route.query.openId) ? route.query.openId[0] : route.query.openId
  if (!openId) {
    openedMachineryDetailId.value = ''
    return
  }
  if (openedMachineryDetailId.value === openId) return
  const machineryId = parsePositiveRouteQueryId(openId)
  if (!machineryId) {
    throw new Error(`设备详情定位参数无效：${openId}`)
  }
  openedMachineryDetailId.value = openId
  openForm('detail', machineryId)
}

const handleDelete = async (id: number) => {
  try {
    await message.delConfirm()
    await DvMachineryApi.deleteMachinery(id)
    message.success(t('common.delSuccess'))
    await getList()
  } catch {}
}

const barcodeDetailRef = ref()
const handleBarcode = async (row: DvMachineryVO) => {
  await barcodeDetailRef.value.openByBusiness(
    row.id,
    BarcodeBizTypeEnum.MACHINERY,
    row.code,
    row.name
  )
}

const handleExport = async () => {
  try {
    await message.exportConfirm()
    exportLoading.value = true
    const data = await DvMachineryApi.exportMachinery(queryParams)
    download.excel(data, '设备台账.xlsx')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

const importFormRef = ref()
const handleImport = () => {
  importFormRef.value.open()
}

let machineryRouteGeneration = 0
const buildMachineryRouteSignature = () => JSON.stringify([route.path, route.query.openId, route.query.code, route.query.codeLinkVisit])
const syncMachineryRoute = async () => {
  const generation = ++machineryRouteGeneration
  if (route.path !== '/mes/dv/machinery') { ++getListRequestSequence; return }
  const signature = buildMachineryRouteSignature()
  codeLinkListTemplate.value?.resetColumnFilters()
  for (const key of Object.keys(queryParams)) {
    if (key !== 'pageSize') (queryParams as Record<string, unknown>)[key] = undefined
  }
  queryParams.pageNo = 1
  queryParams.listFilters = undefined
  queryParams.status = undefined
  queryParams.code = typeof route.query.code === 'string' ? route.query.code : undefined
  machineryQuickFilter.updateState({ fieldKey: 'code', operator: 'contains', value: queryParams.code, conditions: [], appliedConditions: [] })
  openedMachineryDetailId.value = ''
  await getList()
  if (generation !== machineryRouteGeneration || route.path !== '/mes/dv/machinery' || signature !== buildMachineryRouteSignature()) return
  tryOpenDetailFromRoute()
}
onMounted(syncMachineryRoute)
watch(() => [route.path, route.query.openId, route.query.code, route.query.codeLinkVisit], syncMachineryRoute)


const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'status',
    label: '设备状态',
    type: 'select',
    options: listColumnDictOptions(DICT_TYPE.MES_DV_MACHINERY_STATUS)
  }
])
</script>

<style scoped>
.machinery-main-table {
  width: 100%;
}
</style>
