import type { DccFileTypeTaxonomyUploadOption } from '@/api/dcc/controlledFile/fileTypeTaxonomies'

export interface UploadFileTypePath {
  id: string
  names: string[]
  leaf: boolean
  approvalSourceMode: DccFileTypeTaxonomyUploadOption['approvalSourceMode']
  uploadBlocker: string | null
}

export interface UploadFileTypeCandidate extends UploadFileTypePath {
  permissionHint: string | null
  canUpload: boolean
}

/** Category grants are additive; library grants are owned by the selected library. */
export const buildUploadFileTypeCandidates = (
  paths: Map<string, UploadFileTypePath>,
  categories: Array<{ active: boolean; fileTypeTaxonomyId?: number | string | null; canView?: boolean; canUpload?: boolean }>,
  library: boolean,
  projectCanUpload: boolean
): UploadFileTypeCandidate[] => [...paths.values()].filter(path => path.leaf).flatMap(path => {
  const bound = categories.filter(category => category.active && String(category.fileTypeTaxonomyId) === path.id)
  if (!library && !bound.some(category => category.canView === true || category.canUpload === true)) return []
  const categoryCanUpload = library || bound.some(category => category.canUpload === true)
  const permissionHint = !categoryCanUpload ? '仅有浏览权限，不能上传'
    : !projectCanUpload ? '当前项目或文件库没有上传权限' : null
  return [{ ...path, canUpload: categoryCanUpload && projectCanUpload, permissionHint }]
})
export const uploadFileTypeIdentity = (value: unknown): string => {
  if (typeof value === 'number' && !Number.isSafeInteger(value)) throw new Error('文件类型身份发生精度损失')
  if (typeof value !== 'number' && typeof value !== 'string') throw new Error('文件类型身份缺失')
  const id = String(value)
  if (!/^[1-9][0-9]*$/.test(id) || BigInt(id) > 9223372036854775807n) throw new Error('文件类型身份不合法')
  return id
}
export const buildUploadFileTypePaths = (rows: DccFileTypeTaxonomyUploadOption[]): Map<string, UploadFileTypePath> => {
  if (!Array.isArray(rows)) throw new Error('正式文件类型候选缺失')
  const byId = new Map<string, DccFileTypeTaxonomyUploadOption>()
  const collect = (values: DccFileTypeTaxonomyUploadOption[]) => {
    for (const row of values) {
      const id = uploadFileTypeIdentity(row.id)
      if (byId.has(id) || row.active !== true || !row.name?.trim()) throw new Error('正式文件类型候选包含重复或失效身份')
      byId.set(id, row)
      if (row.children) collect(row.children)
    }
  }
  collect(rows)
  const paths = new Map<string, UploadFileTypePath>(), visiting = new Set<string>()
  const resolve = (id: string): UploadFileTypePath => {
    const saved = paths.get(id)
    if (saved) return saved
    const row = byId.get(id)
    if (!row || visiting.has(id)) throw new Error('文件类型上级路径缺失或循环')
    visiting.add(id)
    const parentId = row.parentId == null || String(row.parentId) === '0' ? null : uploadFileTypeIdentity(row.parentId)
    const names = [...(parentId ? resolve(parentId).names : []), row.name]
    const leaf = ![...byId.values()].some(child => child.parentId != null && String(child.parentId) === id)
    const result = { id, names, leaf, approvalSourceMode: row.approvalSourceMode, uploadBlocker: row.uploadBlocker }
    visiting.delete(id); paths.set(id, result)
    return result
  }
  for (const id of byId.keys()) resolve(id)
  return paths
}
