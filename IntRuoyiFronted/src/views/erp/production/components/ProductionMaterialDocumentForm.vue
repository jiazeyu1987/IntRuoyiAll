<template>
  <Dialog
    v-model="visible"
    :title="editingId ? title.replace('新建', '修改') : title"
    width="min(1200px, 94vw)"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
  >
    <el-alert
      class="mb-16px"
      :title="
        editingId
          ? '修改仅更新单据业务信息并保留记录，不改变单号、来源、状态和正式绑定，不增删明细或调整库存。'
          : '新建仅保存本地草稿，不扣减库存，也不用于生产完工。'
      "
      type="info"
      :closable="false"
    />
    <el-form
      ref="formRef"
      v-loading="saving || loading"
      :model="form"
      :rules="rules"
      label-width="100px"
    >
      <el-row :gutter="16">
        <el-col :span="12"
          ><el-form-item label="单据编号" prop="sourceBillNo"
            ><el-input
              v-model="form.sourceBillNo"
              maxlength="128"
              :disabled="!!editingId" /></el-form-item
        ></el-col>
        <el-col :span="12"
          ><el-form-item label="单据日期" prop="billDate"
            ><el-date-picker
              v-model="form.billDate"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss" /></el-form-item
        ></el-col>
        <el-col v-for="field in headerFields" :key="field.key" :span="8"
          ><el-form-item :label="field.label"
            ><el-input v-model="form[field.key]" maxlength="255" /></el-form-item
        ></el-col>
      </el-row>
      <el-form-item label="备注"
        ><el-input v-model="form.description" type="textarea" maxlength="512"
      /></el-form-item>
      <el-button
        v-if="!editingId"
        type="primary"
        plain
        :disabled="saving || form.items.length >= 200"
        @click="addItem"
        ><Icon icon="ep:plus" class="mr-5px" />添加明细</el-button
      >
      <el-scrollbar class="mt-12px" max-height="48vh">
        <div v-for="(item, index) in form.items" :key="index" class="material-item">
          <div class="material-item-title"
            >明细 {{ index + 1
            }}<el-button
              v-if="!editingId"
              type="danger"
              link
              :disabled="saving || form.items.length === 1"
              @click="form.items.splice(index, 1)"
              >删除</el-button
            ></div
          >
          <el-row :gutter="12">
            <el-col v-for="field in itemFields" :key="field.key" :span="8">
              <el-form-item
                :label="field.label"
                :prop="`items.${index}.${field.key}`"
                :rules="
                  field.required && (!editingId || field.key !== 'unitName')
                    ? requiredTextRules
                    : undefined
                "
              >
                <el-input
                  v-model="item[field.key]"
                  :maxlength="field.max"
                  :disabled="
                    !!editingId && ['materialNumber', 'productionOrderNo'].includes(field.key)
                  "
                />
              </el-form-item>
            </el-col>
            <el-col :span="8"
              ><el-form-item
                label="申请数量"
                :prop="`items.${index}.requestedQuantity`"
                :rules="editingId ? actualRules : requestedRules"
                ><el-input-number
                  v-model="item.requestedQuantity"
                  :min="editingId ? 0 : 0.000001"
                  :precision="6"
                  :controls="false" /></el-form-item
            ></el-col>
            <el-col :span="8"
              ><el-form-item
                label="实发数量"
                :prop="`items.${index}.actualQuantity`"
                :rules="actualRules"
                ><el-input-number
                  v-model="item.actualQuantity"
                  :min="0"
                  :precision="6"
                  :controls="false" /></el-form-item
            ></el-col>
          </el-row>
        </div>
      </el-scrollbar>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="saving" :disabled="loading" @click="submit"
        >保存</el-button
      >
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import type {
  ProductionMaterialDocumentCreateRequest,
  ProductionMaterialDocumentItemCreateRequest,
  ProductionMaterialDocumentUpdateRequest,
  ProductionMaterialDocumentEditDetail
} from '@/api/erp/production/material-document'
import { formatDate } from '@/utils/formatTime'
const props = defineProps<{
  title: string
  create: (request: ProductionMaterialDocumentCreateRequest) => Promise<number>
  get?: (id: number) => Promise<ProductionMaterialDocumentEditDetail>
  update?: (request: ProductionMaterialDocumentUpdateRequest) => Promise<boolean>
}>()
const emit = defineEmits<{ success: [editing: boolean] }>()
const message = useMessage()
const visible = ref(false)
const saving = ref(false)
const loading = ref(false)
const editingId = ref<number>()
const formRef = ref<FormInstance>()
const newItem = (): ProductionMaterialDocumentItemCreateRequest => ({
  materialNumber: '',
  materialName: '',
  unitName: '',
  requestedQuantity: 1,
  actualQuantity: 0
})
const newForm = (): ProductionMaterialDocumentCreateRequest => ({
  sourceBillNo: '',
  billDate: formatDate(new Date(), 'YYYY-MM-DD HH:mm:ss'),
  items: [newItem()]
})
const form = ref<
  Omit<ProductionMaterialDocumentCreateRequest, 'items'> & {
    items: (ProductionMaterialDocumentItemCreateRequest & { id?: number })[]
  }
