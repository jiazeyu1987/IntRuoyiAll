<template>
  <section v-if="list && orderExceptions?.length" data-release-order-exceptions>
    <UnifiedListTemplate
      table-key="mes.pro.productionRelease.orderExceptions"
      :rows="exceptionRows"
      :show-column-settings="false"
      :show-query-form="false"
    >
      <template #table="{ rows }">
        <el-table :data="rows" row-key="index" border stripe>
          <el-table-column prop="message" label="异常说明" :min-width="420" />
        </el-table>
      </template>
    </UnifiedListTemplate>
  </section>
  <el-alert
    v-else-if="orderExceptions?.length"
    title="完工异常清单"
    type="warning"
    :closable="false"
    show-icon
    data-release-order-exceptions
  >
    <p>{{ notice }}</p>
    <ul>
      <li v-for="item in exceptionRows" :key="item.index">{{ item.message }}</li>
    </ul>
  </el-alert>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ReleaseOrderException } from '@/api/mes/pro/productionRelease'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { formatCompletionException } from '../../processpool/components/formatCompletionException'

const props = defineProps<{ orderExceptions?: ReleaseOrderException[]; list?: boolean }>()
const notice = computed(() => {
  const review = '这些异常随单保留，无需逐项审批。放行仍需人工复核和签名，系统不会自动放行。'
  return props.orderExceptions?.some(item => item.code === 'LOSS_SOURCE_NOT_FORMED')
    ? `缺少记录的工序不能按零损耗计算。${review}`
    : review
})
const exceptionRows = computed(() =>
  props.orderExceptions?.map((item, index) => ({
    index: index + 1,
    message: formatCompletionException(item)
  }))
)
</script>

<style scoped>
p,
ul {
  margin: 4px 0;
  color: var(--el-text-color-primary);
  line-height: 1.6;
  overflow-wrap: anywhere;
}
ul {
  padding-left: 1.6em;
  list-style: disc;
}
li + li {
  margin-top: 6px;
}
</style>
