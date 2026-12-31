<template>
  <section
    class="reg-pane"
    :class="[part, settings.page]"
    :style="{ '--accent': accent || '#1455c6' }"
  >
    <template v-if="part === 'header'">
      <img :src="logo" alt="INT MEDICAL" />
      <h1>{{ title }}</h1>
      <span class="context">{{ context }}</span>
      <span class="stamp">更新于 {{ updated }}</span>
      <b class="folio">0{{ sheets.indexOf(settings.page) + 1 }} <small>/ 03</small></b>
    </template>
    <template v-else-if="part === 'metrics'">
      <button
        v-for="(m, index) in stats.metrics"
        :key="index"
        :disabled="!m.items.length"
        @click="detail(m.label, m.items)"
      >
        <span>{{ m.label }}</span>
        <strong :aria-label="m.value"
          ><span
            v-for="(char, i) in m.value"
            :key="m.value.length - i + '/' + char"
            aria-hidden="true"
            >{{ char }}</span
          ></strong
        >
      </button>
    </template>
    <template v-else-if="part === 'main' && settings.page === 'overview'">
      <h2>{{ title }}<small>累计证照 · 项</small></h2>
      <div class="categories">
        <div v-for="area in stats.areas" :key="area.key" :style="{ '--market': area.color }">
          <button class="area-name" @click="detail(area.name, area.items)">
            <span><i class="dot"></i>{{ area.name }}</span
            ><b>{{ area.items.length }}</b>
          </button>
          <button class="valid" @click="detail(area.name + ' · 有效', area.valid)">
            <span>现行有效　{{ area.valid.length }}</span
            ><span>占比 {{ percent(area.valid.length, area.items.length) }}</span>
          </button>
          <div class="classes">
            <button
              v-for="group in area.categories"
              :key="group.name"
              class="class-row"
              :disabled="!group.items.length"
              @click="detail(area.name + ' · ' + group.name, group.items)"
            >
              <span>{{ group.name }}</span
              ><span class="track"
                ><i :style="{ width: percent(group.items.length, maxClass) }"></i></span
              ><b>{{ group.items.length }}</b>
            </button>
          </div>
        </div>
      </div>
    </template>
    <template v-else-if="part === 'side' && settings.page === 'overview'">
      <h2>{{ settings.market ? '占集团证照' : '市场占比' }}</h2>
      <div class="share">
        <button
          v-for="area in stats.areas"
          :key="area.key"
          :aria-label="area.name + ' ' + area.items.length"
          :style="{
            background: area.color,
            width: percent(area.items.length, stats.groupTotal || 1)
          }"
          @click="detail(area.name, area.items)"
        ></button>
      </div>
      <button
        :data-tip="area.name + '　' + area.items.length + ' / ' + stats.groupTotal + ' 项'"
        class="share-label"
        v-for="area in stats.areas"
        :key="area.key"
        @click="detail(area.name, area.items)"
      >
        <i class="dot" :style="{ background: area.color }"></i>{{ area.name }}
        <b>{{ percent(area.items.length, stats.groupTotal) }}</b>
      </button>
    </template>
    <template v-else-if="(part === 'main' || part === 'side') && stats.breakdown">
      <h2 v-if="part === 'main'"
        >持证与归属对照
        <span class="market-legend">
          <span v-for="a in stats.areas" :key="a.key"
            ><i :style="{ background: a.color }"></i>{{ a.name }}</span
          >
        </span>
        <small class="position"
          >{{ stats.subjects.length }} 个主体
          <template v-if="pager.pages > 1"
            >　{{ pager.index + 1 }} / {{ pager.pages }}
            <span v-if="pageProgress !== undefined" class="time-track" aria-hidden="true"
              ><i
                :style="{
                  transform: 'scaleX(' + pageProgress + ')',
                  transitionDuration: pageProgress ? '1s' : '0s'
                }"
              ></i></span></template
        ></small>
      </h2>

      <CompanyDetail
        :group-index="pager.index"
        :data="stats.breakdown"
        :side="part === 'side'"
        :subjects="stats.subjects.slice(pager.start, pager.end)"
        @detail="detail"
      />
    </template>
    <template v-else-if="part === 'main'">
      <h2>首次获证与整证撤销<small>单位 · 项</small></h2>
      <div class="legend">
        <span v-for="area of stats.areas" :key="area.key"
          ><i class="dot" :style="{ background: area.color }"></i>{{ area.name }}</span
        >
        <span><i class="dot" style="background: #df7939"></i>整证撤销</span>
        <small>差额为 {{ anchor.name }} 年获证数减去各年获证数</small>
      </div>
      <div
        class="timeline"
        :class="{ compact: stats.years.length > 10, dense: stats.years.length > 15 }"
        :style="{
          '--count': Math.max(1, stats.years.length - 1),
          '--positive': unit * stats.peak + 46 + 'px'
        }"
      >
        <TransitionGroup tag="div" class="years" :name="motion">
          <div
            v-for="(year, i) of stats.years"
            :key="year.name"
            class="year"
            :class="{ pinned: year === anchor }"
            :style="{ '--slot': i }"
          >
            <div class="column">
              <button
                class="total"
                :disabled="!year.cells[0].length"
                @click="detail(year.name + ' 年首次获证', year.cells[0])"
                >{{ year.cells[0].length }}</button
              >
              <template v-for="j in [2, 1, 0]" :key="j">
                <button
                  v-if="year.cells[j + 2].length"
                  :style="{
                    height: unit * year.cells[j + 2].length + 'px',
                    background: palette[j]
                  }"
                  :data-tip="
                    year.name + ' · ' + markets[kinds[j]] + '　' + year.cells[j + 2].length + ' 项'
                  "
                  :aria-label="year.name + markets[kinds[j]] + ' ' + year.cells[j + 2].length"
                  @click="detail(year.name + ' · ' + markets[kinds[j]], year.cells[j + 2])"
                ></button>
              </template>
            </div>
            <button
              class="revoked"
              :disabled="!year.cells[1].length"
              :aria-label="year.name + ' 年整证撤销 ' + year.cells[1].length"
              @click="detail(year.name + ' 年整证撤销', year.cells[1])"
            >
              <i :style="{ height: unit * year.cells[1].length + 'px' }"></i
              ><b>{{ year.cells[1].length }}</b>
            </button>
            <button
              class="year-label"
              :aria-label="year.name"
              :aria-pressed="year === anchor"
              :title="'以 ' + year.name + ' 年为对比基准'"
              @click="emit('anchor', Number(year.name))"
              >{{ year.name }}</button
            >
            <span class="delta" v-if="stats.years.length <= 15 || year === anchor || i === 0">{{
              year === anchor ? '基准' : signed(anchor.cells[0].length - year.cells[0].length)
            }}</span>
          </div>
        </TransitionGroup>
      </div>
    </template>
    <template v-else-if="part === 'side'">
      <h2>{{ title }}<small>项</small></h2>
      <div class="distribution">
        <button
          v-for="a in stats.areas"
          :key="a.key"
          @click="detail(a.name + ' · 首次获证', a.items)"
        >
          <span>{{ a.name }}</span
          ><small>{{ percent(a.items.length, stats.issued.length) }}</small
          ><b>{{ a.items.length }}</b>
          <span class="track"
            ><i
              :style="{
                width: percent(a.items.length, stats.issued.length || 1),
                background: a.color
              }"
            ></i
          ></span>
        </button>
      </div>
      <h3>区间整证撤销<small>按撤销日期</small></h3>
      <button
        v-for="a in stats.areas"
        :key="a.key"
        class="top"
        :disabled="!a.revoked.length"
        @click="detail(a.name + ' · 整证撤销', a.revoked)"
      >
        <span>{{ a.name }}</span
        ><b>{{ a.revoked.length }}</b>
      </button>
      <button class="prior" @click="detail('上年同期获证', stats.prior)"
        >{{ Number(anchor.name) - 1 }} 年同期获证<b>{{ stats.prior.length }}</b></button
      >
    </template>
    <template v-else-if="settings.page === 'annual'">
      <span
        ><span class="hint">点击年份固定右端，左滑展开往年，右滑收起。 </span>区间含起止年份。</span
      >
      <button @click="detail('缺获证日期', stats.series.missingIssue)"
        >缺获证日期 {{ stats.series.missingIssue.length }}</button
      >
      <button @click="detail('缺撤销日期', stats.series.missingVoid)"
        >缺撤销日期 {{ stats.series.missingVoid.length }}</button
      >
    </template>
    <template v-else-if="settings.page === 'overview'">
      <button
        v-for="s in stats.status"
        :key="s.label"
        :disabled="!s.items.length"
        @click="detail(s.label, s.items)"
        ><i class="state-dot"></i>{{ s.label }}　<b>{{ s.value }}</b></button
      >
      <span>含一类备案与 FDA 豁免。撤销状态含批件撤销。</span>
    </template>
    <template v-else>
      <span>两列均含已失效、已撤销证照。同一张证可同时计入两列，请勿相加。</span>
      <span>组内按涉及证照数排序　 /　单位：项</span>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  companyPage,
  signed,
  companyPageSize,
  palette,
  percent,
  sheets,
  type Settings,
  type summarize
} from './model'
import CompanyDetail from '../CompanyDetail.vue'
import type { Entry } from '../report'
import { kinds, markets } from '../report'
import logo from '../../../../../assets/imgs/sidebar-brand-logo.png'

