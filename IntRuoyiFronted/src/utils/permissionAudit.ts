import { createSecureUuid } from './uuid'

export class PermissionAuditKeyError extends Error {
  constructor(message: string, readonly cause?: unknown) {
    super(message)
    this.name = 'PermissionAuditKeyError'
  }
}

/** 权限分配请求使用密码学随机 UUID；getRandomValues 在内网 HTTP 页面也可用。 */
export const createPermissionAuditIdempotencyKey = (
  operation: 'USER-ROLE' | 'ROLE-DEPARTMENT' | 'ROLE-MENU' | 'DATA-SCOPE' | 'TENANT-COMMON-MENU',
  subjectId: number
): string => {
  if (typeof globalThis.crypto?.getRandomValues !== 'function') {
    throw new PermissionAuditKeyError('当前浏览器不支持安全随机数生成，无法生成权限分配请求编号')
  }
  try {
    return `SYSTEM-PERM-${operation}-${subjectId}-${createSecureUuid()}`
  } catch (error) {
    throw new PermissionAuditKeyError('权限分配请求编号生成失败，请检查浏览器后重试', error)
  }
}
