<template>
  <section class="certificate-statistics" aria-label="注册证快捷筛选" :aria-busy="loading">
    <div class="type-strip">
      <button type="button" :aria-pressed="active === 'ALL'" @click="$emit('select', 'ALL')">全部</button>
      <el-popover
        v-for="row in rows" :key="row.key" trigger="hover" placement="bottom"
        :width="300" :disabled="!allowed || !data" :show-after="120" :hide-after="80">
        <template #reference>
          <button type="button" :aria-pressed="active === row.type" @click="$emit('select', row.type)">
            <b>{{ row.label }}</b>
            <span v-if="allowed && data" class="numbers">
              <span v-for="field in fields" :key="field.key">
                {{ field.label }}<strong :class="field.key">{{ data[row.key][field.key] }}</strong>
              </span>
            </span>
          </button>
        </template>
        <table v-if="allowed && data" :aria-label="row.label + '分类明细'">
          <thead>
            <tr><th>{{ row.label }}</th><th v-for="field in fields" :key="field.key">{{ field.label }}</th></tr>
          </thead>
          <tbody>
            <tr v-for="part in row.parts" :key="part.key">
              <th>{{ part.label }}</th>
              <td v-for="field in fields" :key="field.key" :class="field.key">{{ data[part.key][field.key] }}</td>
            </tr>
          </tbody>
        </table>
        <small>{{ row.unit }}</small>
      </el-popover>
    </div>
    <div v-if="allowed && error" class="error" role="alert">
      {{ error }}
      <el-button link type="primary" @click="load">重试</el-button>
    </div>
    <div v-else-if="allowed && !data" class="pending">正在加载注册证统计…</div>
  </section>
</template>

<script setup lang="ts">
import request from '@/config/axios'
import { checkPermi } from '@/utils/permission'

defineProps<{ active: string }>()
defineEmits<{ select: [type: string] }>()

const fields = [
  { key: 'total', label: '总量' },
  { key: 'effective', label: '有效' },
  { key: 'invalid', label: '失效' }
] as const
const rows = [
  { type: 'DOMESTIC', key: 'total', label: '国内 NMPA', unit: '第二、三类注册证数', parts: [
    { key: 'second', label: '第二类' }, { key: 'third', label: '第三类' }
  ] },
  { type: 'CE', key: 'ceTotal', label: 'CE', unit: '产品名、商品名、证书编号均相同才合并。产品名优先用英文名，商品名为空按空值比较，多个编号不分顺序。II 类含 IIa、IIb，跨类总计只算一次', parts: [
    { key: 'ceSecond', label: 'II 类' }, { key: 'ceThird', label: 'III 类' }
  ] },
  { type: 'FDA', key: 'fda', label: 'FDA', unit: 'K/P 号去重统计', parts: [
    { key: 'fdaK', label: 'K 号' }, { key: 'fdaP', label: 'P 号' }
  ] }
] as const
type Row = typeof rows[number]
type Report = Record<Row['key'] | Row['parts'][number]['key'], Record<typeof fields[number]['key'], number>>
const allowed = computed(() => checkPermi(['dcc:registration-certificate:query-current']))
const loading = ref(false)
const error = ref('')
const data = ref<Report>()
let generation = 0
const load = async () => {
  const current = ++generation
  error.value = ''
  loading.value = allowed.value
  if (!allowed.value) {
    data.value = undefined
    return
  }
  try {
    const result = await request.get<Report>({ url: '/dcc/registration-certificates/statistics' })
    if (current !== generation) return
    for (const row of rows) {
      for (const { key } of [row, ...row.parts]) {
        const counts = result?.[key]
        if (!counts || fields.some(f => !Number.isSafeInteger(counts[f.key]) || counts[f.key] < 0)
          || counts.total !== counts.effective + counts.invalid) {
          throw new Error(row.label + '统计数据不完整，请重新加载')
        }
      }
    }
    data.value = result
  } catch (cause) {
    if (current === generation) {
      data.value = undefined
      error.value = cause instanceof Error ? cause.message : '注册证统计加载失败'
    }
  } finally {
    if (current === generation) loading.value = false
  }
}
watch(allowed, load)
defineExpose({ load })
</script>

<style scoped>
.certificate-statistics { flex: none; overflow-x: auto; }
.type-strip {
  display: grid;
  grid-template-columns: .42fr repeat(3, 1fr);
  min-width: 665px;
  border-bottom: 1px solid var(--el-border-color);
}
button {
  position: relative;
  padding: 9px 4px;
  color: var(--el-text-color-primary);
  background: transparent;
  border: 0;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}
button + button::before {
  content: '';
  position: absolute;
  inset: 20% auto 20% 0;
  border-left: 1px solid var(--el-border-color-light);
}
button:hover, button[aria-pressed=true] {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}
button[aria-pressed=true] { box-shadow: inset 0 -3px var(--el-color-primary); }
.numbers {
  display: flex;
  justify-content: center;
  gap: clamp(8px, 1.6cqw, 24px);
  margin-top: 4px;
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-regular);
}
strong { margin-left: 4px; font-size: 16px; font-variant-numeric: tabular-nums; }
.total { color: var(--el-text-color-primary); }
.effective { color: #16834e; }
.invalid, .error { color: #c53c39; }
table { width: 100%; margin-bottom: 6px; line-height: 24px; text-align: right; }
th:first-child { text-align: left; }
small { color: var(--el-text-color-secondary); }
</style>
