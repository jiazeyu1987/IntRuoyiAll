import type { CraftParameter } from '@/api/mes/pro/craft'

/** 在保存和预览共用入口检查必填默认值，后端仍负责完整规则校验。 */
export const validateCraftParameterDefaults = (parameters: CraftParameter[]): string => {
  for (const [index, parameter] of parameters.entries()) {
    const parameterName = parameter.parameterName || parameter.parameterCode || '未命名参数'
    const codeSuffix = parameter.parameterCode && parameterName !== parameter.parameterCode
      ? `（${parameter.parameterCode}）` : ''
    const label = `第${index + 1}行参数“${parameterName}”${codeSuffix}`
    if (
      parameter.valueType === 'BOOLEAN' &&
      parameter.defaultValue !== 0 &&
      parameter.defaultValue !== 1
    ) {
      return `${label}的默认值：请选择“是”或“否”`
    }
    if (parameter.valueType === 'SELECT') {
      let options: unknown
      try {
        options = JSON.parse(parameter.optionValuesJson || '[]')
      } catch {
        return `${label}的下拉选项格式无效，请重新填写选项`
      }
      if (
        !Array.isArray(options) ||
        !options.length ||
        options.some((value) => typeof value !== 'string' || !value.trim())
      ) {
        return `${label}的下拉选项：至少填写一个有效选项，不能包含空选项`
      }
      const values = options.map((value: string) => value.trim())
      if (!parameter.defaultText?.trim() || !values.includes(parameter.defaultText.trim())) {
        return `${label}的默认值：请填写下拉选项中的值`
      }
    }
  }
  return ''
}
