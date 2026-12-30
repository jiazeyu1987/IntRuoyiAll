import {
  byCompany,
  groupBy,
  kinds,
  markets,
  split,
  timeline,
  unique,
  type Dimension,
  type Entry,
  type Report,
  type Market
} from '../report'

export const titles = {
  overview: '集团证照总览',
  companies: '公司证照统计',
  annual: '年度获证与撤销'
}
export const dimensions = { holder: '持证主体', company: '产品归属', owner: '数据所属公司' }
export type Page = keyof typeof titles
export type Settings = {
  page: Page
  dim: Dimension
  from?: number
  until?: number
  market?: Market
}
export const sheets = Object.keys(titles) as Page[]
export const palette = ['#1455c6', '#009889', '#70afea']
export const percent = (a: number, b: number) =>
  b ? ((100 * a) / b).toFixed(1).replace(/\.0$/, '') + '%' : '—'
export const blocks = (page: Page) => [
  { key: 'header', title: titles[page], x: 0, y: 0, w: 1920, h: 116 },
  { key: 'metrics', title: '关键指标', x: 56, y: 128, w: 1808, h: 156 },
  {
    key: 'main',
    title: { overview: '注册市场', companies: '累计证照排名', annual: '历年注册情况' }[page],
    x: 56,
    y: 304,
    w: 1176,
    h: 686
  },
  {
    key: 'side',
    title: { overview: '注册分类', companies: '市场分布', annual: '首次获证分布' }[page],
    x: 1256,
    y: 304,
    w: 608,
    h: 686
  },
  { key: 'note', title: '统计说明', x: 56, y: 1004, w: 1808, h: 60 }
]
export function summarize(report: Report, settings: Settings) {
  const { dim, market, from = report.year - 4, until = report.year, page } = settings
  const rows = market ? report.entries.filter((r) => r.kind === market) : report.entries
  const [all, active, paused, expired, withdrawn] = split(rows)
  const missing = unique(rows.filter((r) => !r[dim]?.trim()))
  const ranked = byCompany(
    rows.filter((r) => r[dim]?.trim()),
    dim
  )
  const series = timeline(rows)
  const years = Array.from({ length: until - from + 1 }, (_, i) => series.year(from + i))
  const issued = years.flatMap((y) => y.cells[0]),
    voids = years.flatMap((y) => y.cells[1])
  const top = byCompany(
    issued.filter((r) => r.holder?.trim()),
    'holder'
  ).slice(0, 5)
  const missingHolder = issued.filter((r) => !r.holder?.trim())
  const areas = kinds
    .filter((k) => !market || market === k)
    .map((k) => {
      const source = (page === 'annual' ? issued : rows).filter((e) => e.kind === k)
      const [items, valid] = split(source)
      const order = {
        DOMESTIC: ['第一类', '第二类', '第三类'],
        CE: ['Class I', 'Class IIa', 'Class IIb', 'Class III'],
        FDA: ['510(k)', 'PMA', '豁免']
      }[k]
      const position = (n: string) => (order.includes(n) ? order.indexOf(n) : order.length)
      const categories = Array.from(
        groupBy(source, (e) => e.category || '未分类'),
        ([name, group]) => ({ name, items: unique(group) })
      ).sort((a, b) => position(a.name) - position(b.name))
      return {
        key: k,
        name: markets[k],
        color: palette[kinds.indexOf(k)],
        items,
        valid,
        categories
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
  const peak = Math.max(...years.map((y) => y.cells[0].length))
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
    overview: [
      total,
      effective,
      validRate,
      amount('暂停', paused),
      amount('失效', expired),
      amount('撤销', withdrawn)
    ],
    companies: [
      total,
      effective,
      validRate,
      amount(dimensions[dim] + '分组', [], String(ranked.length)),
      amount('未填' + dimensions[dim], missing)
    ],
    annual: [
      amount('区间首次获证', issued),
      amount('区间整证撤销', voids),
      amount(until + ' 年获证', current),
      amount(until - 1 + ' 年同期', prior),
      amount(
        '获证同比',
        current,
        change === null ? '—' : (change > 0 ? '+' : '') + change.toFixed(1) + '%'
      )
    ]
  }[page]
  return {
    metrics,
    all,
    active,
    areas,
    ranked,
    missing,
    years,
    issued,
    voids,
    top,
    peak,
    series,
    missingHolder
  }
}
