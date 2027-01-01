<!-- MES 生产订单表单 -->
<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="960px">
    <el-alert v-if="formType === 'update'" class="mb-15px" type="info" :closable="false"
      title="编制状态可修改工单名称、需求日期和备注，其他状态可修改备注。修改会保留记录。" />
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-width="120px"
      v-loading="formLoading"
      :disabled="isDetail"
    >
      <el-row>
        <el-col :span="12">
          <el-form-item label="工单编码" prop="code">
            <el-input
              v-model="formData.code"
              placeholder="请输入工单编码"
              :disabled="isHeaderReadonly"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="工单名称" prop="name">
            <el-input
              v-model="formData.name"
              placeholder="请输入工单名称"
              :disabled="isBusinessReadonly"
            />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row>
        <el-col :span="8">
          <el-form-item label="工单来源" prop="orderSourceType">
            <el-select
              v-model="formData.orderSourceType"
              placeholder="请选择工单来源"
              class="!w-1/1"
              :disabled="isHeaderReadonly"
            >
              <el-option
                v-for="dict in getIntDictOptions(DICT_TYPE.MES_PRO_WORK_ORDER_SOURCE_TYPE)"
                :key="dict.value"
                :label="dict.label"
                :value="dict.value"
              />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="工单类型" prop="type">
            <el-select
              v-model="formData.type"
              placeholder="请选择工单类型"
              class="!w-1/1"
              :disabled="isHeaderReadonly"
            >
              <el-option
                v-for="dict in getIntDictOptions(DICT_TYPE.MES_PRO_WORK_ORDER_TYPE)"
                :key="dict.value"
                :label="dict.label"
                :value="dict.value"
              />
            </el-select>
          </el-form-item>
        </el-col>
      </el-row>
      <el-row>
        <el-col :span="8">
          <el-form-item label="产品" prop="productId">
            <div v-if="isHeaderReadonly">
              <ProductCodeLink :code="formData.productCode" />
              <div>{{ formData.productName }}</div>
            </div>
            <el-select
              v-else
              v-model="formData.productId"
              filterable
              remote
              clearable
              :remote-method="loadProductOptions"
              :loading="productOptionsLoading"
              placeholder="输入产品名称搜索"
              class="!w-1/1"
              @visible-change="handleProductSelectVisible"
            >
              <el-option
                v-for="item in productOptions"
                :key="item.id"
                :label="`${item.code} ${item.name}`"
                :value="item.id"
              />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="工单数量" prop="quantity">
            <el-input-number
              v-model="formData.quantity"
              :min="1"
              :precision="2"
              class="!w-1/1"
              :disabled="isHeaderReadonly"
            />
          </el-form-item>
        </el-col>
        <el-col :span="8" v-if="formData.orderSourceType === MesProWorkOrderSourceTypeEnum.ORDER">
          <el-form-item label="客户" prop="clientId">
            <el-input v-if="isHeaderReadonly" :model-value="formData.clientName" disabled />
            <MdClientSelect v-else-if="checkPermi(['mes:md-client:query'])" v-model="formData.clientId" />
            <el-input v-else disabled placeholder="选择客户需要客户查询权限" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row>
        <el-col
          :span="8"
          v-if="
            formData.type === MesProWorkOrderTypeEnum.OUTSOURCE ||
            formData.type === MesProWorkOrderTypeEnum.PURCHASE
          "
        >
          <el-form-item label="供应商" prop="vendorId">
            <el-input v-if="isHeaderReadonly" :model-value="formData.vendorName" disabled />
            <MdVendorSelect v-else-if="checkPermi(['mes:md-vendor:query'])" v-model="formData.vendorId" />
            <el-input v-else disabled placeholder="选择供应商需要供应商查询权限" />
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="批次号" prop="batchCode">
            <el-input
              v-model="formData.batchCode"
              placeholder="请输入批次号"
              :disabled="isHeaderReadonly"
            />
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item label="需求日期" prop="requestDate">
            <el-date-picker
              v-model="formData.requestDate"
              type="date"
              placeholder="请选择需求日期"
              value-format="x"
              class="!w-1/1"
              :disabled="isBusinessReadonly"
            />
          </el-form-item>
        </el-col>
        <el-col :span="8" v-if="formType !== 'create'">
          <el-form-item label="工单状态" prop="status">
            <dict-tag :type="DICT_TYPE.MES_PRO_WORK_ORDER_STATUS" :value="workOrderStatusValue" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row>
        <el-col :span="24">
          <el-form-item label="备注" prop="remark">
            <el-input
              type="textarea"
              v-model="remarkInput"
              placeholder="请输入备注"
              :disabled="isDetail"
          />
        </el-form-item>
        </el-col>
      </el-row>
      <template v-if="isDetail">
        <el-row>
          <el-col :span="8">
            <el-form-item label="生产车间">
              <el-input v-model="formData.workshopName" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="BOM版本">
              <el-input v-model="formData.bomVersion" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="冲领料">
              <el-input v-model="formData.pickMode" disabled />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row>
          <el-col :span="8">
            <el-form-item label="业务状态">
              <el-input v-model="formData.businessStatus" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="图号">
              <el-input v-model="formData.drawingNumber" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="REF.NO.">
              <el-input v-model="formData.refNo" disabled />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row>
          <el-col :span="8">
            <el-form-item label="备注1助记码">
              <el-input v-model="formData.auxiliaryCode" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="排产状态">
              <el-input v-model="formData.scheduleStatus" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="计划开工时间">
              <el-input :model-value="formatPlannedStartTime(formData.plannedStartTime)" disabled />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row>
          <el-col :span="8">
            <el-form-item label="计划完工时间">
              <el-input :model-value="formatDateTimeValue(formData.plannedEndTime, '')" disabled />
            </el-form-item>
          </el-col>
        </el-row>
      </template>
    </el-form>

    <template v-if="formData.id && formType !== 'update'">
      <el-tabs v-model="activeTab" class="mt-15px">
        <el-tab-pane label="工单BOM" name="bom">
          <WorkOrderBomList
            ref="workOrderBomListRef"
            :work-order-id="formData.id"
            :work-order="formData"
            :form-type="formType"
            @generate-work-order="handleGenerateWorkOrder"
          />
        </el-tab-pane>
        <el-tab-pane label="物料需求" name="item">
          <WorkOrderItemList ref="workOrderItemListRef" :work-order-id="formData.id" />
        </el-tab-pane>
      </el-tabs>
    </template>

    <template #footer>
      <el-button v-if="isEditable" @click="submitForm" type="primary" :disabled="formLoading">
        保存
      </el-button>
      <el-button
        v-if="formType === 'create' && formData.status === MesProWorkOrderStatusEnum.PREPARE"
        @click="handleConfirm"
        type="warning"
        :disabled="formLoading"
      >
        确认
      </el-button>
      <el-button v-if="isConfirm" @click="handleConfirm" type="warning" :disabled="formLoading">
        确认
      </el-button>
      <el-button v-if="isFinish" @click="handleFinish" type="success" :disabled="formLoading">
        完成
      </el-button>
      <el-button
        v-if="formType === 'detail' && canSyncErpBom"
        v-hasPermi="['mes:pro-work-order:update']"
        type="warning"
        plain
        @click="handleSyncErpBom"
        :loading="erpBomSyncLoading"
      >
        更新物料清单
      </el-button>
      <el-button v-if="formType === 'detail' && formData.id" type="primary" plain @click="handleBarcode">
        查看条码
      </el-button>
      <el-button @click="dialogVisible = false">关闭</el-button>
    </template>
  </Dialog>

  <BarcodeDetail ref="barcodeDetailRef" />
