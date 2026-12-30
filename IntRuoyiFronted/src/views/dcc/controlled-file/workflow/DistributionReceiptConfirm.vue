<template>
  <section class="distribution-receipt" data-testid="dcc-exact-distribution-receipt">
    <div class="distribution-receipt__instructions">
      <p>本次下发版本：{{ versionNo }}。电子签名确认收到此版本。</p>
    </div>
      <ElectronicSignatureDialog v-model="signatureOpen" title="确认签收文件"
        v-model:credential="password" :signature="signatureFields"
        :confirm-action="confirmReceipt" :loading="busy" :blocked="saved || !canAcknowledge"
        :field-error="error" :context-key="contextKey" :input-attrs="{ name: 'dcc-distribution-signature-password' }">
        <p>本次签收版本 {{ versionNo }}</p>
      </ElectronicSignatureDialog>
    <el-input v-model="comment" type="textarea" maxlength="1000" placeholder="签收意见（选填）" :disabled="busy || !canAcknowledge" />
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="saved">电子签名已保存，请刷新查看实际完成时间，点击可查看签署时间。</p>
    <el-button type="primary" :loading="busy" :disabled="!canAcknowledge || saved" @click="signatureOpen = true">电子签名确认收到</el-button>
  </section>
</template>
<script setup lang="ts">
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import { ref, watch, onBeforeUnmount } from 'vue'
import type { WorkflowId } from './workflow-actions'
import { submitDistributionReceipt, type DistributionReceiptCommand } from './distribution-facts'
const signatureOpen = ref(false)
const signatureFields = createSignature()
const props = defineProps<{
  controlledFileId: WorkflowId; distributionId: WorkflowId; recipientId: WorkflowId; versionNo: string
  contextKey: string; canAcknowledge: boolean; save: (request: DistributionReceiptCommand) => Promise<boolean>
}>()
const emit = defineEmits<{ saved: [request: { controlledFileId: WorkflowId; distributionId: WorkflowId; recipientId: WorkflowId }] }>()
const password = ref(''), comment = ref(''), error = ref(''), busy = ref(false), saved = ref(false)
const passwordFocused = ref(false)
let generation = 0, mounted = true
watch(() => [props.contextKey, String(props.controlledFileId), String(props.distributionId), String(props.recipientId), props.versionNo], () => {
  signatureOpen.value = false; generation++; password.value = ''; passwordFocused.value = false; comment.value = ''; error.value = ''; busy.value = false; saved.value = false
}, { flush: 'sync' })
onBeforeUnmount(() => { mounted = false; signatureOpen.value = false; generation++; password.value = '' })
const confirmReceipt = async () => {
  if (busy.value || saved.value || !props.canAcknowledge) return
  const current = generation
  const request = { controlledFileId: props.controlledFileId, distributionId: props.distributionId, recipientId: props.recipientId,
    versionNo: props.versionNo, ...signatureFields.capture(), password: password.value, comment: comment.value }
  busy.value = true; error.value = ''
  try {
    await submitDistributionReceipt(request, props.save)
    if (!mounted || current !== generation) return
    signatureOpen.value = false; password.value = ''; saved.value = true
    emit('saved', { controlledFileId: request.controlledFileId, distributionId: request.distributionId, recipientId: request.recipientId })
  } catch (cause) {
    if (mounted && current === generation) error.value = cause instanceof Error ? cause.message : '电子签名保存失败'
  } finally { if (mounted && current === generation) busy.value = false }
}
</script>
<style scoped>
.distribution-receipt {
  display: grid;
  gap: 12px;
  min-width: 0;
}
.distribution-receipt__instructions p {
  margin: 0;
  line-height: 1.6;
  white-space: normal;
  overflow: visible;
  overflow-wrap: anywhere;
}
</style>
