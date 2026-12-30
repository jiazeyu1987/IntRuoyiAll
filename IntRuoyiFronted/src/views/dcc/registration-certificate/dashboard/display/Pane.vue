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
        v-for="m in stats.metrics"
        :key="m.label"
        :disabled="!m.items.length"
        @click="detail(m.label, m.items)"
      >
        <span>{{ m.label }}</span>
        <strong :key="m.value">{{ m.value }}</strong>
      </button>
    </template>
    <template v-else-if="part === 'main' && settings.page === 'overview'">
      <div class="atlas">
        <img :src="land" alt="注册市场分布示意图" />
        <div v-for="area in stats.areas" :key="area.key" class="marker" :class="area.key">
          <i></i>
          <button @click="detail(area.name, area.items)">
            <span>{{ area.name }}</span
            ><strong>{{ area.items.length }}</strong>
          </button>
        </div>
      </div>
      <div class="map-key">
        <button
          v-for="area in stats.areas"
          :key="area.key"
          @click="detail(area.name + ' · 有效', area.valid)"
        >
          <span>{{ area.name }}</span
          ><strong>{{ percent(area.valid.length, area.items.length) }}</strong>
          <small>有效 {{ area.valid.length }} / {{ area.items.length }}</small>
          <div class="track"
            ><i :style="{ width: percent(area.valid.length, area.items.length) }"></i
          ></div>
        </button>
      </div>
    </template>
    <template v-else-if="part === 'side' && settings.page === 'overview'">
      <h2>{{ title }}<small>累计 · 项</small></h2>
      <div class="categories">
        <div v-for="area in stats.areas" :key="area.key">
          <button class="area-name" @click="detail(area.name, area.items)"
            >{{ area.name }}<b>{{ area.items.length }}</b></button
          >
          <button
            v-for="group in area.categories"
            :key="group.name"
            class="class-row"
            @click="detail(area.name + ' · ' + group.name, group.items)"
          >
            <span>{{ group.name }}</span>
            <div class="track"
              ><i :style="{ width: percent(group.items.length, maxClass) }"></i
            ></div>
            <b>{{ group.items.length }}</b>
          </button>
        </div>
      </div>
    </template>
    <template v-else-if="part === 'main' && settings.page === 'companies'">
      <h2
        >{{ title
        }}<small>{{ dimensions[settings.dim] }}　{{ rankPage + 1 }} / {{ pageCount }}</small></h2
      >
      <div class="legend"
        ><span v-for="area in stats.areas" :key="area.key"
          ><i :style="{ background: area.color }"></i>{{ area.name }}</span
        ></div
      >
      <div class="ranklist" :key="rankPage">
        <div v-for="(company, i) in companyRows" :key="i" class="rankrow">
          <b>{{ String(i + 1 + rankPage * 5).padStart(2, '0') }}</b>
          <div>
            <button class="name" @click="detail(company.name, company.cells[0])">{{
              company.name
            }}</button>
            <div class="bars">
              <button
                v-for="(area, j) in stats.areas"
                :key="area.key"
                :style="{
                  width: percent(company.cells[j + 1].length, rankMax),
                  background: area.color
                }"
                :aria-label="company.name + ' ' + area.name + ' ' + company.cells[j + 1].length"
                :title="area.name + ' ' + company.cells[j + 1].length"
                @click="detail(company.name + ' · ' + area.name, company.cells[j + 1])"
                ><span v-if="company.cells[j + 1].length / rankMax > 0.07">{{
                  company.cells[j + 1].length
                }}</span></button
              >
            </div>
          </div>
          <button class="volume" @click="detail(company.name, company.cells[0])">{{
            company.cells[0].length
          }}</button>
        </div>
        <p v-if="!companyRows.length">没有已填写的{{ dimensions[settings.dim] }}</p>
      </div>
    </template>
    <template v-else-if="part === 'main'">
      <h2>{{ title }}<small>首次获证 · 项</small></h2>
      <div class="legend"
        ><span v-for="area in stats.areas" :key="area.key"
          ><i :style="{ background: area.color }"></i>{{ area.name }}</span
        ></div
      >
      <div class="years">
        <div v-for="year in stats.years" :key="year.name" class="year">
          <div class="column">
            <button class="total" @click="detail(year.name + ' 年首次获证', year.cells[0])">{{
              year.cells[0].length
            }}</button>
            <button
              v-for="j in [2, 1, 0]"
              :key="j"
              :style="{
                height: percent(year.cells[j + 2].length, stats.peak || 1),
                background: palette[j]
              }"
              :aria-label="year.name + stats.areas[j].name + ' ' + year.cells[j + 2].length"
              @click="detail(year.name + ' · ' + stats.areas[j].name, year.cells[j + 2])"
            ></button>
          </div>
          <span>{{ year.name }}</span>
        </div>
      </div>
      <h3>整证撤销 <small>项</small></h3>
      <div class="years revoked">
        <div v-for="year in stats.years" :key="year.name" class="year">
          <button class="column" @click="detail(year.name + ' 年整证撤销', year.cells[1])">
            <b>{{ year.cells[1].length }}</b>
            <i :style="{ height: percent(year.cells[1].length, maxVoid) }"></i>
          </button>
          <span>{{ year.name }}</span>
        </div>
      </div>
    </template>
    <template v-else-if="part === 'side'">
      <h2>{{ title }}<small>项</small></h2>
      <div class="distribution">
        <div class="ring" :style="{ background: gradient }"
          ><div
            ><strong>{{ marketTotal }}</strong
            >{{ settings.page === 'annual' ? '首次获证' : '累计证照' }}</div
          ></div
        >
        <div>
          <button v-for="a of stats.areas" :key="a.key" @click="detail(a.name, a.items)">
            <i :style="{ background: a.color }"></i>{{ a.name }} <b>{{ a.items.length }}</b>
          </button>
        </div>
      </div>
      <template v-if="settings.page === 'annual'">
        <h3>新增持证主体 <small>前五名</small></h3>
        <button
          v-for="(row, i) of stats.top"
          :key="i"
          class="top"
          @click="detail(row.name, row.cells[0])"
        >
          <span>{{ row.name }}</span
          ><b>{{ row.cells[0].length }}</b>
        </button>
        <p v-if="!stats.top.length">没有已填写的持证主体</p>
      </template>
      <template v-else>
        <h3>{{ dimensions[settings.dim] }}填写情况</h3>
        <div class="coverage">
          <strong>{{ percent(stats.all.length - stats.missing.length, stats.all.length) }}</strong>
          <span>已填写占比</span>
        </div>
        <div class="track"
          ><i
            :style="{ width: percent(stats.all.length - stats.missing.length, stats.all.length) }"
          ></i
        ></div>
        <button class="missing" @click="detail('未填写' + dimensions[settings.dim], stats.missing)"
          >未填写{{ dimensions[settings.dim] }} <b>{{ stats.missing.length }} 项</b></button
        >
      </template>
    </template>
    <template v-else-if="settings.page === 'annual'">
      <span>变更和延续不计新增。缺少日期的记录不计入年度。</span>
      <button @click="detail('缺获证日期', stats.series.missingIssue)"
        >缺获证日期 {{ stats.series.missingIssue.length }}</button
      >
      <button @click="detail('缺撤销日期', stats.series.missingVoid)"
        >缺撤销日期 {{ stats.series.missingVoid.length }}</button
      >
      <button @click="detail('新增中未填持证主体', stats.missingHolder)"
        >新增中未填持证主体 {{ stats.missingHolder.length }}</button
      >
    </template>
    <template v-else>
      <span>{{
        settings.page === 'overview'
          ? '含国内一类备案与 FDA 豁免。各分类独立去重。'
          : '未填写项计入累计，不参与排名。各分组独立去重。'
      }}</span>
      <span
        >{{ settings.page === 'overview' ? '地图仅表示注册市场' : '按累计证照数量排序' }}　 /　
        单位：项</span
      >
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { dimensions, palette, percent, sheets, type Settings, type summarize } from './model'
import type { Entry } from '../report'
import { markets } from '../report'
import logo from '../../../../../assets/imgs/sidebar-brand-logo.png'
import land from './land.svg?url'

