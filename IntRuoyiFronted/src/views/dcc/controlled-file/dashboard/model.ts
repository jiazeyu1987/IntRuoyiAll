export type Page = 'qms' | 'archive'
export type Folder = { id: string; parent: string; name: string; archive: boolean }
export type Entry = {
  id: string
  master: string
  folder: string | null
  name: string
  number: string
  version: string
  uploaded: string | null
  changeKind: 'NEW' | 'REVISION'
  archiveKind: '升版替换' | '正式作废' | '目录迁入' | null
  qms: boolean
}
export type Report = {
  month: string
  canArchive: boolean
  canQms: boolean
  folders: Folder[]
  files: Entry[]
}
export type Branch = {
  id: string
  name: string
  children: Branch[]
  direct: Entry[]
  rows: Entry[]
}
export type Group = { name: string; rows: Entry[]; versions?: boolean }
export const titles = { qms: 'QMS 体系文件全景', archive: '文件升版与归档分析' }
export const pages: Page[] = ['qms', 'archive']
export const endpoint = '/dcc/controlled-file/dashboard'
export const accent = '#295ede'
export const activityColors = { NEW: '#008576', REVISION: '#b95408' }
export const archiveColors = { 升版替换: '#f49b46', 正式作废: '#df5871', 目录迁入: '#8874dc' }
export const tabs = { qms: 'QMS 现行文件', archive: '升版与归档' }
export function layout(page: Page) {
  const box = (part: string, title: string, x: number, y: number, w: number, h: number) => ({
    part,
    title,
    x,
    y,
    w,
    h,
    accent,
    page
  })
  const header = box('header', tabs[page], 38, 1010, 1844, 56)
  return page === 'qms'
    ? [
        header,
        box('metrics', '现行受控文件', 38, 32, 1014, 232),
        box('tree', '体系文件分布', 38, 264, 1014, 728),
        box('trend', '文件上传趋势', 1080, 32, 802, 318),
        box('recent', '最近文件动态', 1080, 350, 802, 642)
      ]
    : [
        header,
        box('metrics', '作废目录内文件', 38, 32, 392, 326),
        box('tree', '作废文件分布', 38, 386, 714, 606),
        box('methods', '文件归档构成', 430, 32, 1452, 326),
        box('ranking', '文件升版分析', 780, 386, 1102, 606)
      ]
}
export type Block = ReturnType<typeof layout>[number]

export function hierarchy(data: Report, page: Page) {
  const make = (id: string, name: string): Branch => ({
    id,
    name,
    children: [],
    direct: [],
    rows: []
  })
  const archive = page === 'archive'
  const root = make('0', archive ? '作废文件夹' : 'QMS')
  const nodes = new Map([['0', root]])
  const folders = data.folders.filter((f) => f.archive === archive)
  for (const f of folders) nodes.set(f.id, make(f.id, f.name))
  for (const f of folders) {
    const parent = nodes.get(f.parent)
    if (!parent) throw new Error('目录缺少上级：' + f.name)
    parent.children.push(nodes.get(f.id)!)
  }
  for (const file of data.files) {
    if (!!file.archiveKind !== archive) continue
    const node = nodes.get(file.folder ?? '0')
    if (!node) throw new Error('文件缺少可见目录：' + file.number)
    node.direct.push(file)
  }
  const visited = new Set<string>()
  function count(node: Branch) {
    visited.add(node.id)
    node.rows = node.direct.concat(...node.children.map(count))
    return node.rows
  }
  count(root)
  if (visited.size !== nodes.size) throw new Error('目录存在循环，请检查文件夹层级')
  return root
}

