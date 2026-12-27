import { isServiceUnavailable, showServiceUnavailable } from '@/utils/serviceAvailability'
import { ElMessage } from 'element-plus'
import * as ConfigApi from '@/api/infra/config'
import { getInfo, loginOut } from '@/api/login'
import { sessionExit } from '@/utils/sessionExit'
import { getAuthSessionId } from '@/utils/auth'
import { ref } from 'vue'

const IDLE_LOGOUT_MINUTES_CONFIG_KEY = 'system.login.idle-timeout-minutes'
const MIN_IDLE_LOGOUT_MINUTES = 1
const MAX_IDLE_LOGOUT_MINUTES = 1440
const IDLE_EVENTS = ['mousemove', 'mousedown', 'keydown', 'touchstart', 'scroll'] as const

export const useIdleLogout = () => {
  const remaining = ref(0)
  const checking = ref(false)
  const checkError = ref('')
  const session = getAuthSessionId()
  let deadline = 0
  let timer: number | null = null
  let idleTimeoutMs: number | null = null
  let handlingLogout = false
  let disposed = false

  const clearTimer = () => {
    if (timer !== null) {
      window.clearTimeout(timer)
      timer = null
    }
  }

  const handleLogout = async (manual = false) => {
    if (handlingLogout || sessionExit.pending || session !== getAuthSessionId()) return
    handlingLogout = true
    sessionExit.pending = true
    clearTimer()
    remaining.value = 0
    try {
      await loginOut()
    } catch (error) {
      console.error('服务端退出未确认', error)
      ElMessage.error('服务端退出未确认，已结束本地登录')
    } finally {
      if (session === getAuthSessionId()) await sessionExit.finish(manual ? 'manual' : 'idle')
      else sessionExit.pending = false
    }
  }

  const tick = () => {
    clearTimer()
    if (disposed || sessionExit.pending || session !== getAuthSessionId()) return
    const left = deadline - Date.now()
    if (left <= 0) return void handleLogout()
    remaining.value = left <= 60000 ? Math.ceil(left / 1000) : 0
    timer = window.setTimeout(tick, left > 60000 ? left - 60000 : Math.min(left, 1000))
  }

  const resetTimer = () => {
    if (handlingLogout || idleTimeoutMs === null || sessionExit.pending) return
    deadline = Date.now() + idleTimeoutMs
    tick()
  }

  const continueSession = async () => {
    if (checking.value || handlingLogout || sessionExit.pending) return
    checking.value = true
    checkError.value = ''
    try {
      const info = await getInfo()
      if (!info?.user?.id) throw new Error('未能确认当前登录身份')
      if (!disposed && session === getAuthSessionId() && !sessionExit.pending) {
        if (Date.now() >= deadline) tick()
        else resetTimer()
      }
    } catch (error) {
      if (!sessionExit.pending) {
        checkError.value = error instanceof Error ? error.message : '登录校验失败，请重试'
      }
    } finally {
      checking.value = false
    }
  }

  const parseIdleLogoutMinutes = (value: unknown) => {
    const normalized = typeof value === 'string' ? value : value == null ? '' : String(value)
    if (!/^[1-9]\d*$/.test(normalized)) {
      throw new Error('登录空闲退出配置无效')
    }
    const minutes = Number(normalized)
    if (
      !Number.isSafeInteger(minutes) ||
      minutes < MIN_IDLE_LOGOUT_MINUTES ||
      minutes > MAX_IDLE_LOGOUT_MINUTES
    ) {
      throw new Error('登录空闲退出配置无效')
    }
    return minutes
  }

  const handleIdleLogoutConfigError = async (error: unknown) => {
    if (sessionExit.pending) return
    console.error('Idle logout configuration is unavailable.', error)
    if (isServiceUnavailable(error)) {
      clearTimer()
      idleTimeoutMs = null
      showServiceUnavailable()
      return
    }
    ElMessage.error('登录空闲退出配置无效，请联系管理员')
    if (error instanceof Error && error.message === '登录空闲退出配置无效') await handleLogout(true)
  }

  const loadIdleLogoutConfig = async () => {
    try {
      const value = await ConfigApi.getConfigKey(IDLE_LOGOUT_MINUTES_CONFIG_KEY)
      if (disposed) {
        return
      }
      idleTimeoutMs = parseIdleLogoutMinutes(value) * 60 * 1000
      resetTimer()
    } catch (error) {
      if (!disposed) {
        await handleIdleLogoutConfigError(error)
      }
    }
  }

  const handleActivity = (event: Event) => {
    if (checking.value || (event.target instanceof Element && event.target.closest('.session-warning'))) return
    if (deadline && Date.now() >= deadline) return tick()
    if (remaining.value) {
      // Moving the pointer towards the dialog must not dismiss the exit button.
      if (event.type !== 'mousemove' || (event.target instanceof Element && !event.target.closest('.el-overlay'))) {
        void continueSession()
      }
      return
    }
    resetTimer()
  }

  const handleVisibilityChange = () => {
    if (!document.hidden && deadline) {
      tick()
    }
  }

  onMounted(() => {
    disposed = false
    IDLE_EVENTS.forEach((eventName) => window.addEventListener(eventName, handleActivity, { passive: true }))
    document.addEventListener('visibilitychange', handleVisibilityChange)
    void loadIdleLogoutConfig()
  })

  onBeforeUnmount(() => {
    disposed = true
    IDLE_EVENTS.forEach((eventName) => window.removeEventListener(eventName, handleActivity))
    document.removeEventListener('visibilitychange', handleVisibilityChange)
    clearTimer()
  })
  return { remaining, checking, checkError, continueSession, exit: () => handleLogout(true) }
}
