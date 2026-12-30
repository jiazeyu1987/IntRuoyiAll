<template>
  <Dialog title="修改物料清单" v-model="visible" width="650px" :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
    <el-form ref="formRef" :model="form" label-width="130px" v-loading="busy">
      <el-form-item label="BOM编号"><el-input :model-value="header?.bomNumber" disabled /></el-form-item>
      <el-form-item label="父项物料编码"><el-input :model-value="header?.parentMaterialCode" disabled /></el-form-item>
      <el-form-item label="父项物料名称"><el-input :model-value="header?.parentMaterialName" disabled /></el-form-item>
      <el-form-item label="行号"><el-input :model-value="header?.lineNo" disabled /></el-form-item>
      <el-form-item v-for="field in textFields" :key="field.key" :label="field.label" :prop="field.key" :rules="field.required ? required : undefined">
        <el-input v-model="form[field.key]" :maxlength="field.max" />
      </el-form-item>
      <el-form-item v-for="field in quantityFields" :key="field.key" :label="field.label" :prop="field.key" :rules="positiveRules">
        <el-input-number v-model="form[field.key]" :min="0.000001" :precision="6" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :disabled="loading" :loading="saving" @click="submit">保存</el-button>
      <el-button :disabled="busy" @click="visible = false">取消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { ErpBomListApi, type ErpBomListVO, type ErpBomListUpdateVO } from '@/api/erp/production/bom-list'
import type { FormInstance, FormItemRule } from 'element-plus'

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const busy = computed(() => loading.value || saving.value)
const formRef = ref<FormInstance>()
const header = ref<ErpBomListVO>()
const form = ref<ErpBomListUpdateVO>({ id: 0, childMaterialCode: '', childMaterialName: '', childMaterialSpecification: null, childUnitName: '', numerator: 1, denominator: 1 })
const message = useMessage()
const emit = defineEmits<{ success: [] }>()
const required: FormItemRule[] = [{ required: true, whitespace: true, message: '请输入内容', trigger: 'blur' }]
const positiveRules: FormItemRule[] = [{ required: true, type: 'number', min: 0.000001, message: '请输入大于零的数量', trigger: 'change' }]
const textFields = [
  { key: 'childMaterialCode', label: '子项物料编码', max: 64, required: true },
  { key: 'childMaterialName', label: '子项物料名称', max: 255, required: true },
  { key: 'childMaterialSpecification', label: '规格型号', max: 512, required: false },
  { key: 'childUnitName', label: '单位', max: 64, required: true }
] as const
const quantityFields = [{ key: 'numerator', label: '分子' }, { key: 'denominator', label: '分母' }] as const
const open = async (id: number) => {
  if (busy.value) return
  loading.value = true
  try {
    const row = await ErpBomListApi.get(id)
    if (row?.id !== id) throw new Error('物料清单与所选行不一致，请刷新列表')
    header.value = row
    form.value = { id: row.id, childMaterialCode: row.childMaterialCode, childMaterialName: row.childMaterialName, childMaterialSpecification: row.childMaterialSpecification, childUnitName: row.childUnitName, numerator: row.numerator, denominator: row.denominator }
    visible.value = true
    await nextTick()
    formRef.value?.clearValidate()
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
const submit = async () => {
  if (busy.value || !formRef.value) return
  saving.value = true
  try {
    await formRef.value.validate()
    await ErpBomListApi.update(form.value)
    message.success('修改成功')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>