export function branchPath(node: Branch, id: string): Branch[] {
  if (!id || id === node.id) return [node]
  if (id === 'direct-' + node.id) return [node, directBranch(node)]
  for (const child of node.children) {
    const result = branchPath(child, id)
    if (result.length) return [node, ...result]
  }
  return []
}
export function directBranch(node: Branch): Branch {
  return {
    id: 'direct-' + node.id,
    name: '本级文件',
    rows: node.direct,
    direct: node.direct,
    children: []
  }
}
export function summarize(data: Report, qmsFolder = '') {
  const tree = hierarchy(data, 'qms')
  const trail = branchPath(tree, qmsFolder)
  const selected = trail[trail.length - 1]
  const current = selected?.rows ?? []
  // Scope activity by visible current masters. Old versions store their archive location.
  const masters = qmsFolder ? new Set(current.map((f) => f.master)) : undefined
  const archive = data.files.filter((f) => f.archiveKind)
  const activity = data.files
    .filter((f) => f.qms && (!masters || masters.has(f.master)))
    .sort(
      (a, b) =>
        (b.uploaded || '').localeCompare(a.uploaded || '') ||
        b.id.length - a.id.length ||
        b.id.localeCompare(a.id)
    )
  const revisions = activity.filter((f) => f.changeKind === 'REVISION')
  const chains = new Map<string, Entry[]>()
  for (const row of revisions) {
    if (!chains.has(row.master)) chains.set(row.master, [])
    chains.get(row.master)!.push(row)
  }
  const ranking = Array.from(chains.values()).sort((a, b) => b.length - a.length)
  const methods = Object.entries(archiveColors).map(([name, color]) => ({
    name,
    color,
    rows: archive.filter((f) => f.archiveKind === name)
  }))
  const [year, month] = data.month.split('-').map(Number)
  const months = Array.from({ length: 12 }, (_, i) => {
    const key = new Date(Date.UTC(year, month - 12 + i, 1)).toISOString().slice(0, 7)
    const rows = activity.filter((f) => f.uploaded?.startsWith(key))
    return {
      key,
      first: rows.filter((f) => f.changeKind === 'NEW'),
      revisions: rows.filter((f) => f.changeKind === 'REVISION')
    }
  })
  const latest = months[11]
  const metrics = {
    qms: [
      { name: 'QMS 现行文件', rows: current, allowed: data.canQms },
      { name: '作废目录内文件', rows: archive, allowed: data.canArchive },
      { name: '本月首次上传', color: activityColors.NEW, rows: latest.first, allowed: data.canQms },
      {
        name: '本月线下升版',
        color: activityColors.REVISION,
        rows: latest.revisions,
        allowed: data.canQms
      },
      {
        name: '累计线下升版',
        color: activityColors.REVISION,
        rows: revisions,
        allowed: data.canQms
      }
    ],
    archive: [
      { name: '累计线下升版', rows: revisions, allowed: data.canQms },
      { name: '涉及文件', rows: ranking.map((rows) => rows[0]), allowed: data.canQms },
      ...methods.map((item) => ({ ...item, allowed: data.canArchive }))
    ]
  }
  return { tree, trail, selected, metrics, methods, months, activity, ranking, current, archive }
}
export type Stats = ReturnType<typeof summarize>
export function percent(count: number, total: number) {
  return total ? Number(((100 * count) / total).toFixed(1)) + '%' : '—'
}
export function mainBranch(root: Branch) {
  const biggest = root.children.reduce<Branch | undefined>(
    (best, node) => (!best || node.rows.length > best.rows.length ? node : best),
    undefined
  )
  return biggest && biggest.children.length && biggest.rows.length > root.rows.length / 2
    ? biggest
    : undefined
}
// Split each rectangle in proportion to file counts along its longer axis.
export function folderTiles(root: Branch) {
  const main = root.id === '0' ? mainBranch(root) : undefined
  const nodes = root.children.filter((n) => n !== main)
  if (main) {
    nodes.push(...main.children)
    if (main.direct.length) nodes.push({ ...directBranch(main), name: main.name + ' · 本级' })
  }
  if (root.direct.length) nodes.push(directBranch(root))
  const sorted = nodes.filter((n) => n.rows.length).sort((a, b) => b.rows.length - a.rows.length)
  const tiles: { node: Branch; x: number; y: number; w: number; h: number; parent: string }[] = []
  const mainIds = new Set(main?.children.map((n) => n.id))
  function split(items: Branch[], x: number, y: number, w: number, h: number) {
    if (items.length === 1) {
      const node = items[0]
      tiles.push({ node, x, y, w, h, parent: main && mainIds.has(node.id) ? main.name : root.name })
      return
    }
    const total = items.reduce((sum, n) => sum + n.rows.length, 0)
    let cut = 1,
      weight = items[0].rows.length
    while (
      cut < items.length - 1 &&
      Math.abs(total / 2 - weight - items[cut].rows.length) < Math.abs(total / 2 - weight)
    ) {
      weight += items[cut++].rows.length
    }
    const fraction = weight / total
    if (w >= h) {
      split(items.slice(0, cut), x, y, w * fraction, h)
      split(items.slice(cut), x + w * fraction, y, w * (1 - fraction), h)
    } else {
      split(items.slice(0, cut), x, y, w, h * fraction)
      split(items.slice(cut), x, y + h * fraction, w, h * (1 - fraction))
    }
  }
  if (sorted.length) split(sorted, 0, 0, 924, 374)
  return tiles
}
export function dailyActivity(rows: Entry[], days: number, today = new Date(), month?: string) {
  const date = today.toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' })
  let end = Date.parse(date)
  // 本月以报表月份为准，跨月后仍可查看刷新前的报表。
  if (!days && month) {
    const [year, number] = month.split('-').map(Number)
    if (!date.startsWith(month)) end = Date.UTC(year, number, 0)
    days = new Date(end).getUTCDate()
  }
  const buckets = Array.from({ length: days }, (_, i) => ({
    key: new Date(end - (days - i - 1) * 86400000).toISOString().slice(0, 10),
    first: [] as Entry[],
    revisions: [] as Entry[]
  }))
  const byDay = new Map(buckets.map((b) => [b.key, b]))
  for (const row of rows) {
    const bucket = row.uploaded && byDay.get(row.uploaded.slice(0, 10))
    if (bucket) (row.changeKind === 'NEW' ? bucket.first : bucket.revisions).push(row)
  }
  return buckets
}
