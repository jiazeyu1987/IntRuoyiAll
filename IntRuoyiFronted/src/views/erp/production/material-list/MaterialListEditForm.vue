<template>
  <Dialog v-model="visible" title="修改生产用料清单" width="min(1250px, 96vw)"
    :close-on-click-modal="false" :show-close="!saving && !loading" :close-on-press-escape="!saving && !loading">
    <el-alert :title="`单据编号 ${form.sourceBillNo}。修改保存后会留下记录。`" type="info" :closable="false" class="mb-15px" />
    <!-- 加载时明细为空，避免新挂载的数字框把加载状态记为禁用。 -->
    <el-form ref="formRef" v-loading="loading" :model="form" :disabled="saving">
      <el-table :data="form.details" border row-key="id" max-height="500">
        <el-table-column label="生产订单" prop="productionOrderNo" min-width="160" fixed="left" />
        <el-table-column label="订单行号" prop="productionOrderLineNo" width="95" />
        <el-table-column label="子项物料编码" prop="childMaterialCode" min-width="160" />
        <el-table-column label="子项物料名称" prop="childMaterialName" min-width="160" />
        <el-table-column label="单位" prop="childUnitName" width="80" />
        <el-table-column v-for="field in quantityFields" :key="field.key" :label="field.label" min-width="165">
          <template #default="{ row, $index }">
            <el-form-item :prop="`details.${$index}.${field.key}`" :rules="field.rules" label-width="0">
              <el-input-number v-model="row[field.key]" :min="field.min" :max="999999999999999"
                :precision="6" :controls="false" style="width: 100%" />
            </el-form-item>
          </template>
        </el-table-column>
        <el-table-column label="需求日期" min-width="210">
          <template #default="{ row }">
            <el-date-picker v-model="row.demandTime" clearable type="datetime" value-format="x" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="图号" min-width="180">
          <template #default="{ row }"><el-input v-model="row.drawingNumber" clearable maxlength="128" /></template>
        </el-table-column>
      </el-table>
    </el-form>
    <template #footer>
      <el-button :disabled="saving || loading" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="loading || !form.details.length" @click="submit">保存</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import { ErpProductionMaterialListApi, type MaterialListEditDetail, type MaterialListUpdateRequest } from '@/api/erp/production/material-list'

const emit = defineEmits<{ success: [] }>()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const message = useMessage()
const form = reactive<{ sourceBillNo: string; details: MaterialListEditDetail[] }>({ sourceBillNo: '', details: [] })
const requiredQuantityRules: FormRules[string] = [{ required: true, type: 'number', min: 0, message: '请输入不小于零的应发数量', trigger: 'change' }]
const numeratorRules: FormRules[string] = [{ type: 'number', min: 0, message: '分子不能小于零', trigger: 'change' }]
const denominatorRules: FormRules[string] = [{ type: 'number', min: 0.000001, message: '分母必须大于零', trigger: 'change' }]
const quantityFields = [
  { key: 'requiredQuantity', label: '应发数量', min: 0, rules: requiredQuantityRules },
  { key: 'numerator', label: '分子', min: 0, rules: numeratorRules },
  { key: 'denominator', label: '分母', min: 0.000001, rules: denominatorRules }
] as const
const open = async (sourceBillNo: string) => {
  if (loading.value || saving.value) return
  loading.value = true
  form.sourceBillNo = sourceBillNo
  form.details = []
  visible.value = true
  try {
    form.details = await ErpProductionMaterialListApi.getEditDetails(sourceBillNo)
    await nextTick()
    formRef.value?.clearValidate()
  } catch (error) {
    visible.value = false
    throw error
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
const submit = async () => {
  if (saving.value || loading.value || !formRef.value || !form.details.length) return
  saving.value = true
  try {
    await formRef.value.validate()
    const data: MaterialListUpdateRequest = {
      sourceBillNo: form.sourceBillNo,
      details: form.details.map(row => ({
        id: row.id,
        requiredQuantity: row.requiredQuantity,
        numerator: row.numerator ?? null,
        denominator: row.denominator ?? null,
        demandTime: row.demandTime === '' || row.demandTime == null ? null : row.demandTime,
        drawingNumber: row.drawingNumber
      }))
    }
    await ErpProductionMaterialListApi.update(data)
    visible.value = false
    message.success('修改成功')
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>
