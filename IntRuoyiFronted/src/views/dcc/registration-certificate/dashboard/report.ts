export const markets = { DOMESTIC: '国内 NMPA', CE: '欧盟 CE', FDA: '美国 FDA' }
export type Market = keyof typeof markets
export const kinds = Object.keys(markets) as Market[]
export const categories = {
  DOMESTIC: ['第一类', '第二类', '第三类'],
  CE: ['Class I', 'Class IIa', 'Class IIb', 'Class III'],
  FDA: ['510(k)', 'PMA', '豁免']
}
export const states = ['有效', '暂停', '失效', '撤销'] as const
export type Dimension = 'holder' | 'company' | 'owner'
export type Entry = {
  identity: string
  kind: Market
  category?: string
  product?: string
  number?: string
  holder?: string
  holderRequired?: boolean
  ownProduct?: boolean | null
  customerHeld?: boolean | null
  companyId?: string
  company?: string
  ownerId: string
  owner?: string
  state: (typeof states)[number]
  issued?: string
  revoked?: string
  wholeVoid: boolean
}
export type Report = { year: number; entries: Entry[]; companies: { id: string; name: string }[] }

export function groupBy<T>(rows: T[], key: (row: T) => string) {
  const groups = new Map<string, T[]>()
  for (const row of rows) {
    const k = key(row)
    if (!groups.has(k)) groups.set(k, [])
    groups.get(k)!.push(row)
  }
  return groups
}

// Only count a shared identity once in each group. A valid version takes precedence.
export function unique(rows: Entry[]) {
  return Array.from(groupBy(rows, (row) => row.identity).values(), (group) =>
    group.reduce((a, b) => (states.indexOf(a.state) <= states.indexOf(b.state) ? a : b))
  )
}
export function split(rows: Entry[]) {
  const total = unique(rows)
  return [total, ...states.map((state) => total.filter((row) => row.state === state))]
}
export function byCompany(rows: Entry[], dimension: Dimension) {
  const groups = groupBy(rows, (row) => {
    if (dimension === 'holder') return row.holder?.trim() || '持证主体未填写'
    if (dimension === 'owner') return row.ownerId
    return row.companyId || (row.company === '其他' ? '其他' : '产品归属未填写')
  })
  return Array.from(groups, ([key, items]) => ({
    name: items[0][dimension]?.trim() || (dimension === 'owner' ? '公司 #' + key : key),
    cells: [unique(items), ...kinds.map((kind) => unique(items.filter((r) => r.kind === kind)))]
  })).sort((a, b) => b.cells[0].length - a.cells[0].length)
}

export const companyColumns = ['累计', 'NMPA', 'CE', 'FDA', '有效']
export const bases = ['holder', 'company'] as const
export const basisNames = { holder: '持证人', company: '产品归属' }
type Basis = (typeof bases)[number]

function companyCells(entries: Entry[]) {
  const total = unique(entries)
  return [
    total,
    ...kinds.map((kind) => total.filter((entry) => entry.kind === kind)),
    total.filter((entry) => entry.state === '有效')
  ]
}

export const affiliations = ['集团公司', '外部客户持证', '关系待确认'] as const

