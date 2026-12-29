<template>
  <ElectronicSignatureDialog
    v-model="dialogVisible"
    :title="title"
    width="520px"
    v-model:credential="password"
    :signature="signatureFields"
    :confirm-action="handleConfirm"
    :loading="loading"
  >
    <el-form label-width="96px">
      <el-form-item :label="mode === 'reject' ? '驳回原因' : '审批意见'">
        <el-input
          v-model="approvalComment"
          type="textarea"
          :rows="4"
          :placeholder="mode === 'reject' ? '请输入驳回原因' : '可填写审批意见（选填）'"
        />
      </el-form-item>
    </el-form>

    <template #footer="{ confirm, pending }">
      <el-button :disabled="pending" @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="loading" @click="confirm">确认签名</el-button>
    </template>
  </ElectronicSignatureDialog>
</template>

<script setup lang="ts">
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature, type SignatureFields } from '@/components/SignatureCredentialInput/signatureTime'
const signatureFields = createSignature()
defineOptions({ name: 'ShowroomApprovalSignatureDialog' })

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    title: string
    mode: 'approve' | 'reject'
    loading?: boolean
  }>(),
  {
    loading: false
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: [payload: SignatureFields & { password: string; comment: string }]
}>()

const password = ref('')
const approvalComment = ref('')

const dialogVisible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      password.value = ''
      approvalComment.value = ''
    }
  }
)

const handleConfirm = () => {
  emit('confirm', {
    ...signatureFields.capture(), password: password.value,
    comment: approvalComment.value.trim()
  })
}
</script>
