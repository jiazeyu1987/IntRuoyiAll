<template>
  <CompletedHandoffDetail v-if="route.query.handoffReadOnly !== undefined" mode="pqc" />
  <el-alert
    v-else-if="route.query.handoffTaskId !== undefined && route.query.returnTaskId === undefined"
    type="warning"
    :closable="false"
    title="此填报入口已关闭，请从左侧菜单「生产执行 → 检验填报」选择订单。"
  />
  <FrontlineFixedTemplatePanel v-else mode="pqc" />
</template>

<script setup lang="ts">
import FrontlineFixedTemplatePanel from '@/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'
import CompletedHandoffDetail from '@/views/mes/pro/feedback/CompletedHandoffDetail.vue'
import { useRoute } from 'vue-router'
const route = useRoute()

defineOptions({ name: 'MesProEdhrBatchPqcFill' })
</script>
