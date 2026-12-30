<template>
  <Dialog
    v-model="visible"
    title="新建生产用料清单"
    width="min(1100px, 94vw)"
    :close-on-click-modal="false"
    :show-close="!saving"
    :close-on-press-escape="!saving"
  >
    <el-alert
      title="保存为本地人工单据，单据编号由系统生成。请填写当前租户已有的生产订单和物料编码。"
      type="info"
      :closable="false"
      class="mb-15px"
    />
    <el-form ref="formRef" :model="form" :rules="rules" label-width="110px" :disabled="saving">
      <el-form-item label="生产订单编号" prop="productionOrderNo">
        <el-input
          v-model="form.productionOrderNo"
          maxlength="64"
          placeholder="请输入已有生产订单编号"
        />
      </el-form-item>
      <el-form-item label="订单行号" prop="productionOrderLineNo">
        <el-input-number
          v-model="form.productionOrderLineNo"
          :min="1"
          :max="2147483647"
          :precision="0"
        />
      </el-form-item>
      <el-button class="mb-15px" :disabled="saving || form.details.length >= 100" @click="addDetail"
        >添加明细</el-button
      >
      <el-table :data="form.details" border max-height="420">
        <el-table-column label="子项物料编码" min-width="180">
          <template #default="{ row, $index }">
            <el-form-item
              :prop="`details.${$index}.childMaterialCode`"
              :rules="detailRules.childMaterialCode"
              label-width="0"
            >
              <el-input v-model="row.childMaterialCode" maxlength="64" placeholder="已有物料编码" />
            </el-form-item>
          </template>
        </el-table-column>
        <el-table-column
          v-for="field in quantityFields"
          :key="field.key"
          :label="field.label"
          min-width="150"
        >
          <template #default="{ row, $index }">
            <el-form-item
              :prop="`details.${$index}.${field.key}`"
              :rules="positiveRules"
              label-width="0"
            >
              <el-input-number
                v-model="row[field.key]"
                :min="0.000001"
                :max="999999999999999"
                :precision="6"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </template>
        </el-table-column>
        <el-table-column label="需求日期" min-width="200">
          <template #default="{ row, $index }">
            <el-form-item
              :prop="`details.${$index}.demandTime`"
              :rules="detailRules.demandTime"
              label-width="0"
            >
              <el-date-picker
                v-model="row.demandTime"
                type="datetime"
                value-format="YYYY-MM-DD HH:mm:ss"
                style="width: 100%"
              />
            </el-form-item>
          </template>
        </el-table-column>
        <el-table-column label="图号" min-width="150">
          <template #default="{ row }"
            ><el-input v-model="row.drawingNumber" maxlength="128"
          /></template>
        </el-table-column>
        <el-table-column label="操作" width="75" fixed="right">
          <template #default="{ $index }"
            ><el-button
              link
              type="danger"
              :disabled="saving || form.details.length === 1"
              @click="form.details.splice($index, 1)"
              >删除</el-button
            ></template
          >
        </el-table-column>
      </el-table>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import {
  ErpProductionMaterialListApi,
  type MaterialListCreateRequest,
  type MaterialListCreateDetail
} from '@/api/erp/production/material-list'

const emit = defineEmits<{ success: [] }>()
const visible = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const message = useMessage()
const newDetail = (): MaterialListCreateDetail => ({
  childMaterialCode: '',
  requiredQuantity: undefined,
  numerator: 1,
  denominator: 1,
  demandTime: '',
  drawingNumber: ''
})
const form = reactive<MaterialListCreateRequest>({
  productionOrderNo: '',
  productionOrderLineNo: 1,
  details: [newDetail()]
})
const rules: FormRules = {
  productionOrderNo: [
    { required: true, whitespace: true, message: '请输入生产订单编号', trigger: 'blur' }
  ],
  productionOrderLineNo: [
    { required: true, type: 'number', min: 1, message: '订单行号必须大于零', trigger: 'change' }
  ]
}
const detailRules: FormRules = {
  childMaterialCode: [
    { required: true, whitespace: true, message: '请输入子项物料编码', trigger: 'blur' }
  ],
  demandTime: [{ required: true, message: '请选择需求日期', trigger: 'change' }]
}
const positiveRules: FormRules[string] = [
  {
    required: true,
    type: 'number',
    min: 0.000001,
    message: '请输入大于零的数值',
    trigger: 'change'
  }
]
const quantityFields = [
  { key: 'requiredQuantity', label: '应发数量' },
  { key: 'numerator', label: '分子' },
  { key: 'denominator', label: '分母' }
] as const
const addDetail = () => form.details.push(newDetail())
const open = async () => {
  form.productionOrderNo = ''
  form.productionOrderLineNo = 1
  form.details = [newDetail()]
  visible.value = true
  await nextTick()
  formRef.value?.clearValidate()
}
defineExpose({ open })
const submit = async () => {
  if (saving.value || !formRef.value) return
  saving.value = true
  try {
    await formRef.value.validate()
    const codes = form.details.map((row) => row.childMaterialCode.trim().toUpperCase())
    if (new Set(codes).size !== codes.length) {
      message.warning('子项物料不能重复')
      return
    }
    const billNo = await ErpProductionMaterialListApi.create({
      ...form,
      productionOrderNo: form.productionOrderNo.trim(),
      details: form.details.map((row) => ({
        ...row,
        childMaterialCode: row.childMaterialCode.trim()
      }))
    })
    visible.value = false
    message.success(`已新建 ${billNo}`)
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>
