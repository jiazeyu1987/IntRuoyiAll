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
  let pending: string | undefined
  const uncertain = ref(false)
  const checking = ref(false)
  const current = () => session && session === getAuthSessionId() && user.user.id && active()
  const save = () => {
    if (active() && user.user.id && session && (!getAuthSessionId() || session === getAuthSessionId())) {
      retain(scope(), collect(), pending)
    }
  }
  onMounted(() => window.addEventListener('session-interrupted', save))
  onBeforeUnmount(() => window.removeEventListener('session-interrupted', save))

  const check = async (id: string) => {
    const receipt = await request.get<string | null>({
      url: '/dcc/registration-certificates/uploads/receipt', params: { key: id }
    })
    if (receipt != null && !/^[1-9]\d*$/.test(receipt)) throw new Error('上传回执格式异常')
    return receipt
  }

  async function verify() {
    if (!pending) return
    const id = pending
    const owner = scope()
    if (checking.value) return
    checking.value = true
    try {
      const receipt = await check(id)
      if (!current() || owner !== scope() || pending !== id) return
      if (receipt) {
        drafts.delete(owner)
        pending = undefined
        uncertain.value = false
        ElMessage.success('服务端已收到申请 ' + receipt + '，无需重复上传')
        onConfirmed()
      } else {
        ElMessage.warning('暂未查到上传回执，结果仍待确认。请稍后再次核实，勿重复上传')
      }
    } catch (error) {
      if (current() && !sessionExit.pending) {
        ElMessage.error('暂时无法核实上传结果，请稍后再查。' + (error instanceof Error ? error.message : String(error)))
      }
    } finally {
      checking.value = false
    }
  }

  async function send(action: (id: string) => Promise<unknown>) {
    if (pending) throw new Error('上次上传结果待确认，请先核实')
    if (!current() || sessionExit.pending) throw new Error('登录状态已变化，请重新登录后核对')
    const owner = scope()
    const id = key.get()
    pending = id
    try {
      await action(id)
    } catch (error) {
      const failure = error as { code?: string | number; response?: { status: number } }
      const code = failure.response?.status ?? failure.code
      if (code === 'SESSION_EXPIRED' || (typeof code === 'number' && code !== 408 && (code < 500 || code >= 600))) {
        pending = undefined
        throw error
      }
      if (!current() || owner !== scope()) throw error
      uncertain.value = true
      save()
      if (sessionExit.pending) throw new Error('上传结果待核实，请重新登录后打开原申请')
      let receipt
      try {
        receipt = await check(id)
      } catch (cause) {
        throw new Error('暂时无法核实上传结果，请稍后核实，勿重复上传。' +
          (cause instanceof Error ? cause.message : String(cause)))
      }
      if (!receipt) throw new Error('上传结果待确认，请稍后核实，勿重复上传')
    }
    if (drafts.get(owner)?.pending === id) drafts.delete(owner)
    pending = undefined
    uncertain.value = false
    if (!current() || owner !== scope()) throw new Error('申请已提交，请返回原账号核对')
  }

  async function restore(apply: (value: any) => void) {
    pending = undefined
    uncertain.value = false
    const owner = scope()
    const draft = drafts.get(owner)
    if (!draft || !current()) return
    drafts.delete(owner)
    if (draft.expires <= Date.now()) return
    pending = draft.pending
    apply(draft.data)
    if (pending) {
      uncertain.value = true
      drafts.set(owner, draft)
      await verify()
    } else ElMessage.info('已恢复本页未提交的内容，请核对后再提交')
  }
  return { send, restore, uncertain, checking, verify }
}
