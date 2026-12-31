import {
  companyBreakdown,
  annualWindow,
  categories,
  groupBy,
  kinds,
  markets,
  split,
  timeline,
  unique,
  type Entry,
  type Report,
  type Market
} from '../report'

export const titles = {
  overview: '集团证照总览',
  companies: '公司证照统计',
  annual: '年度获证与撤销'
}
export type Page = keyof typeof titles
export type Settings = {
  page: Page
  from?: number
  until?: number
  market?: Market
  search?: string
}
export type ViewSelection = Required<Omit<Settings, 'market' | 'search'>> & {
  market: Market | 'ALL'
}
export const companyMetrics = ['累计证照', ...Object.values(markets), '现行有效']
export const companyPageSize = 10
export const sheets = Object.keys(titles) as Page[]
export const palette = ['#2563eb', '#0d9488', '#8174d6']
export const signed = (n: number) => (n > 0 ? '+' + n : String(n))
export function companyPage(size: number, page: number, limit: number) {
  const pages = Math.max(1, Math.ceil(size / limit))
  const index = page % pages
  return {
    pages,
    index,
    start: Math.ceil((index * size) / pages),
    end: Math.ceil(((index + 1) * size) / pages)
  }
}
export const percent = (a: number, b: number) =>
  b ? ((100 * a) / b).toFixed(1).replace(/\.0$/, '') + '%' : '—'
export const blocks = (page: Page) => [
  { key: 'header', title: titles[page], x: 0, y: 0, w: 1920, h: 116 },
  ...(page === 'companies'
    ? []
    : [{ key: 'metrics', title: '关键指标', x: 56, y: 128, w: 1808, h: 156 }]),
  {
    key: 'main',
    title: { overview: '注册市场与分类', companies: '主体明细', annual: '历年注册情况' }[page],
    x: page === 'companies' ? 530 : 56,
    y: page === 'overview' ? 448 : page === 'companies' ? 148 : 300,
    w: page === 'overview' ? 1808 : page === 'companies' ? 1334 : 1256,
    h: page === 'overview' ? 540 : page === 'companies' ? 840 : 688
  },
  {
    key: 'side',
    title: { overview: '市场构成', companies: '证照归集情况', annual: '区间获证构成' }[page],
    x: page === 'annual' ? 1336 : 56,
    y: page === 'companies' ? 148 : 300,
    w: page === 'overview' ? 1808 : page === 'companies' ? 450 : 528,
    h: page === 'overview' ? 124 : page === 'companies' ? 840 : 688
  },
  { key: 'note', title: '统计说明', x: 56, y: 1004, w: 1808, h: 60 }
]
export function summarize(report: Report, settings: Settings) {
  const { market, from = report.year - 4, until = report.year, page } = settings
  const rows = market ? report.entries.filter((r) => r.kind === market) : report.entries
  const [all, active, paused, expired, withdrawn] = split(rows)
  const breakdown =
    page === 'companies' ? companyBreakdown({ ...report, entries: rows }) : undefined
  const keyword = settings.search?.trim().toLowerCase()
  const subjects =
    breakdown?.byAffiliation
      .flatMap((group) => group.rows)
      .filter((r) => !keyword || r.name.toLowerCase().includes(keyword)) ?? []
  const series = timeline(rows)
  const years = annualWindow(from, until).map(series.year)
  const issued = years.flatMap((y) => y.cells[0]),
    voids = years.flatMap((y) => y.cells[1])
  const areas = kinds
    .filter((k) => !market || market === k)
    .map((k) => {
      const source = (page === 'annual' ? issued : rows).filter((e) => e.kind === k)
      const [items, valid] = split(source)
      const groups = groupBy(source, (e) =>
        !e.category || e.category === '未分类'
          ? '未分类'
          : categories[k].includes(e.category)
            ? e.category
            : '分类待核实'
      )
      const labels = new Set([...categories[k], ...groups.keys()])
      return {
        key: k,
        name: markets[k],
        color: palette[kinds.indexOf(k)],
        items,
        valid,
        revoked: voids.filter((e) => e.kind === k),
        categories: Array.from(labels, (name) => ({ name, items: unique(groups.get(name) || []) }))
      }
    })
  const amount = (label: string, items: Entry[], value = String(items.length)) => ({
    label,
    items,
    value
  })
  const total = amount('累计证照', all)
  const effective = amount('现行有效', active)
  const validRate = amount('有效占比', active, percent(active.length, all.length))
  const last = years[years.length - 1]
  const difference = last.cells[0].length - years[0].cells[0].length
  const status = [
    amount('有效', active),
    amount('暂停', paused),
    amount('失效', expired),
    amount('撤销', withdrawn)
  ]
  const annualAdded = series.year(report.year).cells[0]
  // 历史年份滑动时，固定柱的高度也要保持一致。
  const scaleYears =
    page === 'annual' ? series.years.filter((y) => y <= until).map(series.year) : years
  const peak = Math.max(1, ...scaleYears.map((y) => y.cells[0].length))
  const peakVoid = Math.max(0, ...scaleYears.map((y) => y.cells[1].length))
  const prev = series.year(until - 1).cells[0]
  const now = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' })
  const cutoff = until === report.year ? now.slice(4) : '-12-31'
  const comparable = (items: Entry[]) =>
    items.filter((row) => row.issued && row.issued.slice(4) <= cutoff)
  const prior = comparable(prev),
    current = comparable(last.cells[0])
  const change =
    prior.length && until <= report.year
      ? ((current.length - prior.length) / prior.length) * 100
      : null
  const metrics = {
    overview: [total, effective, validRate, amount(report.year + ' 年首次获证', annualAdded)],
    companies: [],
    annual: [
      amount('区间首次获证', issued),
      amount('区间整证撤销', voids),
      amount(until + ' 年获证', current),
      amount(
        '获证同比',
        current,
        change === null ? '—' : (change > 0 ? '+' : '') + change.toFixed(1) + '%'
      ),
      amount(until + ' 较 ' + from + ' 年', [], from === until ? '—' : signed(difference))
    ]
  }[page]
  return {
    metrics,
    groupTotal: market ? unique(report.entries).length : all.length,
    all,
    active,
    areas,
    breakdown,
    subjects,
    years,
    issued,
    voids,
    peak,
    peakVoid,
    status,
    prior,
    difference,
    series
  }
}
