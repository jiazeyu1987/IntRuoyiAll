// Fetch only the static SDK. Execution still uses the authorized preview response.
export const preloadOfficeScript = () => {
  const base = import.meta.env.VITE_ONLYOFFICE_BASE_URL?.trim()
  if (!base || window.DocsAPI?.DocEditor || document.querySelector('link[data-dcc-office]')) return
  const link = document.createElement('link')
  link.rel = 'preload'
  link.as = 'script'
  link.href = base.replace(/\/+$/, '') + '/web-apps/apps/api/documents/api.js'
  link.dataset.dccOffice = ''
  link.onerror = () => {
    link.remove()
    console.error('OnlyOffice 预览脚本预加载失败')
  }
  document.head.appendChild(link)
}
