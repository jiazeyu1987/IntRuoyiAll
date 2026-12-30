<template>
  <section
    class="board"
    :class="tab"
    aria-label="注册证看板"
    :style="{
      '--heading': jimu.heading,
      '--blue': templates.overview.banner,
      '--banner': design.banner,
      '--cols': design.columns,
      '--rows': gridRows
    }"
  >
    <header>
      <h1><Icon icon="ep:data-analysis" :size="24" />注册证看板</h1>
      <nav>
        <button
          v-for="(name, key) in tabs"
          :key="key"
          :aria-pressed="tab === key"
          @click="tab = key"
          >{{ name }}</button
        >
      </nav>
      <div class="tools">
        <el-button v-if="data" size="small" type="primary" @click="display = tab"
          >大屏展示</el-button
        >
        <small v-if="updated">更新于 {{ updated }} · 每分钟刷新</small>
        <el-button size="small" :loading="loading" @click="refresh"
          ><Icon icon="ep:refresh" />刷新</el-button
        >
      </div>
    </header>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-else-if="data">
      <div class="filters">
        <div class="tools" v-if="tab === 'overview'">
          <button
            v-for="card in cards"
            :key="card.key"
            :aria-pressed="market === card.key"
            @click="market = card.key"
            >{{ card.name }} <b>{{ card.items.length }}</b></button
          >
        </div>
        <div class="tools" v-else-if="tab === 'companies'">
          <el-radio-group v-model="dimension">
            <el-radio-button value="holder">持证人</el-radio-button>
            <el-radio-button value="company">产品归属</el-radio-button>
          </el-radio-group>
          <span class="basis">{{
            dimension === 'holder'
              ? '按证照持证人全称匹配集团公司'
              : '按产品归属公司编号匹配集团公司'
          }}</span>
        </div>
        <div v-else class="tools">
          <button
            v-for="n in [5, 10]"
            :key="n"
            :aria-pressed="start === data.year - n + 1 && end === data.year"
            @click="setPeriod(n, data.year)"
            >近{{ n }}年</button
          >
          <el-select v-model="start" aria-label="起始年度" style="width: 120px">
            <el-option v-for="y in years" :key="y" :value="y" :disabled="y > end" />
          </el-select>
          至
          <el-select v-model="end" aria-label="结束年度" style="width: 120px">
            <el-option v-for="y in years" :key="y" :value="y" :disabled="y < start" />
          </el-select>
          <el-button
            v-if="series.missingIssue.length"
            link
            type="warning"
            @click="show('未填写获证日期', series.missingIssue)"
          >
            未填写获证日期 {{ series.missingIssue.length }}
          </el-button>
          <el-button
            v-if="series.missingVoid.length"
            link
            type="warning"
            @click="show('未填写整证撤销日期', series.missingVoid)"
          >
            未填写整证撤销日期 {{ series.missingVoid.length }}
          </el-button>
        </div>

        <el-popover title="统计口径" :content="note" :width="330" trigger="click">
          <template #reference
            ><button class="help"><Icon icon="ep:info-filled" /> 统计口径</button></template
          >
        </el-popover>
      </div>
      <div class="layout" :key="tab" :data-template="design.source">
        <template v-if="tab === 'companies'">
          <article class="area-summary" :style="panel('summary')">
            <div class="summary">
              <button
                v-for="(list, i) in breakdown.matched"
                :key="i"
                :disabled="!list.length"
                @click="show(dimensions[dimension] + ' · ' + labels[i], list)"
              >
                {{ i === 0 ? '集团公司证照小计' : labels[i] }}<strong>{{ list.length }}</strong>
              </button>
            </div>
          </article>
          <article class="area-ranking" :style="panel('ranking')">
            <h2>未归入集团公司</h2>
            <div class="exceptions">
              <button
                class="separate"
                :disabled="!breakdown.separate.length"
                @click="show('单列证照', breakdown.separate)"
                >单列证照<b>{{ breakdown.separate.length }}</b></button
              >
              <button
                v-for="row in breakdown.exceptions"
                :key="row.name"
                @click="show(row.name, row.cells[0])"
                >{{ row.name }}<b>{{ row.cells[0].length }}</b></button
              >
              <small
                >单列证照不计入集团公司小计。各组独立去重，同一证照跨公司时，小计只计一次。</small
              >
            </div>
          </article>
        </template>
        <template v-else>
          <article class="area-summary" :style="panel('summary')">
            <h2 v-if="tab === 'overview'">{{ scope }} · 概览</h2>
            <div class="summary">
              <button
                v-for="(list, i) in metrics"
                :key="i"
                :style="{ backgroundColor: design.metrics[i] }"
                :disabled="!list.length"
                @click="show(metricNames[i], list)"
              >
                {{ metricNames[i] }}<strong>{{ list.length }}</strong>
                <small v-if="annual">{{ start === end ? start : start + ' — ' + end }} 年</small>
              </button>
              <div v-if="annual" class="peak"
                >新增最多的年度<strong>{{ peakYear }}</strong
                ><small>{{ peakCount ? '新增 ' + peakCount + ' 张' : '无新增' }}</small></div
              >
            </div>
            <div class="breakdown" v-if="tab === 'overview'">
              <button
                v-for="(list, i) in distribution"
                :key="i"
                :disabled="!list.length"
                @click="show(distributionNames[i], list)"
              >
                <i :style="{ background: palette[i] }"></i>{{ distributionNames[i] }}
                <b>{{ list.length }}</b>
              </button>
            </div>
          </article>
          <article class="area-bars" :style="panel('bars')">
            <h2>{{ title }}</h2>
            <DashboardChart
              v-if="rows.length"
              :label="title"
              :option="bars"
              class="full"
              @select="selectBar"
            />
            <div v-else class="empty">暂无正式证照</div>
          </article>
          <article class="area-ring" :style="panel('ring')">
            <h2>{{ annual ? '新增证照市场占比' : '证照状态占比' }}</h2>
            <div class="donut" v-if="totals[0].length">
              <DashboardChart
                label="证照构成"
                :option="ring"
                class="circle"
                @select="(i) => show(ringNames[i], ringItems[i])"
              />
              <div class="percent"
                ><b>{{ Math.round((ringItems[leading].length * 100) / totals[0].length) }}%</b
                >{{ ringNames[leading] }}</div
              >
            </div>
            <div v-else class="empty">暂无{{ annual ? '新增' : '' }}证照</div>
            <div class="legend">
              <button
                v-for="(list, i) in ringItems"
                :key="i"
                :disabled="!list.length"
                @click="show(ringNames[i], list)"
                ><i :style="{ background: palette[i] }"></i>{{ ringNames[i] }}
                {{ list.length }}</button
              >
            </div>
          </article>
          <article class="area-trend" :style="panel('trend')">
            <h2>{{ annual ? '获证与整证撤销趋势' : '近五年获证与撤销' }}</h2>
            <DashboardChart label="年度趋势" class="full" :option="trend" @select="selectTrend" />
          </article>
        </template>
        <article class="area-table" :style="panel('table')">
          <h2>{{
            annual
              ? '年度明细 · 按市场拆分新增'
              : tab === 'companies'
                ? '按' + dimensions[dimension] + '统计 · 集团公司 ' + rows.length + ' 家'
                : firstColumn + '统计明细'
          }}</h2>
          <div class="table-wrap">
            <table>
              <thead
                ><tr
                  ><th>{{ firstColumn }}</th
                  ><th v-for="(label, i) in labels" :key="label" :title="label"
                    ><i
                      v-if="tab === 'companies' && i >= 1 && i <= 3"
                      class="market-key"
                      :style="{ background: marketColors[i - 1] }"
                    ></i
                    >{{ annual ? ['新增', '撤销', '国内', 'CE', 'FDA'][i] : label }}</th
                  ></tr
                ></thead
              >
              <tbody>
                <tr v-if="tab === 'companies' && !rows.length"
                  ><td colspan="6">集团名册暂无启用公司</td></tr
                >
                <tr v-for="(row, index) in rows" :key="index">
                  <td>{{ row.name }}</td>
                  <td v-for="(items, i) in row.cells" :key="i">
                    <div v-if="tab === 'companies' && i === 0" class="meter"
                      ><i
                        v-for="j in [1, 2, 3]"
                        :key="j"
                        :style="{
                          background: marketColors[j - 1],
                          width: (100 * row.cells[j].length) / (peakCount || 1) + '%'
                        }"
                      ></i
                    ></div>
                    <button
                      :disabled="!items.length"
                      @click="show(row.name + ' · ' + labels[i], items)"
                      >{{ items.length }}</button
                    >
                  </td>
                </tr>
              </tbody>
              <tfoot
                ><tr
                  ><td>{{ tab === 'companies' ? '集团公司小计' : '合计' }}</td
                  ><td v-for="(items, i) in totals" :key="i">
                    <button
                      :disabled="!items.length"
                      @click="
                        show(
                          (tab === 'companies' ? '集团公司小计' : '合计') + ' · ' + labels[i],
                          items
                        )
                      "
                      >{{ items.length }}</button
                    >
                  </td></tr
                ></tfoot
              >
            </table>
          </div>
        </article>
        <article v-if="tab !== 'companies'" class="area-ranking" :style="panel('ranking')">
          <template v-if="annual">
            <h2>区间新增与撤销</h2>
            <div class="compare">
              <div><span>市场</span><span>新增</span><span>整证撤销</span></div>
              <div v-for="(name, i) in marketNames" :key="name"
                ><span>{{ name }}</span>
                <button
                  :disabled="!distribution[i].length"
                  @click="show(name + ' · 新增', distribution[i])"
                  >{{ distribution[i].length }}</button
                >
                <button
                  :disabled="!revokedMarkets[i].length"
                  @click="show(name + ' · 整证撤销', revokedMarkets[i])"
                  >{{ revokedMarkets[i].length }}</button
                >
              </div>
              <small>新增按首次获证年统计，撤销按整证撤销年统计。</small>
            </div>
          </template>
          <template v-else>
            <h2>持证人 · 前五</h2>
            <div v-if="ranking.length" class="rank">
              <button
                v-for="(row, i) in ranking"
                :key="i"
                :title="row.name"
                @click="show(row.name, row.cells[0])"
              >
                <em>{{ i + 1 }}</em
                ><span>{{ row.name }}</span
                ><b>{{ row.cells[0].length }}</b>
                <div
                  ><i
                    :style="{
                      width: (100 * row.cells[0].length) / ranking[0].cells[0].length + '%'
                    }"
                  ></i
                ></div>
              </button>
            </div>
            <div v-else class="empty">暂无可排名数据</div>
            <button
              v-if="missingNames.length"
              class="missing"
              @click="show(missingTitle, missingNames)"
              >{{ missingTitle }} {{ missingNames.length }} 张 ›</button
            >
          </template>
        </article>
        <article v-if="annual" class="area-revoked" :style="panel('revoked')">
          <h2>整证撤销市场占比</h2>
          <div v-if="totals[1].length" class="donut">
            <DashboardChart
              label="整证撤销构成"
              class="circle"
              :option="voidRing"
              @select="(i) => show(marketNames[i] + ' · 整证撤销', revokedMarkets[i])"
            />
            <div class="percent"
              ><b>{{ totals[1].length }}</b
              >整证撤销</div
            >
          </div>
          <div v-else class="empty">所选年度无整证撤销</div>
          <div class="legend">
            <button
              v-for="(list, i) in revokedMarkets"
              :key="i"
              :disabled="!list.length"
              @click="show(marketNames[i] + ' · 整证撤销', list)"
            >
              <i :style="{ background: palette[i] }"></i>{{ marketNames[i] }} {{ list.length }}
            </button>
          </div>
        </article>
      </div>
      <p>正式注册证与备案凭证 · 含失效及撤销　｜　点击图表或数字查看明细</p>
    </template>
    <el-skeleton v-else :rows="10" animated />
    <Show
      v-if="display && data"
      :report="data"
      :updated="updated"
      :initial="display"
      :dimension="dimension"
      :start="start"
      :end="end"
      :market="market"
      :rotate="route.query.rotate === '1'"
      @leave="leaveDisplay"
    />
    <el-drawer v-model="open" :title="detailTitle" size="82%" destroy-on-close>
      <el-table :data="details" height="100%" stripe>
        <el-table-column label="类型" width="115"
          ><template #default="{ row }">{{
            markets[row.kind as Market]
          }}</template></el-table-column
        >
        <el-table-column prop="product" label="产品名称" min-width="180" />
        <el-table-column prop="number" label="证件或列名编号" min-width="175" />
        <el-table-column prop="holder" label="持证主体" min-width="110" />
        <el-table-column prop="company" label="产品归属" min-width="120" />
        <el-table-column prop="owner" label="数据所属公司" min-width="120" />
        <el-table-column prop="state" label="状态" width="70" />
        <el-table-column prop="issued" label="获证日期" width="120" />
        <el-table-column prop="revoked" label="整证撤销日期" width="125" />
      </el-table>
    </el-drawer>
  </section>
