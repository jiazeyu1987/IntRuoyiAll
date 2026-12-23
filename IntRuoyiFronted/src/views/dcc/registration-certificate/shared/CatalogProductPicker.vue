<template>
  <section class="catalog-picker">
    <div class="picker-heading"><strong>关联产品</strong></div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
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
import { computed, ref, watch } from 'vue'
import { buildDirectory } from '../index/directoryModel'
import {
  getRegistrationCatalogPage,
  type CatalogDirectory
} from '@/api/dcc/registrationCertificate/catalog'
const props = defineProps<{ modelValue: Array<number | string>; readonly?: boolean }>()
const columns = [
  { prop: 'source', label: '来源', width: 90 },
  { prop: 'categoryOne', label: '产品类别Ⅰ', width: 90 },
  { prop: 'categoryTwo', label: '产品类别Ⅱ', width: 90 },
  { prop: 'sequence', label: '产品序号', width: 85 },
  { prop: 'name', label: '产品名称', width: 140 },
  { prop: 'productCode', label: '产品编码', width: 120 }
]
const loading = ref(false)
const error = ref('')
const directory = ref<CatalogDirectory>({ nodes: [], details: [] })
const tree = computed(() => buildDirectory(directory.value))
const rows = computed(() =>
  directory.value.details.map((detail) => {
    const path = tree.value.path(detail.nodeId)
    const at = (depth: number) => path.find((node) => node.depth === depth)
    return {
      ...detail,
      source: at(1)?.name,
      categoryOne: at(2)?.name,
      categoryTwo: at(3)?.name,
      sequence: at(4)?.productSequence,
      name: at(4)?.name
    }
  })
)
const unavailableCount = computed(() =>
  loading.value || error.value
    ? 0
    : props.modelValue.filter((id) => !rows.value.some((row) => String(row.id) === String(id)))
        .length
)
const selectedRows = computed(() =>
  props.modelValue.map(
    (id) =>
      rows.value.find((row) => String(row.id) === String(id)) ?? {
        id,
        name: loading.value
          ? '正在加载'
          : error.value
            ? `明细 #${id} 加载失败`
            : `明细 #${id} 已失效或无权查看`
      }
  )
)
let pending: Promise<void> | undefined
const load = () => {
  if (pending) return pending
  pending = (async () => {
    loading.value = true
    error.value = ''
    try {
      directory.value = (
        await getRegistrationCatalogPage({ directoryId: 0, pageNo: 1, pageSize: 1 })
      ).directory
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '产品目录加载失败'
    } finally {
      loading.value = false
      pending = undefined
    }
  })()
  return pending
}
watch(
  () => props.modelValue,
  (ids) => {
    if (ids.length && !directory.value.nodes.length) void load()
  },
  { immediate: true }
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
