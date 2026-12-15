import router from '@/router'

const eventMessage = (payload: unknown) => {
  if (payload instanceof Error) return payload.message
  if (typeof payload === 'string') return payload
  return ''
}

const assetPath = (message: string) => {
  const match = message.match(/(?:https?:\/\/[^\s"']+|\/[^\s"']+\.(?:js|css)(?:\?[^\s"']*)?)/i)
  if (!match) return null
  try {
    return new URL(match[0], window.location.origin).pathname
  } catch {
    return match[0].split('?')[0]
  }
}

export const setupRuntimeChunkDiagnostics = () => {
  window.addEventListener('vite:preloadError', (event: Event) => {
    const payload = (event as Event & { payload?: unknown }).payload
    const message = eventMessage(payload)
    console.error('[eDHR-DIAG] vite_preload_failure', {
      route: String(router.currentRoute.value.name || router.currentRoute.value.path),
      assetPath: assetPath(message),
      errorName: payload instanceof Error ? payload.name : null,
      timestamp: new Date().toISOString()
    })
  })
}