// 只匹配启用的集团公司。重名、ID 与名称矛盾的记录不推断归属。
export function companyBreakdown(report: Report) {
  const names = new Map(report.companies.map((c) => [c.id, c.name.trim()]))
  const byName = groupBy(report.companies, (c) => c.name.trim())
  function match(name: string, id?: string) {
    const matches = byName.get(name)
    if (matches?.length !== 1 || (id && matches[0].id !== id)) return
    return matches[0].id
  }
  const groups = new Map<string, Record<Basis, Entry[]>>()
  const cross: { entry: Entry; holder: string; product: string }[] = []
  const conflicts = new Set<string>()
  const customers = new Set<string>()
  const exceptions: Record<Basis, Map<string, Entry[]>> = { holder: new Map(), company: new Map() }
  function collect(basis: Basis, entry: Entry, name: string | undefined, reason: string) {
    if (name) {
      if (!groups.has(name)) groups.set(name, { holder: [], company: [] })
      groups.get(name)![basis].push(entry)
    } else {
      const list = exceptions[basis]
      if (!list.has(reason)) list.set(reason, [])
      list.get(reason)!.push(entry)
    }
  }
  for (const entry of report.entries) {
    const skip = entry.kind === 'FDA' && entry.holderRequired === false
    const holder = skip ? undefined : entry.holder?.trim()
    collect('holder', entry, holder, skip ? 'FDA 持证人不适用' : '持证人未填写')
    if (holder && entry.customerHeld) customers.add(holder)
    const company = entry.company?.trim()
    const other = entry.ownProduct === false || company === '其他'
    const name = company || (entry.companyId ? names.get(entry.companyId) : undefined)
    collect('company', entry, other ? undefined : name, other ? '其他' : '产品归属未明确')
    if (!other && name) {
      const productId = match(name, entry.companyId)
      if (entry.companyId && !productId) conflicts.add(name)
      const holderId = holder && match(holder)
      if (holder && holderId && productId && holderId !== productId && !entry.customerHeld)
        cross.push({ entry, holder, product: name })
    }
  }
  const companies = Array.from(groups, ([name, entries]) => {
    // 同一证照可同时属于两个口径，市场条形只按主体去重计一次。
    const involved = companyCells([...entries.holder, ...entries.company])
    const internal = match(name)
    const external = customers.has(name)
    const affiliation =
      conflicts.has(name) || (external && byName.has(name))
        ? affiliations[2]
        : internal
          ? affiliations[0]
          : external
            ? affiliations[1]
            : affiliations[2]
    return {
      name,
      affiliation,
      holder: companyCells(entries.holder),
      company: companyCells(entries.company),
      involved,
      count: involved[0].length
    }
  }).sort((a, b) => b.count - a.count || a.name.localeCompare(b.name, 'zh-CN'))
  const summary = bases.map((basis) => ({
    basis,
    cells: companyCells(companies.flatMap((row) => row[basis][0])),
    exceptions: Array.from(exceptions[basis], ([name, entries]) => ({
      name,
      items: unique(entries)
    }))
  }))
  const byAffiliation = affiliations.map((label) => ({
    label,
    rows: companies.filter((row) => row.affiliation === label)
  }))
  const internalNames = new Set(byAffiliation[0].rows.map((r) => r.name))
  const crossHeld = unique(
    cross
      .filter(({ holder, product }) => internalNames.has(holder) && internalNames.has(product))
      .map((r) => r.entry)
  )
  return { companies, byAffiliation, crossHeld, summary, totals: companyCells(report.entries) }
}
export type CompanyBreakdown = ReturnType<typeof companyBreakdown>

// 选中的年份为固定右端，起止两端和中间所有年份都参与统计。
export function annualWindow(start: number, end: number) {
  return Array.from({ length: end - start + 1 }, (_, i) => start + i)
}

// Earliest known first issue per identity. Only whole-certificate void events enter the annual series.
export function timeline(rows: Entry[]) {
  const first: Entry[] = []
  const voids: Entry[] = []
  for (const group of groupBy(rows, (row) => row.identity).values()) {
    first.push(group.reduce((a, b) => (b.issued && (!a.issued || b.issued < a.issued) ? b : a)))
    voids.push(...group.filter((row) => row.wholeVoid))
  }
  const issued = groupBy(first, (row) => row.issued?.slice(0, 4) || '')
  const revoked = groupBy(voids, (row) => row.revoked?.slice(0, 4) || '')
  const year = (value: number) => {
    const added = issued.get(String(value)) || []
    return {
      name: String(value),
      cells: [
        added,
        unique(revoked.get(String(value)) || []),
        ...kinds.map((kind) => added.filter((row) => row.kind === kind))
      ]
    }
  }
  return {
    year,
    missingIssue: issued.get('') || [],
    missingVoid: unique(revoked.get('') || []),
    years: [...issued.keys(), ...revoked.keys()].filter(Boolean).map(Number)
  }
}
