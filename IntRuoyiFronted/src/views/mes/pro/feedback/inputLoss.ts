import type { FrontlineRuntimeMaterialVO } from '@/api/mes/pro/feedback'

export interface InputLossDraft {
  materialId: string
  materialName: string
  materialCode?: string
  unitName: string
  quantity: number
}

export const OTHER_INPUT_LOSS = '-1'

export function toggleInputLossReason(selected: string[], id: string) {
  const next = selected.includes(id) ? selected.filter(key => key !== id) : [...selected, id]
  return next.length ? next : [OTHER_INPUT_LOSS]
}

// 未保存计量单位的输入物料按支登记；不推算单件用量。
export function inputLossUnit(material: FrontlineRuntimeMaterialVO) {
  return material.unitName?.trim() ? material.unitName : '支'
}

export function expandInputLosses(materials: FrontlineRuntimeMaterialVO[], all: boolean, count: number): InputLossDraft[] {
  return materials.map(m => {
    if (all && !(Number(m.bomQuantity) > 0)) throw new Error(m.materialName + ' 缺少单件用量')
    return {
      materialId: String(m.materialId), materialName: m.materialName, materialCode: m.materialCode,
      unitName: inputLossUnit(m),
      quantity: all ? Number((Number(m.bomQuantity) * count).toFixed(12)) : count
    }
  })
}

export function captureInputLosses(rows: InputLossDraft[]) {
  const seen = new Set<string>()
  return rows.map(row => {
    if (!Number.isFinite(row.quantity) || row.quantity <= 0)
      throw new Error(row.materialName + ' 损耗数量必须为正数')
    if (seen.has(row.materialId)) throw new Error(row.materialName + ' 请合并相同配件的损耗')
    seen.add(row.materialId)
    return { materialId: row.materialId, quantity: row.quantity }
  })
}
