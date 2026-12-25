import { reactive } from 'vue'

export type ExitReason = 'idle' | 'expired' | 'manual'
export const sessionExit = reactive({
  pending: false,
  active: false,
  async finish(_reason: ExitReason): Promise<void> {
    throw new Error('登录退出处理尚未初始化')
  }
})

export const safeReturnPath = (value: unknown) => {
  if (typeof value !== 'string' || !/^\/(?![\/\\])/.test(value) ||
    /[\\\x00-\x1f]|%2f|%5c/i.test(value.split(/[?#]/)[0]) ||
    /^\/(login|redirect|auth-redirect|403|404)(?:[/?#]|$)/.test(value)) return '/user/profile'
  return value
}
