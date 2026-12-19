<template>
  <el-alert
    v-if="orderExceptions?.length"
    :title="`完工异常清单（${orderExceptions.length} 项）`"
    type="warning"
    :closable="false"
    show-icon
    data-release-order-exceptions
  >
    <p>这些异常随单保留，无需逐项审批。放行仍需人工复核和签名，系统不会自动放行。</p>
    <ol>
      <li v-for="(item, index) in orderExceptions" :key="index">
        {{ item.message }} <code>{{ item.code }}</code>
      </li>
    </ol>
  </el-alert>
</template>

<script setup lang="ts">
import type { ReleaseOrderException } from '@/api/mes/pro/productionRelease'

defineProps<{ orderExceptions?: ReleaseOrderException[] }>()
</script>

<style scoped>
p,
ol {
  margin: 4px 0;
  color: var(--el-text-color-primary);
  line-height: 1.6;
  overflow-wrap: anywhere;
}
ol {
  padding-left: 1.6em;
  list-style: decimal;
}
code {
  font-size: 0.9em;
  color: var(--el-text-color-regular);
}
</style>