</template>

<script setup lang="ts">
import type { EChartsOption } from 'echarts'
import Show from './display/Show.vue'
import {
  sheets,
  dimensions,
  palette as marketColors,
  type ViewSelection,
  type Page
} from './display/model'
import DashboardChart from './DashboardChart.vue'
import templates from './templates.json'
import jimu from './jimu.json'
import request from '@/config/axios'
import {
  byCompany,
  companyBreakdown,
  companyColumns,
  categories,
  kinds,
  markets,
  split,
  states,
  timeline,
  unique,
  type Entry,
  type Report,
  type Dimension,
  type Market
} from './report'

defineOptions({ name: 'RegistrationDashboard' })
const tabs = { overview: '集团证照总览', companies: '公司证照统计', annual: '年度获证与撤销' }
const tab = ref<keyof typeof tabs>('overview')
const route = useRoute()
const router = useRouter()
const display = ref<Page>()
watch(
  () => route.query.display,
  (value) => {
    display.value = sheets.find((p) => p === value)
  },
  { immediate: true }
)
function leaveDisplay(selection: ViewSelection) {
  tab.value = selection.page
  dimension.value = selection.dim
  start.value = selection.from
  end.value = selection.until
  market.value = selection.market
  display.value = undefined
  if (route.query.display) {
    const query = { ...route.query }
    delete query.display
    delete query.rotate
    router.replace({ query })
  }
}
const annual = computed(() => tab.value === 'annual')
const dimension = ref<Dimension>('holder')
const market = ref<Market | 'ALL'>('ALL')
const data = shallowRef<Report>()
const entries = computed(() => data.value?.entries || [])
const loading = ref(false)
const updated = ref('')
const error = ref('')
const start = ref(0)
const end = ref(0)
function setPeriod(n: number, year: number) {
  end.value = year
  start.value = year - n + 1
}
const cards = computed(() => [
  { key: 'ALL' as const, name: '累计证照', items: unique(entries.value) },
  ...kinds.map((key) => ({
    key,
    name: markets[key],
    items: unique(entries.value.filter((row) => row.kind === key))
  }))
])
const series = computed(() => timeline(entries.value))
const years = computed(() => {
  if (!data.value) return []
  const from = Math.min(data.value.year - 9, ...series.value.years)
  const until = Math.max(data.value.year, ...series.value.years)
  return Array.from({ length: until - from + 1 }, (_, i) => from + i)
})
const title = computed(() => (annual.value ? '分市场年度新增' : '注册分类与状态'))
const firstColumn = computed(() =>
  tab.value === 'annual' ? '年度' : tab.value === 'companies' ? '集团公司' : '注册分类'
)
const labels = computed(() =>
  tab.value === 'annual'
    ? ['新增', '整证撤销', '国内新增', 'CE 新增', 'FDA 新增']
    : tab.value === 'companies'
      ? companyColumns
      : ['累计', ...states]
)
const chartLabels = computed(() => (tab.value === 'overview' ? labels.value.slice(1) : marketNames))
const note = computed(() =>
  tab.value === 'annual'
    ? '新增按首次获证统计，一类备案和 FDA 非豁免取批准日期，豁免取列名日期。撤销只计整证撤销事件，缺日期不计入年度。'
    : tab.value === 'companies'
      ? '按启用公司名册统计。持证人按名称唯一匹配，产品归属按公司编号匹配。小计只含匹配到集团公司的证照，跨公司重合的证照只计一次。'
      : '点击市场筛选。CE 按产品名、商品名和证号集合去重，FDA 按 K/P 号去重，豁免按英文名、产品代码和列名编号去重。跨分类合计只计一次。'
)
const breakdown = computed(() => companyBreakdown(data.value!, dimension.value))
const rows = computed(() => {
  if (tab.value === 'annual')
    return years.value.filter((y) => y >= start.value && y <= end.value).map(series.value.year)
  if (tab.value === 'companies') return breakdown.value.companies
  return kinds
    .filter((k) => market.value === 'ALL' || k === market.value)
    .flatMap((k) => {
      const items = entries.value.filter((row) => row.kind === k)
      const category = (row: Entry) => row.category || '未分类'
      return Array.from(new Set([...categories[k], ...items.map(category)]), (label) => ({
        name: markets[k] + ' · ' + label,
        cells: split(items.filter((row) => category(row) === label))
      }))
    })
})
const totals = computed(() => {
  if (tab.value === 'overview') return split(rows.value.flatMap((row) => row.cells[0]))
  if (tab.value === 'companies') return breakdown.value.matched
  return labels.value.map((_, i) => rows.value.flatMap((row) => row.cells[i]))
})