</template>

<script setup lang="ts">
import { businessRecordRemark } from '@/utils/errorMessage'
import type { FormRules } from 'element-plus'
import { formatDate, formatDateTimeValue, toDateTimeValue } from '@/utils/formatTime'
import { getIntDictOptions, DICT_TYPE } from '@/utils/dict'
import { ProWorkOrderApi, ProWorkOrderVO } from '@/api/mes/pro/workorder'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import { MdItemApi, type MdItemVO } from '@/api/mes/md/item'
import { checkPermi } from '@/utils/permission'
import { CommonStatusEnum } from '@/utils/constants'
import MdClientSelect from '@/views/mes/md/client/components/MdClientSelect.vue'
import MdVendorSelect from '@/views/mes/md/vendor/components/MdVendorSelect.vue'
import WorkOrderBomList from './WorkOrderBomList.vue'
import WorkOrderItemList from './WorkOrderItemList.vue'
import {
  MesProWorkOrderSourceTypeEnum,
  MesProWorkOrderTypeEnum,
  MesProWorkOrderStatusEnum,
  BarcodeBizTypeEnum
} from '@/views/mes/utils/constants'
import { BarcodeDetail } from '@/views/mes/wm/barcode/components'

const formatPlannedStartTime = (value: Parameters<typeof toDateTimeValue>[0]) => {
  if (value === undefined || value === null || value === '') return ''
  const date = toDateTimeValue(value)
  return date ? formatDate(date, 'YYYY-MM-DD') : '时间格式异常'
}

