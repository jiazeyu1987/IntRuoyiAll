import type { RouteMaterialGroup } from '@/api/mes/pro/route/flowconfig'

const memberId = (id: string | number) => {
  if ((typeof id === 'number' && !Number.isSafeInteger(id)) || !/^[1-9]\d*$/.test(String(id))) {
    throw new Error('分组物料编号无效或超出安全整数范围')
  }
  return String(id)
}

export const copyMaterialGroups = (groups?: RouteMaterialGroup[]) =>
  groups?.map((group) => ({
    mode: group.mode,
    materialIds: group.materialIds.map(memberId),
    modelByMaterialId: group.modelByMaterialId ? { ...group.modelByMaterialId } : undefined
  }))

export const setGroupMembers = (group: RouteMaterialGroup, ids: string[]): RouteMaterialGroup => ({
  mode: group.mode,
  materialIds: ids,
  modelByMaterialId: group.mode === 'MODEL'
    ? Object.fromEntries(ids.map((id) => [id, group.modelByMaterialId?.[id] ?? '']))
    : undefined
})

export const validateMaterialGroups = (
  label: string,
  ids: string[],
  groups: RouteMaterialGroup[]
) => {
  const assigned = new Set<string>()
  if (!groups.length) throw new Error(`${label}分组不能为空`)
  groups.forEach(({ mode, materialIds, modelByMaterialId }, index) => {
    const name = `${label}第${index + 1}组`
    if (!['ALL', 'ANY', 'ORDER_LIST', 'MODEL'].includes(mode)) throw new Error(`${name}规则无效`)
    if (!materialIds.length) throw new Error(`${name}请选择物料`)
    if ((mode === 'ANY' || mode === 'MODEL') && materialIds.length < 2) throw new Error(`${name}至少需要两种候选物料`)
    const models = new Set<string>()
    for (const value of materialIds) {
      const id = memberId(value)
      if (assigned.has(id) || !ids.includes(id)) throw new Error(`${name}物料重复或不属于当前工序`)
      assigned.add(id)
      if (mode === 'MODEL') {
        const model = modelByMaterialId?.[id]?.trim()
        if (!model || models.has(model)) throw new Error(`${name}工单型号不能为空或重复`)
        models.add(model)
      }
    }
  })
  if (assigned.size !== ids.length) throw new Error(`${label}还有未分组的物料`)
}
