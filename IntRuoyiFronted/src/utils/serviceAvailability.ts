import { ElMessageBox } from 'element-plus'

// 网络中断和服务端故障不代表登录凭证失效。
export const isServiceUnavailable = (error: unknown): boolean => {
  if (!error || typeof error !== 'object') return false
  const failure = error as { code?: number | string; isAxiosError?: boolean; response?: { status?: number } }
  const status = failure.response?.status
  if (status !== undefined) return status === 408 || (status >= 500 && status <= 599)
  if (typeof failure.code === 'number') return failure.code >= 500 && failure.code <= 599
  return failure.isAxiosError === true &&
    ['ERR_NETWORK', 'ECONNABORTED', 'ETIMEDOUT', 'ECONNREFUSED', 'ECONNRESET'].includes(String(failure.code))
}

export const showServiceUnavailable = (retryPath?: string) => {
  // 阻止尚未完成初始化的页面继续操作，凭证保留供恢复后重新校验。
  void ElMessageBox.alert('暂时无法连接服务，登录信息已保留。请等待服务恢复后刷新重试。', '服务暂时不可用', {
    confirmButtonText: '刷新重试',
    showClose: false,
    closeOnClickModal: false,
    closeOnPressEscape: false,
    callback: () => {
      if (retryPath) window.location.assign(retryPath)
      else window.location.reload()
    }
  })
}