defineOptions({ name: 'WorkOrderForm' })
const emit = defineEmits(['success'])

const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const erpBomSyncLoading = ref(false)
const productOptions = ref<MdItemVO[]>([])
const productOptionsLoading = ref(false)
let productOptionsRequest = 0
const loadProductOptions = async (name: string) => {
  const request = ++productOptionsRequest
  productOptionsLoading.value = true
  try {
    const data = await MdItemApi.getItemPage({
      pageNo: 1, pageSize: 50, name: name.trim() || undefined, status: CommonStatusEnum.ENABLE
    })
    if (request === productOptionsRequest) productOptions.value = data.list
  } finally {
    if (request === productOptionsRequest) productOptionsLoading.value = false
  }
}
const handleProductSelectVisible = async (visible: boolean) => {
  if (visible) await loadProductOptions('')
}
const formType = ref<string>('create')
const isEditable = computed(() => ['create', 'update'].includes(formType.value))
const isConfirm = computed(() => formType.value === 'confirm')
const isFinish = computed(() => formType.value === 'finish')
const isDetail = computed(() => ['detail', 'confirm', 'finish'].includes(formType.value))
const isHeaderReadonly = computed(() => ['update', 'confirm', 'finish', 'detail'].includes(formType.value))
const isBusinessReadonly = computed(() => isDetail.value || (formType.value === 'update'
  && formData.value.status !== MesProWorkOrderStatusEnum.PREPARE))
const workOrderStatusValue = computed(() => formData.value.status as number)
const canSyncErpBom = computed(
  () =>
    !!formData.value.id &&
    [MesProWorkOrderStatusEnum.PREPARE, MesProWorkOrderStatusEnum.CONFIRMED].includes(
      formData.value.status as number
    )
)
const dialogTitle = computed(() => {
  if (['create', 'update'].includes(formType.value) && formData.value.parentId) {
    return formType.value === 'create' ? '新增子工单' : '编辑子工单'
  }
  const titles: Record<string, string> = {
    create: '新增工单',
    update: '编辑工单',
    confirm: '确认工单',
    finish: '完成工单',
    detail: '工单详情'
  }
  return titles[formType.value] || formType.value
})
const activeTab = ref('bom')
const workOrderBomListRef = ref<any>()
const workOrderItemListRef = ref<any>()

type WorkOrderFormData = Partial<ProWorkOrderVO>

const formData = ref<WorkOrderFormData>({
  id: undefined as number | undefined,
  parentId: undefined as number | undefined,
  code: undefined,
  name: undefined,
  type: undefined,
  orderSourceType: undefined,
  orderSourceCode: undefined,
  productId: undefined,
  quantity: undefined,
  clientId: undefined,
  vendorId: undefined,
  batchCode: undefined,
  workshopName: undefined,
  bomVersion: undefined,
  pickMode: undefined,
  auxiliaryCode: undefined,
  businessStatus: undefined,
  drawingNumber: undefined,
  refNo: undefined,
  scheduleStatus: undefined,
  plannedStartTime: undefined,
  plannedEndTime: undefined,
  requestDate: undefined,
  status: undefined as number | undefined,
  remark: undefined
})

