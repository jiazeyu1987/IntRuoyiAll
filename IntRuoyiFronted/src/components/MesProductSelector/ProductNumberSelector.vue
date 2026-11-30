<template>
  <Dialog
    v-model="visible"
    title="选择产品编号"
    width="min(1100px, 94vw)"
    top="4vh"
    :before-close="handleClose"
  >
    <div class="product-number-selector">
      <el-form class="product-number-selector__search" @submit.prevent="search">
        <div class="product-number-selector__fields">
          <el-select v-model="searchMode" aria-label="搜索方式" :disabled="loading || submitting" @change="changeMode">
            <el-option label="组合搜索" value="fields" />
            <el-option label="快捷搜索" value="quick" />
          </el-select>
          <template v-if="searchMode === 'fields'">
            <el-input v-model="filters.name" aria-label="产品名称" placeholder="名称，例如：一代 压力泵" clearable :disabled="loading || submitting" />
            <el-input v-model="filters.code" aria-label="产品编码" placeholder="产品编码" clearable :disabled="loading || submitting" />
            <el-input v-model="filters.remark" aria-label="产品备注" placeholder="备注，例如：美联" clearable :disabled="loading || submitting" />
          </template>
          <el-input v-else v-model="keyword" aria-label="产品名称或编号" placeholder="请输入产品名称或编号" clearable :disabled="loading || submitting" />
        </div>
        <el-checkbox v-if="searchMode === 'quick'"
          v-model="exactMatch"
          :disabled="loading || submitting"
          @change="handleMatchChange"
        >完全匹配</el-checkbox>
        <el-button native-type="submit" type="primary" :loading="loading" :disabled="submitting">
          查询
        </el-button>
      </el-form>
      <p v-if="searchMode === 'fields'" class="product-number-selector__hint">可只填一项。多个词用空格隔开，填写的条件须全部匹配。</p>
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <div class="product-number-selector__summary">
        <span>匹配 {{ results.length }} 个编号 · 已选 {{ selectedItems.length }} 个</span>
        <div>
          <el-button :disabled="!selectableItems.length || loading || submitting" @click="selectAll">
            全选查询结果（{{ selectableItems.length }}）
          </el-button>
          <el-button :disabled="!selectedItems.length || submitting" @click="clearSelection">
            清空已选
          </el-button>
        </div>
      </div>
      <el-table
        ref="tableRef"
        v-loading="loading"
        :data="pageItems"
        row-key="id"
        border
        height="min(440px, 48vh)"
        :empty-text="searched ? '没有匹配的产品编号' : '请填写搜索条件后查询'"
        @select="handleRowSelect"
        @select-all="handlePageSelect"
      >
        <el-table-column type="selection" width="50" :selectable="isSelectable" />
        <el-table-column prop="code" label="产品编号" min-width="180" show-overflow-tooltip><template #default="{ row }"><ProductCodeLink :code="row.code" /></template></el-table-column>
        <el-table-column prop="name" label="产品名称" min-width="220" show-overflow-tooltip />
        <el-table-column prop="specification" label="规格型号" min-width="180" show-overflow-tooltip />
        <el-table-column prop="remark" label="备注" min-width="150" show-overflow-tooltip />
        <el-table-column label="关联状态" width="140">
          <template #default="{ row }">
            <el-tag :type="linkedIds.has(row.id) ? 'success' : 'info'">
              {{ occupiedIds.has(row.id) ? '其他流程已绑定' : linkedIds.has(row.id) ? '本流程已绑定' : '未关联' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="pageNo"
        :page-size="PAGE_SIZE"
        :total="results.length"
        layout="total, prev, pager, next"
        :disabled="loading || submitting"
        class="product-number-selector__pagination"
      />
    </div>
    <template #footer>
      <el-button
        type="primary"
        :loading="submitting"
        :disabled="loading || !!error || !selectedItems.length"
        @click="emit('confirm', selectedItems)"
      >确认关联（{{ selectedItems.length }}）</el-button>
      <el-button :disabled="submitting" @click="visible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { ProRouteProductApi } from '@/api/mes/pro/route/product'
import ProductCodeLink from '@/components/ProductCodeLink.vue'
import { MdItemApi, type MdItemVO } from '@/api/mes/md/item'
import { CommonStatusEnum } from '@/utils/constants'
import type { ElTable } from 'element-plus'

const props = withDefaults(defineProps<{
  modelValue: boolean
  routeId: number
  linkedItemIds: number[]
  submitting?: boolean
}>(), { submitting: false })
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: [items: MdItemVO[]]
}>()
const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})
const PAGE_SIZE = 20
const searchMode = ref<'fields' | 'quick'>('fields')
const filters = reactive({ name: '', code: '', remark: '' })
const keyword = ref('')
const exactMatch = ref(false)
const results = ref<MdItemVO[]>([])
const selected = ref(new Map<number, MdItemVO>())
const loading = ref(false)
const searched = ref(false)
const error = ref('')
const pageNo = ref(1)
const tableRef = ref<InstanceType<typeof ElTable>>()
const occupiedIds = ref(new Set<number>())
const linkedIds = computed(() => new Set([...props.linkedItemIds, ...occupiedIds.value]))
const isSelectable = (item: MdItemVO) => !props.submitting && !linkedIds.value.has(item.id)
const selectableItems = computed(() => results.value.filter((item) => !linkedIds.value.has(item.id)))
const selectedItems = computed(() => [...selected.value.values()].filter((item) => !linkedIds.value.has(item.id)))
const pageItems = computed(() => results.value.slice((pageNo.value - 1) * PAGE_SIZE, pageNo.value * PAGE_SIZE))
let searchId = 0

