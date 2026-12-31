<template>
  <div class="heading">
    <h2>{{ title }}</h2>
    <span v-if="present">{{ range }}</span>
    <select v-else v-model="period" aria-label="上传趋势时间范围" @keydown.stop>
      <option v-for="p in periods" :key="p.value" :value="p.value">{{ p.text }}</option>
    </select>
  </div>
  <div class="totals">
    <button
      v-for="item in totals"
      :key="item.name"
      @click="emit('open', { name: range + ' · ' + item.name, rows: item.rows })"
    >
      <i :style="{ background: item.fill }"></i>{{ item.name
      }}<b>{{ item.rows.length.toLocaleString() }}</b>
    </button>
  </div>
  <Graph v-if="totals.some((t) => t.rows.length)" :option="option" @pick="pick" />
  <div v-else class="empty">{{ range }}暂无上传记录</div>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { dailyActivity, type Stats, type Group } from './model'
import Graph from './Graph.vue'
const props = defineProps<{ stats: Stats; title: string; present?: boolean }>()
const emit = defineEmits<{ (e: 'open', group: Group): void }>()
const period = ref(0)
const periods = [
  { value: 0, text: '本月' },
  { value: 30, text: '近30天' },
  { value: 90, text: '近90天' },
  { value: 12, text: '近12个月' }
]
const range = computed(() => periods.find((p) => p.value === period.value)!.text)
const series = computed(() => {
  if (period.value === 12) return props.stats.months
  return dailyActivity(props.stats.activity, period.value, new Date(), props.stats.months[11].key)
})
const totals = computed(() => [
  { name: '首次上传', rows: series.value.flatMap((b) => b.first), fill: '#13a798' },
  { name: '线下升版', rows: series.value.flatMap((b) => b.revisions), fill: '#ee8c34' }
])
const option = computed(() => ({
  tooltip: { trigger: 'axis', renderMode: 'richText', confine: true, textStyle: { fontSize: 18 } },
  grid: { left: 2, right: 22, top: 14, bottom: 0, containLabel: true },
  xAxis: {
    type: 'category',
    data: series.value.map((b) => b.key),
    axisLabel: {
      fontSize: 18,
      color: '#60738c',
      formatter: (k: string) => k.slice(period.value === 12 ? 2 : 5).replace('-', '/')
    },
    axisTick: { show: false },
    axisLine: { show: false }
  },
  yAxis: {
    type: 'value',
    minInterval: 1,
    splitNumber: 2,
    axisLabel: { fontSize: 18 },
    splitLine: { lineStyle: { color: '#e1e9f2', type: 'dashed' } }
  },
  series: totals.value.map((t, i) => ({
    name: t.name,
    type: 'bar',
    stack: 'events',
    barMaxWidth: 24,
    itemStyle: { color: t.fill, borderRadius: [3, 3, 0, 0] },
    data: series.value.map((b) => (i ? b.revisions : b.first).length)
  }))
}))
function pick(point: { dataIndex: number; seriesIndex: number; seriesName: string }) {
  const day = series.value[point.dataIndex]
  emit('open', {
    name: day.key + ' ' + point.seriesName,
    rows: point.seriesIndex ? day.revisions : day.first
  })
}
</script>
<style scoped>
.heading select,
.heading span {
  font: inherit;
  color: var(--muted);
  border: 0;
  background: transparent;
  padding: 4px 6px;
}
.heading select {
  cursor: pointer;
}
.heading select:hover {
  color: var(--accent);
}
.totals {
  display: flex;
  align-items: center;
  gap: 44px;
  margin-bottom: 6px;
}
.totals button {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--muted);
  font-size: 21px;
}
.totals i {
  width: 14px;
  height: 14px;
  border-radius: 4px;
}
.totals b {
  color: #132948;
  font:
    600 34px/1.25 'Segoe UI',
    sans-serif;
}
</style>