const createFormRules = reactive<FormRules<WorkOrderFormData>>({
  code: [{ required: true, message: '工单编码不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '工单名称不能为空', trigger: 'blur' }],
  type: [{ required: true, message: '工单类型不能为空', trigger: 'change' }],
  orderSourceType: [{ required: true, message: '工单来源不能为空', trigger: 'change' }],
  productId: [{ required: true, message: '产品不能为空', trigger: 'change' }],
  quantity: [{ required: true, message: '工单数量不能为空', trigger: 'blur' }],
  requestDate: [{ required: true, message: '需求日期不能为空', trigger: 'change' }]
})
const remarkInput = computed({
  get: () => businessRecordRemark(formData.value.remark ?? ''),
  set: (value: string) => {
    if (value !== businessRecordRemark(formData.value.remark ?? '')) formData.value.remark = value
  }
})

const formRules = computed(() => formType.value === 'update'
  ? (isBusinessReadonly.value ? {} : { name: createFormRules.name, requestDate: createFormRules.requestDate })
  : createFormRules)

const formRef = ref()
const barcodeDetailRef = ref()
const originalFormData = ref<string>('')

const handleBarcode = () => {
  barcodeDetailRef.value?.openByBusiness(
    formData.value.id!,
    BarcodeBizTypeEnum.WORKORDER,
    formData.value.code,
    formData.value.name
  )
}

const handleSyncErpBom = async () => {
  if (!formData.value.id) {
    return
  }
  const assignedVersion = String(formData.value.bomVersion || '').trim()
  await message.confirm(assignedVersion
    ? `本订单指定BOM编码：${assignedVersion}。将按该编码精确匹配已审核BOM并更新本地用料。编码不匹配时会停止更新，请由业务数据负责人核对订单BOM关联及审核状态。确认更新？`
    : '本订单未记录BOM编码。仅当该产品只有一个已审核BOM时可以更新；多个版本时将停止，请由业务数据负责人先确认订单BOM关联。确认查询并更新？')
  erpBomSyncLoading.value = true
  try {
    const result = await ProWorkOrderApi.syncErpBom(formData.value.id)
    message.success(`物料清单更新成功：版本 ${result.erpBomVersion}，共 ${result.syncedBomCount} 条`)
    await Promise.all([workOrderBomListRef.value?.reload?.(), workOrderItemListRef.value?.reload?.()])
    emit('success')
  } finally {
    erpBomSyncLoading.value = false
  }
}

let formOpenRequestSequence = 0
const open = async (type: string, id?: number | string, parentRow?: any) => {
  if (type === 'update' && !id) throw new Error('修改生产订单缺少编号')
  const request = ++formOpenRequestSequence
  dialogVisible.value = true
  formType.value = type
  activeTab.value = 'bom'
  resetForm()
  formLoading.value = !!id
  if (id) {
    try {
      const data = await ProWorkOrderApi.getWorkOrder(id)
      if (request !== formOpenRequestSequence) return
      if (!data || String(data.id) !== String(id)) throw new Error('生产订单与所选行不一致，请刷新列表')
      formData.value = data
    } catch (error) {
      if (request === formOpenRequestSequence) dialogVisible.value = false
      throw error
    } finally {
      if (request === formOpenRequestSequence) formLoading.value = false
    }
  }
  if (parentRow) {
    formData.value.parentId = parentRow.id
    formData.value.type = parentRow.type
    formData.value.orderSourceType = parentRow.orderSourceType
    formData.value.clientId = parentRow.clientId
    formData.value.vendorId = parentRow.vendorId
    formData.value.requestDate = parentRow.requestDate
  }
  originalFormData.value = JSON.stringify(formData.value)
}

const handleGenerateWorkOrder = (bomRow: any) => {
  const currentWorkOrder = { ...formData.value }
  resetForm()
  formType.value = 'create'
  activeTab.value = 'bom'
  formData.value.parentId = currentWorkOrder.id
  formData.value.type = currentWorkOrder.type
  formData.value.orderSourceType = currentWorkOrder.orderSourceType
  formData.value.clientId = currentWorkOrder.clientId
  formData.value.vendorId = currentWorkOrder.vendorId
  formData.value.requestDate = currentWorkOrder.requestDate
  formData.value.productId = bomRow.itemId
  formData.value.quantity = bomRow.quantity
  formData.value.name = `${bomRow.itemName}·${bomRow.quantity}·${bomRow.unitMeasureName || ''}`
  message.info('已从 BOM 物料预填子工单，请补充工单编码等信息后保存')
}

watch(
  () => formData.value.orderSourceType,
  (val) => {
    if (val !== MesProWorkOrderSourceTypeEnum.ORDER) {
      formData.value.orderSourceCode = undefined
      formData.value.clientId = undefined
    }
  }
)

watch(
  () => formData.value.type,
  (val) => {
    if (val !== MesProWorkOrderTypeEnum.OUTSOURCE && val !== MesProWorkOrderTypeEnum.PURCHASE) {
      formData.value.vendorId = undefined
    }
  }
)

const submitForm = async () => {
  if (formLoading.value || !formRef.value) return
  formLoading.value = true
  try {
    await formRef.value.validate()
    const data = formData.value as unknown as ProWorkOrderVO
    if (formType.value === 'create') {
      await ProWorkOrderApi.createWorkOrder(data)
      message.success('新增成功')
      dialogVisible.value = false
      emit('success', { created: true })
      return
    } else {
      await ProWorkOrderApi.updateWorkOrder({
        id: data.id,
        remark: data.remark ?? null,
        ...(data.status === MesProWorkOrderStatusEnum.PREPARE
          ? { name: data.name, requestDate: data.requestDate } : {})
      })
      message.success('修改成功')
      dialogVisible.value = false
    }
    originalFormData.value = JSON.stringify(formData.value)
    emit('success')
  } finally {
    formLoading.value = false
  }
}

const handleConfirm = async () => {
  if (isEditable.value) {
    await formRef.value.validate()
  }
  try {
    await message.confirm('确认要完成工单编制吗？确认后将不能更改。')
    formLoading.value = true
    if (isEditable.value && JSON.stringify(formData.value) !== originalFormData.value) {
      const data = formData.value as unknown as ProWorkOrderVO
      await ProWorkOrderApi.updateWorkOrder(data)
    }
    await ProWorkOrderApi.confirmWorkOrder(formData.value.id!)
    message.success('工单已确认')
    dialogVisible.value = false
    emit('success')
  } catch {
  } finally {
    formLoading.value = false
  }
}

const handleFinish = async () => {
  try {
    await message.confirm('确认要完成该工单吗？')
    formLoading.value = true
    await ProWorkOrderApi.finishWorkOrder(formData.value.id!)
    message.success('工单已完成')
    dialogVisible.value = false
    emit('success')
  } catch {
  } finally {
    formLoading.value = false
  }
}

const resetForm = () => {
  formData.value = {
    id: undefined,
    parentId: undefined,
    code: undefined,
    name: undefined,
    type: undefined,
    orderSourceType: undefined,
    orderSourceCode: undefined,
    productId: undefined,
    quantity: undefined,
    clientId: undefined,
    vendorId: undefined,
    batchCode: undefined,
    workshopName: undefined,
    bomVersion: undefined,
    pickMode: undefined,
    auxiliaryCode: undefined,
    businessStatus: undefined,
    drawingNumber: undefined,
    refNo: undefined,
    scheduleStatus: undefined,
    plannedStartTime: undefined,
    plannedEndTime: undefined,
    requestDate: undefined,
    status: undefined,
    remark: undefined
  }
  formRef.value?.resetFields()
}

defineExpose({ open })
</script>
