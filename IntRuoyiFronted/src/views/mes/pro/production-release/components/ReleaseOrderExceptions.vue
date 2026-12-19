<template>
  <section v-if="list && orderExceptions?.length" data-release-order-exceptions>
    <p><strong>完工异常清单</strong>：{{ notice }}</p>
    <UnifiedListTemplate
      table-key="mes.pro.productionRelease.orderExceptions"
      :rows="exceptionRows"
      :columns="columns"
      :show-column-settings="false"
      show-filter-actions
    >
      <template #table="{ rows }">
        <el-table :data="rows" row-key="index" border stripe>
          <el-table-column prop="index" label="序号" width="72" align="center" />
          <el-table-column
            v-for="column in columns"
            :key="column.key"
            :prop="column.key"
            :label="column.label"
            :min-width="column.minWidth"
          />
        </el-table>
      </template>
    </UnifiedListTemplate>
  </section>
  <el-alert
    v-else-if="orderExceptions?.length"
    :title="`完工异常清单（${orderExceptions.length} 项）`"
    type="warning"
    :closable="false"
    show-icon
    data-release-order-exceptions
  >
    <p>{{ notice }}</p>
    <ol>
      <li v-for="(item, index) in orderExceptions" :key="index">
        {{ item.message }} <code>{{ item.code }}</code>
      </li>
    </ol>
  </el-alert>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ReleaseOrderException } from '@/api/mes/pro/productionRelease'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'

const props = defineProps<{ orderExceptions?: ReleaseOrderException[]; list?: boolean }>()
const notice = '这些异常随单保留，无需逐项审批。放行仍需人工复核和签名，系统不会自动放行。'
const columns = [
  { key: 'message', label: '异常说明', visible: true, minWidth: 420 },
  { key: 'code', label: '异常编码', visible: true, minWidth: 260 }
]
const exceptionRows = computed(() =>
  props.orderExceptions?.map((item, index) => ({ ...item, index: index + 1 }))
)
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