const props = defineProps<{
  settings: Settings
  stats: ReturnType<typeof summarize>
  title: string
  part: string
  updated: string
  offset?: number
  pageProgress?: number
  accent?: string
}>()
const emit = defineEmits<{
  (e: 'detail', name: string, items: Entry[]): void
  (e: 'anchor', year: number): void
}>()
function detail(name: string, items: Entry[]) {
  if (items.length) emit('detail', name, items)
}
const context = computed(() => {
  const { page, market } = props.settings
  const years = props.stats.years
  if (page === 'annual')
    return years.length === 1
      ? years[0].name + ' 年'
      : years[0].name + ' — ' + years[years.length - 1].name
  return page === 'companies'
    ? '集团及相关主体'
    : (market ? markets[market] : '全部市场') + '　/　累计'
})
const maxClass = computed(() =>
  Math.max(1, ...props.stats.areas.flatMap((a) => a.categories.map((c) => c.items.length)))
)
const motion = ref('earlier')
watch(
  () => Number(props.stats.years[0].name),
  (now, previous) => {
    motion.value = now < previous ? 'earlier' : 'later'
  }
)
const pager = computed(() =>
  companyPage(props.stats.subjects.length, props.offset || 0, companyPageSize)
)
const anchor = computed(() => props.stats.years[props.stats.years.length - 1])
const unit = computed(() => 350 / (props.stats.peak + props.stats.peakVoid))
</script>
<style scoped>
.reg-pane {
  width: 100%;
  height: 100%;
  overflow: hidden;
  position: relative;
  color: #102d51;
  font:
    26px/1.24 'Segoe UI',
    'Microsoft YaHei',
    sans-serif;
  letter-spacing: 0;
  font-variant-numeric: tabular-nums;
  text-align: left;
  box-sizing: border-box;
  /* 卡片外框占 1px，标题、指标和页脚共用卡片内容边线。 */
  --inset: 37px;
  --quiet: #526f8e;
  --rule: #d7e5f2;
}
.reg-pane * {
  box-sizing: border-box;
}
button {
  background: none;
  border: none;
  color: inherit;
  cursor: pointer;
  text-align: left;
  font: inherit;
  padding: 0;
  outline-offset: 3px;
}
button:disabled {
  cursor: default;
}
button:enabled:hover {
  color: var(--accent);
}
h1,
h2,
h3,
p {
  margin: 0;
  font-weight: 600;
}
small {
  font-size: 23px;
  color: var(--quiet);
  font-weight: 400;
}
strong,
b {
  font-family: Arial, 'Microsoft YaHei', sans-serif;
  font-weight: 600;
}
.header {
  background: white;
  display: flex;
  align-items: center;
  padding-inline: calc(100% * 56 / 1920 + var(--inset));
  border-bottom: 2px solid var(--rule);
  gap: 24px;
}
.header img {
  position: absolute;
  inset-inline-start: calc((100% * 56 / 1920 + var(--inset) - 60px) / 2);
  width: 60px;
  height: 60px;
}
h1 {
  font-size: 44px;
  letter-spacing: 2px;
}
.context {
  border-left: 2px solid var(--rule);
  padding-left: 32px;
  margin-left: 12px;
  color: var(--quiet);
  font-size: 26px;
}
.stamp {
  margin-left: auto;
  color: var(--quiet);
  font-size: 23px;
}
.folio {
  margin-left: 26px;
  font-size: 32px;
  color: var(--accent);
}
.metrics,
.note {
  padding-inline: var(--inset);
}
.metrics {
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: minmax(0, 1fr);
  align-items: center;
}
.metrics button {
  display: grid;
  grid-template-rows: auto 82px;
  gap: 6px;
  padding-left: 52px;
  border-left: 2px solid #cedeee;
  color: var(--quiet);
  font-size: 27px;
}
.metrics button:first-child {
  padding-left: 0;
  border: 0;
}
.position {
  position: relative;
}
.time-track {
  position: absolute;
  left: 0;
  right: 0;
  bottom: -10px;
  border-radius: 3px;
  height: 5px;
  background: #e6edf6;
  overflow: hidden;
}
.time-track i {
  display: block;
  height: 100%;
  background: var(--accent);
  transform-origin: left;
  transition: transform linear;
}
.metrics strong span {
  display: inline-block;
}
@media (prefers-reduced-motion: no-preference) {
  .metrics strong span {
    animation: digit-in 0.32s cubic-bezier(0.18, 0.75, 0.26, 1);
  }
  @keyframes digit-in {
    from {
      transform: translateY(0.18em);
      opacity: 0.25;
    }
  }
}
@media (prefers-reduced-motion: reduce) {
  .time-track i {
    transition: none;
  }
}
[data-tip],
:deep(.segments button) {
  position: relative;
}
.reg-pane [data-tip]::after,
:deep(.segments [data-tip]::after) {
  content: attr(data-tip);
  position: absolute;
  z-index: 5;
  bottom: calc(100% + 9px);
  left: 50%;
  transform: translateX(-50%);
  visibility: hidden;
  pointer-events: none;
  white-space: nowrap;
  background: #213953;
  color: white;
  font:
    500 21px/1.4 'Microsoft YaHei',
    sans-serif;
  padding: 8px 15px;
  border-radius: 7px;
  box-shadow: 0 3px 10px #102d511c;
}
.reg-pane [data-tip]:is(:hover, :focus-visible),
:deep(.segments [data-tip]:is(:hover, :focus-visible)) {
  z-index: 3;
}
.reg-pane [data-tip]:is(:hover, :focus-visible)::after,
:deep(.segments [data-tip]:is(:hover, :focus-visible)::after) {
  visibility: visible;
}
.reg-pane.side.overview {
  overflow: visible;
  z-index: 1;
}
.reg-pane .share-label::after {
  left: auto;
  right: 0;
  transform: none;
}
.reg-pane .year:first-child [data-tip]::after {
  left: 0;
  transform: none;
}
.reg-pane .pinned [data-tip]::after {
  left: auto;
  right: 0;
  transform: none;
}
.reg-pane .year:is(:hover, :focus-within) {
  z-index: 2;
}
.reg-pane .year [data-tip]::after {
  bottom: auto;
  top: calc(100% + 8px);
}
.metrics strong {
  color: #102e56;
  font-size: 65px;
  line-height: 1.05;
  letter-spacing: -2px;
}
.metrics button:first-child strong {
  color: var(--accent);
  font-size: 78px;
}
.metrics.overview button:nth-child(3) strong {
  color: #008977;
}
.main,
.side {
  background: white;
  border: 1px solid #dee5ed;
  border-radius: 16px;
  padding: 28px calc(var(--inset) - 1px);
}
h2,
h3,
.area-name,
.class-row,
.valid,
.top,
.prior,
.legend,
.market-legend,
.note,
.side.overview,
.share-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
h2 {
  font-size: 32px;
}
h3 {
  font-size: 28px;
}
.dot,
.market-legend i {
  display: inline-block;
  width: 15px;
  height: 15px;
  border-radius: 4px;
  margin-right: 12px;
  background: var(--market);
  vertical-align: 0.05em;
}
.track,
.share {
  background: #eef2f7;
  height: 15px;
  border-radius: 4px;
  overflow: hidden;
}
.track i {
  display: block;
  background: var(--market);
  height: 100%;
  border-radius: 4px;
}
.categories {
  display: flex;
  margin-top: 30px;
  height: 408px;
}
.categories > div {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.categories > div + div {
  border-left: 2px solid var(--rule);
  padding-left: 44px;
  margin-left: 44px;
}
.area-name,
.valid,
.class-row,
.top,
.prior {
  width: 100%;
}
.area-name {
  font-size: 32px;
  font-weight: 600;
}
.area-name b {
  font-size: 52px;
}
.valid {
  margin: 12px 0 20px;
  padding-bottom: 24px;
  color: var(--quiet);
  font-size: 25px;
  border-bottom: 1px solid var(--rule);
}
.classes {
  display: grid;
  flex: 1;
  grid-auto-rows: 1fr;
}
.class-row {
  display: grid;
  grid-template-columns: 145px minmax(0, 1fr) 76px;
}
.class-row b {
  text-align: right;
  font-size: 30px;
}
.class-row:disabled,
.year button:disabled {
  color: #8193a6;
}
.side.overview {
  gap: 44px;
}
.share {
  height: 26px;
  display: flex;
  flex: 1;
}
.share button:hover,
.column button:not(.total):hover {
  filter: brightness(0.85);
}
.share-label b {
  margin-left: 16px;
}
.reg-pane.companies {
  --inset: 33px;
}
.side.companies {
  padding: 0;
  background: none;
  border: none;
}
.main.companies {
  display: flex;
  flex-direction: column;
  padding: 24px 26px;
  gap: 15px;
}
.market-legend,
.legend {
  font-size: 23px;
  gap: 28px;
  color: var(--quiet);
  font-weight: 400;
}
.market-legend {
  margin-left: 36px;
  margin-right: auto;
}
.companies :deep(.paged) {
  flex: 1;
}
.legend {
  justify-content: flex-start;
  margin: 18px 0 20px;
}
.legend small {
  margin-left: auto;
  font-size: 21px;
}
.timeline {
  touch-action: pan-y;
  user-select: none;
  cursor: ew-resize;
}
.years {
  height: 520px;
  position: relative;
  overflow: hidden;
}
.year {
  position: absolute;
  display: grid;
  grid-template-rows: var(--positive) 1fr 48px 36px;
  justify-items: center;
  left: calc(var(--slot) * 84% / var(--count));
  width: calc(84% / var(--count));
  height: 100%;
  text-align: center;
}
.year.pinned {
  left: 84%;
  width: 16%;
  background: #f2f6ff;
  border-radius: 10px;
}
.years::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  top: var(--positive);
  border-top: 2px solid #b8c7da;
  pointer-events: none;
}
.column,
.revoked {
  display: flex;
  align-items: center;
  flex-direction: column;
  width: min(52%, 106px);
}
.column {
  justify-content: flex-end;
}
.column button,
.revoked i {
  width: 100%;
  flex: none;
}
.column button:nth-child(2) {
  border-radius: 5px 5px 0 0;
}
.total,
.revoked b {
  text-align: center;
  font-weight: 600;
  font-size: 31px;
  line-height: 44px;
}
.total {
  display: flex;
  justify-content: center;
}
.revoked i {
  background: #df7939;
  border-radius: 0 0 4px 4px;
}
.revoked:enabled b {
  color: #ba591e;
}
.year-label {
  padding: 4px 10px;
  border-radius: 6px;
  font-weight: 600;
}
.year-label:hover {
  background: #eaf1fd;
}
.delta {
  font-size: 23px;
  color: #59718d;
}
.pinned .year-label,
.pinned .delta {
  color: var(--accent);
  font-weight: 600;
}
.compact .year-label,
.compact .total,
.compact .revoked b,
.compact .delta {
  font-size: 21px;
  padding: 0;
}
.dense .year-label:not([aria-pressed='true']) {
  font-size: 20px;
  transform: rotate(-43deg);
  width: 45px;
  text-align: center;
}
.dense .year:not(.pinned) .delta {
  font-size: 17px;
}
.dense .year-label:hover,
.dense .year-label:focus-visible {
  z-index: 1;
  background: #eaf1fd;
}
.dense .delta,
.dense .revoked b,
.dense .total {
  font-size: 16px;
}
.earlier-enter-active,
.later-enter-active,
.earlier-leave-active,
.later-leave-active,
.earlier-move,
.later-move {
  transition:
    transform 0.32s ease,
    opacity 0.24s ease;
}
.earlier-enter-from,
.later-leave-to {
  opacity: 0;
  transform: translateX(-40px);
}
.later-enter-from,
.earlier-leave-to {
  opacity: 0;
  transform: translateX(40px);
}
.side.annual {
  display: flex;
  flex-direction: column;
}
.distribution {
  height: 288px;
  display: grid;
  align-content: space-evenly;
  margin-bottom: 18px;
  border-bottom: 1px solid var(--rule);
}
.distribution button {
  display: grid;
  align-items: center;
  grid-template-columns: 1fr auto 82px;
  row-gap: 12px;
}
.distribution b {
  text-align: right;
  font-size: 31px;
}
.distribution .track {
  grid-column: 1/-1;
  height: 12px;
}
.top {
  margin-top: 22px;
}
.prior {
  margin-top: auto;
  padding-top: 24px;
  border-top: 1px solid var(--rule);
}
.note {
  color: var(--quiet);
  font-size: 23px;
  gap: 45px;
}
.note button:first-of-type:not(:first-child),
.note.overview span {
  margin-left: auto;
}
.state-dot {
  display: inline-block;
  width: 12px;
  height: 12px;
  margin-right: 12px;
  border-radius: 50%;
  background: #0d9488;
}
.note button:nth-child(2) .state-dot {
  background: #d99b39;
}
.note button:nth-child(3) .state-dot {
  background: #94a3b8;
}
.note button:nth-child(4) .state-dot {
  background: #d26332;
}
.note b {
  color: #213d5e;
}
@media (prefers-reduced-motion: reduce) {
  .year {
    transition: none !important;
  }
}
</style>
