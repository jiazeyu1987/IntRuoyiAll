<template>
  <Dialog
    v-model="dialogVisible"
    title="新建库存"
    width="min(560px, 94vw)"
    :close-on-click-modal="false"
  >
    <el-alert
      title="该产品在所选仓库还没有库存记录时才能新建。保存后立即计入本地库存并生成初始化流水。后续更新时若发现同一条库存，会提示冲突并保留本地数量。"
      type="info"
      :closable="false"
      class="mb-16px"
    />
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px" :disabled="saving">
      <el-form-item label="产品" prop="productId">
        <RemoteProductSelect
          v-model="formData.productId"
          placeholder="请选择产品"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="仓库" prop="warehouseId">
        <el-select
          v-model="formData.warehouseId"
          filterable
          placeholder="请选择仓库"
          class="!w-full"
          :loading="loadingWarehouses"
        >
          <el-option
            v-for="warehouse in warehouses"
            :key="warehouse.id"
            :label="warehouse.name"
            :value="warehouse.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="初始库存量" prop="count">
        <el-input-number
          v-model="formData.count"
          :min="0.000001"
          :precision="6"
          :controls="false"
          class="!w-full"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="saving" :disabled="loadingWarehouses" @click="submitForm"
        >保存</el-button
      >
      <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import RemoteProductSelect from '@/views/erp/components/RemoteProductSelect.vue'
import { WarehouseApi, type WarehouseVO } from '@/api/erp/stock/warehouse'
import { StockApi } from '@/api/erp/stock/stock'

defineOptions({ name: 'ErpStockCreateForm' })
const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const dialogVisible = ref(false)
const saving = ref(false)
const loadingWarehouses = ref(false)
const warehouses = ref<WarehouseVO[]>([])
const formRef = ref<FormInstance>()
const formData = ref<{ productId?: number; warehouseId?: number; count?: number }>({})
const rules: FormRules = {
  productId: [{ required: true, message: '请选择产品', trigger: 'change' }],
  warehouseId: [{ required: true, message: '请选择仓库', trigger: 'change' }],
  count: [
    {
      required: true,
      type: 'number',
      min: 0.000001,
      message: '初始库存量必须大于零',
      trigger: 'blur'
    }
  ]
}
const open = async () => {
  warehouses.value = []
  formData.value = {}
  dialogVisible.value = true
  await nextTick()
  formRef.value?.clearValidate()
  loadingWarehouses.value = true
  try {
    warehouses.value = await WarehouseApi.getWarehouseSimpleList()
  } finally {
    loadingWarehouses.value = false
  }
}
defineExpose({ open })
const submitForm = async () => {
  if (saving.value || !formRef.value) return
  saving.value = true
  try {
    await formRef.value.validate()
    await StockApi.createStock(
      formData.value as { productId: number; warehouseId: number; count: number }
    )
    message.success('库存创建成功')
    dialogVisible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>
