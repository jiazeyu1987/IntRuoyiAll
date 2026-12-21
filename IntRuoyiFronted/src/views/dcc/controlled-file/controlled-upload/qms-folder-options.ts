import type { ProjectFolder } from '@/api/dcc/controlledFile/projectAttributes'
import { buildProjectFolderTree } from '../basic-data/components/project-folder-tree'

export interface QmsFolderOption {
  value: string
  name: string
  path: string
  disabled: boolean
  children: QmsFolderOption[]
}

/** Same source and sibling order as browsing; import candidates still control selection. */
export const buildQmsFolderOptions = (
  projectId: string, folders: ProjectFolder[], importableIds: Set<string>
): QmsFolderOption[] => {
  const map = (nodes: ReturnType<typeof buildProjectFolderTree>, parents: string[]): QmsFolderOption[] =>
    nodes.map(node => {
      const names = [...parents, node.name]
      return {
        value: String(node.id), name: node.name, path: names.join(' / '),
        disabled: !node.active || !importableIds.has(String(node.id)),
        children: map(node.children, names)
      }
    })
  return map(buildProjectFolderTree(projectId, folders), [])
}
