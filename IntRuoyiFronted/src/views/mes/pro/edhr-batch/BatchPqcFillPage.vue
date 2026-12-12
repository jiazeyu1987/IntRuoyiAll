<template>
  <CompletedHandoffDetail v-if="route.query.handoffReadOnly !== undefined" mode="pqc" />
  <FrontlineFixedTemplatePanel v-else mode="pqc" />
</template>

<script setup lang="ts">
import FrontlineFixedTemplatePanel from '@/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'
import CompletedHandoffDetail from '@/views/mes/pro/feedback/CompletedHandoffDetail.vue'
import { useRoute } from 'vue-router'
const route = useRoute()

defineOptions({ name: 'MesProEdhrBatchPqcFill' })
</script>
