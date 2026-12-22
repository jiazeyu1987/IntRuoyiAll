export type Target = { type: string; id: string; name: string }
export type Change = {
  actor: string
  path: string
  added: Target[]
  removed: Target[]
  before: number
  after: number
}
export type View = {
  folderId: string
  path: string
  revision: string
  deptIds: string[]
  userIds: string[]
  direct: Target[]
}
export type Person = {
  id: string
  nickname: string
  username: string
  department: string
  positions: string
  unavailable: string
  sources: string[]
  selectable: boolean
}
export type Options = {
  departments: { id: string; name: string; parentId: string; supervisor?: string; count: number; enabled: boolean; covered: boolean }[]
  users: { list: Person[]; total: number }
  eligible: number
  eligibleIds: string[]
  selected: Target[]
  change: Change
  gained: number
  lost: number
  retained: string[]
  children: number
  preview: string
}

export function mergeDraft(old: string[], draft: string[], latest: string[]) {
  const removed = new Set(old.filter(id => !draft.includes(id)))
  return [...new Set([...latest.filter(id => !removed.has(id)), ...draft.filter(id => !old.includes(id))])]
}

export function selectedTargets(original: Target[], selected: Target[], kind: string, query: string) {
  const key = (t: Target) => t.type + t.id
  const before = new Set(original.map(key))
  const after = new Set(selected.map(key))
  const term = query.trim().toLowerCase()
  return [...selected, ...original.filter(t => !after.has(key(t)))].map(t => ({
    ...t, state: !after.has(key(t)) ? '待移除' : before.has(key(t)) ? '已授权' : '新增'
  })).filter(t => t.name.toLowerCase().includes(term) && (kind === '全部' ||
    (kind === '变更' && t.state !== '已授权') || (kind === '个人' && t.type === 'USER') ||
    (kind === '部门' && t.type !== 'USER')))
}
