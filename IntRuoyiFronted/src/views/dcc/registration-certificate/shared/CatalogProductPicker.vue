<template>
  <section class="catalog-picker">
    <div class="picker-heading"><strong>关联产品</strong></div>
    <el-alert
      v-if="unavailableCount"
      :title="`${unavailableCount} 条历史明细已失效或无权查看。`"
      type="warning"
      :closable="false"
    />
    <el-table v-if="selectedRows.length" :data="selectedRows" size="small" border>
      <el-table-column
        v-for="column in columns"
        :key="column.prop"
        :prop="column.prop"
        :label="column.label"
        :min-width="column.width"
      />
    </el-table>
  </section>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import type { RegistrationCatalogDetail } from '@/api/dcc/registrationCertificate'

const props = defineProps<{
  modelValue: Array<number | string>
  details?: RegistrationCatalogDetail[]
  readonly?: boolean
}>()
const columns = [
  { prop: 'source', label: '来源', width: 90 },
  { prop: 'categoryOne', label: '产品类别Ⅰ', width: 90 },
  { prop: 'categoryTwo', label: '产品类别Ⅱ', width: 90 },
  { prop: 'sequence', label: '产品序号', width: 85 },
  { prop: 'name', label: '产品名称', width: 140 },
  { prop: 'productCode', label: '产品编码', width: 120 }
]
// Read only the products returned with this authorized certificate or approval snapshot.
const byId = computed(() => new Map(props.details?.map(row => [String(row.id), row])))
const unavailableCount = computed(() => props.modelValue.filter(id => !byId.value.has(String(id))).length)
const selectedRows = computed(() =>
  props.modelValue.map(id => byId.value.get(String(id)) ?? {
    id,
    name: `明细 #${id} 已失效或无权查看`
  })
)
</script>
<style scoped>
.catalog-picker {
  margin: 14px 0;
}
.picker-heading {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 10px;
}
.catalog-picker > .el-alert {
  margin-bottom: 10px;
}
</style>
