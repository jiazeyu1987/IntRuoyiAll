import type { QaBatchRange } from '@/api/mes/qc/template'

// 具体范围名和订单范围键都是字符串，数值选项不会与它们重名。
export const ALL_PQC_RANGES = 0

export interface QaRangeStep {
  key: string
  name: string
}

export const rangeConditions: Record<QaBatchRange['mode'], string> = {
  BEFORE: '指定工序之前（不含）',
  THROUGH: '指定工序及之前',
  ONLY: '仅指定工序',
  AFTER: '指定工序之后（不含）',
  FROM: '指定工序及之后',
  BETWEEN: '两个工序之间',
  CUSTOM: '自选多个工序'
}

const matchRange = (rule: QaBatchRange, steps: QaRangeStep[]) => {
  const start = steps.findIndex(step => step.key === rule.startKey)
  if (rule.mode !== 'CUSTOM' && start < 0) return []
  switch (rule.mode) {
    case 'BEFORE': return steps.slice(0, start)
    case 'THROUGH': return steps.slice(0, start + 1)
    case 'ONLY': return [steps[start]]
    case 'AFTER': return steps.slice(start + 1)
    case 'FROM': return steps.slice(start)
    case 'BETWEEN': {
      const end = steps.findIndex(step => step.key === rule.endKey)
      return end > start ? steps.slice(start + Number(!rule.includeStart), end + Number(rule.includeEnd)) : []
    }
    case 'CUSTOM': return steps.filter(step => rule.processKeys?.includes(step.key))
  }
}

export const previewBatchRanges = (rules: QaBatchRange[], steps: QaRangeStep[]) => {
  const covered = new Set<string>()
  const names = new Set<string>()
  const issues = new Set<string>()
  const members = rules.map((rule, index) => {
    const name = rule.name.trim()
    if (!name) issues.add(`第 ${index + 1} 段未命名`)
    else if (names.has(name)) issues.add(`范围名称重复：${name}`)
    names.add(name)
    const selected = matchRange(rule, steps)
    if (!selected.length || (rule.mode === 'CUSTOM' && selected.length !== rule.processKeys?.length)) {
      issues.add(`第 ${index + 1} 段的工序为空或已变更，请重新选择`)
    }
    for (const step of selected) {
      if (covered.has(step.key)) issues.add(`${step.name} 被重复划分`)
      covered.add(step.key)
    }
    return selected.map(step => step.name).join('、')
  })
  const missing = steps.filter(step => !covered.has(step.key))
  if (rules.length && missing.length) issues.add('未划分：' + missing.map(step => step.name).join('、'))
  return { members, issues: [...issues] }
}
