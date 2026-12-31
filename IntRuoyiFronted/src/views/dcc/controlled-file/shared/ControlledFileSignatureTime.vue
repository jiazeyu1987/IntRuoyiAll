<template>
  <SignatureTimeLink v-if="signature" :signature-id="signature.id" :signer="signature.actorNicknameSnapshot"
    :signed-at="signature.signedAt" :completed-at="signature.businessOccurredAt ?? signature.signedAt" />
  <span v-else-if="signatureId == null">尚未签名确认</span>
  <span v-else role="alert">未找到对应的签名记录</span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ControlledFileVO } from '@/api/dcc/controlledFile/workflow'
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'

const props = defineProps<{ file: ControlledFileVO; signatureId?: string | number | null }>()
const signature = computed(() => props.file.signatureSummaries?.find(
  row => props.signatureId != null && String(row.id) === String(props.signatureId)
))
</script>