// 总览取自积木 BI 导出配置。公司、年度取自对应模板预览的 24 列网格，合并同一区域的标题和内容。
const design = computed(() => templates[tab.value])
const gridRows = computed(() =>
  Math.max(...Object.values(design.value.panels).map((p) => p.y + p.h))
)
type Panel = keyof typeof templates.overview.panels | 'revoked'
function panel(key: Panel) {
  const panels: Partial<Record<Panel, typeof templates.overview.panels.ring>> = design.value.panels
  const { x, y, w, h } = panels[key]!
  return { gridColumn: x + 1 + ' / span ' + w, gridRow: y + 1 + ' / span ' + h }
}
const palette = [templates.overview.banner, '#34b8a4', '#ffb344', '#ed7179']
const scope = computed(() => (market.value === 'ALL' ? '集团' : markets[market.value]))
const selected = computed(() =>
  tab.value === 'overview' && market.value !== 'ALL'
    ? entries.value.filter((e) => e.kind === market.value)
    : entries.value
)
const stats = computed(() => split(selected.value))
const metricNames = computed(() =>
  annual.value ? ['新增证照', '整证撤销'] : ['累计证照', '有效证照']
)
const metrics = computed(() => (annual.value ? totals.value : stats.value).slice(0, 2))
const peakCount = computed(() => Math.max(0, ...rows.value.map((r) => r.cells[0].length)))
const peakYear = computed(() => {
  if (!peakCount.value) return '—'
  const best = rows.value.filter((r) => r.cells[0].length === peakCount.value)
  return best.length === 1 ? best[0].name : best.length + ' 年并列'
})
const marketNames = Object.values(markets)
const distributionNames = computed(() =>
  annual.value ? ['国内新增', 'CE 新增', 'FDA 新增'] : marketNames
)
const distribution = computed(() =>
  annual.value
    ? totals.value.slice(2)
    : kinds.map((k) => stats.value[0].filter((e) => e.kind === k))
)
const ringItems = computed(() => (annual.value ? distribution.value : stats.value.slice(1)))
const ringNames = computed(() => (annual.value ? marketNames : [...states]))
const leading = computed(() =>
  ringItems.value.reduce((best, a, i) => (a.length > ringItems.value[best].length ? i : best), 0)
)
const hasName = (entry: Entry) => Boolean(entry.holder?.trim())
const missingNames = computed(() =>
  unique(selected.value.filter((row) => row.holderRequired !== false && !hasName(row)))
)
const missingTitle = '未填写持证人'
const ranking = computed(() => byCompany(selected.value.filter(hasName), 'holder').slice(0, 5))
const revokedMarkets = computed(() => kinds.map((k) => totals.value[1].filter((e) => e.kind === k)))
const ring = computed(() => makeRing(ringItems.value, ringNames.value))
const voidRing = computed(() => makeRing(revokedMarkets.value, marketNames))
function makeRing(items: Entry[][], names: string[]): EChartsOption {
  return {
    color: palette,
    tooltip: {
      ...jimu.JRing.tooltip,
      trigger: 'item',
      confine: true,
      formatter: '{b}  {c}  ({d}%)'
    },
    series: [
      {
        type: 'pie',
        radius: jimu.JRing.radius,
        label: { show: false },
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        data: items.map((list, i) => ({ name: names[i], value: list.length }))
      }
    ]
  }
}
const legend = {
  top: 9,
  itemWidth: 12,
  itemHeight: 8,
  textStyle: { color: '#536783', fontSize: 11 }
}
const bars = computed<EChartsOption>(() => {
  const groups = rows.value
  if (tab.value !== 'overview') {
    return {
      color: palette,
      legend,
      grid: { left: 14, right: 16, top: 44, bottom: 12, containLabel: true },
      tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, confine: true },
      xAxis: {
        type: 'category',
        data: groups.map((r) => r.name)
      },
      yAxis: { type: 'value', minInterval: 1, splitLine: jimu.JStackBar.splitLine },
      series: chartLabels.value.map((name, i) => ({
        type: 'bar' as const,
        name,
        barMaxWidth: 30,

        data: groups.map((r) => r.cells[i + 2].length)
      }))
    }
  }
  const scroll = groups.length > 12
  return {
    color: palette,
    legend,
    grid: { left: 14, top: 40, right: 24, bottom: scroll ? 36 : 12, containLabel: true },
    tooltip: {
      ...jimu.JStackBar.tooltip,
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      confine: true
    },
    xAxis: { type: 'value', minInterval: 1, splitLine: jimu.JStackBar.splitLine },
    yAxis: {
      type: 'category',
      inverse: true,
      data: groups.map((r) => r.name),
      axisLabel: { interval: 0, width: 132, overflow: 'truncate', color: '#475977' },
      axisLine: { show: false },
      axisTick: { show: false }
    },
    dataZoom: scroll
      ? [
          {
            type: 'slider',
            yAxisIndex: 0,
            startValue: 0,
            endValue: 11,
            width: 10,
            right: 5,
            showDetail: false
          }
        ]
      : [],
    series: chartLabels.value.map((name, i) => ({
      type: 'bar',
      name,
      barMaxWidth: 22,
      stack: 'total',
      data: groups.map((r) => r.cells[i + 1].length)
    }))
  }
})
function selectBar(index: number, i: number) {
  const row = rows.value[index]
  show(row.name + ' · ' + chartLabels.value[i], row.cells[i + (annual.value ? 2 : 1)])
}
const trendRows = computed(() => {
  if (annual.value) return rows.value
  const current = data.value!.year
  const history = timeline(selected.value)
  return Array.from({ length: 5 }, (_, i) => history.year(current - 4 + i))
})
const trendNames = ['新增', '整证撤销']
const trend = computed<EChartsOption>(() => ({
  color: [palette[0], palette[3]],
  legend,
  grid: { left: 12, top: 48, right: 20, bottom: 14, containLabel: true },
  tooltip: { trigger: 'axis', confine: true },
  xAxis: {
    type: 'category',
    data: trendRows.value.map((r) => r.name),
    axisTick: { show: false },
    axisLabel: { fontSize: 11 }
  },
  yAxis: { type: 'value', minInterval: 1, splitLine: jimu.JStackBar.splitLine },
  series: trendNames.map((name, i) => ({
    ...jimu.JSmoothLine,
    type: 'line' as const,
    name,
    symbolSize: 7,
    areaStyle: { opacity: 0.08 },
    data: trendRows.value.map((r) => r.cells[i].length)
  }))
}))
function selectTrend(index: number, i: number) {
  const row = trendRows.value[index]
  show(row.name + ' · ' + trendNames[i], row.cells[i])
}
const open = ref(false)
const detailTitle = ref('')
const details = shallowRef<Entry[]>([])
function show(name: string, items: Entry[]) {
  detailTitle.value = name + '（' + items.length + '）'
  details.value = items
  open.value = true
}
async function refresh() {
  if (loading.value) return
  loading.value = true
  try {
    const result = await request.get<Report>({ url: '/dcc/registration-certificates/dashboard' })
    for (const row of result.entries) {
      if ([row.issued, row.revoked].some((value) => value && !/^\d{4}-\d{2}-\d{2}$/.test(value))) {
        throw new Error('获证日期或整证撤销日期格式错误，无法按年度统计')
      }
    }
    data.value = result
    if (!start.value) {
      start.value = result.year - 4
      end.value = result.year
    }
    updated.value = new Date().toLocaleTimeString('zh-CN')
    error.value = ''
  } catch (e) {
    error.value = e instanceof Error ? e.message : '注册证看板加载失败，请重试'
    data.value = undefined
    updated.value = ''
  } finally {
    loading.value = false
  }
}
let timer: ReturnType<typeof setInterval>
function visibleRefresh() {
  if (!document.hidden && !open.value && !loading.value) refresh()
}
onMounted(() => {
  refresh()
  timer = setInterval(visibleRefresh, 60000)
  document.addEventListener('visibilitychange', visibleRefresh)
})
onUnmounted(() => {
  clearInterval(timer)
  document.removeEventListener('visibilitychange', visibleRefresh)
})
</script>

