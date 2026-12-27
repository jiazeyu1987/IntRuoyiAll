import type { QaInspectionRegulationMissingFieldVO } from '@/api/mes/qc/template'
import { AQL_VALUES } from '@/utils/qcSampling'
import type { QaItemInspectionState } from './qaRegulationItemInspection'

type Item = QaItemInspectionState & {
  processCode: string
  processName: string
  itemCode: string
  itemName: string
  standardText?: string
  samplingPlanText?: string
  inspectionMethod?: string
  inspectionTool?: string
  resultType?: string
  critical?: boolean
  lowerLimit?: number
  upperLimit?: number
}

type Issue = QaInspectionRegulationMissingFieldVO & { rowIndex?: number; detail: string }
type InspectionRule = { inspectionType: string; required: boolean }
const positiveInteger = (value?: number) => Number.isSafeInteger(value) && Number(value) > 0

// Check all rows, not just the visible page. Keep the real row index for navigating back to the editor.
export function qaRegulationMissingFields(items: Item[], finalReason: string, rules?: InspectionRule[]): Issue[] {
  const issues: Issue[] = []
  const finalProcesses = new Set(items.filter(i => i.finalInspectionEnabled).map(i => i.processCode.trim()))
  if (!finalProcesses.size && !finalReason.trim()) {
    issues.push({ field: 'finalInspectionNotApplicableReason', label: '末检不适用依据', detail: '总览：末检不适用依据' })
  }
  items.forEach((item, rowIndex) => {
    const processCode = item.processCode.trim()
    const itemCode = item.itemCode.trim()
    const add = (field: string, label: string) => {
      const location = [item.processName, item.itemName, itemCode].filter(Boolean).join(' / ')
      issues.push({ processCode, itemCode, rowIndex, field, label,
        detail: `第 ${rowIndex + 1} 行 ${location}：${label}` })
    }
    if (!processCode) add('processCode', 'QA 工序编码')
    if (!item.processName.trim()) add('processName', '工序名称')
    if (!itemCode) add('itemCode', '检验项目编码')
    if (!item.itemName.trim()) add('itemName', '检验项目名称')
    if (!item.standardText?.trim()) add('standardText', '接受标准')
    if (!item.samplingPlanText?.trim()) add('samplingPlanText', '抽样方案原文')
    if (!item.inspectionMethod?.trim()) add('inspectionMethod', '检验方法')
    if (!item.inspectionTool?.trim()) add('inspectionTool', '检验器具及设备')
    if (!item.resultType) add('resultType', '结果类型')
    if (typeof item.critical !== 'boolean') add('critical', '是否关键项')
    if (item.resultType === 'NUMERIC') {
      if (item.lowerLimit == null) add('standardLowerLimit', '数值下限')
      if (item.upperLimit == null) add('standardUpperLimit', '数值上限')
    }
    if (finalProcesses.has(processCode) && !item.finalInspectionEnabled) {
      add('applicableInspectionTypes', '工序末检')
    } else if (!item.firstInspectionEnabled && !item.patrolInspectionEnabled && !item.finalInspectionEnabled) {
      add('applicableInspectionTypes', '适用检验类型')
    }
    if (item.firstInspectionEnabled && !positiveInteger(item.firstInspectionQuantity)) {
      add('firstInspectionQuantity', '首检数量')
    }
    if (item.patrolInspectionEnabled) {
      if (!item.inspectionLevel?.trim()) add('inspectionLevel', '巡检检验水平')
      if (!AQL_VALUES.some(value => value === item.aql)) add('aql', '巡检 AQL')
    }
    if (finalProcesses.has(processCode) && (!item.finalInspectionEnabled || !positiveInteger(item.finalInspectionQuantity))) {
      add('finalInspectionQuantity', '末检数量')
    }
  })
  if (rules) {
    const enabledTypes = new Set(rules.filter(rule => rule.required).map(rule => rule.inspectionType))
    const types = [
      { type: 'FIRST', label: '首检', enabled: (item: Item) => item.firstInspectionEnabled },
      { type: 'PATROL', label: '巡检', enabled: (item: Item) => item.patrolInspectionEnabled },
      { type: 'FINAL', label: '末检', enabled: (item: Item) => item.finalInspectionEnabled }
    ]
    const processNames = (rows: Item[]) => Array.from(new Set(rows.map(item =>
      `${item.processName}（${item.processCode.trim()}）`))).join('、')
    for (const { type, label, enabled } of types) {
      const actualItems = items.filter(enabled)
      const typeLabel = `${label}（${type}）`
      if (enabledTypes.has(type) && !actualItems.length) {
        issues.push({ field: `inspectionTypeCoverage.${type}`, label: `${typeLabel}检验项目`,
          detail: `规程内未找到${typeLabel}检验项目，当前工序为${processNames(items)}` })
      }
      if (!enabledTypes.has(type) && actualItems.length) {
        issues.push({ field: `inspectionTypeCoverage.${type}`, label: `${typeLabel}检验规则`,
          detail: `工序${processNames(actualItems)}已配置${typeLabel}检验项目，但对应检验规则未启用` })
      }
    }
  }
  return issues
}
