<template>
  <Teleport to="body" :disabled="embedded">
    <section
      class="display"
      :class="{ embedded }"
      ref="stage"
      aria-label="注册证看板"
      @pointermove="wake"
      @click="restartDwell"
      @focusin="wake"
    >
      <div
        class="canvas"
        ref="canvas"
        @pointerdown="beginSlide"
        @pointermove="moveSlide"
        @pointerup="endSlide"
        @pointercancel="endSlide"
        @click.capture="guardClick"
      >
        <div class="sheet" :style="{ width: sheetWidth + 'px', transform: 'scale(' + scale + ')' }">
          <div class="slide" :key="page">
            <Pane
              v-for="b of blocks(page)"
              :key="b.key"
              :style="{
                position: 'absolute',
                left: (b.x / 1920) * 100 + '%',
                top: b.y + 'px',
                width: (b.w / 1920) * 100 + '%',
                height: b.h + 'px'
              }"
              :settings="settings"
              :stats="stats"
              :part="b.key"
              :title="b.title"
              :updated="updated"
              :offset="offset"
              :page-progress="
                !embedded && b.key === 'main' && page === 'companies' && groups > 1
                  ? elapsed / pageSeconds
                  : undefined
              "
              @detail="detail"
              @anchor="anchorYear"
            />
          </div>
        </div>
      </div>
      <dialog
        class="records"
        ref="records"
        aria-labelledby="record-title"
        @cancel.prevent="closeDetail"
        @click.self="closeDetail"
      >
        <template v-if="selected">
          <header>
            <h2 id="record-title">{{ selected.label }}</h2>
            <span class="result-count" aria-live="polite"
              >{{ filtered.length
              }}<template v-if="query.trim()"> / {{ selected.items.length }}</template> 项</span
            >
            <input
              autofocus
              v-model="query"
              type="search"
              placeholder="搜索产品、证号或公司"
              aria-label="搜索明细"
            />
            <button @click="closeDetail">关闭</button>
          </header>
          <p v-if="page === 'annual'" class="explain"
            >国内注册证和 CE 按首次获证日，国内备案和 FDA 非豁免按批准日，FDA
            豁免按列名日。撤销只计整证撤销。</p
          >
          <div class="result-table"
            ><table
              ><thead
                ><tr
                  ><th>市场</th><th>注册分类</th><th>产品名称</th><th>证件或列名编号</th
                  ><th>持证主体</th><th>产品归属</th><th>数据所属公司</th><th>状态</th
                  ><th>获证日期</th><th>整证撤销日期</th></tr
                ></thead
              >
              <tbody
                ><tr v-for="(e, i) of filtered" :key="i"
                  ><td>{{ markets[e.kind] }}</td
                  ><td>{{ e.category || '未分类' }}</td
                  ><td>{{ e.product }}</td
                  ><td>{{ e.number }}</td
                  ><td>{{ e.holder }}</td
                  ><td>{{ e.company }}</td
                  ><td>{{ e.owner }}</td
                  ><td>{{ e.state }}</td
                  ><td>{{ e.issued }}</td
                  ><td>{{ e.revoked }}</td></tr
                ><tr v-if="!filtered.length"><td colspan="10">没有匹配的证照</td></tr></tbody
              ></table
            >
          </div>
        </template>
      </dialog>
      <nav
        v-show="embedded || !selected"
        :class="{ awake: awake || dragging }"
        aria-label="看板切换与筛选"
      >
        <div
          class="strip"
          role="group"
          aria-label="切换看板"
          :style="{ '--slot': sheets.indexOf(page) }"
          @keydown="stepStrip"
        >
          <button v-for="p of sheets" :key="p" :aria-pressed="page === p" @click="switchTo(p)">{{
            titles[p]
          }}</button>
        </div>
        <div
          v-if="page === 'overview'"
          class="strip markets"
          role="group"
          aria-label="注册市场"
          :style="{ '--slot': marketKeys.indexOf(market) }"
          @keydown="stepStrip"
        >
          <button
            v-for="key in marketKeys"
            :key="key"
            :aria-pressed="market === key"
            @click="market = key"
            >{{ key === 'ALL' ? '全部市场' : markets[key] }}</button
          >
        </div>
        <input
          v-if="embedded && page === 'companies'"
          class="find"
          v-model="search"
          type="search"
          placeholder="搜索主体"
          aria-label="搜索主体"
          @input="offset = 0"
        />
        <div
          v-if="embedded && page === 'companies' && groups > 1"
          class="pager"
          role="group"
          aria-label="主体分页"
        >
          <button aria-label="上一组" @click="offset = (offset + groups - 1) % groups">‹</button>
          <button
            v-for="n in pageNumbers"
            :key="n"
            :aria-label="'第 ' + n + ' 组'"
            :aria-current="offset === n - 1 ? 'page' : undefined"
            @click="offset = n - 1"
            >{{ n }}</button
          >
          <button aria-label="下一组" @click="offset = (offset + 1) % groups">›</button>
        </div>
        <YearRange
          v-if="page === 'annual'"
          :year="report.year"
          :end="until"
          @reset="resetYears"
          :years="stats.series.years"
          :start="from"
          ref="slider"
          :paused="!!selected || paused"
          @drag="dragging = $event"
          @change="from = $event"
        />
        <template v-if="embedded">
          <button class="refresh" :disabled="loading" @click="emit('refresh')">{{
            loading ? '刷新中…' : '刷新'
          }}</button>
          <button @click="emit('table', selection())">统计报表</button>
          <button class="present" @click="emit('present', page)">大屏展示</button>
        </template>
        <template v-else>
          <button title="空格键暂停或继续" @click="togglePlayback">{{
            playing ? '暂停轮播' : '自动轮播'
          }}</button>
          <button @click="fullscreen">{{ full ? '退出全屏' : '全屏' }}</button>
          <button @click="leave">返回看板</button>
        </template>
      </nav>
      <div v-if="problem" role="alert">{{ problem }}</div>
    </section>
  </Teleport>
