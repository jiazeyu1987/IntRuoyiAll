import dayjs from 'dayjs'
import { getMultiFilterOperatorOptions, normalizeMultiFilterCondition,
  type ListMultiFilterCondition, type ListMultiFilterDefinition } from '@/hooks/web/useTableMultiFilter'

export type Period = 'fixed' | 'today' | 'week' | 'month'
export interface FilterPreset { name: string; conditions: ListMultiFilterCondition[]; period: Period }
export interface Presets { items: FilterPreset[]; defaultName?: string }

export function parsePresets(raw?: string): Presets {
  if (!raw) return { items: [] }
  const data = JSON.parse(raw)
  if (!Array.isArray(data?.items) || data.items.length > 8 || data.items.some((item: FilterPreset) =>
    !item || typeof item.name !== 'string' || !item.name.trim() || !Array.isArray(item.conditions) ||
    !item.conditions.length || !['fixed', 'today', 'week', 'month'].includes(item.period)) ||
    (data.defaultName && !data.items.some((item: FilterPreset) => item.name === data.defaultName))) {
    throw new Error('常用筛选数据无效，请在个人中心重置列表偏好')
  }
  return data
}

export function resolvePreset(preset: FilterPreset, fields: ListMultiFilterDefinition[], now = dayjs()) {
  return preset.conditions.map((condition, index) => {
    const field = fields.find(item => item.key === condition.key)
    if (!field || !getMultiFilterOperatorOptions(field).includes(condition.operator)) {
      throw new Error(`筛选项 ${condition.key} 已变化，请重新保存方案`)
    }
    const draft = { ...condition, id: `saved-${index + 1}` }
    if (field.type === 'dateRange' && preset.period !== 'fixed') {
      const start = preset.period === 'month' ? now.startOf('month') :
        preset.period === 'week' ? now.subtract((now.day() + 6) % 7, 'day') : now
      const end = preset.period === 'month' ? now.endOf('month') :
        preset.period === 'week' ? start.add(6, 'day') : now
      draft.value = start.format('YYYY-MM-DD')
      draft.valueEnd = end.format('YYYY-MM-DD')
    }
    const normalized = normalizeMultiFilterCondition(field, draft)
    if (!normalized) throw new Error(`${field.label} 的筛选条件不完整`)
    const values = Array.isArray(normalized.value) ? normalized.value : [normalized.value]
    if (field.options && values.some(value => !field.options!.some(option => option.value === value))) {
      throw new Error(`${field.label} 的选项已变化，请重新保存方案`)
    }
    return normalized
  })
}
