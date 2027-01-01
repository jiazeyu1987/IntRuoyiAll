<template>
  <div class="erp-runtime-panel">
    <el-tabs v-model="activeList" class="erp-list-tabs">
      <el-tab-pane label="运行记录" name="history" />
      <el-tab-pane label="成功水位" name="watermarks" />
      <el-tab-pane v-if="hasPermission(['erp:data-config:operate'])" label="物料对账" name="reconcile" />
    </el-tabs>
    <ReconcilePanel v-if="activeList === 'reconcile'" />
  <Dialog title="新增外部工单" v-model="productionOrderDialogVisible" width="720px">
    <el-form
      ref="productionOrderFormRef"
      :model="productionOrderForm"
      :rules="productionOrderRules"
      label-width="116px"
      v-loading="productionOrderSubmitting"
    >
      <el-row :gutter="16">
        <el-col :span="12">
          <el-form-item label="外部工单号" prop="billNo">
            <el-input v-model="productionOrderForm.billNo" placeholder="请输入外部生产订单号" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="物料编码" prop="materialNumber">
            <el-input
              v-model="productionOrderForm.materialNumber"
              placeholder="请输入有工艺路线的物料编码"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="单位编码" prop="unitNumber">
            <el-input v-model="productionOrderForm.unitNumber" placeholder="请输入外部单位编码" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="生产数量" prop="quantity">
            <el-input-number
              v-model="productionOrderForm.quantity"
              :min="0.0001"
              v-decimal-display
              :precision="4"
              controls-position="right"
              class="!w-1/1"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="计划开始" prop="plannedStartDate">
            <el-date-picker
              v-model="productionOrderForm.plannedStartDate"
              type="datetime"
              value-format="x"
              placeholder="请选择计划开始时间"
              class="!w-1/1"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="计划完成" prop="plannedFinishDate">
            <el-date-picker
              v-model="productionOrderForm.plannedFinishDate"
              type="datetime"
              value-format="x"
              placeholder="请选择计划完成时间"
              class="!w-1/1"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="来源单号" prop="sourceBillNo">
            <el-input
              v-model="productionOrderForm.sourceBillNo"
              placeholder="请输入来源单号，可为空"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="批次号" prop="batchNumber">
            <el-input v-model="productionOrderForm.batchNumber" placeholder="请输入批次号" />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>
    <template #footer>
      <el-button @click="productionOrderDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="productionOrderSubmitting" @click="submitProductionOrder">
        创建并提交外部工单
      </el-button>
    </template>
  </Dialog>

  <ContentWrap v-if="lastProductionOrderClosure" class="erp-production-order-closure">
    <el-alert
      title="外部系统已保存并提交；MES 工单生成需要等待生产订单更新任务完成。"
      type="success"
      :closable="false"
      show-icon
      class="mb-12px"
    />
    <el-descriptions :column="3" border>
      <el-descriptions-item label="外部工单号">
        {{ lastProductionOrderClosure.erpBillNo }}
      </el-descriptions-item>
      <el-descriptions-item label="外部记录ID">
        {{ lastProductionOrderClosure.erpFid }}
      </el-descriptions-item>
      <el-descriptions-item label="保存/提交">
        {{ lastProductionOrderClosure.saved ? '已保存' : '未保存' }} /
        {{ lastProductionOrderClosure.submitted ? '已提交' : '未提交' }}
      </el-descriptions-item>
      <el-descriptions-item label="MES工单生成状态">
        {{
          lastProductionOrderClosure.syncSubmitted
            ? '更新任务已提交，等待生成确认'
            : '待触发生产订单更新'
        }}
      </el-descriptions-item>
      <el-descriptions-item label="更新处理器">
        {{ getHandlerLabel(lastProductionOrderClosure.syncHandlerName || 'kingdeeProductionOrderSyncJob') }}
      </el-descriptions-item>
      <el-descriptions-item label="下一步责任">
        A2 在 MES 生产订单与排产工单池确认入池
      </el-descriptions-item>
    </el-descriptions>
  </ContentWrap>

  <ContentWrap v-show="activeList === 'watermarks'" class="erp-runtime-summary">
    <ErpLocalList
      table-key="erp.sync.watermarks"
      :rows="syncStatusRows"
      :default-columns="watermarkColumns"
      :filter-definitions="watermarkFilters"
    >
      <template #default="{ rows, isColumnVisible, getColumnWidthString, handleHeaderDragend }">
        <el-table
          v-loading="watermarkLoading"
          :data="rows"
          :stripe="true"
          data-user-table-column-explicit
          data-user-table-key="erp.sync.watermarks"
          @header-dragend="handleHeaderDragend"
         height="100%">
          <el-table-column
            v-if="isColumnVisible('label')"
            column-key="label"
            label="更新对象"
            :min-width="getColumnWidthString('label', 150)"
          >
            <template #default="{ row }">{{ row.label }}</template>
          </el-table-column>
          <el-table-column
            v-if="isColumnVisible('handlerName')"
            column-key="handlerName"
            label="处理器"
            prop="handlerName"
            :min-width="getColumnWidthString('handlerName', 240)"
          />
          <el-table-column
            v-if="isColumnVisible('lastSuccessTime')"
            column-key="lastSuccessTime"
            label="最近成功水位"
            :min-width="getColumnWidthString('lastSuccessTime', 180)"
          >
            <template #default="{ row }">
              {{ formatDate(row.lastSuccessTime) || '-' }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="false"
            column-key="schedule"
            label="调度"
            :width="getColumnWidthString('schedule', 210)"
          >
            <template #default="{ row }">
              <el-button link type="primary" @click="openJobPage(row.jobHandlerName)"
                >任务配置</el-button
              >

            </template>
          </el-table-column>
        </el-table>
      </template>
    </ErpLocalList>
  </ContentWrap>

  <ContentWrap v-show="activeList === 'history'" class="erp-runtime-history">
    <UnifiedListTemplate
      table-key="erp.sync.runs"
      single-line-toolbar
      :query-model="queryParams"
      :filter-definitions="runFilters"
      :quick-filter-state="runFilter.state"
      :selected-filter-definition="runFilter.selectedDefinition.value"
      :operator-options="runFilter.operatorOptions.value"
      :columns="runColumns"
      :column-saving="runColumnSaving"
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @update:quick-filter-state="runFilter.updateState"
      @quick-filter-query="runFilter.applyQuickFilter"
      @column-change="saveRunColumns"
      @pagination="getRunList"
      server-filter
      :server-filter-query="getRunList"

      :column-filter-definitions="listColumnFilterDefinitions0"
    >
      <template #actions>
        <el-button type="primary" plain @click="getList" v-hasPermi="['erp:kingdee-sync:query']">
          <Icon icon="ep:refresh-right" class="mr-5px" /> 刷新
        </el-button>
        <el-button
          v-show="false"
          type="primary"
          @click="openProductionOrderDialog"
          v-hasPermi="['erp:kingdee-sync:query']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增外部工单
        </el-button>
      </template>
      <template #table="{ resolveRows }"
        ><el-table
          v-loading="loading"
          :data="resolveRows(list)"
          :stripe="true"
          :show-overflow-tooltip="true"
          border
          row-key="id"
          data-user-table-column-explicit
          data-user-table-key="erp.sync.runs"
          @header-dragend="handleRunHeaderDragend"
         height="100%">
          <el-table-column
            v-if="isRunColumnVisible('id')"
            column-key="id"
            label="编号"
            prop="id"
            :width="getRunColumnWidthString('id', 90)"
          />
          <el-table-column
            v-if="isRunColumnVisible('syncType')"
            column-key="syncType"
            label="更新类型"
            :width="getRunColumnWidthString('syncType', 150)"
          >
            <template #default="{ row }">{{ getSyncTypeLabel(row.syncType) }}</template>
          </el-table-column>
          <el-table-column
            v-if="isRunColumnVisible('triggerType')"
            column-key="triggerType"
            label="触发"
            prop="triggerType"
            :width="getRunColumnWidthString('triggerType', 100)"
          />
          <el-table-column
            v-if="isRunColumnVisible('targetCode')"
            column-key="targetCode"
            label="更新目标编号"
            prop="targetCode"
            :width="getRunColumnWidthString('targetCode', 180)"
          />
          <el-table-column
            v-if="isRunColumnVisible('startedAt')"
            column-key="startedAt"
            label="开始时间"
            :width="getRunColumnWidthString('startedAt', 170)"
          >
            <template #default="{ row }">{{ formatDate(row.startedAt) || '-' }}</template>
          </el-table-column>
          <el-table-column
            v-if="isRunColumnVisible('endedAt')"
            column-key="endedAt"
            label="结束时间"
            :width="getRunColumnWidthString('endedAt', 170)"
          >
            <template #default="{ row }">{{ formatDate(row.endedAt) || '-' }}</template>
          </el-table-column>
          <el-table-column
            v-if="isRunColumnVisible('status')"
            column-key="status"
            label="状态"
            :width="getRunColumnWidthString('status', 100)"
          >
            <template #default="{ row }">
              <el-tag :type="getStatusTagType(row.status)">{{ getStatusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isRunColumnVisible('windowStartTime')"
            column-key="windowStartTime"
            label="窗口开始"
            :width="getRunColumnWidthString('windowStartTime', 170)"
          >
            <template #default="{ row }">{{ formatDate(row.windowStartTime) || '-' }}</template>
          </el-table-column>
          <el-table-column
            v-if="isRunColumnVisible('windowEndTime')"
            column-key="windowEndTime"
            label="窗口结束"
            :width="getRunColumnWidthString('windowEndTime', 170)"
          >
            <template #default="{ row }">{{ formatDate(row.windowEndTime) || '-' }}</template>
          </el-table-column>
          <el-table-column
            :formatter="erpListIntegerColumnFormatter"
            v-if="isRunColumnVisible('createdCount')"
            column-key="createdCount"
            label="新增"
            prop="createdCount"
            :width="getRunColumnWidthString('createdCount', 80)"
          />
          <el-table-column
            :formatter="erpListIntegerColumnFormatter"
            v-if="isRunColumnVisible('updatedCount')"
            column-key="updatedCount"
            label="更新"
            prop="updatedCount"
            :width="getRunColumnWidthString('updatedCount', 80)"
          />
          <el-table-column
            :formatter="erpListIntegerColumnFormatter"
            v-if="isRunColumnVisible('skippedCount')"
            column-key="skippedCount"
            label="跳过"
            prop="skippedCount"
            :width="getRunColumnWidthString('skippedCount', 80)"
          />
          <el-table-column
            :formatter="erpListIntegerColumnFormatter"
            v-if="isRunColumnVisible('failedCount')"
            column-key="failedCount"
            label="失败"
            prop="failedCount"
            :width="getRunColumnWidthString('failedCount', 80)"
          />
          <el-table-column
            v-if="isRunColumnVisible('failureMessage')"
            column-key="failureMessage"
            label="失败原因"
            prop="failureMessage"
            :width="getRunColumnWidthString('failureMessage', 220)"
          >
            <template #default="{ row }">{{ row.failureMessage ? businessDisplayText(toChineseErrorMessage(row.failureMessage)) : '' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="155" fixed="right">
            <template #default="{ row }">
              <span v-if="row.pauseAvailable" v-hasPermi="['erp:data-config:operate', erpSyncPermission(row.syncType)]">
                <el-button link type="primary" :loading="resumingRunIds.has(row.id)" @click="pauseRun(row)">安全暂停</el-button>
              </span>
              <el-tooltip
                v-if="row.status === 10 || row.status === 50"
                content="任务意外中断时使用。系统确认没有执行实例后才结束记录，保留数据和断点；随后可继续更新。"
              >
                <span v-hasPermi="['erp:data-config:operate']">
                  <el-button link type="warning" :loading="resumingRunIds.has(row.id)" @click="recoverInterruptedRun(row)">核验中断</el-button>
                </span>
              </el-tooltip>
              <el-tooltip
                v-if="[30, 60].includes(row.status) && syncTypes.some(t => t.type === row.syncType)"
                :content="row.resumeAvailable ? `从已确认批次后继续，已续传 ${row.resumeCount} 次` : businessDisplayText(row.resumeUnavailableReason || '')"
                :disabled="!row.resumeAvailable && !row.resumeUnavailableReason"
              >
                <span v-hasPermi="['erp:data-config:operate', erpSyncPermission(row.syncType)]">
                  <el-button
                    link
                    type="primary"
                    :loading="resumingRunIds.has(row.id)"
                    :disabled="!row.resumeAvailable || resumingRunIds.has(row.id)"
                    @click="resumeRun(row)"
                  >继续更新</el-button>
                </span>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="失败明细" width="110" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openFailures(row)" v-hasPermi="['erp:kingdee-sync:query']">查看明细</el-button>
            </template>
          </el-table-column>
          </el-table
      ></template>
    </UnifiedListTemplate>
  </ContentWrap>
  <Dialog v-model="failureVisible" title="更新失败明细" width="1000px">
    <el-table :data="failureRows" v-loading="failureLoading" border max-height="500">
      <el-table-column prop="sourceId" label="来源ID" width="150" />
      <el-table-column prop="sourceCode" label="来源单号" width="180" />
      <el-table-column prop="stage" label="失败阶段" width="160"><template #default="{ row }">{{ businessDisplayText(row.stage) }}</template></el-table-column>
      <el-table-column prop="reason" label="失败原因" min-width="360">
        <template #default="{ row }"><div style="white-space: pre-wrap; user-select: text">{{ row.reason ? businessDisplayText(toChineseErrorMessage(row.reason)) : '' }}</div></template>
      </el-table-column>
      <el-table-column v-if="failureSyncType" label="定向重试" width="110">
        <template #default="{ row }">
          <span v-hasPermi="['erp:data-config:operate', erpSyncPermission(failureSyncType)]">
            <FailureRetryPanel :key="row.id" :run-id="row.runId" :failure-id="row.id" :sync-type="failureSyncType" />
          </span>
        </template>
      </el-table-column>
    </el-table>
    <Pagination :total="failureTotal" v-model:page="failureQuery.pageNo" v-model:limit="failureQuery.pageSize" @pagination="getFailures" />
  </Dialog>
  </div>
</template>
<script setup lang="ts">
import { vDecimalDisplay } from '@/directives/decimalDisplay'
import { businessDisplayText, toChineseErrorMessage } from '@/utils/errorMessage'
import { useLatestListRequest } from '@/hooks/web/useServerListFilter'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'
import { erpSyncPermission } from '@/utils/erpDataPermission'
import { hasPermission } from '@/directives/permission/hasPermi'
import ReconcilePanel from './ReconcilePanel.vue'
import FailureRetryPanel from './FailureRetryPanel.vue'

const failureVisible = ref(false)
const failureSyncType = ref('')
const failureRows = ref<import('@/api/erp/sync').ErpKingdeeSyncFailureVO[]>([])
const failureTotal = ref(0)
const failureQuery = reactive({ runId: 0, pageNo: 1, pageSize: 10 })
const failureRequest = useLatestListRequest()
const failureLoading = failureRequest.loading
const getFailures = () => failureRequest.run(
  () => ErpKingdeeSyncApi.getFailurePage({ ...failureQuery }),
  data => { failureRows.value = data.list; failureTotal.value = data.total }
)
const openFailures = async (row: ErpKingdeeSyncRunVO) => {
  failureQuery.runId = row.id
  failureSyncType.value = syncTypes.some(t => t.type === row.syncType) ? row.syncType : ''
  failureQuery.pageNo = 1
  failureRows.value = []
  failureTotal.value = 0
  failureVisible.value = true
  await getFailures()
}
const activeList = ref('history')
import { erpListIntegerColumnFormatter } from '@/views/erp/utils/integerDisplay'
import ErpLocalList from '@/views/erp/components/ErpLocalList.vue'
import type { UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import type { TableQuickFilterDefinition } from '@/hooks/web/useTableQuickFilter'

const watermarkColumns: UserTableColumnDefinition[] = [
  {
    "key": "label",
    "label": "更新对象",
    "width": 150,
    "sortable": false
  },
  {
    "key": "handlerName",
    "label": "处理器",
    "width": 240,
    "sortable": false
  },
  {
    "key": "lastSuccessTime",
    "label": "最近成功水位",
    "width": 180,
    "sortable": false
  },
]
const watermarkFilters: TableQuickFilterDefinition[] = [
  { key: 'label', label: '更新对象', type: 'text', queryParamKey: 'label', operators: ['contains'] },
  {
    "key": "handlerName",
    "label": "处理器",
    "type": "text",
    "queryParamKey": "handlerName",
    "operators": [
      "contains"
    ]
  }
]

import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { useTableQuickFilter } from '@/hooks/web/useTableQuickFilter'
import { useUserTableColumns } from '@/hooks/web/useUserTableColumns'
import { ErpKingdeeSyncApi } from '@/api/erp/sync'
import type {
  ErpKingdeeProductionOrderCreateReqVO,
  ErpKingdeeProductionOrderCreateRespVO,
  ErpKingdeeSyncRunVO
} from '@/api/erp/sync'
import { formatDate } from '@/utils/formatTime'
import type { FormInstance, FormRules } from 'element-plus'

defineOptions({ name: 'ErpSyncRuntime' })

const message = useMessage()
const resumingRunIds = reactive(new Set<number>())
const pauseRun = async (row: ErpKingdeeSyncRunVO) => {
  if (!row.pauseAvailable || resumingRunIds.has(row.id)) return
  resumingRunIds.add(row.id)
  try {
    await message.confirm('暂停会保留已提交的数据和断点。状态变为“已暂停”后，可以从这条记录继续。是否暂停？')
    await ErpKingdeeSyncApi.pauseRun(row.id, row.syncType)
    message.success('已提交暂停请求，请刷新查看状态')
    await getRunList()
  } finally {
    resumingRunIds.delete(row.id)
  }
}
const recoverInterruptedRun = async (row: ErpKingdeeSyncRunVO) => {
  if (resumingRunIds.has(row.id)) return
  resumingRunIds.add(row.id)
  try {
    await message.confirm('系统将核验任务是否仍在执行；只有确认已中断，才会结束运行记录并保留断点。是否核验？')
    await ErpKingdeeSyncApi.recoverRun(row.id)
    message.success('已核验并结束中断记录，请刷新后继续更新')
    await getRunList()
  } finally {
    resumingRunIds.delete(row.id)
  }
}
const resumeRun = async (row: ErpKingdeeSyncRunVO) => {
  if (!row.resumeAvailable || ![30, 60].includes(row.status) || resumingRunIds.has(row.id)) return
  resumingRunIds.add(row.id)
  try {
    await message.confirm('将从上次已提交的断点继续，保留原更新范围和已完成数量。失败明细继续保留，不会专门重跑失败清单。是否继续？')
    const result = await ErpKingdeeSyncApi.resumeRun(row.id, row.syncType)
    message.success(businessDisplayText(result.message))
    await getRunList()
  } finally {
    resumingRunIds.delete(row.id)
  }
}
const { push } = useRouter()

const syncTypes = [
  { type: 'PRODUCT', label: '物料列表', handlerName: 'kingdeeProductItemSyncJob' },
  { type: 'STOCK', label: '库存', handlerName: 'kingdeeStockSyncJob' },
  { type: 'STOCK_MOVE', label: '调拨单', handlerName: 'kingdeeStockMoveSyncJob' },
  { type: 'PURCHASE_ORDER', label: '采购订单', handlerName: 'kingdeePurchaseOrderSyncJob' },
  { type: 'SALE_ORDER', label: '销售订单', handlerName: 'kingdeeSaleOrderSyncJob' },
  { type: 'PRODUCTION_ORDER', label: '生产订单', handlerName: 'kingdeeProductionOrderSyncJob' },
  {
    type: 'PRODUCTION_PICK_LIST',
    label: '生产领料单列表',
    handlerName: 'kingdeeProductionPickListSyncJob'
  },
  {
    type: 'PRODUCTION_REPLENISHMENT_LIST',
    label: '生产补料单列表',
    handlerName: 'kingdeeProductionReplenishmentListSyncJob'
  },
  {
    type: 'PRODUCTION_MATERIAL_LIST',
    label: '生产用料清单',
    handlerName: 'kingdeeProductionMaterialListSyncJob'
  },
  { type: 'BOM', label: '产品 BOM', handlerName: 'kingdeeBomSyncJob' }
]

const listRequest = useLatestListRequest()
const loading = listRequest.loading
const watermarkLoading = ref(false)
const list = ref<ErpKingdeeSyncRunVO[]>([])
const total = ref(0)
const watermarks = ref<Record<string, string | undefined>>({})
const lastProductionOrderClosure = ref<{
  erpBillNo: string
  erpFid: string
  saved: boolean
  submitted: boolean
  syncSubmitted: boolean
  syncHandlerName: string
  confirmedAt: string
} | null>(null)
const productionOrderDialogVisible = ref(false)
const productionOrderSubmitting = ref(false)
const productionOrderFormRef = ref<FormInstance>()
const queryParams = reactive({
  listFilters: undefined as string | undefined,
  pageNo: 1,
  pageSize: 10,
  syncType: undefined,
  targetCode: undefined,
  status: undefined
})
const productionOrderForm = reactive<ErpKingdeeProductionOrderCreateReqVO>({
  billNo: '',
  materialNumber: '',
  unitNumber: '',
  quantity: 1,
  plannedStartDate: Date.now() + 12 * 60 * 60 * 1000,
  plannedFinishDate: Date.now() + 36 * 60 * 60 * 1000,
  sourceBillNo: '',
  batchNumber: ''
})
const productionOrderRules = reactive<FormRules>({
  billNo: [{ required: true, message: '请输入外部生产订单号', trigger: 'blur' }],
  materialNumber: [{ required: true, message: '请输入物料编码', trigger: 'blur' }],
  unitNumber: [{ required: true, message: '请输入单位编码', trigger: 'blur' }],
  quantity: [{ required: true, message: '请输入生产数量', trigger: 'blur' }],
  plannedStartDate: [{ required: true, message: '请选择计划开始时间', trigger: 'change' }],
  plannedFinishDate: [{ required: true, message: '请选择计划完成时间', trigger: 'change' }],
  batchNumber: [{ required: true, message: '请输入批次号', trigger: 'blur' }]
})

const syncStatusRows = computed(() =>
  syncTypes.map((item) => ({
    ...item,
    jobHandlerName: item.handlerName,
    handlerName: item.label,
    lastSuccessTime: watermarks.value[item.type]
  }))
)

const getSyncTypeLabel = (syncType: string) =>
  syncTypes.find((item) => item.type === syncType)?.label || syncType

const getStatusLabel = (status: number) => {
  if (status === 10) return '运行中'
  if (status === 20) return '成功'
  if (status === 30) return '失败'
  if (status === 40) return '停止中'
  if (status === 50) return '暂停中'
  if (status === 60) return '已暂停'
  return String(status)
}

const getStatusTagType = (status: number) => {
  if (status === 20) return 'success'
  if (status === 30) return 'danger'
  if (status === 40 || status === 50 || status === 60) return 'warning'
  return 'primary'
}

const getWatermarks = async () => {
  watermarkLoading.value = true
  try {
    const data = await ErpKingdeeSyncApi.getWatermarkList()
    watermarks.value = data.reduce<Record<string, string | undefined>>((acc, item) => {
      acc[item.syncType] = item.lastSuccessTime
      return acc
    }, {})
  } finally {
    watermarkLoading.value = false
  }
}

const getRunList = () => listRequest.run(
  () => ErpKingdeeSyncApi.getRunPage({ ...queryParams }),
  (data) => {
    list.value = data.list
    total.value = data.total
  }
)

const getList = async () => {
  await Promise.all([getWatermarks(), getRunList()])
}

const resetProductionOrderForm = () => {
  productionOrderForm.billNo = ''
  productionOrderForm.materialNumber = ''
  productionOrderForm.unitNumber = ''
  productionOrderForm.quantity = 1
  productionOrderForm.plannedStartDate = Date.now() + 12 * 60 * 60 * 1000
  productionOrderForm.plannedFinishDate = Date.now() + 36 * 60 * 60 * 1000
  productionOrderForm.sourceBillNo = ''
  productionOrderForm.batchNumber = ''
}

const openProductionOrderDialog = () => {
  resetProductionOrderForm()
  productionOrderDialogVisible.value = true
}

const submitProductionOrder = async () => {
  await productionOrderFormRef.value?.validate()
  const plannedStartDate = Number(productionOrderForm.plannedStartDate)
  const plannedFinishDate = Number(productionOrderForm.plannedFinishDate)
  if (plannedFinishDate < plannedStartDate) {
    message.error('计划完成时间不能早于计划开始时间')
    return
  }
  productionOrderSubmitting.value = true
  try {
    const result: ErpKingdeeProductionOrderCreateRespVO = await ErpKingdeeSyncApi.createProductionOrder({
      ...productionOrderForm,
      plannedStartDate,
      plannedFinishDate
    })
    lastProductionOrderClosure.value = {
      erpBillNo: result.erpBillNo,
      erpFid: result.erpFid,
      saved: result.saved,
      submitted: result.submitted,
      syncSubmitted: false,
      syncHandlerName: 'kingdeeProductionOrderSyncJob',
      confirmedAt: new Date().toISOString()
    }
    message.success(`外部系统已保存并提交：${result.erpBillNo}`)
    productionOrderDialogVisible.value = false
    await getList()
  } finally {
    productionOrderSubmitting.value = false
  }
}

const getHandlerLabel = (handlerName: string) =>
  syncTypes.find((item) => item.handlerName === handlerName)?.label || businessDisplayText(handlerName)

const openJobPage = (handlerName: string) => {
  push({ name: 'InfraJob', query: { handlerName } })
}

const runFilters: TableQuickFilterDefinition[] = [
  { key: 'targetCode', label: '更新目标编号', type: 'text', operators: ['eq'], queryParamKey: 'targetCode' },
  { key: 'syncType', label: '更新类型', type: 'select', queryParamKey: 'syncType', options: syncTypes.map(item => ({label:item.label,value:item.type})) },
  { key: 'status', label: '运行状态', type: 'select', queryParamKey: 'status', options: [10,20,30,40,50,60].map(value => ({label: getStatusLabel(value), value})) }
]
const runDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'targetCode', label: '更新目标编号', width: 180, sortable: false },
  { key: 'startedAt', label: '开始时间', width: 170, sortable: false },
  { key: 'endedAt', label: '结束时间', width: 170, sortable: false },
  {
    "key": "id",
    "label": "编号",
    "width": 90,
    "sortable": false
  },
  {
    "key": "syncType",
    "label": "更新类型",
    "width": 150,
    "sortable": false
  },
  {
    "key": "triggerType",
    "label": "触发",
    "width": 100,
    "sortable": false
  },
  {
    "key": "status",
    "label": "状态",
    "width": 100,
    "sortable": false
  },
  {
    "key": "windowStartTime",
    "label": "窗口开始",
    "width": 170,
    "sortable": false
  },
  {
    "key": "windowEndTime",
    "label": "窗口结束",
    "width": 170,
    "sortable": false
  },
  {
    "key": "createdCount",
    "label": "新增",
    "width": 80,
    "sortable": false
  },
  {
    "key": "updatedCount",
    "label": "更新",
    "width": 80,
    "sortable": false
  },
  {
    "key": "skippedCount",
    "label": "跳过",
    "width": 80,
    "sortable": false
  },
  {
    "key": "failedCount",
    "label": "失败",
    "width": 80,
    "sortable": false
  },
  {
    "key": "failureMessage",
    "label": "失败原因",
    "width": 220,
    "sortable": false
  }
]
const { columns: runColumns, saving: runColumnSaving, isColumnVisible: isRunColumnVisible,
  getColumnWidthString: getRunColumnWidthString, handleHeaderDragend: handleRunHeaderDragend,
  saveConfig: saveRunColumns } = useUserTableColumns('erp.sync.runs', runDefaultColumns)
const runFilter = useTableQuickFilter('erp.sync.runs', runFilters, queryParams, getRunList)

onMounted(getList)

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'syncType',
    label: '更新类型',
    type: 'select',
    options: syncTypes.map(item => ({label: item.label, value: item.type}))
  },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    options: [10,20,30,40,50,60].map(value => ({label: getStatusLabel(value), value}))
  }
])
</script>
