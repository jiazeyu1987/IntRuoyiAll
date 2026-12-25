<template>
  <el-dialog
    v-model="visible"
    title="抽样标准"
    width="min(96vw, 1680px)"
    align-center
    destroy-on-close
  >
    <div class="sampling-info">
      <strong>GB/T 2828.1-2012 · 正常一次抽样量（支）</strong>
      <el-checkbox v-if="canMatch" v-model="onlyCurrent">
        只看当前生产数量（{{ quantity }} 支）
      </el-checkbox>
    </div>
    <p class="sampling-note">
      按检验水平和批量查行，点击 AQL 数值可高亮整列。批量为 1
      支或抽样量达到批量时全检，实际应检数以本轮任务为准。
    </p>
    <el-alert v-if="error" type="error" :title="error" :closable="false" />
    <div v-else-if="loading" role="status" class="sampling-loading">正在加载抽样标准…</div>
    <div v-else class="sampling-scroll" tabindex="0" role="region" aria-label="抽样量对照表">
      <table>
        <thead>
          <tr>
            <th class="level" rowspan="2" scope="col">检验水平</th>
            <th class="batch" rowspan="2" scope="col">批量（支）</th>
            <th class="code" rowspan="2" scope="col">样本量<br />字码</th>
            <th :colspan="AQL_VALUES.length" scope="colgroup">
              <span class="aql-title">AQL（接收质量限）</span>
            </th>
          </tr>
          <tr>
            <th
              v-for="aql in AQL_VALUES"
              :key="aql"
              scope="col"
              :class="{ marked: selectedAql === aql }"
            >
              <button
                type="button"
                :aria-pressed="selectedAql === aql"
                :title="`突出显示 AQL ${aql} 列`"
                @click="selectedAql = selectedAql === aql ? undefined : aql"
                >{{ aql < 0.1 ? aql.toFixed(3) : aql }}</button
              >
            </th>
          </tr>
        </thead>
        <tbody v-for="group in groups" :key="group.level">
          <tr v-for="(row, index) in group.rows" :key="row.min" :class="{ current: matches(row) }">
            <th v-if="index === 0" class="level" scope="rowgroup" :rowspan="group.rows.length">
              <span>{{ group.label }}</span>
            </th>
            <th class="batch" scope="row">
              {{ row.max === null ? `${row.min} 及以上` : `${row.min}～${row.max}` }}
            </th>
            <td class="code">{{ row.code }}</td>
            <td
              v-for="cell in row.cells"
              :key="cell.aql"
              :class="{ marked: selectedAql === cell.aql, invalid: cell.error }"
              :title="cell.error"
              >{{ cell.error ? '超出范围' : cell.size }}</td
            >
          </tr>
        </tbody>
      </table>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onDeactivated, ref, shallowRef } from 'vue'
import { getSamplingTable, type SamplingRow } from '@/api/mes/qc/sampling'
import { adjustSampleSizeByAql, AQL_VALUES } from '@/utils/qcSampling'

const props = defineProps<{ quantity?: number }>()
const visible = ref(false)
const loading = ref(false)
const error = ref('')
const onlyCurrent = ref(false)
const selectedAql = ref<number>()
const levels = ['S1', 'S2', 'S3', 'S4', 'I', 'II', 'III'] as const

const sampleCells = (code: string) =>
  AQL_VALUES.map((aql) => {
    try {
      return { aql, size: adjustSampleSizeByAql(code, aql).sampleSize }
    } catch (err) {
      if (err instanceof RangeError) return { aql, error: err.message }
      throw err
    }
  })

interface StandardRow {
  min: number
  max: number | null
  code: string
  cells: ReturnType<typeof sampleCells>
}

// 同一检验水平下，连续批量区间的字码相同就合并成一行。
const buildGroups = (table: SamplingRow[]) =>
  levels.map((level) => {
    const rows: StandardRow[] = []
    for (const source of table) {
      const code = source.samples[level].sampleCode
      const previous = rows[rows.length - 1]
      if (previous?.code === code && previous.max === source.minQuantity - 1) {
        previous.max = source.maxQuantity
      } else {
        rows.push({
          min: source.minQuantity,
          max: source.maxQuantity,
          code,
          cells: sampleCells(code)
        })
      }
    }
    return { level, label: level.startsWith('S') ? `S-${level.slice(1)}` : level, rows }
  })

