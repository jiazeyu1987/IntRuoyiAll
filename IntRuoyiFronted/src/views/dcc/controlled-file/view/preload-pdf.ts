// Preload static code only. PDF.js still owns worker creation and destruction.
export const schedulePdfPreload = () => {
  if (!window.requestIdleCallback) return
  const handle = window.requestIdleCallback(() => {
    if (document.visibilityState !== 'visible') return
    void import('./vendor/pdf.min.mjs').catch(error => {
      console.error('PDF 预览引擎预加载失败', error)
    })
  })
  return () => window.cancelIdleCallback(handle)
}
