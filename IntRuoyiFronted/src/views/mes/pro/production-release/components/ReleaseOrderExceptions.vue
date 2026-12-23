<template>
  <section v-if="orderExceptions?.length" data-release-order-exceptions>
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
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ReleaseOrderException } from '@/api/mes/pro/productionRelease'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { formatCompletionException } from '../../processpool/components/formatCompletionException'

const props = defineProps<{ orderExceptions?: ReleaseOrderException[] }>()
const exceptionRows = computed(() =>
  props.orderExceptions?.map((item, index) => ({
    index: index + 1,
    message: formatCompletionException(item)
  }))
)
</script>