const standard = shallowRef<ReturnType<typeof buildGroups>>([])
const canMatch = computed(
  () => props.quantity !== undefined && Number.isSafeInteger(props.quantity) && props.quantity >= 2
)
const matches = (row: StandardRow) => {
  const quantity = props.quantity
  return (
    quantity !== undefined &&
    canMatch.value &&
    quantity >= row.min &&
    (row.max === null || quantity <= row.max)
  )
}
const groups = computed(() =>
  onlyCurrent.value && canMatch.value
    ? standard.value.map((group) => ({ ...group, rows: group.rows.filter(matches) }))
    : standard.value
)

const open = async () => {
  onlyCurrent.value = false
  selectedAql.value = undefined
  visible.value = true
  if (loading.value) return
  loading.value = true
  error.value = ''
  standard.value = []
  try {
    const table = await getSamplingTable()
    if (!table.length) throw new Error('未获取到抽样标准数据')
    standard.value = buildGroups(table)
  } catch (err) {
    error.value = `抽样标准加载失败，请重新打开。 ${err instanceof Error ? err.message : String(err)}`
  } finally {
    loading.value = false
  }
}
onDeactivated(() => (visible.value = false))
defineExpose({ open })
</script>

<style scoped>
.sampling-info {
  display: flex;
  align-items: center;
  gap: 4px 24px;
  flex-wrap: wrap;
}
.sampling-note {
  margin: 4px 0 12px;
  line-height: 1.5;
}
.sampling-loading {
  padding: 32px;
  text-align: center;
}
.sampling-scroll {
  --level-width: 80px;
  --batch-width: 140px;
  --fixed-width: calc(var(--level-width) + var(--batch-width) + 58px);
  max-height: 65vh;
  overflow: auto;
  border: 1px solid var(--el-border-color);
  font-variant-numeric: tabular-nums;
}
table {
  width: 100%;
  border-spacing: 0;
  white-space: nowrap;
  text-align: center;
}
th,
td {
  box-sizing: border-box;
  padding: 6px 4px;
  border-right: 1px solid var(--el-border-color-lighter);
  border-bottom: 1px solid var(--el-border-color-lighter);
  background: var(--el-bg-color);
}
thead {
  position: sticky;
  top: 0;
  z-index: 2;
}
thead th,
.level {
  background: var(--el-fill-color-light);
  color: var(--el-text-color-primary);
}
thead tr:last-child th {
  padding: 0;
}
.aql-title {
  position: sticky;
  left: calc(var(--fixed-width) + 8px);
  right: 8px;
}
button {
  width: 100%;
  min-width: 47px;
  padding: 8px 4px;
  font: inherit;
  color: inherit;
  background: transparent;
  border: 0;
  cursor: pointer;
}
.level,
.batch,
.code {
  position: sticky;
  z-index: 1;
}
.level {
  left: 0;
  width: var(--level-width);
  min-width: var(--level-width);
}
.level span {
  position: sticky;
  display: block;
  top: 76px;
  bottom: 8px;
}
.batch {
  left: var(--level-width);
  width: var(--batch-width);
  min-width: var(--batch-width);
  font-weight: normal;
}
.code {
  left: calc(var(--level-width) + var(--batch-width));
  min-width: 58px;
  border-right-color: var(--el-border-color);
}
@media (max-width: 600px) {
  .sampling-scroll {
    --level-width: 46px;
    --batch-width: 106px;
    max-height: 55vh;
    font-size: 12px;
  }
  .level,
  .batch {
    white-space: normal;
    overflow-wrap: anywhere;
  }
}
tbody + tbody tr:first-child > * {
  border-top: 1px solid var(--el-border-color);
}
tbody tr:hover > :not(.level),
.current > :not(.level),
.marked,
button:hover {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}
thead .marked,
.current td.marked,
tbody tr:hover td.marked {
  background: var(--el-color-primary);
  color: var(--el-color-white);
  font-weight: bold;
}
td.invalid {
  color: var(--el-color-danger);
  font-size: 12px;
}
</style>
