<template>
  <button v-if="signedAt != null" type="button" class="signature-time-link" aria-haspopup="dialog"
    title="查看电子签名和签署时间" @click.stop="visible = true">
    <slot>{{ completionText }}</slot>
  </button>
  <span v-else><slot>{{ completionText }}</slot></span>
  <el-dialog v-if="visible" v-model="visible" title="电子签名详情" append-to-body
    width="min(460px, 94vw)" destroy-on-close>
    <el-descriptions :column="1" border>
      <el-descriptions-item v-if="signer" label="签名人">{{ signer }}</el-descriptions-item>
      <el-descriptions-item label="实际完成时间">{{ completedAt == null ? '实际完成时间未记录' : signatureRecordSignedAt(completedAt, false) }}</el-descriptions-item>
      <el-descriptions-item label="签署时间">{{ signatureRecordSignedAt(signedAt, false) }}</el-descriptions-item>
      <el-descriptions-item label="时区">北京时间（UTC+8）</el-descriptions-item>
      <el-descriptions-item v-if="signatureId != null" label="签名编号">{{ signatureId }}</el-descriptions-item>
    </el-descriptions>
    <template #footer><el-button type="primary" @click="visible = false">关闭</el-button></template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { formatSignatureLinkText, signatureRecordSignedAt } from '@/views/signature-governance/components/signatureRecordEvidence'

type Time = string | number | readonly number[] | null
const props = withDefaults(defineProps<{
  signer?: string
  signatureId?: string | number
  signedAt?: Time
  completedAt?: Time
  showSigner?: boolean
}>(), { showSigner: false })
const visible = ref(false)
const completionText = computed(() => {
  if (!props.showSigner) return props.completedAt == null
    ? '实际完成时间未记录'
    : signatureRecordSignedAt(props.completedAt, false)
  return formatSignatureLinkText(props.signer, props.completedAt, props.signedAt)
})
watch(() => [props.signatureId, props.signedAt, props.completedAt, props.signer], () => { visible.value = false })
</script>

<style scoped>
.signature-time-link {
  background: none;
  border: 0;
  padding: 0;
  color: var(--el-color-primary);
  font: inherit;
  line-height: inherit;
  cursor: pointer;
  text-decoration: underline;
  text-underline-offset: 3px;
  white-space: normal;
  overflow-wrap: anywhere;
  text-align: inherit;
}
.signature-time-link:hover { color: var(--el-color-primary-dark-2); }
</style>
