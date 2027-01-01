import { layout, type Block, type Page } from './model'
export type Project = { id: number; name: string; content: string }
export type Design = { id: number; blocks: Block[] }

// Only consume the geometry, labels and colors of this user's DCC panels.
// Never evaluate GoView scripts, filters, HTML or data source definitions.
export function projectLayout(project: Project, page: Page): Design {
  const { componentList } = JSON.parse(project.content)
  const template = layout(page)
  const blocks: Block[] = []
  for (const item of componentList) {
    if (item.key !== 'DccPanel' || item.option.page !== page || item.status?.hide) continue
    const { part, title, accent } = item.option
    const base = template.find((b) => b.part === part)
    const { x, y, w, h } = item.attr
    if (
      !base ||
      typeof title !== 'string' ||
      !/^#[a-f0-9]{6,8}$/i.test(accent) ||
      ![x, y, w, h].every(Number.isFinite) ||
      w <= 0 ||
      h <= 0
    )
      throw Error('GoView 文控组件配置无效')
    blocks.push({ ...base, title, accent, x, y, w, h })
  }
  if (!blocks.length) throw Error('GoView 项目缺少文控组件：' + project.name)
  return { id: project.id, blocks }
}
