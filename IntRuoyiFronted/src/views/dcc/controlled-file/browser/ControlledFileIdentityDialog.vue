<template>
  <el-dialog
    :model-value="modelValue"
    title="修改文件信息"
    width="min(560px, 95vw)"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
    :before-close="close"
  >
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-16px" />
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" :disabled="saving">
      <el-form-item label="文件名" prop="fileName">
        <el-input v-model="form.fileName" maxlength="256" show-word-limit />
      </el-form-item>
      <el-form-item label="文件编号" prop="fileNumber">
        <el-input v-model="form.fileNumber" maxlength="64" />
      </el-form-item>
      <el-form-item label="版本号" prop="versionNo">
        <el-input v-model="form.versionNo" maxlength="64" placeholder="例如 A/1" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="close">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="!changed" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { updateControlledFileIdentity } from '@/api/dcc/controlledFile/identity'
import type { FileCandidate } from '../relations/selector-state'

const props = defineProps<{ modelValue: boolean; file: FileCandidate }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean]; saved: [] }>()
const formRef = ref<FormInstance>()
const saving = ref(false)
const error = ref('')
const form = reactive({ fileName: '', fileNumber: '', versionNo: '' })
const changed = computed(
  () =>
    form.fileName !== props.file.fileName ||
    form.fileNumber !== props.file.fileNumber ||
    form.versionNo !== props.file.versionNo
)
const rules: FormRules = {
  fileName: [{ required: true, whitespace: true, message: '请输入文件名', trigger: 'blur' }],
  fileNumber: [{ required: true, whitespace: true, message: '请输入文件编号', trigger: 'blur' }],
  versionNo: [{ required: true, whitespace: true, message: '请输入版本号', trigger: 'blur' }]
}
watch(
  () => props.modelValue,
  (visible) => {
    if (!visible) return
    const { fileName, fileNumber, versionNo } = props.file
    Object.assign(form, { fileName, fileNumber, versionNo })
    error.value = ''
    formRef.value?.clearValidate()
  },
  { immediate: true }
)
const close = () => {
  if (!saving.value) emit('update:modelValue', false)
}
const save = async () => {
  if (saving.value || !changed.value || !formRef.value) return
  saving.value = true
  error.value = ''
  try {
    const valid = await formRef.value.validate((ok, fields) => {
      if (!ok && fields) formRef.value?.scrollToField(Object.keys(fields)[0])
    })
    if (!valid) return
    await updateControlledFileIdentity(props.file.controlledFileId, {
      ...form,
      expectedFileName: props.file.fileName,
      expectedFileNumber: props.file.fileNumber,
      expectedVersionNo: props.file.versionNo
    })
    emit('update:modelValue', false)
    emit('saved')
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    saving.value = false
  }
}
</script>
