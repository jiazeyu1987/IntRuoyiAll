<template>
  <div v-if="eligible">
    <el-button v-hasPermi="['dcc:registration-certificate:change:submit']" @click="open">补录旧版批准日期</el-button>
    <el-dialog v-model="visible" title="补录旧版批准日期" width="540px" :close-on-click-modal="false">
      <el-alert type="info" :closable="false" title="原批准日期缺失。请根据本版原始证件填写，提交后等待审批；审批通过后旧版仍保持停用。" />
      <p>{{ detail.certificateNo }} · 第 {{ detail.versionNo }} 版（旧版）</p>
      <el-form label-width="100px">
        <el-form-item label="批准日期" required><el-date-picker v-model="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="补录原因" required><el-input v-model="reason" type="textarea" maxlength="1000" show-word-limit /></el-form-item>
        <el-form-item label="证据文件" required>
          <el-checkbox v-model="confirmed">依据本版原始证件：{{ detail.registrationFileName }}</el-checkbox>
          <el-button link type="primary" @click="$emit('preview', detail.registrationFileId!, detail.registrationFileName!)">查看证据</el-button>
        </el-form-item>
      </el-form>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <template #footer><el-button :disabled="busy" @click="visible = false">取消</el-button><el-button type="primary" :loading="busy" @click="submit">提交审批</el-button></template>
    </el-dialog>
  </div>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { submitHistoricalApprovalDateSupplement } from '@/api/dcc/registrationCertificate/historicalApprovalDate'
import { generateUUID } from '@/utils'
import type { DccRegistrationCertificateDetailVO } from '@/api/dcc/registrationCertificate'
import { parseFacts } from '../shared/facts'
const props = defineProps<{ detail: DccRegistrationCertificateDetailVO }>()
const emit = defineEmits<{ saved: []; preview: [number | string, string] }>()
const message = useMessage()
const eligible = computed(() => props.detail.status === 'OLD' && ['DOMESTIC', 'CE'].includes(parseFacts(props.detail.factsJson).certificateType) && !parseFacts(props.detail.factsJson).approvalDate && !props.detail.approvalDate && !!props.detail.registrationFileId && !!props.detail.registrationFileName)
const visible = ref(false), busy = ref(false), confirmed = ref(false)
const date = ref(''), reason = ref(''), error = ref('')
let key = ''
const open = () => { date.value = ''; reason.value = ''; confirmed.value = false; error.value = ''; key = generateUUID(); visible.value = true }
const submit = async () => {
  if (!date.value || !reason.value.trim() || !confirmed.value) { error.value = '请填写批准日期、补录原因并确认原始证件依据'; return }
  busy.value = true; error.value = ''
  try {
    await submitHistoricalApprovalDateSupplement(props.detail.certificateId, { targetVersionId: props.detail.versionId, expectedSnapshotRevision: props.detail.snapshotRevision, approvalDate: date.value, reason: reason.value.trim(), evidenceFileId: props.detail.registrationFileId! }, key)
    message.success('已提交，等待审批'); visible.value = false; emit('saved')
  } catch (e: any) { error.value = e?.message || '提交失败，请查看错误提示后重试' } finally { busy.value = false }
}
</script>
