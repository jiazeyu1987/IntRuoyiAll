import { onBeforeUnmount, onMounted, ref } from 'vue'
import { cloneDeep } from 'lodash-es'
import { ElMessage } from 'element-plus'
import request from '@/config/axios'
import { getTenantId, getVisitTenantId, getAuthSessionId } from '@/utils/auth'
import { useUserStore } from '@/store/modules/user'
import { sessionExit } from '@/utils/sessionExit'
import type { createSubmissionKey } from './submissionKey'

// Keep only the explicitly selected form fields and File objects, never request headers.
// The login route stays in this tab. Closing or reloading the tab discards the copies.
const drafts = new Map<string, { data: object; pending?: string; expires: number }>()
function retain(scope: string, data: object, pending?: string) {
  const expires = Date.now() + 30 * 60_000
  const draft = { data: cloneDeep(data), pending, expires }
  drafts.set(scope, draft)
  window.setTimeout(() => {
    if (drafts.get(scope)?.expires === expires) drafts.delete(scope)
  }, 30 * 60_000)
}

export function useInterruptedSubmission(
  key: ReturnType<typeof createSubmissionKey>, active: () => boolean,
  record: () => unknown[], collect: () => object, onConfirmed: () => void
) {
  const user = useUserStore()
  const route = useRoute()
  const page = route.path
  const tenant = getTenantId()
  const visit = getVisitTenantId()
  const session = getAuthSessionId()
  const scope = () => JSON.stringify([tenant, visit, user.user.id, page, ...record()])
  const marker = (owner: string) => 'dcc:interrupted:' + owner
  const pendingFor = (owner: string) => window.sessionStorage.getItem(marker(owner))
  let pending: string | undefined
  let sending = false
  let disposed = false
  let timer: number | undefined
  type State = 'IDLE' | 'UPLOADING' | 'UNKNOWN' | 'SUCCESS' | 'FAILED'
  const state = ref<State>('IDLE')
  const uncertain = ref(false)
  const checking = ref(false)
  const current = () => !disposed && session && session === getAuthSessionId() && user.user.id && active()
  const save = () => {
    if (active() && user.user.id && session && (!getAuthSessionId() || session === getAuthSessionId())) {
      retain(scope(), collect(), pending)
    }
  }
  onMounted(() => window.addEventListener('session-interrupted', save))
  onBeforeUnmount(() => {
    disposed = true
    window.clearTimeout(timer)
    window.removeEventListener('session-interrupted', save)
  })

  // Store only the random submission number. Inputs and files remain in memory.
  // Expiring a draft must never turn an unconfirmed write into permission to resend.
  function schedule(owner: string, id: string, delay: number) {
    window.clearTimeout(timer)
    timer = window.setTimeout(() => {
      if (current() && scope() === owner && pending === id && !sending) void verify()
    }, delay)
  }

  function clear(owner: string, id: string) {
    if (pendingFor(owner) === id) window.sessionStorage.removeItem(marker(owner))
    if (drafts.get(owner)?.pending === id) drafts.delete(owner)
    if (pending !== id) return
    window.clearTimeout(timer)
    pending = undefined
    uncertain.value = false
  }

  const base = '/dcc/registration-certificates/uploads'
  const retryMessage = '服务端确认本次上传未成功，请核对后重新提交'
  const unknownMessage = '上传结果仍待确认，请稍后核实，勿重复上传'

  async function verify() {
    if (!pending || checking.value || !current() || sessionExit.pending) return
    const id = pending
    const owner = scope()
    if (pendingFor(owner) !== id) return
    checking.value = true
    try {
      const [attempt, businessKey] = id.split(':')
      const result = await request.post<{ state: string; requestId?: string }>({
        url: base + '/receipt', params: { key: businessKey, attempt }, ignoreErrorMessage: true
      })
      if (!current() || owner !== scope() || pending !== id) return
      if (result?.state === 'UPLOADING') {
        state.value = 'UPLOADING'
        schedule(owner, id, 5000)
        return
      }
      if (result?.state === 'FAILED' && result.requestId == null) {
        state.value = 'FAILED'
        clear(owner, id)
        if (!sending) ElMessage.warning(retryMessage)
        return
      }
      if (result?.state !== 'SUCCESS' || typeof result.requestId !== 'string' ||
          !/^[1-9]\d*$/.test(result.requestId)) throw new Error('上传回执格式异常')
      state.value = 'SUCCESS'
      clear(owner, id)
      if (!sending) {
        ElMessage.success('服务端已收到申请 ' + result.requestId + '，无需重复上传')
        onConfirmed()
      }
    } catch (error) {
      if (state.value === 'SUCCESS') throw error
      if (pending !== id || !current() || owner !== scope()) return
      state.value = 'UNKNOWN'
      if (!sending && !sessionExit.pending) {
        ElMessage.error(unknownMessage + '。' + (error instanceof Error ? error.message : String(error)))
      }
    } finally {
      checking.value = false
    }
  }

  async function send(action: (id: string, attempt: string) => Promise<unknown>) {
    if (!current() || sessionExit.pending) throw new Error('登录状态已变化，请重新登录后核对')
    const owner = scope()
    if (sending || pending || pendingFor(owner)) throw new Error(unknownMessage)
    sending = true
    try {
      const businessKey = key.get()
      const attempt = await request.post<string>({ url: base + '/attempt', params: { key: businessKey } })
      const id = attempt + ':' + businessKey
      if (!/^DCC-UP2-[0-9a-f-]{36}$/.test(attempt)) throw new Error('获取上传编号失败')
      if (!current() || sessionExit.pending || owner !== scope() || pendingFor(owner)) {
        throw new Error('申请页面或登录状态已变化，请重新核对')
      }
      window.sessionStorage.setItem(marker(owner), id)
      pending = id
      state.value = 'UPLOADING'
      try {
        await action(businessKey, attempt)
      } catch (error) {
        if (!current() || owner !== scope() || pending !== id) throw error
        uncertain.value = true
        state.value = 'UNKNOWN'
        save()
        schedule(owner, id, 30 * 60_000)
        await verify()
        const outcome = state.value as State
        if (outcome === 'FAILED') {
          const code = (error as { code?: number }).code
          if (typeof code === 'number' && code !== 408 && (code < 500 || code >= 600)) throw error
          throw new Error(retryMessage)
        }
        if (outcome === 'UPLOADING') throw new Error('正在上传，请等待服务端确认')
        if (outcome !== 'SUCCESS') throw new Error(unknownMessage)
      }
      if (!current() || owner !== scope()) throw new Error('申请已提交，请返回原账号核对')
      state.value = 'SUCCESS'
      clear(owner, id)
    } finally {
      sending = false
    }
  }

  async function restore(apply: (value: any) => void | Promise<void>) {
    if (!current()) return
    const owner = scope()
    window.clearTimeout(timer)
    pending = pendingFor(owner) ?? undefined
    uncertain.value = !!pending
    state.value = pending ? 'UNKNOWN' : 'IDLE'
    const draft = drafts.get(owner)
    drafts.delete(owner)
    if (draft && draft.expires > Date.now() && draft.pending === pending) {
      await apply(draft.data)
      if (!current() || owner !== scope()) return
      if (!pending) ElMessage.info('已恢复本页未提交的内容，请核对后再提交')
      else drafts.set(owner, draft)
    }
    if (pending && owner === scope()) {
      schedule(owner, pending, 30 * 60_000)
      await verify()
    }
  }
  return { send, restore, uncertain, checking, verify, state }
}
