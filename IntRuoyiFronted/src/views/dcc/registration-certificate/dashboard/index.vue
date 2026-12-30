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
            <el-radio-button value="holder">持证主体</el-radio-button>
            <el-radio-button value="company">产品归属</el-radio-button>
            <el-radio-button value="owner">数据所属公司</el-radio-button>
          </el-radio-group>
        </div>
        <div v-else class="tools">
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
        <article class="area-table" :style="panel('table')">
          <h2>{{ annual ? '年度明细 · 按市场拆分新增' : firstColumn + '统计明细' }}</h2>
          <div class="table-wrap">
            <table>
              <thead
                ><tr
                  ><th>{{ firstColumn }}</th
                  ><th v-for="(label, i) in labels" :key="label" :title="label">{{
                    annual ? ['新增', '撤销', '国内', 'CE', 'FDA'][i] : label
                  }}</th></tr
                ></thead
              >
              <tbody>
                <tr v-for="(row, index) in rows" :key="index">
                  <td>{{ row.name }}</td>
                  <td v-for="(items, i) in row.cells" :key="i">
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
                  ><td>合计</td
                  ><td v-for="(items, i) in totals" :key="i">
                    <button :disabled="!items.length" @click="show('合计 · ' + labels[i], items)">{{
                      items.length
                    }}</button>
                  </td></tr
                ></tfoot
              >
            </table>
          </div>
        </article>
        <article class="area-ranking" :style="panel('ranking')">
          <h2>{{ rankTitle }} · 前五</h2>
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
                  :style="{ width: (100 * row.cells[0].length) / ranking[0].cells[0].length + '%' }"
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
        <article v-if="tab === 'companies'" class="area-markets" :style="panel('markets')">
          <h2>各市场有效证照</h2>
          <div class="progress-list">
            <button
              v-for="(list, i) in distribution"
              :key="i"
              :disabled="!validMarkets[i].length"
              @click="show(marketNames[i] + ' · 有效', validMarkets[i])"
            >
              <span>{{ marketNames[i] }}</span
              ><b>{{ validMarkets[i].length }} / {{ list.length }}</b>
              <div
                ><i
                  :style="{
                    background: palette[i],
                    width: (list.length ? (100 * validMarkets[i].length) / list.length : 0) + '%'
                  }"
                ></i
              ></div>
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
import { sheets, type Page } from './display/model'
import DashboardChart from './DashboardChart.vue'
import templates from './templates.json'
import jimu from './jimu.json'
import request from '@/config/axios'
import {
  byCompany,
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
function leaveDisplay() {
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
  const from = Math.min(data.value.year - 4, ...series.value.years)
  const until = Math.max(data.value.year, ...series.value.years)
  return Array.from({ length: until - from + 1 }, (_, i) => from + i)
})
const title = computed(() =>
  tab.value === 'annual'
    ? '分市场年度新增'
    : tab.value === 'companies'
      ? dimensions[dimension.value] + ' · 各市场证照分布'
      : '注册分类与状态'
)
const firstColumn = computed(() =>
  tab.value === 'annual' ? '年度' : tab.value === 'companies' ? '公司 / 主体' : '注册分类'
)
const labels = computed(() =>
  tab.value === 'annual'
    ? ['新增', '整证撤销', '国内新增', 'CE 新增', 'FDA 新增']
    : tab.value === 'companies'
      ? ['累计', ...Object.values(markets)]
      : ['累计', ...states]
)
const chartLabels = computed(() => (annual.value ? marketNames : labels.value.slice(1)))
const note = computed(() =>
  tab.value === 'annual'
    ? '新增按首次获证统计，一类备案和 FDA 非豁免取批准日期，豁免取列名日期。撤销只计整证撤销事件，缺日期不计入年度。'
    : tab.value === 'companies'
      ? '各公司分别去重，跨公司重合的证照在合计中只计一次。点击数字查看明细。'
      : '点击市场筛选。CE 按产品名、商品名和证号集合去重，FDA 按 K/P 号去重，豁免按英文名、产品代码和列名编号去重。跨分类合计只计一次。'
)
const rows = computed(() => {
  if (tab.value === 'annual')
    return years.value.filter((y) => y >= start.value && y <= end.value).map(series.value.year)
  if (tab.value === 'companies') return byCompany(entries.value, dimension.value)
  const categories = {
    DOMESTIC: ['第一类', '第二类', '第三类'],
    CE: ['Class IIa', 'Class IIb', 'Class III'],
    FDA: ['510(k)', 'PMA', '豁免']
  }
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
  return labels.value.map((_, i) => {
    const items = rows.value.flatMap((row) => row.cells[i])
    return tab.value === 'companies' ? unique(items) : items
  })
})