</template>
<script setup lang="ts">
import { ref, computed, shallowRef, onMounted, onUnmounted, watch } from 'vue'
import { kinds, markets, type Entry, type Report, type Market } from '../report'
import {
  blocks,
  titles,
  sheets,
  summarize,
  companyPageSize,
  companyPage,
  type ViewSelection,
  type Page
} from './model'
import Pane from './Pane.vue'
import YearRange from '../YearRange.vue'
const props = defineProps<{
  embedded: boolean
  loading: boolean
  report: Report
  updated: string
  initial: Page
  rotate: boolean
  start: number
  end: number
  market: Market | 'ALL'
}>()
const emit = defineEmits<{
  (e: 'leave' | 'table', selection: ViewSelection): void
  (e: 'present', page: Page): void
  (e: 'refresh'): void
}>()
const canvas = ref<HTMLElement>()
const stage = ref<HTMLElement>(),
  scale = ref(1),
  page = ref(props.initial),
  sheetWidth = ref(1920),
  dragging = ref(false),
  market = ref(props.market)
const marketKeys: (Market | 'ALL')[] = ['ALL', ...kinds]
function stepStrip(event: KeyboardEvent) {
  if (!(event.currentTarget instanceof HTMLElement)) return
  const buttons = Array.from(event.currentTarget.querySelectorAll('button'))
  const i = buttons.findIndex((b) => b === event.target)
  const positions: Record<string, number> = {
    ArrowLeft: (i + buttons.length - 1) % buttons.length,
    ArrowRight: (i + 1) % buttons.length,
    Home: 0,
    End: buttons.length - 1
  }
  const button = buttons[positions[event.key]]
  if (!button) return
  event.preventDefault()
  button.focus()
  button.click()
}
const search = ref('')
const from = ref(props.start)
const until = ref(props.end)
const settings = computed(() => ({
  page: page.value,
  search: props.embedded && page.value === 'companies' ? search.value : undefined,
  market: page.value === 'overview' && market.value !== 'ALL' ? market.value : undefined,
  from: from.value,
  until: until.value
}))
const stats = computed(() => summarize(props.report, settings.value))
const groups = computed(() => companyPage(stats.value.subjects.length, 0, companyPageSize).pages)
const offset = ref(0),
  playing = ref(!props.embedded && props.rotate),
  paused = ref(false),
  full = ref(false),
  awake = ref(true),
  problem = ref('')
