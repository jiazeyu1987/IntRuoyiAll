import { displayDecimal } from '@/utils/decimalDisplay'
import type { DeviceParameterRange, DeviceParameterRanges } from '@/api/mes/pro/parameterRanges'

interface NumericRule extends DeviceParameterRanges {
  valueType?: string
  decimalScale?: number | null
}

const contains = (range: DeviceParameterRange, value: number) =>
  range.lowerLimit != null && range.upperLimit != null &&
  value >= range.lowerLimit && value <= range.upperLimit

export const inParameterRanges = (ranges: DeviceParameterRange[], value: number) =>
  ranges.some((range) => contains(range, value))

export const formatParameterRanges = (rule: DeviceParameterRanges) => {
  if (!rule.ranges?.length) return ''
  const mode = rule.validationMode === 'REQUIRED' ? '强制' : rule.validationMode === 'REFERENCE' ? '参考' : '未选校验方式'
  const values = rule.ranges.map(({ productSpecification, lowerLimit, upperLimit }) => {
    const model = productSpecification ? `${productSpecification}：` : ''
    return model + (lowerLimit === upperLimit ? `固定 ${displayDecimal(lowerLimit)}` : `${displayDecimal(lowerLimit)}～${displayDecimal(upperLimit)}`)
  })
  return `${mode} · ${values.join('、')}`
}

const precisionError = (rule: NumericRule, value: number) => {
  const scale = rule.valueType === 'INTEGER' ? 0 : rule.decimalScale ?? 6
  if (!Number.isFinite(value)) return '请填写有效数值'
  if (!Number.isInteger(scale) || scale < 0 || scale > 6) return '小数位数必须在 0 到 6 之间'
  if (Number(value.toFixed(scale)) !== value) return scale ? `最多允许 ${scale} 位小数` : '请填写整数'
  return ''
}

export const validateParameterRanges = (rule: NumericRule, target?: number | null) => {
  if (rule.validationMode == null && rule.ranges == null) return ''
  if (rule.validationMode !== 'REFERENCE' && rule.validationMode !== 'REQUIRED') return '请选择参考或强制校验'
  if (!rule.ranges?.length) return '请至少填写一个区间或固定值'
  const models = new Set<string | undefined>()
  for (const [index, row] of rule.ranges.entries()) {
    const label = `第 ${index + 1} 个区间：`
    if (row.lowerLimit == null || row.upperLimit == null) return label + '请填写上下限，固定值填两次相同的数字'
    if (row.lowerLimit > row.upperLimit) return label + '下限不能大于上限'
    const error = precisionError(rule, row.lowerLimit) || precisionError(rule, row.upperLimit)
    if (error) return label + error
    const model = row.productSpecification
    if (model != null && (!model.trim() || model.trim() !== model)) return label + '产品型号不能是空白或带首尾空格'
    models.add(model ?? undefined)
  }
  if (models.size > 1 && models.has(undefined)) return '请为所有区间填写产品型号，或全部留空'
  if (target != null) {
    const error = precisionError(rule, target)
    if (error) return '默认值：' + error
    for (const model of models) {
      if (!rule.ranges.some((r) => (r.productSpecification ?? undefined) === model && contains(r, target))) {
        return `默认值不在${model ? `型号 ${model} 的` : ''}允许范围内，没有共同默认值时请留空`
      }
    }
  }
  return ''
}

/** 参考越界仅提示；数值格式和强制区间在提交前阻断。 */
export const parameterReadingError = (rule: NumericRule, value: number) => {
  if (rule.validationMode == null && rule.ranges == null) return ''
  const error = precisionError(rule, value)
  if (error) return error
  if (!rule.ranges?.length || !['REFERENCE', 'REQUIRED'].includes(rule.validationMode ?? '')) return '缺少冻结的校验规则'
  const model = rule.ranges[0].productSpecification
  if (rule.ranges.some(r => r.productSpecification !== model)) return '冻结标准包含多个产品型号，不能跨型号校验'
  const standardError = validateParameterRanges(rule)
  if (standardError) return standardError
  return rule.validationMode === 'REQUIRED' && !inParameterRanges(rule.ranges, value)
    ? `超出强制范围，${formatParameterRanges(rule)}` : ''
}
