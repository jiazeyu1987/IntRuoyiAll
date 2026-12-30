<template>
  <Dialog
    title="新建物料清单"
    v-model="visible"
    width="min(1050px, 94vw)"
    :close-on-click-modal="false"
  >
    <el-alert
      title="保存为本地物料清单草稿，不会修改金蝶数据。"
      type="info"
      :closable="false"
      class="mb-16px"
    />
    <el-form ref="formRef" :model="form" label-width="120px" v-loading="saving">
      <el-row :gutter="16">
        <el-col :span="12" v-for="field in headerFields" :key="field.key">
          <el-form-item
            :label="field.label"
            :prop="field.key"
            :rules="field.required ? required : undefined"
          >
            <el-input v-model="form[field.key]" :maxlength="field.max" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="父项数量" prop="parentQuantity" :rules="positiveRules">
            <el-input-number v-model="form.parentQuantity" :min="0.000001" :precision="6" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-button
        type="primary"
        plain
        :disabled="saving || form.details.length >= 500"
        @click="addDetail"
        >添加子项</el-button
      >
      <el-table :data="form.details" max-height="42vh" border class="mt-10px">
        <el-table-column label="行号" type="index" width="60" />
        <el-table-column
          v-for="field in detailFields"
          :key="field.key"
          :label="field.label"
          :min-width="field.width"
        >
          <template #default="{ row, $index }">
            <el-form-item
              label-width="0"
              :prop="`details.${$index}.${field.key}`"
              :rules="field.required ? required : undefined"
            >
              <el-input v-model="row[field.key]" :maxlength="field.max" />
            </el-form-item>
          </template>
        </el-table-column>
        <el-table-column
          v-for="field in quantityFields"
          :key="field.key"
          :label="field.label"
          width="170"
        >
          <template #default="{ row, $index }">
            <el-form-item
              label-width="0"
              :prop="`details.${$index}.${field.key}`"
              :rules="positiveRules"
            >
              <el-input-number
                v-model="row[field.key]"
                :min="0.000001"
                :precision="6"
                controls-position="right"
                style="width: 145px"
              />
            </el-form-item>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="70" fixed="right">
          <template #default="{ $index }">
            <el-button
              type="danger"
              link
              :disabled="saving || form.details.length === 1"
              @click="form.details.splice($index, 1)"
              >删除</el-button
            >
          </template>
        </el-table-column>
      </el-table>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { ErpBomListApi, type ErpBomListCreateVO } from '@/api/erp/production/bom-list'
import type { FormInstance, FormItemRule } from 'element-plus'

const visible = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const message = useMessage()
const emit = defineEmits<{ success: [] }>()
const newDetail = () => ({
  childMaterialCode: '',
  childMaterialName: '',
  childMaterialSpecification: '',
  childUnitName: '',
  numerator: 1,
  denominator: 1
})
const newForm = (): ErpBomListCreateVO => ({
  bomNumber: '',
  bomType: '',
  parentMaterialCode: '',
  parentMaterialName: '',
  parentMaterialSpecification: '',
  parentQuantity: 1,
  details: [newDetail()]
})
const form = ref(newForm())
const required: FormItemRule[] = [
  { required: true, whitespace: true, message: '请输入内容', trigger: 'blur' }
]
const positiveRules: FormItemRule[] = [
  {
    required: true,
    type: 'number',
    min: 0.000001,
    message: '请输入大于零的数量',
    trigger: 'change'
  }
]
const headerFields = [
  { key: 'bomNumber', label: 'BOM编号', max: 64, required: true },
  { key: 'bomType', label: 'BOM类型', max: 64, required: false },
  { key: 'parentMaterialCode', label: '父项物料编码', max: 64, required: true },
  { key: 'parentMaterialName', label: '父项物料名称', max: 255, required: true },
  { key: 'parentMaterialSpecification', label: '父项规格型号', max: 512, required: false }
] as const
const detailFields = [
  { key: 'childMaterialCode', label: '子项物料编码', max: 64, required: true, width: 150 },
  { key: 'childMaterialName', label: '子项物料名称', max: 255, required: true, width: 150 },
  { key: 'childMaterialSpecification', label: '规格型号', max: 512, required: false, width: 150 },
  { key: 'childUnitName', label: '单位', max: 64, required: true, width: 100 }
] as const
const quantityFields = [
  { key: 'numerator', label: '分子' },
  { key: 'denominator', label: '分母' }
] as const
const addDetail = () => form.value.details.push(newDetail())
const open = async () => {
  form.value = newForm()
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
    await ErpBomListApi.create(form.value)
    message.success('新建成功')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>
