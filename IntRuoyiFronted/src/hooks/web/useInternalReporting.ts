import { onActivated, onBeforeUnmount, onDeactivated, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/config/axios'
import { authContextRevision } from '@/utils/auth'

const url = '/mes/pro/internal-reporting-setting'
const revision = ref(0)

export async function setInternalReporting(enabled: boolean) {
  const updated = await request.put({ url, data: { enabled } })
  if (updated !== true) throw new Error('内部工序报工设置保存失败')
  revision.value++
}

export function useInternalReporting(
  inScope: () => boolean = () => true,
  runtimeSetting?: () => { enabled: boolean } | undefined
) {
  const enabled = ref<boolean>()
  let active = false
  let generation = 0

  const load = async () => {
    const current = ++generation
    if (!active || !inScope()) return
    try {
      const data = await request.get({ url })
      if (current !== generation) return
      if (typeof data?.enabled !== 'boolean') throw new Error('内部工序报工设置无效')
      enabled.value = data.enabled
    } catch (error) {
      if (current !== generation) return
      if (!runtimeSetting) enabled.value = undefined
      ElMessage.error(error instanceof Error ? error.message : '内部工序报工设置读取失败')
    }
  }
  if (runtimeSetting) {
    // 新工序响应优先于在它之前发出的焦点刷新。读取工序缓存不会触发此监听。
    watch(runtimeSetting, (setting) => {
      if (!setting || !inScope()) return
      generation++
      enabled.value = setting.enabled
    }, { flush: 'sync', immediate: true })
  }
  let reactivating = false
  const activate = () => {
    if (active) return
    active = true
    window.addEventListener('focus', load)
    if (!runtimeSetting || reactivating) void load()
    reactivating = true
  }
  const deactivate = () => {
    active = false
    generation++
    window.removeEventListener('focus', load)
  }
  watch([authContextRevision, inScope], () => {
    enabled.value = undefined
    void load()
  }, { flush: 'sync' })
  watch(revision, load)
  onMounted(activate)
  onActivated(activate)
  onDeactivated(deactivate)
  onBeforeUnmount(deactivate)
  // 一线生产的首次状态随工序配置返回。重新激活或切换设置时才刷新，签署不等待独立请求。
  return enabled
}
