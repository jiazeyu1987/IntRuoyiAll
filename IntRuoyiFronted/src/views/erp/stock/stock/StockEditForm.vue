<template>
  <Dialog
    v-model="dialogVisible"
    title="修改库存"
    width="min(560px, 94vw)"
    :close-on-click-modal="false"
    :close-on-press-escape="false"
    :show-close="!saving"
  >
    <el-alert
      title="修改数量会生成库存调整流水并保留修改记录。金蝶来源仓库的数量仍会在后续同步时按 ERP 数据更新。"
      type="info"
      :closable="false"
      class="mb-16px"
    />
    <el-form ref="formRef" v-loading="loading" :model="formData" :rules="rules" label-width="100px" :disabled="loading || saving">
      <el-form-item label="产品">
        <el-input :model-value="productLabel" disabled />
      </el-form-item>
      <el-form-item label="仓库">
        <el-input :model-value="warehouseLabel" disabled />
      </el-form-item>
      <el-form-item label="原库存量">
        <el-input :model-value="original ? String(original.count) : ''" disabled />
      </el-form-item>
      <!-- 数字框挂载时会记录禁用状态，等库存回填完成后再挂载。 -->
      <el-form-item v-if="!loading" label="库存量" prop="count">
        <el-input-number v-model="formData.count" :min="0" :precision="6" :controls="false" class="!w-full" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="saving" :disabled="loading || !original" @click="submitForm">保存</el-button>
      <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import { StockApi, type StockVO } from '@/api/erp/stock/stock'

defineOptions({ name: 'ErpStockEditForm' })
const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const saving = ref(false)
const original = ref<Readonly<StockVO>>()
const productLabel = ref('')
const warehouseLabel = ref('')
const formRef = ref<FormInstance>()
const formData = ref<{ count?: number }>({})
const rules: FormRules = {
  count: [{ required: true, type: 'number', min: 0, message: '库存量必须大于或等于零', trigger: 'blur' }]
}
const open = async (row: StockVO) => {
  if (loading.value || saving.value) return
  // 保存所选行身份，加载时不引用随后可能刷新的表格行对象。
  const selected = { ...row }
  original.value = undefined
  formData.value = {}
  productLabel.value = `${selected.productName ?? ''}（产品编号 ${selected.productId}）`
  warehouseLabel.value = `${selected.warehouseName ?? ''}（仓库编号 ${selected.warehouseId}）`
  dialogVisible.value = true
  loading.value = true
  try {
    await nextTick()
    formRef.value!.clearValidate()
    const stock = await StockApi.getStock(selected.id)
    if (!stock || stock.id !== selected.id || stock.productId !== selected.productId || stock.warehouseId !== selected.warehouseId) {
      throw new Error('库存记录与选中行不一致，请刷新列表')
    }
    if (typeof stock.count !== 'number' || !Number.isFinite(stock.count)) {
      throw new Error('当前库存数量无效，不能修改')
    }
    original.value = Object.freeze({ ...stock })
    formData.value = { count: stock.count }
  } catch (error) {
    dialogVisible.value = false
    throw error
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
const submitForm = async () => {
  if (saving.value || loading.value || !original.value || !formRef.value) return
  saving.value = true
  try {
    await formRef.value.validate()
    const stock = original.value
    await StockApi.updateStock({
      id: stock.id,
      productId: stock.productId,
      warehouseId: stock.warehouseId,
      expectedCount: stock.count,
      count: formData.value.count!
    })
    message.success('库存修改成功')
    dialogVisible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>
