export const markets = { DOMESTIC: '国内 NMPA', CE: '欧盟 CE', FDA: '美国 FDA' }
export type Market = keyof typeof markets
export const kinds = Object.keys(markets) as Market[]
export const states = ['有效', '暂停', '失效', '撤销'] as const
export type Dimension = 'holder' | 'company' | 'owner'
export type Entry = {
  identity: string
  kind: Market
  category?: string
  product?: string
  number?: string
  holder?: string
  companyId?: string
  company?: string
  ownerId: string
  owner?: string
  state: (typeof states)[number]
  issued?: string
  revoked?: string
  wholeVoid: boolean
}
export type Report = { year: number; entries: Entry[] }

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
