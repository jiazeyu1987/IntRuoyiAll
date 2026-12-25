import type { CatalogDirectory, CatalogNode } from '@/api/dcc/registrationCertificate/catalog'

export const root: CatalogNode = { id: 0, parentId: 0, depth: 0, name: '全部产品' }
export const levelNames = ['全部产品', '来源', '一级类别', '二级类别', '产品']
export const nodeLabel = (node: CatalogNode) =>
  [node.productSequence, node.name].filter(Boolean).join(' ')

export const buildDirectory = (directory: CatalogDirectory) => {
  const nodes = new Map([root, ...directory.nodes].map(node => [node.id, node]))
  const children = new Map<number, CatalogNode[]>()
  const codes = new Map<number, string[]>()
  for (const node of directory.nodes) {
    if (!children.has(node.parentId)) children.set(node.parentId, [])
    children.get(node.parentId)!.push(node)
  }
  for (const detail of directory.details) {
    if (!codes.has(detail.nodeId)) codes.set(detail.nodeId, [])
    codes.get(detail.nodeId)!.push(detail.productCode ?? '')
  }
  const path = (id: number) => {
    const result: CatalogNode[] = []
    let node = nodes.get(id)
    while (node && node.depth > 0) {
      result.unshift(node)
      node = nodes.get(node.parentId)
    }
    return [root, ...result]
  }
  const fullPath = (id: number) => path(id).map(nodeLabel).join(' / ')
  const ancestors = (id: number) => path(id).slice(1, -1).map(node => node.id)
  const search = (input: string) => {
    const term = input.trim().toLowerCase()
    if (!term) return
    const result = new Set([root.id])
    for (const node of directory.nodes) {
      const chain = path(node.id).slice(1)
      const text = [...chain.map(nodeLabel), ...(codes.get(node.id) ?? [])].join(' ')
      if (text.toLowerCase().includes(term)) chain.forEach(item => result.add(item.id))
    }
    return result
  }
  return { nodes, children, codes, path, fullPath, ancestors, search }
}
export type DirectoryTree = ReturnType<typeof buildDirectory>

export const limitPanelWidth = (value: number, available: number) =>
  Math.max(270, Math.min(Math.round(value), 620, available - 480 - 12))
