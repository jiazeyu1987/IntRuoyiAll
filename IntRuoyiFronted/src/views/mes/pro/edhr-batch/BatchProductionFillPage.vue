<template>
  <CompletedHandoffDetail v-if="route.query.handoffReadOnly !== undefined" mode="production" />
  <FrontlineFixedTemplatePanel v-else mode="production" />
</template>

<script setup lang="ts">
import FrontlineFixedTemplatePanel from '@/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'
import CompletedHandoffDetail from '@/views/mes/pro/feedback/CompletedHandoffDetail.vue'
import { useRoute } from 'vue-router'
const route = useRoute()

defineOptions({ name: 'MesProEdhrBatchProductionFill' })
</script>
