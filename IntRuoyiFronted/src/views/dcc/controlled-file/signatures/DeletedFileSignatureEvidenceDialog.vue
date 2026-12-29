<template>
  <el-dialog v-model="visible" title="保留的签名证据" width="850px" @close="loader.clear()">
    <el-alert
      title="原件已删除，签名记录仍保留。以下核验仅针对保留的签名证据，无法核对当前原件或受控副本。"
      type="warning"
      :closable="false"
      show-icon
    />
    <el-alert v-if="state.error" class="mt-16px" :title="state.error" type="error" :closable="false" show-icon />
    <el-skeleton v-else-if="state.loading" class="mt-16px" :rows="8" animated />
    <template v-else-if="state.selected && state.selected.sealedSignatureVerification">
      <el-descriptions :column="2" border class="mt-16px evidence-fields">
        <el-descriptions-item label="签名编号">{{ state.selected.signatureId }}</el-descriptions-item>
        <el-descriptions-item label="原件状态">已删除</el-descriptions-item>
        <el-descriptions-item label="签署时文件编号">{{ state.selected.fileNumberSnapshot || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="签署时版本">{{ state.selected.versionNo || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="签署时姓名">{{ state.selected.actorNicknameSnapshot || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="签署时账号">{{ state.selected.actorUsernameSnapshot || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="签名目的" :span="2">{{ state.selected.signaturePurpose || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="签署时间" :span="2">{{ signatureRecordSignedAt(state.selected.signedAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="state.selected.businessOccurredAt != null" label="实际完成时间" :span="2">{{ signatureRecordSignedAt(state.selected.businessOccurredAt) }}</el-descriptions-item>
        <el-descriptions-item label="签署意见" :span="2">{{ state.selected.comment || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="保留签名核验" :span="2">{{ signatureRecordVerificationDisplay(state.selected.sealedSignatureVerification).status }}</el-descriptions-item>
        <el-descriptions-item label="本地摘要核验">{{ evidenceDimensionLabel(state.selected.sealedSignatureVerification.digestStatus) }}</el-descriptions-item>
        <el-descriptions-item label="时间值核验">{{ evidenceDimensionLabel(state.selected.sealedSignatureVerification.timeConsistencyStatus) }}</el-descriptions-item>
        <el-descriptions-item label="创建审计绑定">{{ evidenceDimensionLabel(state.selected.sealedSignatureVerification.auditBindingStatus) }}</el-descriptions-item>
        <el-descriptions-item label="时间信任">{{ evidenceDimensionLabel(state.selected.sealedSignatureVerification.timeTrustStatus) }}</el-descriptions-item>
        <el-descriptions-item label="核验范围" :span="2">{{ signatureRecordVerificationDisplay(state.selected.sealedSignatureVerification).scope }}</el-descriptions-item>
        <el-descriptions-item label="核验原因" :span="2">{{ signatureRecordVerificationDisplay(state.selected.sealedSignatureVerification).reasons }}</el-descriptions-item>
        <el-descriptions-item label="签署时原件摘要" :span="2">{{ state.selected.sourceFileHash || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="签署时副本摘要" :span="2">{{ state.selected.controlledCopyHash || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="签名证据摘要" :span="2">{{ state.selected.evidenceHash || '未记录' }}</el-descriptions-item>
      </el-descriptions>
    </template>
    <template #footer><el-button @click="visible = false">关闭</el-button></template>
  </el-dialog>
</template>

<script setup lang="ts">
import { onBeforeUnmount, reactive, ref } from 'vue'
import { getDccElectronicSignatureEvidence, type DccSignatureEvidenceRespVO } from '@/api/dcc/controlledFile/signatures'
import { evidenceDimensionLabel, signatureRecordSignedAt, signatureRecordVerificationDisplay } from '@/views/signature-governance/components/signatureRecordEvidence'
import { createDeletedSignatureEvidenceLoader } from './deletedSignatureEvidence'

const visible = ref(false)
const state = reactive<{ loading: boolean; error: string; selected?: DccSignatureEvidenceRespVO }>({ loading: false, error: '' })
const loader = createDeletedSignatureEvidenceLoader(getDccElectronicSignatureEvidence, state)
const open = (signatureId: number | string) => {
  visible.value = true
  void loader.open(signatureId)
}
defineExpose({ open })
onBeforeUnmount(loader.clear)
</script>

<style scoped>
.evidence-fields { overflow-wrap: anywhere; }
</style>
