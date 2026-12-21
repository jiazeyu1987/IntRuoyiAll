<template>
  <el-popover v-if="!directedEntry" v-model:visible="open" placement="bottom-end" :width="366" trigger="click">
    <template #reference>
      <el-button :disabled="loading" :title="defaultName ? `默认筛选：${defaultName}` : '保存并复用本页的筛选条件'">常用筛选</el-button>
    </template>
    <section v-loading="busy">
      <div v-for="item in presets.items" :key="item.name" class="preset-row">
        <el-button link type="primary" :disabled="loading" @click="applyPreset(item)">{{ item.name }}</el-button>
        <el-button link @click="setDefault(item.name)">{{ item.name === defaultName ? '取消默认' : '设为默认' }}</el-button>
        <el-popconfirm title="删除此筛选方案？" @confirm="remove(item.name)">
          <template #reference><el-button link type="danger">删除</el-button></template>
        </el-popconfirm>
      </div>
      <p>先查询，再保存已生效的条件。默认方案在下次打开列表时自动应用。</p>
      <el-select v-if="hasDateRange" v-model="period" aria-label="方案日期范围">
        <el-option label="保留所选日期" value="fixed" />
        <el-option label="所有日期范围使用今天" value="today" />
        <el-option label="所有日期范围使用本周（周一至周日）" value="week" />
        <el-option label="所有日期范围使用本月" value="month" />
      </el-select>
      <div class="preset-row">
        <el-input v-model="name" maxlength="20" placeholder="方案名称" @keyup.enter="add" />
        <el-button type="primary" :disabled="!canSave" @click="add">保存当前筛选</el-button>
      </div>
    </section>
  </el-popover>
</template>
<script setup lang="ts">
import { ElMessage } from 'element-plus'
import { readPreference, savePreference } from '@/hooks/web/useOperationPreferences'
import { cloneMultiFilterConditions, type ListMultiFilterDefinition, type ListMultiFilterState,
  type ListMultiFilterCondition } from '@/hooks/web/useTableMultiFilter'
import { parsePresets, resolvePreset, type Period, type FilterPreset, type Presets } from './filterPreferences'

const props = defineProps<{
  tableKey: string
  definitions: ListMultiFilterDefinition[]
  state: ListMultiFilterState
  apply: (conditions: ListMultiFilterCondition[]) => Promise<void>
  loading?: boolean
}>()
const route = useRoute()
const directedEntry = computed(() => ['handoffTaskId', 'eventId', 'handoffReadOnly', 'returnTaskId', 'workTaskId', 'applicationId', 'activeOrderId']
  .some(key => key in route.query))
const key = `list.filters.${props.tableKey}` as const
const open = ref(false)
const busy = ref(false)
const name = ref('')
const period = ref<Period>('fixed')
const presets = ref<Presets>({ items: [] })
const defaultName = computed(() => presets.value.defaultName)
const hasDateRange = computed(() => props.state.appliedConditions.some(condition =>
  props.definitions.some(field => field.key === condition.key && field.type === 'dateRange')))
const canSave = computed(() => !busy.value && !props.loading && !!name.value.trim() && !!props.state.appliedConditions.length)
async function persist(next: Presets) {
  if (busy.value) return
  const raw = JSON.stringify(next)
  if (raw.length > 12000) return ElMessage.warning('筛选条件过长，请精简或删除旧方案')
  busy.value = true
  try {
    await savePreference(key, raw)
    presets.value = next
    name.value = ''
    period.value = 'fixed'
  } finally { busy.value = false }
}
function add() {
  if (!canSave.value) return
  const title = name.value.trim()
  if (presets.value.items.length >= 8) return ElMessage.warning('最多保存 8 个方案')
  if (presets.value.items.some(item => item.name === title)) return ElMessage.warning('方案名称已存在')
  const item = { name: title, conditions: cloneMultiFilterConditions(props.state.appliedConditions),
    period: hasDateRange.value ? period.value : 'fixed' as const }
  return persist({ ...presets.value, items: [...presets.value.items, item] })
}
function setDefault(title: string) {
  return persist({ ...presets.value, defaultName: defaultName.value === title ? undefined : title })
}
function remove(title: string) {
  return persist({ items: presets.value.items.filter(item => item.name !== title),
    defaultName: defaultName.value === title ? undefined : defaultName.value })
}
async function applyPreset(item: FilterPreset) {
  try {
    await props.apply(resolvePreset(item, props.definitions))
    open.value = false
  } catch (error) { ElMessage.error(`应用筛选方案失败：${String(error)}`) }
}
onMounted(async () => {
  try { presets.value = parsePresets(readPreference(key)) }
  catch (error) { ElMessage.error(String(error)); return }
  const initial = presets.value.items.find(item => item.name === defaultName.value)
  if (!initial || Object.keys(route.query).length) return
  await nextTick()
  if (!props.state.conditions.length && !props.state.appliedConditions.length) await applyPreset(initial)
})
</script>
<style scoped>
.preset-row { display: flex; gap: 8px; align-items: center; margin: 8px 0; }
.preset-row > :first-child { flex: 1; min-width: 0; white-space: normal; overflow-wrap: anywhere; justify-content: flex-start; }
p { font-size: 13px; color: var(--el-text-color-secondary); }
</style>