// 查询全部分页，避免“全选”只关联第一页的编号。
const queryAll = async (params: Record<string, string | undefined>, requestId: number) => {
  const items: MdItemVO[] = []
  let page = 1
  let total: number
  do {
    const result = await MdItemApi.getItemPage({
      pageNo: page++, pageSize: 100, status: CommonStatusEnum.ENABLE, ...params
    })
    if (requestId !== searchId) return []
    if (!Array.isArray(result.list) || !Number.isInteger(result.total) || result.total < 0) {
      throw new Error('产品查询返回的数据格式不正确，请重试')
    }
    total = result.total
    if (!result.list.length && items.length < total) {
      throw new Error('产品编号未加载完整，请重新查询')
    }
    items.push(...result.list)
  } while (items.length < total)
  return items
}

const search = async () => {
  if (loading.value || props.submitting) return
  const value = keyword.value.trim()
  const quick = searchMode.value === 'quick'
  const matchExactly = quick && exactMatch.value
  const fields = Object.fromEntries(Object.entries(filters)
    .map(([field, text]) => [field + 'Words', text.trim()])
    .filter(([, text]) => text.length > 0))
  if (quick ? !value : !Object.keys(fields).length) {
    error.value = quick ? '请输入产品名称或编号' : '请至少填写名称、编码或备注中的一项'
    return
  }
  const requestId = ++searchId
  loading.value = true
  error.value = ''
  results.value = []
  pageNo.value = 1
  try {
    const queries = quick ? (matchExactly ? [{ name: value }] : [{ code: value }, { name: value }]) : [fields]
    const [pages, occupied] = await Promise.all([
      Promise.all(queries.map(params => queryAll(params, requestId))),
      ProRouteProductApi.getOtherRouteItemIds(props.routeId)
    ])
    if (requestId !== searchId) return
    if (!Array.isArray(occupied)) throw new Error('未能读取产品绑定状态，请重新查询')
    occupiedIds.value = new Set(occupied)
    for (const id of occupied) selected.value.delete(id)
    results.value = [...new Map(pages.flat().map((item) => [item.id, item])).values()]
      .filter((item) => !matchExactly || item.name === value)
      .sort((left, right) => left.code.localeCompare(right.code, 'zh-CN', { numeric: true }))
    searched.value = true
  } catch (cause) {
    if (requestId !== searchId) return
    error.value = cause instanceof Error ? cause.message : '产品编号查询失败，请重试'
  } finally {
    if (requestId === searchId) loading.value = false
  }
}

const changeMode = () => {
  results.value = []
  searched.value = false
  error.value = ''
  pageNo.value = 1
}
const handleMatchChange = () => {
  if (keyword.value.trim()) search()
}

const handleRowSelect = (items: MdItemVO[], row: MdItemVO) => {
  if (!isSelectable(row)) return
  if (items.some((item) => item.id === row.id)) selected.value.set(row.id, row)
  else selected.value.delete(row.id)
}
const handlePageSelect = (items: MdItemVO[]) => {
  for (const item of pageItems.value) selected.value.delete(item.id)
  for (const item of items) {
    if (!linkedIds.value.has(item.id)) selected.value.set(item.id, item)
  }
}
const syncSelection = async () => {
  await nextTick()
  tableRef.value?.clearSelection()
  for (const item of pageItems.value) {
    if (selected.value.has(item.id) && !linkedIds.value.has(item.id)) {
      tableRef.value?.toggleRowSelection(item, true)
    }
  }
}
const selectAll = () => {
  for (const item of selectableItems.value) selected.value.set(item.id, item)
  syncSelection()
}
const clearSelection = () => {
  selected.value.clear()
  syncSelection()
}
const handleClose = (done: () => void) => {
  if (!props.submitting) done()
}
watch([pageItems, linkedIds], syncSelection, { flush: 'post' })
watch(visible, (open) => {
  ++searchId
  loading.value = false
  if (open) {
    occupiedIds.value.clear()
    searchMode.value = 'fields'
    Object.assign(filters, { name: '', code: '', remark: '' })
    keyword.value = ''
    exactMatch.value = false
    results.value = []
    selected.value.clear()
    searched.value = false
    error.value = ''
    pageNo.value = 1
  }
})
</script>

<style scoped>
.product-number-selector__search {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.product-number-selector__fields {
  flex: 1;
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.product-number-selector__fields .el-select { width: 110px; }
.product-number-selector__hint { color: var(--el-text-color-secondary); margin: 0; font-size: 13px; }
.product-number-selector__search .el-input {
  flex: 1 1 150px;
  min-width: 0;
}
.product-number-selector__search .el-checkbox {
  flex-shrink: 0;
  margin-right: 0;
}
.product-number-selector__summary {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin: 16px 0;
}
.product-number-selector__pagination {
  justify-content: flex-end;
  margin-top: 16px;
  overflow-x: auto;
}
</style>
