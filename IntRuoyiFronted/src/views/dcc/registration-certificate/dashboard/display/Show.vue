<template>
  <Teleport to="body">
    <div class="display" ref="stage" @pointermove="wake" @focusin="wake">
      <div class="sheet" :style="{ transform: 'scale(' + scale + ')' }">
        <div class="slide" :key="page">
          <Pane
            v-for="b of blocks(page)"
            :key="b.key"
            :style="{
              position: 'absolute',
              left: b.x + 'px',
              top: b.y + 'px',
              width: b.w + 'px',
              height: b.h + 'px'
            }"
            :settings="settings"
            :stats="stats"
            :part="b.key"
            :title="b.title"
            :updated="updated"
            :offset="offset"
            @detail="detail"
            @dimension="changeDimension"
          />
        </div>
      </div>
      <div v-if="selected" class="veil" @click.self="selected = null">
        <div class="records" role="dialog" aria-modal="true">
          <h2
            ><span
              >{{ selected.label }} · {{ filtered.length
              }}<template v-if="query.trim()"> / {{ selected.items.length }}</template> 项</span
            >
            <input
              v-model="query"
              type="search"
              placeholder="搜索产品、证号或公司"
              aria-label="搜索明细"
            />
            <button @click="selected = null">关闭</button></h2
          >
          <table
            ><thead
              ><tr
                ><th>市场</th><th>产品名称</th><th>证件或列名编号</th><th>持证主体</th
                ><th>产品归属</th><th>数据所属公司</th><th>状态</th><th>获证日期</th
                ><th>整证撤销日期</th></tr
              ></thead
            >
            <tbody
              ><tr v-for="(e, i) of filtered" :key="i"
                ><td>{{ markets[e.kind] }}</td
                ><td>{{ e.product }}</td
                ><td>{{ e.number }}</td
                ><td>{{ e.holder }}</td
                ><td>{{ e.company }}</td
                ><td>{{ e.owner }}</td
                ><td>{{ e.state }}</td
                ><td>{{ e.issued }}</td
                ><td>{{ e.revoked }}</td></tr
              ><tr v-if="!filtered.length"><td colspan="9">没有匹配的证照</td></tr></tbody
            ></table
          >
        </div>
      </div>
      <nav v-else :class="{ awake }">
        <button v-for="p of sheets" :key="p" :aria-pressed="page === p" @click="switchTo(p)">{{
          titles[p]
        }}</button>
        <select v-if="page === 'overview'" v-model="market" aria-label="注册市场">
          <option value="ALL">全部市场</option>
          <option v-for="(label, k) in markets" :key="k" :value="k">{{ label }}</option>
        </select>
        <template v-if="page === 'companies' && groups > 1">
          <button @click="offset = (offset + groups - 1) % groups">上一组</button>
          <button @click="offset = (offset + 1) % groups">下一组</button>
        </template>
        <template v-if="page === 'annual'">
          <button
            v-for="n in [5, 10]"
            :key="n"
            @click="setPeriod(n)"
            :aria-pressed="until === report.year && from === until - n + 1"
            >近{{ n }}年</button
          >
          <select v-model.number="from" aria-label="起始年度"
            ><option v-for="y of options" :key="y" :disabled="y > until">{{ y }}</option></select
          >至
          <select v-model.number="until" aria-label="结束年度"
            ><option v-for="y of options" :key="y" :disabled="y < from">{{ y }}</option></select
          >
        </template>
        <button title="空格键暂停或继续" @click="togglePlayback">{{
          playing ? '暂停轮播' : '自动轮播'
        }}</button>
        <button @click="fullscreen">{{ full ? '退出全屏' : '全屏' }}</button>
        <button @click="leave">返回看板</button>
      </nav>
      <div v-if="problem" role="alert">{{ problem }}</div>
    </div>
  </Teleport>
</template>
<script setup lang="ts">
import { ref, computed, shallowRef, onMounted, onUnmounted } from 'vue'
import { markets, type Dimension, type Entry, type Report, type Market } from '../report'
import {
  blocks,
  titles,
  sheets,
  summarize,
  companyPageSize,
  type ViewSelection,
  type Page
} from './model'
import Pane from './Pane.vue'
const props = defineProps<{
  report: Report
  updated: string
  initial: Page
  rotate: boolean
  dimension: Dimension
  start: number
  end: number
  market: Market | 'ALL'
}>()
const emit = defineEmits<{ (e: 'leave', selection: ViewSelection): void }>()
const stage = ref<HTMLElement>(),
  scale = ref(1),
  page = ref(props.initial),
  dim = ref<Dimension>(props.dimension),
  market = ref(props.market)
const from = ref(props.start),
  until = ref(props.end)
const settings = computed(() => ({
  page: page.value,
  dim: dim.value,
  market: page.value === 'overview' && market.value !== 'ALL' ? market.value : undefined,
  from: from.value,
  until: until.value
}))
const stats = computed(() => summarize(props.report, settings.value))
const groups = computed(() => Math.ceil(stats.value.ranked.length / companyPageSize))
const options = computed(() => {
  const years = stats.value.series.years
  const start = Math.min(props.report.year - 9, ...years)
  return Array.from(
    { length: Math.max(props.report.year, ...years) - start + 1 },
    (_, i) => start + i
  )
})
const offset = ref(0),
  playing = ref(props.rotate),
  full = ref(false),
  awake = ref(true),
  problem = ref('')
