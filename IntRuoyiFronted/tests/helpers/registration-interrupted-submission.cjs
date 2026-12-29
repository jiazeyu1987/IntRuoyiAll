const fs = require('node:fs')
const { randomUUID } = require('node:crypto')

// Run the actual submission lifecycle with a separate tab and session per mounted dialog.
module.exports = function loadInterruptedSubmission(transpile) {
  const storage = new Map()
  const tab = Object.assign(new EventTarget(), {
    clearTimeout, setTimeout: (fn, ms) => setTimeout(fn, ms).unref(),
    sessionStorage: {
      getItem: key => storage.get(key) ?? null,
      setItem: (key, value) => storage.set(key, value),
      removeItem: key => storage.delete(key)
    }
  })
  const attempts = new Map()
  const dependencies = {
    vue: require('vue'), 'lodash-es': require('lodash-es'),
    'element-plus': { ElMessage: {} },
    '@/utils/auth': { getTenantId: () => 1, getVisitTenantId: () => undefined, getAuthSessionId: () => 'test-session' },
    '@/store/modules/user': { useUserStore: () => ({ user: { id: 1 } }) },
    '@/utils/sessionExit': { sessionExit: { pending: false } },
    '@/config/axios': { default: { async post({ url, params }) {
      if (url === '/dcc/registration-certificates/uploads/attempt') {
        const attempt = 'DCC-UP2-' + randomUUID()
        attempts.set(attempt, params.key)
        return attempt
      }
      if (url === '/dcc/registration-certificates/uploads/receipt' &&
          attempts.has(params.attempt) && attempts.get(params.attempt) === params.key) {
        return { state: 'FAILED' }
      }
      throw new Error('Unexpected submission request: ' + url)
    } } }
  }
  const source = fs.readFileSync('src/views/dcc/registration-certificate/shared/interruptedSubmission.ts', 'utf8')
  const result = {}
  new Function('exports', 'require', 'window', 'useRoute', transpile(source))(result, id => {
    if (!(id in dependencies)) throw new Error('Unexpected import: ' + id)
    return dependencies[id]
  }, tab, () => ({ path: '/dcc/registration-certificate' }))
  return result
}
