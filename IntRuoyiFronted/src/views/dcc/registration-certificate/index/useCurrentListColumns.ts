import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  getUserTableColumnConfig,
  saveUserTableColumnConfig
} from '@/api/system/userTableColumnConfig'
import type { UserTableColumnState } from '@/hooks/web/useUserTableColumns'
import { mergedKey, listScope, defaultKeys, fieldLabel, selectedTypes } from './listModel'
const widths: Record<string, number> = {
  certificateType: 115, certificateStatus: 132, productName: 246, displayNumber: 215, catalogProductCode: 140,
  projectCode: 145, classification: 132, effectiveDate: 128, expiryDate: 128, actions: 88
}
export const useCurrentListColumns = (applied: any, withDirectory = true) => {
  const configs = reactive<Record<string, UserTableColumnState[]>>({})
  const saving = ref(false)
  const types = computed(() => selectedTypes(applied.value.combinedFilters))
  const scope = computed(() => listScope(applied.value.combinedFilters))
  const mode = computed(() => {
    if (scope.value === 'filing') return 'DOMESTIC-FILING'
    if (scope.value === 'domesticRegistration') return 'DOMESTIC-REGISTRATION'
    return types.value.join('-')
  })
  const tableKey = computed(() => `dcc.registrationCertificate.current.listV3.${mode.value}`)
  const defaults = () => {
    const base = defaultKeys(types.value, scope.value).filter(key => withDirectory || key !== 'catalogProductCode')
    const extras = [
      'ownerCompanyName',
      ...(scope.value !== 'filing' && types.value.some((t) => t !== 'FDA') ? ['reminder'] : []),
      ...(scope.value !== 'filing' && types.value.includes('DOMESTIC') ? ['firstObtainedDate'] : [])
    ]
    return [...base, ...extras, 'actions'].map((key) => ({
      key,
      label: key === 'actions' ? '操作' : fieldLabel(key, types.value, scope.value),
      visible: base.includes(key) || key === 'actions',
      minWidth: widths[key] ?? 156,
      sortable: key === 'actions' || key === 'certificateStatus' ? false : 'custom',
      ...(key === 'actions' ? { width: widths.actions, hideable: false, movable: false, business: false } : {})
    })) as UserTableColumnState[]
  }
  const columns = computed(() => configs[mode.value] ?? (configs[mode.value] = defaults()))
  const loadError = ref('')
  const loading = ref(false)
  let generation = 0
  const load = async () => {
    loading.value = true
    const current = ++generation,
      key = tableKey.value,
      selectedMode = mode.value,
      base = defaults()
    try {
      const saved = await getUserTableColumnConfig(key)
      if (current !== generation) return
      let legacy: any[] = []
      if (!saved?.columns?.length && scope.value !== 'filing')
        legacy =
          (
            await getUserTableColumnConfig(
              'dcc.registrationCertificate.current.attributeModificationV2'
            )
          )?.columns ?? []
      if (current !== generation) return
      const preferences = saved?.columns?.length ? saved.columns : legacy
      const order = [...new Set((saved?.columns ?? []).map(item => mergedKey(item.key)))]
      const migrated = base.map((column) => {
        const found = preferences.filter(item => mergedKey(item.key) === column.key)
        const width = found.find(item => item.key === column.key)?.width ?? found[0]?.width
        return {
          ...column,
          width: column.key === 'actions' ? widths.actions : width,
          visible: column.hideable === false || (found.length ? found.some(item => item.visible) : column.visible)
        }
      })
      // The old list had separate language and certificate number columns. Keep their first saved position.
      const existing = migrated.filter(column => order.includes(column.key) && column.key !== 'actions')
        .sort((left, right) => order.indexOf(left.key) - order.indexOf(right.key))
      for (const [index, column] of migrated.entries()) {
        if (!existing.includes(column)) existing.splice(index, 0, column)
      }
      configs[selectedMode] = existing
      loadError.value = ''
    } catch (error) {
      if (current === generation) loadError.value = '显示字段偏好读取失败，请重试。' + String(error)
    } finally {
      if (current === generation) loading.value = false
    }
  }
  onMounted(load)
  watch(mode, () => {
    void load()
  })
  const save = async (next?: UserTableColumnState[]) => {
    const selectedMode = mode.value
    const proposed = (next ?? columns.value).map(column => ({ ...column }))
    saving.value = true
    try {
      await saveUserTableColumnConfig({
        tableKey: tableKey.value,
        columns: proposed.map(({ key, visible, width }) => ({ key, visible, width }))
      })
      configs[selectedMode] = proposed
      if (selectedMode === mode.value) loadError.value = ''
    } catch (error) {
      loadError.value = '显示字段未保存。请重新读取已保存的偏好。' + String(error)
    } finally {
      saving.value = false
    }
  }
  const reset = () => save(defaults())
  const drag = async (width: number, _old: number, column: any) => {
    if (columns.value.some(item => item.key === column.property)) {
      await save(columns.value.map(item => item.key === column.property ? { ...item, width } : item))
    }
  }
  return { columns, tableKey, saving, save, reset, drag, types, loadError, loading, load }
}
