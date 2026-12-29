<template>
  <section v-if="allowed" class="certificate-statistics" aria-label="注册证全量统计" :aria-busy="loading">
    <div v-if="error" class="error" role="alert">
      {{ error }}
      <el-button link type="primary" @click="load">重试</el-button>
    </div>
    <div v-else-if="!data" class="pending">正在加载注册证统计…</div>
    <table v-else aria-label="权限范围内全部证件，分类数字依次为有效、失效、总量">
      <tbody>
        <tr v-for="row in rows" :key="row.label">
          <th scope="row" :title="row.unit">{{ row.label }}</th>
          <td v-for="field in fields" :key="field.key" class="count">
            {{ field.label }} <strong :class="field.key">{{ data[row.key][field.key] }}</strong>
          </td>
          <td v-for="part in row.parts" :key="part.key" class="part">
            <span>{{ part.label }}</span>
            <template v-for="(field, i) in fields" :key="field.key">
              <span v-if="i" aria-hidden="true" class="slash">/</span>
              <strong :class="field.key" :title="field.label">
                <span class="sr-only">{{ field.label }}</span>{{ data[part.key][field.key] }}
              </strong>
            </template>
          </td>
        </tr>
      </tbody>
    </table>
  </section>
</template>

<script setup lang="ts">
import request from '@/config/axios'
import { checkPermi } from '@/utils/permission'

const fields = [
  { key: 'effective', label: '有效' },
  { key: 'invalid', label: '失效' },
  { key: 'total', label: '总量' }
] as const
const rows = [
  { key: 'total', label: '国内', unit: '第二、三类注册证数', parts: [
    { key: 'second', label: '第二类' }, { key: 'third', label: '第三类' }
  ] },
  { key: 'ceTotal', label: 'CE', unit: '产品名、商品名、证书编号均相同才合并。产品名优先用英文名，商品名为空按空值比较，多个编号不分顺序。II 类含 IIa、IIb，跨类总计只算一次', parts: [
    { key: 'ceSecond', label: 'II 类' }, { key: 'ceThird', label: 'III 类' }
  ] },
  { key: 'fda', label: 'FDA', unit: '去重 K 号数', parts: [] }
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
.certificate-statistics {
  flex: none;
  overflow-x: auto;
  margin-bottom: 8px;
  color: var(--el-text-color-regular);
  font-size: var(--el-font-size-base);
}
table { border-collapse: collapse; white-space: nowrap; font-variant-numeric: tabular-nums; }
th, td { padding: 0 10px; line-height: 24px; text-align: left; }
th, .total { font-weight: 600; color: var(--el-text-color-primary); }
strong { display: inline-block; min-width: 4ch; font-weight: 500; text-align: right; }
.effective { color: #16834e; }
.invalid, .error { color: #c53c39; }
.count + .count { background: linear-gradient(var(--el-border-color), var(--el-border-color)) left center / 1px 12px no-repeat; }
.part { padding-left: 26px; }
.part > span:first-child { display: inline-block; width: 3.5em; }
.slash { margin-left: 7px; color: var(--el-text-color-placeholder); }
.pending { line-height: 72px; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
</style>