<style scoped>
.board {
  color: #203958;
  font-size: 14px;
  font-variant-numeric: tabular-nums;
  container-type: inline-size;
}
header,
h1,
nav,
.tools,
.filters,
.breakdown button,
.legend button,
.help {
  display: flex;
  align-items: center;
  gap: 10px;
}
header,
.filters {
  justify-content: space-between;
  gap: 10px;
  padding: 10px 18px;
  flex-wrap: wrap;
}
header {
  color: white;
  background: linear-gradient(110deg, #2566bd, var(--blue));
  border-radius: 9px 9px 0 0;
}
h1,
h2,
p {
  margin: 0;
}
h1 {
  font-size: 21px;
}
nav {
  padding: 4px;
  border-radius: 7px;
  background: #164c993d;
  gap: 3px;
}
button {
  background: none;
  border: 0;
  cursor: pointer;
  font: inherit;
  color: inherit;
  padding: 0;
}
button:disabled {
  cursor: default;
}
button:not(:disabled):hover {
  filter: brightness(0.92);
  text-decoration: underline;
}
button[aria-pressed] {
  padding: 7px 14px;
  border-radius: 5px;
}
button[aria-pressed='true'] {
  background: white;
  color: #2465bd;
  font-weight: 600;
}
.tools {
  flex-wrap: wrap;
}
.filters {
  background: white;
  margin-bottom: 12px;
  border-radius: 0 0 8px 8px;
}
.filters button[aria-pressed='true'] {
  background: #e8f3ff;
}
.filters b {
  margin-left: 7px;
}
.help,
p {
  font-size: 13px;
  color: #627993;
}
p {
  margin-top: 10px;
}
.layout {
  display: grid;
  grid-template-columns: repeat(var(--cols), minmax(0, 1fr));
  grid-template-rows: repeat(var(--rows), minmax(0, 1fr));
  height: clamp(650px, 70vh, 840px);
  margin: -6px;
}
article {
  margin: 6px;
  min-height: 0;
  min-width: 0;
  background: #fff;
  overflow: hidden;
  border-radius: 8px;
  box-shadow: 0 2px 7px #1f477d0b;
  display: flex;
  flex-direction: column;
}
h2 {
  text-align: center;
  background: var(--heading);
  color: #205ca7;
  font-size: 15px;
  line-height: 38px;
}
.summary,
.legend {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  padding: 14px;
}
.summary button {
  padding: 14px 0;
  color: white;
  border-radius: 6px;
}
.summary strong {
  display: block;
  font-size: 30px;
  margin-top: 4px;
  line-height: 1.25;
}
.breakdown,
.rank {
  padding: 0 17px 12px;
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: space-evenly;
}
.breakdown button {
  padding: 6px 2px;
}
.breakdown b {
  font-size: 17px;
  margin-left: auto;
}
.legend i,
.breakdown i {
  width: 9px;
  height: 9px;
  border-radius: 3px;
}
.full,
.donut,
.empty {
  flex: 1;
  min-height: 0;
}
.empty,
.donut {
  display: grid;
  place-items: center;
  color: #7288a1;
  position: relative;
}
.circle {
  position: absolute;
  inset: 0;
}
.percent {
  pointer-events: none;
  text-align: center;
  z-index: 1;
  font-size: 12px;
}
.percent b {
  display: block;
  font-size: 20px;
  color: #214a79;
}
.legend {
  padding: 0 10px 14px;
  font-size: 13px;
}
.legend button {
  justify-content: center;
  gap: 5px;
}
.rank {
  padding: 10px 16px;
}
.missing {
  color: #a2601d;
  font-size: 13px;
  padding: 6px 0;
  background: #fff8ec;
}
.rank button {
  display: grid;
  grid-template-columns: 20px 1fr auto;
  align-items: center;
  gap: 4px 7px;
  text-align: left;
}
.rank em {
  font-style: normal;
  text-align: center;
  background: #ebf4ff;
  color: #2d71bb;
  border-radius: 4px;
  font-size: 12px;
}
.rank span {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.rank div {
  grid-column: 2/4;
  background: #eef4fb;
  border-radius: 4px;
}
.rank i {
  display: block;
  background: linear-gradient(90deg, var(--blue), #6ecce7);
  border-radius: 4px;
  height: 6px;
}
.table-wrap {
  overflow: auto;
  font-size: 13px;
}
table {
  width: 100%;
  border-spacing: 0;
  text-align: right;
  white-space: nowrap;
}
th,
td {
  padding: 7px 12px;
  border-bottom: 1px solid #eef3f8;
}
th,
tfoot td {
  position: sticky;
  background: #f2f7fd;
  font-weight: 600;
}
th {
  top: 0;
}
tfoot td {
  bottom: 0;
}
td:first-child,
th:first-child {
  text-align: left;
}
td button {
  color: #226bbf;
  padding: 0 3px;
  font-weight: 600;
}
td button:disabled {
  color: #97a9bf;
  font-weight: 400;
}
tbody tr:hover {
  background: #f7fbff;
}

.companies header {
  background: linear-gradient(110deg, #166785, var(--banner));
}
.companies h2 {
  text-align: left;
  background: white;
  padding: 0 15px;
  color: #20516e;
  border-bottom: 1px solid #e3edf1;
}
.companies .area-summary,
.annual .area-summary {
  background: transparent;
  box-shadow: none;
}
.companies .summary,
.annual .summary {
  grid-template-columns: repeat(4, minmax(0, 1fr));
  height: 100%;
  padding: 0;
}
.companies .area-summary {
  background: white;
}
.companies .summary {
  grid-template-columns: repeat(5, 1fr);
  gap: 0;
  align-items: center;
}
.companies .summary button {
  padding: 0 20px;
  text-align: left;
  color: #536783;
  border-left: 1px solid #e5ecf4;
  border-radius: 0;
}
.companies .summary strong {
  color: #183859;
  font-size: 32px;
}
.companies .summary button:first-child strong,
.companies .summary button:hover strong {
  color: #1763bd;
}
.companies .area-table table {
  font-size: 15px;
  font-variant-numeric: tabular-nums;
}
.companies .area-table td:nth-child(2) {
  white-space: nowrap;
  min-width: 125px;
}
.market-key {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 2px;
  margin-right: 6px;
}
.companies .area-table tr > :first-child {
  position: sticky;
  left: 0;
  z-index: 1;
  white-space: normal;
  min-width: 150px;
  max-width: 240px;
  overflow-wrap: anywhere;
}
.companies .area-table tbody td:first-child {
  background: white;
  z-index: 0;
}
.companies .area-table tbody tr:hover td:first-child {
  background: inherit;
}
.meter {
  display: inline-flex;
  width: 68%;
  margin-right: 12px;
  height: 8px;
  background: #eef4fb;
  border-radius: 4px;
  overflow: hidden;
}
.companies .area-table td {
  height: 45px;
}
.companies .area-table th {
  height: 42px;
}
.companies .area-table tbody tr:hover {
  background: #edf6ff;
}
.companies .area-table h2 {
  line-height: 52px;
  font-size: 17px;
}
.basis {
  font-size: 13px;
  color: #536783;
}
.exceptions,
.compare {
  display: flex;
  flex-direction: column;
  justify-content: space-evenly;
  flex: 1;
  padding: 8px 16px;
  gap: 8px;
  overflow: auto;
}
.exceptions button {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.exceptions b,
.compare button:enabled {
  color: #1759a4;
  font-weight: 600;
}
.exceptions small,
.compare small {
  color: #536783;
  line-height: 1.6;
}
.compare > div {
  display: grid;
  grid-template-columns: 1fr 40px 62px;
  align-items: center;
  text-align: right;
}
.compare span:first-child {
  text-align: left;
}
.compare button {
  text-align: right;
  font-size: 18px;
}
.compare button:disabled {
  color: #7588a3;
}
.companies .area-table th,
.companies .area-table td {
  padding: 7px 8px;
}

.exceptions {
  justify-content: flex-start;
  padding: 20px;
  gap: 0;
}
.exceptions button {
  border-bottom: 1px solid #eaf0f7;
  padding: 16px 0;
}
.exceptions .separate {
  padding-top: 0;
  font-weight: 600;
}
.exceptions .separate b {
  font-size: 30px;
  color: #183859;
}
.exceptions small {
  margin-top: 22px;
  font-size: 13px;
}
@media (prefers-reduced-motion: no-preference) {
  .meter i {
    transition: width 0.3s ease-out;
  }
}
.annual header {
  background: var(--banner);
  color: #2149a8;
}
.annual nav {
  background: #c4dafa;
}
.annual article {
  background: linear-gradient(#e2efff, #f1f7ff);
  border: 1px solid #d9e8fc;
  box-shadow: none;
}
.annual h2 {
  background: transparent;
  text-align: left;
  padding: 2px 14px;
  color: #234674;
}
.annual .summary {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}
.annual .summary button,
.peak {
  background: var(--banner);
  color: #264875;
  padding: 5px 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  border-radius: 6px;
}
.annual .summary strong {
  font-size: 28px;
  color: #3860df;
  margin: 6px 0;
}
.annual .summary small {
  color: #376e81;
}
.annual .legend {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  font-size: 12px;
}
.annual .area-table th,
.annual .area-table td {
  padding: 9px 4px;
}
.annual .area-table th,
.annual tfoot td {
  background: #cfdef9;
}
.annual .area-table td button {
  padding: 0 2px;
}
.annual .area-table th:first-child,
.annual .area-table td:first-child {
  padding-left: 10px;
}
.annual .area-table th:last-child,
.annual .area-table td:last-child {
  padding-right: 10px;
}
.annual .rank i {
  background: #649ef2;
}
@container (max-width:1040px) {
  .layout {
    height: auto;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    grid-template-rows: none;
  }
  article {
    grid-column: auto !important;
    grid-row: auto !important;
    height: 300px;
  }
  .area-bars,
  .area-table,
  .companies .area-summary,
  .annual .area-summary,
  .annual .area-trend {
    grid-column: span 2 !important;
  }
  .companies .area-summary,
  .annual .area-summary {
    height: 120px;
  }
  .area-summary {
    order: -3;
  }
  .overview .area-ring,
  .companies .area-table,
  .annual .area-trend {
    order: -2;
  }
  .companies .area-table {
    height: auto;
    max-height: 680px;
  }
  .companies .area-ranking {
    grid-column: span 2 !important;
    height: auto;
  }
  .annual .area-bars {
    order: -1;
  }
  .area-table {
    order: 2;
  }
}
@container (max-width:650px) {
  .layout {
    display: flex;
    flex-direction: column;
  }
  header,
  .filters {
    padding: 10px;
  }
  nav {
    width: 100%;
    font-size: 13px;
  }
  button[aria-pressed] {
    flex: 1;
    padding: 6px;
  }
  .filters .tools {
    display: grid;
    grid-template-columns: 1fr 1fr;
    width: 100%;
  }
  .companies .summary button {
    padding: 0 6px;
    font-size: 12px;
  }
  .companies .summary strong {
    font-size: 24px;
  }
  .companies .summary {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .companies .area-summary {
    height: 170px;
  }
  .annual .summary strong {
    font-size: 21px;
  }
  .annual .summary {
    font-size: 12px;
  }
  .filters .el-radio-group {
    grid-column: span 2;
  }
}
</style>
