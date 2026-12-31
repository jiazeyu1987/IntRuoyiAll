<template>
  <div class="signature-samples">
    <el-input
      :model-value="samples.fileNumber"
      @update:model-value="samples.setFileNumber"
      placeholder="完整受控文件编号"
      aria-label="受控文件编号"
      clearable
      @keyup.enter="samples.loadDccSignatureCandidates()"
      @clear="samples.loadDccSignatureCandidates()"
    />
    <el-button :loading="samples.loading" @click="samples.loadDccSignatureCandidates()">查询签名</el-button>
    <el-select
      :model-value="samples.selectedId"
      @update:model-value="samples.select"
      aria-label="签名样本"
      placeholder="请选择签名样本"
      filterable
      clearable
      :loading="samples.loading"
    >
      <el-option
        v-for="row in samples.candidates"
        :key="row.id"
        :label="sampleLabel(row)"
        :value="row.id"
        :disabled="!!sampleError(row)"
      />
    </el-select>
    <el-pagination
      v-if="samples.total > samples.pageSize"
      small
      layout="prev, pager, next"
      :pager-count="5"
      :current-page="samples.pageNo"
      :page-size="samples.pageSize"
      :total="samples.total"
      @current-change="samples.loadDccSignatureCandidates"
    />
    <span v-if="samples.checking" role="status">正在核验签名证据</span>
    <span v-if="samples.error" role="alert">{{ samples.error }}</span>
    <div v-if="samples.selected" class="signature-samples__time">
      实际完成时间
      <SignatureTimeLink :signature-id="samples.selected.id" :signer="samples.selected.actorNicknameSnapshot"
        :signed-at="samples.selected.signedAt" :completed-at="samples.selected.businessOccurredAt ?? samples.selected.signedAt" />
    </div>
  </div>
</template>

<script setup lang="ts">
import type { DccElectronicSignatureVO } from '@/api/dcc/controlledFile/signatures'
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import { sampleError, type useDccSignatureSamples } from './useDccSignatureSamples'

defineProps<{ samples: ReturnType<typeof useDccSignatureSamples> }>()

const sampleLabel = (row: DccElectronicSignatureVO) => [
  row.fileNumber, row.versionNo, row.taskActionResult, row.actorNicknameSnapshot,
  `签名编号 ${row.id}`, sampleError(row)
].filter(Boolean).join(' / ')
</script>

<style scoped>
.signature-samples {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  max-width: 100%;
}
.signature-samples__time {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 16px;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}
.signature-samples .el-input { width: min(200px, 100%); }
.signature-samples .el-select { width: min(380px, 100%); }
.signature-samples [role="alert"] { color: var(--el-color-danger); }
</style>
