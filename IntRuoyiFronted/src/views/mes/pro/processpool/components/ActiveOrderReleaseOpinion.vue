<template>
  <div class="release-opinion">
    <strong>{{ production ? '生产放行意见' : '上市放行意见' }}</strong>
    <span v-if="state.loading">正在读取签署记录…</span>
    <span v-else-if="state.error || !state.selected" class="text-warning">
      记录待核{{ state.error ? '（' + state.error + '）' : '' }}
    </span>
    <span v-else>{{ state.selected.evidence.reason?.trim() ? state.selected.evidence.reason : '未填写' }}</span>
  </div>
</template>

<script setup lang="ts">
import { computed, watch } from 'vue'
import { getActiveOrderSignatureEvidence } from '@/api/mes/pro/edhr/activeOrderSignature'
import type { TeamLeaderActiveOrderOperationFactRespVO } from '@/api/mes/pro/processpool/teamLeader'
import { createActiveOrderSignatureEvidenceViewer, type SignatureBusinessContext } from './activeOrderSignatureEvidenceViewer'

const props = defineProps<{ context?: SignatureBusinessContext; fact: TeamLeaderActiveOrderOperationFactRespVO }>()
const production = computed(() => props.fact.operationType === 'PQC_PRODUCTION_RELEASE_APPROVED')
const { state, open, close } = createActiveOrderSignatureEvidenceViewer(
  () => props.context, getActiveOrderSignatureEvidence, ({ evidence, verification }) => {
    const matches = production.value
      ? evidence.actionCode === 'PQC_RELEASE'
      : props.fact.operationType === 'BATCH_RECORD_RELEASE_APPROVED' &&
        (evidence.actionCode === 'MARKET_RELEASE' ||
          (evidence.actionCode === 'APPROVE' && evidence.moduleCode === 'BPM' &&
           evidence.subjectType === 'BPM_APPROVAL_TASK' && /^EDHR_RELEASE:[1-9]\d*$/.test(evidence.subjectId)))
    if (!matches || String(evidence.actorId) !== String(props.fact.actorUserId)) {
      throw new Error('签署动作或人员不一致')
    }
    if (verification.verificationStatus !== 'VALID') throw new Error('签名证据未通过完整性核验')
  }
)
watch(() => [props.context, props.fact.signatureId, props.fact.actorUserId, props.fact.operationType] as const,
  (_, __, onCleanup) => {
    onCleanup(close)
    if (props.fact.signatureId) void open(props.fact.signatureId)
  }, { immediate: true, flush: 'sync' })
</script>

<style scoped>
.release-opinion { display: flex; gap: 12px; text-align: left; white-space: pre-wrap; overflow-wrap: anywhere; }
.release-opinion strong { flex-shrink: 0; }
</style>