const props = defineProps<{
  settings: Settings
  stats: ReturnType<typeof summarize>
  title: string
  part: string
  updated: string
  offset?: number
  accent?: string
}>()
const emit = defineEmits<{ (e: 'detail', name: string, items: Entry[]): void }>()
function detail(name: string, items: Entry[]) {
  if (items.length) emit('detail', name, items)
}
const context = computed(() => {
  const { page, market, dim } = props.settings
  const years = props.stats.years
  if (page === 'annual')
    return years.length === 1
      ? years[0].name + ' 年'
      : years[0].name + ' — ' + years[years.length - 1].name
  return (
    (page === 'companies' ? dimensions[dim] : market ? markets[market] : '全部市场') + '　/　累计'
  )
})
const maxClass = computed(() =>
  Math.max(1, ...props.stats.areas.flatMap((a) => a.categories.map((c) => c.items.length)))
)
const maxVoid = computed(() => Math.max(1, ...props.stats.years.map((y) => y.cells[1].length)))
const pageCount = computed(() => Math.max(1, Math.ceil(props.stats.ranked.length / 5)))
const rankPage = computed(() => (props.offset || 0) % pageCount.value)
const companyRows = computed(() =>
  props.stats.ranked.slice(rankPage.value * 5, rankPage.value * 5 + 5)
)
const rankMax = computed(() =>
  Math.max(1, ...props.stats.ranked.map((r) => r.cells.slice(1).reduce((s, c) => s + c.length, 0)))
)
const marketTotal = computed(() => props.stats.areas.reduce((s, a) => s + a.items.length, 0))
const gradient = computed(() => {
  if (!marketTotal.value) return '#e1edf9'
  let count = 0
  return (
    'conic-gradient(' +
    props.stats.areas
      .map((a) => {
        const from = count
        count += a.items.length
        return (
          a.color +
          ' ' +
          (100 * from) / marketTotal.value +
          '% ' +
          (100 * count) / marketTotal.value +
          '%'
        )
      })
      .join(',') +
    ')'
  )
})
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
  padding: 0 56px;
  border-bottom: 2px solid var(--rule);
  gap: 24px;
}
.header img {
  width: 72px;
  height: 72px;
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
.metrics {
  display: flex;
  align-items: center;
}
.metrics button {
  flex: 1;
  display: grid;
  gap: 6px;
  padding-left: 52px;
  border-left: 2px solid #cedeee;
  color: var(--quiet);
  font-size: 27px;
}
.metrics button:first-child {
  padding-left: 4px;
  border: 0;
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
  background: #fff;
  border-radius: 16px;
  padding: 32px 38px;
}
h2,
h3,
.area-name,
.class-row,
.top,
.missing {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}
h2 {
  font-size: 32px;
}
h3 {
  font-size: 27px;
  border-top: 2px solid var(--rule);
  padding-top: 22px;
  margin-bottom: 12px;
}
.main.overview {
  background: linear-gradient(180deg, #fcfdff, #e6f3ff 79%, white 79%);
  padding: 0;
}
.atlas {
  height: 536px;
  position: relative;
}
.atlas img {
  position: absolute;
  inset: 16px 20px;
  width: 1136px;
  height: 510px;
}
.marker {
  position: absolute;
  display: flex;
  justify-content: center;
}
.marker.FDA {
  left: 25%;
  top: 31%;
}
.marker.DOMESTIC {
  left: 78%;
  top: 35%;
}
.marker.CE {
  left: 53%;
  top: 26%;
}
.marker i {
  position: absolute;
  width: 24px;
  height: 24px;
  border: 4px solid white;
  border-radius: 50%;
  background: var(--accent);
  box-shadow: 0 0 0 10px #1569e334;
  z-index: 1;
}
.marker:before {
  content: '';
  height: 69px;
  width: 2px;
  background: #195192;
  position: absolute;
  top: 10px;
}
.marker button {
  position: absolute;
  top: 74px;
  display: flex;
  align-items: center;
  justify-content: space-around;
  gap: 16px;
  padding: 12px 22px;
  color: white;
  background: var(--accent);
  font-weight: 600;
  border-radius: 8px;
  white-space: nowrap;
  box-shadow: 0 5px 18px #14468721;
}
.marker button:hover {
  color: white;
  background: #003e97;
}
.marker strong {
  font-size: 42px;
}
.map-key {
  display: flex;
  background: white;
  padding: 24px 0;
}
.map-key button {
  flex: 1;
  display: grid;
  grid-template-columns: 1fr auto;
  align-items: center;
  padding: 0 36px;
  row-gap: 2px;
  border-right: 2px solid var(--rule);
}
.map-key strong {
  font-size: 37px;
  color: var(--accent);
}
.map-key small,
.map-key .track {
  grid-column: 1/-1;
}
.track {
  height: 10px;
  background: #e6eff9;
  overflow: hidden;
  border-radius: 3px;
}
.track i {
  display: block;
  height: 100%;
  background: var(--accent);
  border-radius: 3px;
}
.map-key .track {
  margin-top: 12px;
}
.categories {
  max-height: 581px;
  overflow: auto;
}
.area-name {
  color: var(--accent);
  font-size: 25px;
  font-weight: 600;
  padding: 14px 0 6px;
}
.class-row {
  height: 36px;
  gap: 14px;
  font-size: 23px;
}
.class-row span {
  width: 148px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.class-row .track {
  flex: 1;
  height: 12px;
}
.class-row b {
  width: 52px;
  text-align: right;
}
.legend {
  display: flex;
  gap: 34px;
  color: var(--quiet);
  margin: 22px 0;
  font-size: 23px;
}
.legend i,
.distribution i {
  width: 15px;
  height: 15px;
  display: inline-block;
  margin-right: 10px;
  border-radius: 3px;
}
.rankrow {
  display: grid;
  grid-template-columns: 72px 1fr 110px;
  align-items: center;
  height: 106px;
}
.rankrow > b {
  font-size: 30px;
  color: var(--quiet);
}
.rankrow:nth-child(-n + 3) > b {
  color: var(--accent);
}
.name {
  font-weight: 600;
  font-size: 27px;
  max-height: 66px;
  overflow: hidden;
  overflow-wrap: anywhere;
}
.volume {
  font-size: 43px;
  text-align: right;
  font-weight: 600;
}
.bars {
  height: 30px;
  display: flex;
  border-radius: 3px;
  margin-top: 11px;
  background: #eff5fb;
  overflow: hidden;
}
.bars button {
  min-width: 0;
  color: white;
  text-align: center;
  font: bold 22px/30px Arial;
}
.bars button:last-child {
  color: #092d53;
}
.distribution {
  height: 265px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.distribution button {
  display: flex;
  align-items: center;
  width: 250px;
  gap: 6px;
  height: 60px;
  font-size: 25px;
}
.distribution b {
  margin-left: auto;
  font-size: 32px;
}
.ring {
  width: 214px;
  height: 214px;
  display: grid;
  place-items: center;
  border-radius: 50%;
}
.ring div {
  width: 154px;
  height: 154px;
  border-radius: 50%;
  background: white;
  display: grid;
  place-content: center;
  text-align: center;
  font-size: 21px;
  color: var(--quiet);
}
.ring strong {
  font-size: 48px;
  color: #102d51;
}
.coverage {
  margin: 26px 0 10px;
  display: flex;
  align-items: baseline;
  gap: 18px;
  color: var(--quiet);
}
.coverage strong {
  color: var(--accent);
  font-size: 65px;
}
.missing {
  margin-top: 36px;
}
.missing b {
  color: #a85512;
}
.top {
  font-size: 23px;
  height: 48px;
  gap: 15px;
}
.top span {
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}
.years {
  display: flex;
  height: 311px;
  align-items: end;
  overflow-x: auto;
  background: repeating-linear-gradient(to top, transparent 0 79px, #e1ebf4 79px 80px);
  background-position: 0 -45px;
}
.year {
  flex: 1;
  min-width: 60px;
  text-align: center;
}
.year span {
  display: block;
  height: 45px;
  padding-top: 12px;
  border-top: 2px solid #cadbea;
  font-size: 24px;
}
.column {
  margin: auto;
  width: 54%;
  max-width: 116px;
  height: 210px;
  display: flex;
  flex-direction: column;
  align-items: stretch;
  justify-content: flex-end;
}
.column > * {
  flex-shrink: 0;
  display: block;
}
.column .total,
.column b {
  text-align: center;
  font:
    bold 34px/1.4 Arial,
    sans-serif;
  color: var(--accent);
}
.main h3 {
  margin-top: 15px;
  margin-bottom: 0;
  padding-top: 12px;
}
.revoked {
  height: 141px;
  background: none;
}
.revoked .column {
  height: 57px;
}
.revoked i {
  background: #d87438;
}
.revoked b {
  color: #b44d14;
  font-size: 29px;
}
.note {
  display: flex;
  align-items: center;
  gap: 36px;
  font-size: 22px;
  color: var(--quiet);
}
.note span:first-child {
  margin-right: auto;
}
@media (prefers-reduced-motion: no-preference) {
  .marker,
  .ranklist,
  .metrics strong {
    animation: appear 0.44s ease-out both;
  }
  .marker.CE {
    animation-delay: 0.12s;
  }
  .marker.DOMESTIC {
    animation-delay: 0.24s;
  }
  .bars,
  .track i {
    transform-origin: left;
    animation: grow 0.58s cubic-bezier(0.2, 0.65, 0.25, 1) both;
  }
  .years .column {
    transform-origin: bottom;
    animation: rise 0.5s ease-out both;
  }
  @keyframes appear {
    from {
      opacity: 0;
      translate: 0 5px;
    }
  }
  @keyframes grow {
    from {
      transform: scaleX(0);
    }
  }
  @keyframes rise {
    from {
      opacity: 0.1;
      translate: 0 10px;
    }
  }
}
</style>
