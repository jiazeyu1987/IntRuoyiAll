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

export const companyColumns = ['累计', '国内 NMPA', '欧盟 CE', '美国 FDA', '有效']

// Membership comes from the tenant's company roster, never from certificate presence.
export function companyBreakdown(report: Report, dimension: Dimension) {
  const buckets = new Map(report.companies.map((company) => [company.id, [] as Entry[]]))
  const exceptional = new Map<string, Entry[]>()
  const labels = { holder: '持证人', company: '产品归属', owner: '数据所属公司' }
  for (const entry of report.entries) {
    let id: string | undefined
    let exception: string | undefined
    if (dimension === 'holder') {
      const name = entry.holder?.trim()
      if (entry.kind === 'FDA' && entry.holderRequired === false) {
        exception = 'FDA 持证人不适用'
      } else if (!name) {
        exception = '持证人未明确'
      } else {
        const matches = report.companies.filter((company) => company.name.trim() === name)
        if (matches.length === 1) id = matches[0].id
        else exception = entry.customerHeld === true ? '外部客户持证人' : '持证人名册未匹配'
      }
    } else if (dimension === 'company' && entry.ownProduct === false) {
      exception = '其他'
    } else {
      const value = dimension === 'company' ? entry.companyId : entry.ownerId
      const name = entry[dimension]?.trim()
      if (value && buckets.has(value)) id = value
      else if (value || name) exception = `${labels[dimension]}名册未匹配`
      else exception = `${labels[dimension]}未明确`
    }
    if (id !== undefined) buckets.get(id)!.push(entry)
    else {
      if (!exceptional.has(exception!)) exceptional.set(exception!, [])
      exceptional.get(exception!)!.push(entry)
    }
  }
  const cells = (entries: Entry[]) => {
    const total = unique(entries)
    return [
      total,
      ...kinds.map((kind) => total.filter((entry) => entry.kind === kind)),
      total.filter((entry) => entry.state === '有效')
    ]
  }
  const matched = cells(Array.from(buckets.values()).flat())
  const separate = unique(Array.from(exceptional.values()).flat())
  return {
    matched,
    separate,
    companies: report.companies
      .map((company) => ({
        name: company.name,
        cells: cells(buckets.get(company.id)!)
      }))
      .sort((a, b) => b.cells[0].length - a.cells[0].length),
    exceptions: Array.from(exceptional, ([name, entries]) => ({ name, cells: cells(entries) }))
  }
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