>(newForm())
const headerFields: {
  key: 'stockOrgName' | 'productionOrgName' | 'departmentName'
  label: string
}[] = [
  { key: 'stockOrgName', label: '库存组织' },
  { key: 'productionOrgName', label: '生产组织' },
  { key: 'departmentName', label: '部门' }
]
type TextKey = Exclude<
  keyof ProductionMaterialDocumentItemCreateRequest,
  'requestedQuantity' | 'actualQuantity'
>
const itemFields: { key: TextKey; label: string; max: number; required?: boolean }[] = [
  { key: 'materialNumber', label: '物料编码', max: 64, required: true },
  { key: 'materialName', label: '物料名称', max: 255, required: true },
  { key: 'unitName', label: '单位', max: 64, required: true },
  { key: 'materialSpecification', label: '规格型号', max: 512 },
  { key: 'warehouseName', label: '仓库', max: 255 },
  { key: 'stockLocationName', label: '仓位', max: 255 },
  { key: 'lotNumber', label: '批号', max: 128 },
  { key: 'productionOrderNo', label: '生产订单编号', max: 128 },
  { key: 'workshopName', label: '车间', max: 255 },
  { key: 'stockStatusName', label: '库存状态', max: 255 }
]
const requiredTextRules = [
  { required: true, whitespace: true, message: '请填写此项', trigger: 'blur' }
]
const requestedRules = [
  {
    required: true,
    type: 'number' as const,
    min: 0.000001,
    message: '申请数量必须大于0',
    trigger: 'change'
  }
]
const actualRules = [
  {
    required: true,
    type: 'number' as const,
    min: 0,
    message: '实发数量不能小于0',
    trigger: 'change'
  }
]
const rules: FormRules = {
  sourceBillNo: requiredTextRules,
  billDate: [
    {
      validator: (_rule, value, callback) =>
        !editingId.value && !value ? callback(new Error('请选择单据日期')) : callback(),
      trigger: 'change'
    }
  ]
}
const addItem = () => form.value.items.push(newItem())
const open = async (id?: number) => {
  if (saving.value || loading.value) return
  editingId.value = id
  form.value = newForm()
  visible.value = true
  if (id) {
    if (!props.get) throw new Error('缺少单据详情接口')
    loading.value = true
    try {
      const data = await props.get(id)
      if (data.id !== id) throw new Error('单据与所选记录不一致，请刷新列表')
      form.value = {
        sourceBillNo: data.sourceBillNo,
        billDate: data.billDate == null ? '' : formatDate(new Date(data.billDate)),
        stockOrgName: data.stockOrgName,
        productionOrgName: data.productionOrgName,
        departmentName: data.departmentName,
        description: data.description,
        items: data.items.map((item) => ({
          id: item.id,
          ...Object.fromEntries(itemFields.map(({ key }) => [key, item[key]])),
          materialNumber: item.materialNumber,
          materialName: item.materialName,
          unitName: item.unitName,
          requestedQuantity: Number(item.requestedQuantity),
          actualQuantity: Number(item.actualQuantity)
        }))
      }
    } catch (error) {
      visible.value = false
      throw error
    } finally {
      loading.value = false
    }
  }
  nextTick(() => formRef.value?.clearValidate())
}
defineExpose({ open })
const submit = async () => {
  if (saving.value || loading.value || !formRef.value) return
  saving.value = true
  try {
    await formRef.value.validate()
    if (editingId.value) {
      if (!props.update) throw new Error('缺少单据修改接口')
      const { sourceBillNo: _sourceBillNo, ...fields } = form.value
      const request: ProductionMaterialDocumentUpdateRequest = {
        ...fields,
        billDate: fields.billDate || null,
        id: editingId.value,
        items: form.value.items.map((item) => {
          if (!item.id) throw new Error('缺少明细编号')
          return { ...item, id: item.id }
        })
      }
      await props.update(request)
    } else {
      await props.create(form.value)
    }
    message.success(editingId.value ? '修改成功' : '创建成功')
    visible.value = false
    emit('success', !!editingId.value)
  } finally {
    saving.value = false
  }
}
</script>
<style scoped>
.material-item {
  border: 1px solid var(--el-border-color);
  padding: 16px;
  margin-bottom: 12px;
}
.material-item-title {
  display: flex;
  justify-content: space-between;
  margin-bottom: 12px;
}
</style>