const pageSeconds = 12
const pageNumbers = computed(() => {
  const length = Math.min(5, groups.value)
  const start = Math.max(0, Math.min(offset.value - 2, groups.value - length))
  return Array.from({ length }, (_, i) => start + i + 1)
})
watch(groups, (count) => {
  if (offset.value >= count) offset.value = 0
})
const records = ref<HTMLDialogElement>()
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
const elapsed = ref(0)
let hideTimer: number, timer: number
function detail(label: string, items: Entry[]) {
  query.value = ''
  elapsed.value = 0
  selected.value = { label, items }
}
watch(
  selected,
  (selection) => {
    if (selection) records.value?.showModal()
  },
  { flush: 'post' }
)
function closeDetail() {
  records.value?.close()
  selected.value = null
}
function switchTo(p: Page) {
  dragging.value = false
  page.value = p
  offset.value = 0
  elapsed.value = 0
  wake()
}
watch(
  () => props.initial,
  (next) => switchTo(next)
)
watch(
  () => props.embedded,
  (embedded) => {
    offset.value = 0
    playing.value = !embedded && props.rotate
    paused.value = false
    if (!embedded && props.rotate) market.value = 'ALL'
    elapsed.value = 0
    problem.value = ''
    resize()
    wake()
  },
  { flush: 'post' }
)
function restartDwell() {
  if (!props.embedded) elapsed.value = 0
}
watch(
  () => props.report.year,
  (_year, previous) => {
    if (until.value === previous) resetYears()
  }
)
function wake() {
  if (props.embedded) return
  awake.value = true
  window.clearTimeout(hideTimer)
  hideTimer = window.setTimeout(() => {
    awake.value = false
  }, 2500)
}
function resize() {
  if (canvas.value) {
    const { clientWidth, clientHeight } = canvas.value
    if (clientWidth && clientHeight) {
      scale.value = Math.min(clientWidth / (props.embedded ? 1780 : 1920), clientHeight / 1080)
      sheetWidth.value = clientWidth / scale.value
    }
  }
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
function selection(): ViewSelection {
  return { ...settings.value, market: market.value }
}
async function leave() {
  if (document.fullscreenElement) await document.exitFullscreen()
  emit('leave', selection())
}
const slider = ref<InstanceType<typeof YearRange>>()
function anchorYear(year: number) {
  const earliest = Math.min(props.report.year - 4, ...stats.value.series.years)
  if (from.value >= year) from.value = Math.max(earliest, year - 4)
  until.value = year
  slider.value?.stop()
  elapsed.value = 0
}
function resetYears() {
  until.value = props.report.year
  from.value = until.value - 4
  elapsed.value = 0
}
let gesture: { id: number; x: number; start: number; width: number } | undefined
let moved = false
function beginSlide(e: PointerEvent) {
  moved = false
  if (!slider.value || !e.isPrimary || e.button !== 0 || !(e.target instanceof Element)) return
  const chart = e.target.closest('.timeline')
  if (!chart) return
  gesture = {
    id: e.pointerId,
    x: e.clientX,
    start: from.value,
    width: chart.getBoundingClientRect().width
  }
  slider.value.hold()
}
function moveSlide(e: PointerEvent) {
  if (!gesture || gesture.id !== e.pointerId) return
  const distance = gesture.x - e.clientX
  if (!moved && Math.abs(distance) < 8) return
  if (!moved) {
    canvas.value?.setPointerCapture(e.pointerId)
    slider.value?.stop()
  }
  moved = true
  slider.value?.seek(gesture.start - Math.round(distance / Math.max(32, gesture.width / 10)))
}
function endSlide(e: PointerEvent) {
  if (gesture?.id !== e.pointerId) return
  gesture = undefined
  slider.value?.release()
}
function guardClick(e: MouseEvent) {
  if (moved && e.detail) e.stopPropagation()
}
function togglePlayback() {
  playing.value = !playing.value
  paused.value = !playing.value
  elapsed.value = 0
  wake()
}
function keys(e: KeyboardEvent) {
  if (dragging.value || e.defaultPrevented) return
  if (e.key === 'Escape') {
    if (selected.value) {
      e.preventDefault()
      closeDetail()
    } else if (!props.embedded && !full.value) leave()
    return
  }
  if (props.embedded || selected.value) return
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
const observer = new ResizeObserver(resize)
onMounted(() => {
  observer.observe(canvas.value!)
  resize()
  wake()
  document.addEventListener('fullscreenchange', resize)
  window.addEventListener('keydown', keys)
  timer = window.setInterval(() => {
    if (props.embedded || paused.value || selected.value || dragging.value || document.hidden)
      return
    // 单屏展示也自动翻完公司列表。开启整屏轮播时，最后一组结束才进入下一屏。
    if (page.value === 'companies' && groups.value > 1) {
      if (++elapsed.value < pageSeconds) return
      elapsed.value = 0
      offset.value = (offset.value + 1) % groups.value
      if (offset.value !== 0 || !playing.value) return
    } else {
      if (!playing.value) return
      // 自动轮播时为历史年度逐年展开预留时间。
      const duration = page.value === 'annual' ? Math.max(20, slider.value?.cycleSeconds ?? 0) : 20
      if (++elapsed.value < duration) return
    }
    elapsed.value = 0
    if (page.value === 'annual') resetYears()
    page.value = sheets[(sheets.indexOf(page.value) + 1) % sheets.length]
  }, 1000)
})
onUnmounted(() => {
  clearInterval(timer)
  clearTimeout(hideTimer)
  observer.disconnect()
  document.removeEventListener('fullscreenchange', resize)
  window.removeEventListener('keydown', keys)
})
</script>
<style scoped>
.explain {
  font-size: 14px;
  color: #425d79;
  padding: 0 18px;
}
.display {
  position: fixed;
  inset: 0;
  display: grid;
  place-items: center;
  overflow: hidden;
  background: #f3f5f8;
  z-index: 4000;
  color: #102e56;
}
.canvas {
  width: 100%;
  height: 100%;
  position: relative;
  display: grid;
  place-items: center;
  overflow: hidden;
}
.display.embedded {
  position: relative;
  inset: auto;
  z-index: auto;
  display: flex;
  flex-direction: column;
  align-items: stretch;
  width: 100%;
  border: 1px solid #dae6f2;
  border-radius: 8px;
}
.embedded .canvas {
  aspect-ratio: 1780 / 1080;
  max-height: max(450px, calc(100dvh - 176px));
  height: auto;
}
.embedded nav {
  order: -1;
  position: relative;
  bottom: auto;
  z-index: 1;
  opacity: 1;
  pointer-events: auto;
  justify-content: flex-start;
  box-shadow: none;
  border: 0;
  border-radius: 0;
  border-bottom: 1px solid #dae6f2;
  gap: 4px;
  padding: 8px 12px;
}
.embedded nav button {
  font-size: 14px;
  padding: 7px 10px;
  background: transparent;
}
.embedded nav button:hover {
  background: #eef4ff;
  color: var(--accent, #1455c6);
}
.strip,
.pager {
  display: flex;
  align-items: center;
  position: relative;
}
.strip {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  background: #eef2f7;
  border: 3px solid #eef2f7;
  border-radius: 9px;
}
.strip::before {
  content: '';
  position: absolute;
  inset: 0 auto 0 0;
  width: calc(100% / 3);
  background: white;
  box-shadow: 0 1px 3px #142c501c;
  border-radius: 6px;
  transform: translateX(calc(var(--slot) * 100%));
}
.markets {
  grid-template-columns: repeat(4, 1fr);
  margin-left: 10px;
}
.markets::before {
  width: 25%;
}
.display nav .strip button {
  position: relative;
  background: none;
  white-space: nowrap;
  color: #50647a;
  padding: 6px 10px;
}
.display nav .strip button[aria-pressed='true'],
.display nav .strip button:hover {
  color: #1254bc;
}
.strip button[aria-pressed='true'] {
  font-weight: 600;
}
.pager {
  margin-left: 6px;
  gap: 2px;
}
.embedded nav .pager button {
  padding: 0;
  min-width: 29px;
  height: 29px;
  font-variant-numeric: tabular-nums;
}
.embedded nav .pager button:first-child,
.embedded nav .pager button:last-child {
  font-size: 21px;
}
.embedded nav .pager [aria-current] {
  background: #eaf1fd;
  color: #1455c6;
  font-weight: 600;
}
.display:not(.embedded) :deep(.hint) {
  display: none;
}
.find {
  width: clamp(130px, 12vw, 205px);
  margin-left: 10px;
  padding: 6px 12px;
  font-size: 14px;
  background: #f6f8fb;
  color: #142b44;
  border: 1px solid #dbe3ec;
  border-radius: 6px;
}
.embedded nav .refresh {
  margin-left: auto;
}
.embedded nav .present {
  background: #1455c6;
  color: white;
}
.sheet {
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
  bottom: 1.4%;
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
.records {
  color: #142f50;
  border: 1px solid #dbe3ec;
  border-radius: 16px;
  background: white;
  padding: 0;
  width: min(94vw, 1680px);
  max-width: 96vw;
  max-height: 88dvh;
  overflow: hidden;
  box-shadow: 0 18px 72px #0b25452e;
  font-size: 15px;
  margin: auto;
}
.records[open] {
  display: flex;
  flex-direction: column;
}
.records::backdrop {
  background: rgb(14 35 60 / 38%);
}
.records header {
  display: flex;
  align-items: center;
  gap: 15px;
  padding: 20px 24px;
}
.records h2 {
  font-size: 21px;
  margin: 0;
  overflow-wrap: anywhere;
}
.result-count {
  padding: 4px 10px;
  border-radius: 6px;
  background: #eef4fc;
  color: #1656b3;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.records input {
  margin-left: auto;
  font: inherit;
  width: min(320px, 27vw);
  padding: 9px 14px;
  border: 1px solid #cdd9e6;
  border-radius: 7px;
  color: inherit;
  background: #fafbfd;
}
.records input:focus,
.find:focus {
  outline: 2px solid #b5d2fb;
  outline-offset: 1px;
}
.records header button {
  font-size: 15px;
  white-space: nowrap;
}
.result-table {
  overflow: auto;
  overscroll-behavior: contain;
  padding: 0 22px 20px;
}
table {
  width: 100%;
  border-spacing: 0;
}
td,
th {
  text-align: left;
  padding: 13px 12px;
  border-bottom: 1px solid #e4eaf1;
  overflow-wrap: anywhere;
}
th {
  position: sticky;
  top: 0;
  background: #f1f5fa;
  font-weight: 600;
  white-space: nowrap;
}
td:first-child,
td:nth-child(n + 8) {
  white-space: nowrap;
}
td[colspan] {
  padding: 56px;
  text-align: center;
  color: #557089;
}
tbody tr:hover {
  background: #f6faff;
}
@media (prefers-reduced-motion: no-preference) {
  .strip::before {
    transition: transform 220ms cubic-bezier(0.22, 0.72, 0.22, 1);
  }
  .records[open] {
    animation: enter-dialog 170ms ease-out;
  }
  @keyframes enter-dialog {
    from {
      opacity: 0;
      transform: translateY(6px);
    }
  }
}
[role='alert'] {
  position: absolute;
  top: 0;
  background: #fff0e1;
  padding: 12px;
}
</style>
