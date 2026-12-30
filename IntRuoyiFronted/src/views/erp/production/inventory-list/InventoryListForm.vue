<template>
  <Dialog
    v-model="visible"
    :title="editingId ? '修改即时库存' : '新建即时库存'"
    width="min(650px, 94vw)"
    :close-on-click-modal="false"
  >
    <el-alert
      :title="editingId ? '修改本地库存，组织编码、仓库编码、物料编码和批号保持不变。修改会记录留痕，ERP后续同步仍按原规则更新同步记录。' : '手工库存独立保留，不会写入ERP，也不会替换同步库存。同一组织、仓库、物料和批号只能新建一次。'"
      type="info"
      :closable="false"
      class="mb-16px"
    />
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="120px" v-loading="saving">
      <el-form-item
        v-for="field in textFields"
        :key="field.key"
        :label="field.label"
        :prop="field.key"
      >
        <el-input
          v-model="formData[field.key]"
          :maxlength="field.max"
          :disabled="!!editingId && identityFields.includes(field.key)"
          :placeholder="`请输入${field.label}`"
        />
      </el-form-item>
      <el-form-item label="库存数量" prop="quantity">
        <el-input
          v-model="formData.quantity"
          inputmode="decimal"
          :placeholder="editingId ? '请输入不小于0的数量，最多6位小数' : '请输入大于0的数量，最多6位小数'"
          maxlength="25"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import {
  ErpInventoryListApi,
  type ErpInventoryListCreateReq
} from '@/api/erp/production/inventory-list'

type TextKey = Exclude<keyof ErpInventoryListCreateReq, 'quantity'>
const textFields: { key: TextKey; label: string; max: number; required?: boolean }[] = [
  { key: 'stockOrgNumber', label: '库存组织编码', max: 64, required: true },
  { key: 'stockOrgName', label: '库存组织名称', max: 255, required: true },
  { key: 'warehouseNumber', label: '仓库编码', max: 64, required: true },
  { key: 'warehouseName', label: '仓库名称', max: 255, required: true },
  { key: 'materialNumber', label: '物料编码', max: 64, required: true },
  { key: 'materialName', label: '物料名称', max: 255, required: true },
  { key: 'materialSpecification', label: '规格型号', max: 512 },
  { key: 'lotNumber', label: '批号', max: 128 },
  { key: 'unitName', label: '单位', max: 64, required: true }
]
const emptyForm = (): ErpInventoryListCreateReq => ({
  stockOrgNumber: '',
  stockOrgName: '',
  warehouseNumber: '',
  warehouseName: '',
  materialNumber: '',
  materialName: '',
  materialSpecification: '',
  lotNumber: '',
  unitName: '',
  quantity: '1'
})
const editingId = ref<number>()
const editVersion = ref('')
const identityFields: TextKey[] = ['stockOrgNumber', 'warehouseNumber', 'materialNumber', 'lotNumber']
const visible = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const formData = ref(emptyForm())
const message = useMessage()
const rules = computed<FormRules>(() => ({ ...Object.fromEntries(
  textFields
    .filter((field) => field.required && !(editingId.value && field.key === 'unitName'))
    .map((field) => [
      field.key,
      [{ required: true, whitespace: true, message: `请输入${field.label}`, trigger: 'blur' }]
    ])
), quantity: [
  {
    validator: (_rule, value, callback) => {
      if (!/^(?:0|[1-9]\d{0,17})(?:\.\d{1,6})?$/.test(value) || (!editingId.value && !/[1-9]/.test(value))) {
        callback(new Error(editingId.value ? '库存数量不能小于0，最多18位整数和6位小数' : '库存数量必须大于0，最多18位整数和6位小数'))
        return
      }
      callback()
    },
    trigger: 'blur'
  }
] }))
const open = async (id?: number) => {
  if (saving.value) return
  editingId.value = id
  editVersion.value = ''
  formData.value = emptyForm()
  visible.value = true
  if (id !== undefined) {
    saving.value = true
    try {
      const data = await ErpInventoryListApi.get(id)
      if (data?.id !== id) throw new Error('库存记录与所选行不一致，请刷新列表')
      formData.value = {
        stockOrgNumber: data.stockOrgNumber,
        stockOrgName: data.stockOrgName,
        warehouseNumber: data.warehouseNumber,
        warehouseName: data.warehouseName,
        materialNumber: data.materialNumber,
        materialName: data.materialName,
        materialSpecification: data.materialSpecification,
        lotNumber: data.lotNumber,
        unitName: data.unitName,
        quantity: data.quantityText
      }
      editVersion.value = data.editVersion
    } catch (error) {
      visible.value = false
      throw error
    } finally {
      saving.value = false
    }
  }
  await nextTick()
  formRef.value?.clearValidate()
}
defineExpose({ open })
const emit = defineEmits<{ success: [updated: boolean] }>()
const submit = async () => {
  if (saving.value || !formRef.value) return
  saving.value = true
  try {
    await formRef.value.validate()
    if (editingId.value !== undefined) {
      await ErpInventoryListApi.update({
        id: editingId.value,
        editVersion: editVersion.value,
        materialName: formData.value.materialName,
        materialSpecification: formData.value.materialSpecification,
        warehouseName: formData.value.warehouseName,
        unitName: formData.value.unitName,
        quantity: formData.value.quantity,
        stockOrgName: formData.value.stockOrgName
      })
    } else {
      await ErpInventoryListApi.create(formData.value)
    }
    message.success(editingId.value ? '修改成功' : '新建成功')
    visible.value = false
    emit('success', editingId.value !== undefined)
  } finally {
    saving.value = false
  }
}
</script>
