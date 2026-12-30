<template>
  <SignatureTimeLink v-if="record" :signature-id="record.id" :signer="actor"
    :signed-at="record.signedAt" :completed-at="record.businessOccurredAt ?? record.signedAt">
    {{ actor }} 完成于 {{ signatureRecordSignedAt(record.businessOccurredAt ?? record.signedAt, false) }}
  </SignatureTimeLink>
  <span v-else>未签名</span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { EdhrSignatureSummaryVO } from '@/api/mes/pro/edhr/signatures'
import { signatureRecordSignedAt } from '@/views/signature-governance/components/signatureRecordEvidence'
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
const props = defineProps<{ record?: EdhrSignatureSummaryVO }>()
const actor = computed(() => props.record?.actorName || props.record?.actorNickname || String(props.record?.actorId || '未知签名人'))
</script>
