export interface ProductionOutputMaterialQuantityInput {
  materialId: number | string
  outputQuantity: number | string
  quantityFactor?: number | string | null
  materialName?: string
}

const MAX_JAVA_LONG = 9223372036854775807n

const requireMaterialId = (value: number | string) => {
  const text = String(value).trim()
  if (!/^[1-9]\d{0,18}$/.test(text) || BigInt(text) > MAX_JAVA_LONG) {
    throw new Error('输出物料编号无效，无法计算报工数量。')
  }
  return text
}

const parseDecimalRatio = (value: number | string, label: string, allowZero: boolean) => {
  if (typeof value === 'number' && !Number.isFinite(value)) throw new Error(`${label}无效。`)
  const text = String(value).trim().toLowerCase()
  const match = /^([+-]?)(\d+)(?:\.(\d*))?(?:e([+-]?\d+))?$/.exec(text)
  if (!match) throw new Error(`${label}无效。`)
  const sign = match[1]
  const fraction = match[3] ?? ''
  const exponent = Number(match[4] ?? 0)
  if (!Number.isSafeInteger(exponent) || Math.abs(exponent) > 1000) {
    throw new Error(`${label}超出可计算范围。`)
  }
  let numerator = BigInt(`${match[2]}${fraction}`)
  if (sign === '-') numerator = -numerator
  const scale = fraction.length - exponent
  let denominator = 1n
  if (scale < 0) numerator *= 10n ** BigInt(-scale)
  else if (scale > 0) denominator = 10n ** BigInt(scale)
  if (numerator < 0n || (!allowZero && numerator === 0n)) {
    throw new Error(`${label}${allowZero ? '不能小于 0' : '必须大于 0'}。`)
  }
  return { numerator, denominator }
}

const parsePositiveDecimal = (value: number | string | null | undefined, materialName?: string) => {
  const label = materialName ? `${materialName}的输出物料系数` : '输出物料系数'
  if (value == null) throw new Error(`${label}缺失或无效，请刷新后重试。`)
  const ratio = parseDecimalRatio(value, label, false)
  return ratio
}

const parseNonnegativeDecimal = (value: number | string, materialName?: string) => {
  const label = materialName ? `${materialName}完成数量` : '物料完成数量'
  return parseDecimalRatio(value, label, true)
}

/** Mirrors frontline reporting: max(floor(material output / that material's frozen factor)). */
export function calculateProductionOutputQuantity(materials: ProductionOutputMaterialQuantityInput[]) {
  if (!Array.isArray(materials) || materials.length === 0) {
    throw new Error('缺少输出物料，无法按物料系数计算报工数量。')
  }
  const ids = new Set<string>()
  let maximum = 0n
  for (const material of materials) {
    if (!material || typeof material !== 'object') throw new Error('输出物料明细无效。')
    const id = requireMaterialId(material.materialId)
    if (ids.has(id)) throw new Error('输出物料明细重复，无法计算报工数量。')
    ids.add(id)
    const output = parseNonnegativeDecimal(material.outputQuantity, material.materialName)
    const factor = parsePositiveDecimal(material.quantityFactor, material.materialName)
    const processQuantity = output.numerator * factor.denominator
      / (output.denominator * factor.numerator)
    if (processQuantity > maximum) maximum = processQuantity
  }
  if (maximum > BigInt(Number.MAX_SAFE_INTEGER)) {
    throw new Error('计算后的工序数量超出可用范围。')
  }
  return Number(maximum)
}