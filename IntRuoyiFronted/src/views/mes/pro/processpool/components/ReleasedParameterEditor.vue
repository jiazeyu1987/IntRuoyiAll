<template>
  <el-button v-if="editable || history.length" link type="primary" @click="open">
    {{ editable ? '更正参数' : '查看更正历史' }}
  </el-button>
  <ElectronicSignatureDialog v-if="visible" v-model="visible" :title="title" width="min(720px, 95vw)"
    :show-close="!saving" :close-on-click-modal="false" :close-on-press-escape="!saving"
    v-model:credential="password"
    :signature="signatureFields"
    :confirm-action="save"
    :loading="saving"
    :blocked="!value.trim() || value.trim() === current || !reason.trim() || !password"
    :signing="editable"
  >
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <p>放行时：{{ original }}　当前：{{ current }} {{ parameter.unit }}</p>
    <el-table :data="history" empty-text="尚无更正记录" max-height="260">
      <el-table-column label="修改前" prop="beforeValue" />
      <el-table-column label="修改后" prop="afterValue" />
      <el-table-column label="修改人" prop="actorName" />
      <el-table-column label="实际完成时间" min-width="180">
        <template #default="{ row }"><SignatureTimeLink :signer="row.actorName" :signature-id="row.signatureId" :completed-at="row.completedAt" :signed-at="row.signedAt" /></template>
      </el-table-column>
      <el-table-column label="原因" prop="reason" />
    </el-table>
    <el-form v-if="editable" label-position="top" :disabled="saving" class="mt-12px">
      <el-form-item label="新参数值"><el-input v-model="value" maxlength="512" /></el-form-item>
      <el-form-item label="更正原因"><el-input v-model="reason" type="textarea" maxlength="512" /></el-form-item>
    </el-form>
    <template #footer="{ confirm }">
      <el-button :disabled="saving" @click="close">关闭</el-button>
      <el-button v-if="editable" type="primary" :loading="saving"
        :disabled="!value.trim() || value.trim() === current || !reason.trim() || !password" @click="confirm">签名并保存</el-button>
    </template>
  </ElectronicSignatureDialog>
</template>

<script setup lang="ts">
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { correctReleasedParameter } from '@/api/mes/pro/edhr/batchExecution'
import type { TeamLeaderActiveOrderSubmissionDeviceParameterRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { hasPermission } from '@/directives/permission/hasPermi'
const signatureFields = createSignature()

const props = defineProps<{ batchId: string; parameter: TeamLeaderActiveOrderSubmissionDeviceParameterRespVO; readOnly?: boolean }>()
const emit = defineEmits<{ saved: [] }>()
const visible = ref(false), saving = ref(false)
const error = ref('')
const openedRevision = ref(0)
const value = ref(''), reason = ref(''), password = ref('')
const history = computed(() => props.parameter.correctionHistory ?? [])
const title = computed(() => (props.parameter.parameterName || props.parameter.parameterCode) + ' · 更正记录')
const original = computed(() => String(props.parameter.textValue || (props.parameter.value ?? '未记录')))
const current = computed(() => history.value.slice(-1)[0]?.afterValue ?? original.value)
const editable = computed(() => !!props.parameter.correctionKey && !props.readOnly && hasPermission(['mes:pro-edhr-release:approve']))
const open = () => {
  openedRevision.value = history.value.slice(-1)[0]?.revision ?? 0
  error.value = ''
  value.value = ''
  reason.value = ''
  password.value = ''
  visible.value = true
}
const close = () => { visible.value = false; password.value = '' }
watch(visible, shown => { if (!shown) password.value = '' })
const save = async () => {
  if (saving.value || !editable.value || !props.parameter.correctionKey) return
  saving.value = true
  try {
    await correctReleasedParameter({ batchId: props.batchId, fieldKey: props.parameter.correctionKey,
      revision: openedRevision.value, value: value.value.trim(),
      reason: reason.value.trim(), ...signatureFields.capture(), password: password.value })
    close()
    ElMessage.success('参数已更正，修改历史已保存')
    emit('saved')
  } catch (failure) {
    error.value = failure instanceof Error ? failure.message : typeof failure === 'string' ? failure : '更正失败，请核对提示后重试'
  } finally { saving.value = false; password.value = '' }
}
</script>
