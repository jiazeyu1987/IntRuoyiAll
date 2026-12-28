// 只处理在制工单的产品计件单位，领料、物料损耗仍按各自单据展示。
export function productQuantityUnit(unit?: string | null): string {
  const name = unit?.trim()
  if (!name) return '单位未记录'
  return name.toLowerCase() === 'pcs' ? '支' : name
}
