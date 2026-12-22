import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  getUserTableColumnConfig,
  saveUserTableColumnConfig
} from '@/api/system/userTableColumnConfig'
import type { UserTableColumnState } from '@/hooks/web/useUserTableColumns'
import { listScope, defaultKeys, fieldLabel, selectedTypes } from './listModel'
export const useCurrentListColumns = (applied: any) => {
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
    const base = defaultKeys(types.value, scope.value)
    const extras = [
      'ownerCompanyName',
      ...(scope.value !== 'filing' && types.value.some((t) => t !== 'FDA') ? ['reminder'] : []),
      ...(scope.value !== 'filing' && types.value.includes('DOMESTIC') ? ['firstObtainedDate'] : [])
    ]
    return [...base, ...extras, 'actions'].map((key) => ({
      key,
      label: key === 'actions' ? '操作' : fieldLabel(key, types.value, scope.value),
      visible: base.includes(key) || key === 'actions',
      minWidth: 160,
      sortable: key === 'actions' ? false : 'custom',
      ...(key === 'actions' ? { width: 270, hideable: false, business: false } : {})
    })) as UserTableColumnState[]
  }
  const columns = computed(() => configs[mode.value] ?? (configs[mode.value] = defaults()))
  const loadError = ref('')
  let generation = 0
  const load = async () => {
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
      configs[selectedMode] = base.map((column) => {
        const found = saved?.columns?.find((item) => item.key === column.key)
        const old = legacy.find((item) => item.key === column.key)
        const width = found?.width ?? old?.width ?? column.width
        return {
          ...column,
          // 旧版紧凑操作列的宽度可能已随用户偏好保存到新配置。
          width:
            column.key === 'actions' && column.width != null && width != null
              ? Math.max(column.width, width)
              : width,
          visible:
            column.hideable === false
              ? true
              : found
                ? found.visible
                : old
                  ? old.visible
                  : column.visible
        }
      })
      loadError.value = ''
    } catch (error) {
      loadError.value = '显示字段偏好读取失败，请刷新后重试'
      throw error
    }
  }
  onMounted(load)
  watch(mode, () => {
    void load()
  })
  const save = async (next?: UserTableColumnState[]) => {
    if (next) configs[mode.value] = next
    saving.value = true
    try {
      await saveUserTableColumnConfig({
        tableKey: tableKey.value,
        columns: columns.value.map(({ key, visible, width }) => ({ key, visible, width }))
      })
    } finally {
      saving.value = false
    }
  }
  const reset = async () => {
    configs[mode.value] = defaults()
    await save()
  }
  const drag = async (width: number, _old: number, column: any) => {
    const item = columns.value.find((item) => item.key === column.property)
    if (item) {
      item.width = width
      await save()
    }
  }
  return { columns, tableKey, saving, save, reset, drag, types, loadError }
}
