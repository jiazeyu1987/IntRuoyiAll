import { computed, shallowRef, triggerRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/config/axios'
import { authContextRevision, getAuthSessionId, getTenantId, getVisitTenantId } from '@/utils/auth'
import { useUserStoreWithOut } from '@/store/modules/user'

const url = '/system/user/profile/preferences'
export const preferenceGroups = {
  production: '生产执行', inspection: '检验填报', leader: '组长工作台',
  config: '工艺及规程', record: '批记录及报表', list: '列表及常用筛选'
}
type Group = keyof typeof preferenceGroups
type Key = `${Group}.${string}`
type Snapshot = {
  owner: string
  values: Record<string, string>
  inFlight: Map<Key, { value: string }>
}
const snapshot = shallowRef<Snapshot>()
const owner = () => {
  const user = useUserStoreWithOut().getUser.id
  const tenant = getTenantId()
  const session = getAuthSessionId()
  return user && tenant && session ? JSON.stringify([session, tenant, getVisitTenantId() ?? tenant, user]) : undefined
}
let generation = 0
watch(authContextRevision, () => { generation++; snapshot.value = undefined }, { flush: 'sync' })
export const preferencesReady = computed(() => Boolean(snapshot.value))
export const preferencesEnabled = computed(() => preferencesReady.value && snapshot.value?.values.enabled !== 'false')

// 在页面组件创建之前加载一次；访问租户或登录会话切换后，不复用上一个人的快照。
export async function loadOperationPreferences() {
  const scope = owner()
  if (!scope || snapshot.value?.owner === scope) return
  const requestId = ++generation
  snapshot.value = undefined
  try {
    const values = await request.get<Record<string, string>>({ url })
    if (requestId !== generation || scope !== owner()) return
    if (!values || typeof values !== 'object' || Array.isArray(values) ||
        Object.values(values).some(value => typeof value !== 'string')) throw new Error('偏好数据格式无效')
    snapshot.value = { owner: scope, values, inFlight: new Map() }
  } catch (error) {
    if (requestId === generation && scope === owner()) ElMessage.error(`操作偏好加载失败，已停止读写偏好：${String(error)}`)
  }
}

export function readPreference(key: Key): string | undefined {
  const current = snapshot.value
  if (current && preferencesEnabled.value && current.owner === owner()) {
    return current.inFlight.get(key)?.value ?? current.values[key]
  }
}
export function preferredOption<T extends string>(key: Key, options: readonly T[], initial: T): T {
  const value = readPreference(key)
  return options.find(option => option === value) ?? initial
}

// 同一会话按操作顺序写入，重置不会被较早的请求覆盖。只传界面选项，不传业务表单。
let pending = Promise.resolve()
function enqueue(action: (current: Snapshot) => Promise<void>) {
  const current = snapshot.value
  const operation = pending.then(async () => {
    if (!current || current !== snapshot.value || current.owner !== owner()) throw new Error('账号或租户已切换，请重新加载页面')
    await action(current)
    if (current !== snapshot.value || current.owner !== owner()) throw new Error('操作期间账号或租户已切换')
  })
  pending = operation.catch(error => { ElMessage.error(`操作偏好未保存：${String(error)}`) })
  return operation
}

function save(key: Key | 'enabled', value: string) {
  return enqueue(async current => {
    if (key !== 'enabled' && current.values.enabled === 'false') return
    if (current.values[key] === value) return
    if (await request.put<boolean>({ url, data: { key, value } }) !== true) throw new Error('保存未确认')
    current.values[key] = value
    if (key === 'enabled' && current === snapshot.value) triggerRef(snapshot)
  })
}
export async function savePreference(key: Key, value: string) {
  if (!preferencesEnabled.value) throw new Error('请先开启操作偏好')
  await save(key, value)
}
export function rememberPreference(key: Key, value: string) {
  const current = snapshot.value
  if (!current || !preferencesEnabled.value || !value || current.owner !== owner()) return
  // 连续切单可能快于网络写入。只在当前会话内暂记最后一次选择；失败提示由队列统一处理。
  const choice = { value }
  current.inFlight.set(key, choice)
  const clear = () => {
    if (current.inFlight.get(key) === choice) current.inFlight.delete(key)
  }
  void save(key, value).then(clear, clear)
}
export const setPreferencesEnabled = (enabled: boolean) => save('enabled', String(enabled))
export const resetPreferences = (group: Group | 'all') => enqueue(async current => {
  if (await request.delete<boolean>({ url, params: { group } }) !== true) throw new Error('重置未确认')
  for (const key of Object.keys(current.values)) {
    if (key !== 'enabled' && (group === 'all' || key.startsWith(`${group}.`))) delete current.values[key]
  }
})