const selected = shallowRef<{ label: string; items: Entry[] } | null>(null)
const query = ref('')
const filtered = computed(() => {
  const items = selected.value?.items || []
  const term = query.value.trim().toLowerCase()
  return term
    ? items.filter((row) =>
        [row.product, row.number, row.holder, row.company, row.owner].some((value) =>
          value?.toLowerCase().includes(term)
        )
      )
    : items
})
let elapsed = 0,
  hideTimer: number,
  timer: number
function detail(label: string, items: Entry[]) {
  query.value = ''
  elapsed = 0
  selected.value = { label, items }
}
function changeDimension(key: Dimension) {
  elapsed = 0
  dim.value = key
  offset.value = 0
}
function switchTo(p: Page) {
  page.value = p
  elapsed = 0
  wake()
}
function wake() {
  awake.value = true
  window.clearTimeout(hideTimer)
  hideTimer = window.setTimeout(() => {
    awake.value = false
  }, 2500)
}
function resize() {
  scale.value = Math.min(innerWidth / 1920, innerHeight / 1080)
  full.value = !!document.fullscreenElement
}
async function fullscreen() {
  try {
    if (document.fullscreenElement) await document.exitFullscreen()
    else await stage.value!.requestFullscreen()
    problem.value = ''
  } catch (e) {
    problem.value = '全屏失败 ' + String(e)
  }
}
async function leave() {
  if (document.fullscreenElement) await document.exitFullscreen()
  emit('leave', { ...settings.value, market: market.value })
}
function setPeriod(n: number) {
  elapsed = 0
  from.value = props.report.year - n + 1
  until.value = props.report.year
}
function togglePlayback() {
  playing.value = !playing.value
  elapsed = 0
  wake()
}
function keys(e: KeyboardEvent) {
  if (e.key === 'Escape') {
    if (selected.value) selected.value = null
    else if (!full.value) leave()
    return
  }
  if (selected.value || e.target instanceof HTMLSelectElement) return
  if (
    e.code === 'Space' &&
    !e.repeat &&
    !(e.target instanceof HTMLButtonElement && e.target.matches(':focus-visible'))
  ) {
    e.preventDefault()
    togglePlayback()
    return
  }
  if (['ArrowLeft', 'ArrowRight'].includes(e.key))
    switchTo(sheets[(sheets.indexOf(page.value) + (e.key === 'ArrowRight' ? 1 : 2)) % 3])
}
onMounted(() => {
  resize()
  wake()
  window.addEventListener('resize', resize)
  document.addEventListener('fullscreenchange', resize)
  window.addEventListener('keydown', keys)
  timer = window.setInterval(() => {
    if (!playing.value || selected.value || document.hidden) return
    elapsed++
    if (page.value === 'companies' && elapsed === 12) offset.value++
    if (elapsed >= 25) {
      if (page.value === 'companies') offset.value++
      page.value = sheets[(sheets.indexOf(page.value) + 1) % 3]
      elapsed = 0
    }
  }, 1000)
})
onUnmounted(() => {
  clearInterval(timer)
  clearTimeout(hideTimer)
  window.removeEventListener('resize', resize)
  document.removeEventListener('fullscreenchange', resize)
  window.removeEventListener('keydown', keys)
})
</script>
<style scoped>
.display,
.veil {
  position: fixed;
  inset: 0;
  display: grid;
  place-items: center;
  overflow: hidden;
  background: #edf4fb;
  z-index: 4000;
  color: #102e56;
}
.sheet {
  width: 1920px;
  height: 1080px;
  position: absolute;
}
.slide {
  position: absolute;
  inset: 0;
}
@media (prefers-reduced-motion: no-preference) {
  .slide {
    animation: show 0.32s ease-out;
  }
  @keyframes show {
    from {
      opacity: 0.15;
    }
  }
}
nav {
  position: absolute;
  bottom: 3%;
  padding: 9px 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  flex-wrap: wrap;
  background: white;
  border: 1px solid #c6daee;
  box-shadow: 0 6px 28px #0a3b7826;
  border-radius: 9px;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.18s;
}
nav.awake,
nav:has(select:focus),
nav:has(:focus-visible) {
  opacity: 1;
  pointer-events: auto;
}
button,
select {
  border: 0;
  background: #edf4fb;
  padding: 9px 13px;
  cursor: pointer;
  color: #13385e;
  border-radius: 5px;
  font:
    16px 'Microsoft YaHei',
    sans-serif;
}
button:hover,
button[aria-pressed='true'] {
  background: #1354c4;
  color: white;
}
.veil {
  background: #14294070;
}
.records {
  width: 92vw;
  max-height: 82vh;
  overflow: auto;
  background: white;
  padding: 0 28px 32px;
  border-radius: 12px;
  font-size: 17px;
}
.records h2 {
  display: flex;
  justify-content: space-between;
  align-items: center;
  position: sticky;
  top: 0;
  background: white;
  padding: 22px 0;
  margin: 0;
}
.records input {
  width: min(360px, 34vw);
  color: #102e56;
  background: white;
  font:
    17px 'Microsoft YaHei',
    sans-serif;
  padding: 10px 15px;
  border: 1px solid #b8cde3;
  border-radius: 6px;
  margin: 0 18px 0 auto;
}
table {
  width: 100%;
  border-collapse: collapse;
}
td,
th {
  text-align: left;
  padding: 14px;
  border-bottom: 1px solid #d4e1ec;
  word-break: break-word;
}
th {
  background: #eaf3ff;
  white-space: nowrap;
}
[role='alert'] {
  position: absolute;
  top: 0;
  background: #fff0e1;
  padding: 12px;
}
</style>