// 总览取自积木 BI 导出配置。公司、年度取自对应模板预览的 24 列网格，合并同一区域的标题和内容。
const design = computed(() => templates[tab.value])
const gridRows = computed(() =>
  Math.max(...Object.values(design.value.panels).map((p) => p.y + p.h))
)
type Panel = keyof typeof templates.overview.panels | 'markets' | 'revoked'
function panel(key: Panel) {
  const panels: Partial<Record<Panel, typeof templates.overview.panels.ring>> = design.value.panels
  const { x, y, w, h } = panels[key]!
  return { gridColumn: x + 1 + ' / span ' + w, gridRow: y + 1 + ' / span ' + h }
}
const palette = [templates.overview.banner, '#34b8a4', '#ffb344', '#ed7179']
const dimensions = { holder: '持证主体', company: '产品归属', owner: '数据所属公司' }
const scope = computed(() =>
  tab.value === 'companies'
    ? dimensions[dimension.value]
    : market.value === 'ALL'
      ? '集团'
      : markets[market.value]
)
const selected = computed(() =>
  tab.value === 'overview' && market.value !== 'ALL'
    ? entries.value.filter((e) => e.kind === market.value)
    : entries.value
)
const stats = computed(() => split(selected.value))
const metricNames = computed(() =>
  tab.value === 'companies'
    ? labels.value
    : annual.value
      ? ['新增证照', '整证撤销']
      : ['累计证照', '有效证照']
)
const metrics = computed(() =>
  tab.value === 'companies' ? totals.value : (annual.value ? totals.value : stats.value).slice(0, 2)
)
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
const rankTitle = computed(() =>
  annual.value
    ? '新增持证主体'
    : tab.value === 'companies'
      ? dimensions[dimension.value]
      : '持证主体'
)
const rankDimension = computed<Dimension>(() =>
  tab.value === 'companies' ? dimension.value : 'holder'
)
const rankSource = computed(() => (annual.value ? totals.value[0] : selected.value))
const hasName = (entry: Entry) => Boolean(entry[rankDimension.value]?.trim())
const missingNames = computed(() => unique(rankSource.value.filter((row) => !hasName(row))))
const missingTitle = computed(() => '未填写' + dimensions[rankDimension.value])
const ranking = computed(() =>
  byCompany(rankSource.value.filter(hasName), rankDimension.value).slice(0, 5)
)
const validMarkets = computed(() =>
  distribution.value.map((list) => list.filter((e) => e.state === '有效'))
)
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
    const companies = tab.value === 'companies'
    const scroll = companies && groups.length > 7
    return {
      color: palette,
      legend,
      grid: { left: 14, right: 16, top: 44, bottom: scroll ? 42 : 12, containLabel: true },
      tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, confine: true },
      xAxis: {
        type: 'category',
        data: groups.map((r) => r.name),
        axisLabel: companies ? { width: 64, overflow: 'truncate', interval: 0, rotate: 18 } : {}
      },
      yAxis: { type: 'value', minInterval: 1, splitLine: jimu.JStackBar.splitLine },
      dataZoom: scroll
        ? [{ type: 'slider', startValue: 0, endValue: 6, bottom: 7, height: 15, showDetail: false }]
        : [],
      series: chartLabels.value.map((name, i) => ({
        type: 'bar' as const,
        name,
        barMaxWidth: 30,
        stack: companies ? 'total' : undefined,
        data: groups.map((r) => r.cells[i + (companies ? 1 : 2)].length)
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
.companies .summary button {
  display: flex;
  flex-direction: column-reverse;
  justify-content: center;
  align-items: center;
  padding: 0;
}
.companies .summary strong {
  margin: 0;
  font-size: 26px;
}
.companies thead th {
  background: #d5f4ec;
  color: #176553;
}
.companies .rank i {
  background: linear-gradient(90deg, #178e99, #60cdbf);
}
.progress-list {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: space-evenly;
  padding: 0 18px;
}
.progress-list button {
  display: grid;
  grid-template-columns: 1fr auto;
  text-align: left;
  gap: 8px;
}
.progress-list div {
  grid-column: 1/-1;
  background: #eaf2f8;
  border-radius: 5px;
}
.progress-list i {
  height: 9px;
  display: block;
  border-radius: 5px;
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
  .companies .area-bars,
  .annual .area-trend {
    order: -2;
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
  .companies .summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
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
