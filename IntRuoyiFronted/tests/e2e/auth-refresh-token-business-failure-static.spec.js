const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')

function readUtf8(relativePath) {
  const absolutePath = path.join(frontendRoot, relativePath)
  assert.ok(fs.existsSync(absolutePath), `missing required file: ${relativePath}`)
  return fs.readFileSync(absolutePath, 'utf8')
}

const packageJson = JSON.parse(readUtf8('package.json'))
const axiosService = readUtf8('src/config/axios/service.ts')

assert.equal(
  packageJson.scripts?.['e2e:auth:refresh-token-business-failure:static'],
  'node tests/e2e/auth-refresh-token-business-failure-static.spec.js',
  'package.json must expose the refresh-token business failure static gate'
)

const permission = readUtf8('src/permission.ts')
const store = readUtf8('src/store/modules/user.ts')
const renewal = axiosService.slice(axiosService.indexOf('async function renewSession('))
assert.match(renewal, /payload = response\.data/)
assert.match(renewal, /if \(payload\?\.code === 401\) return expired\(session\)/)
assert.match(renewal, /!\[0, 200\]\.includes\(payload\?\.code\)/)
assert.match(renewal, /!payload\.data\.accessToken\.trim\(\)[\s\S]*!payload\.data\.refreshToken\.trim\(\)/)
const validationIndex = renewal.indexOf('throw createApiError(reason, payload?.code')
const persistenceIndex = renewal.indexOf('setRefreshedToken(payload.data)')
assert.ok(validationIndex >= 0 && persistenceIndex > validationIndex,
  'business failure validation must run before setRefreshedToken')
assert.match(axiosService, /ElMessageBox\.confirm[\s\S]*session === getAuthSessionId\(\)[\s\S]*sessionExit\.finish\('expired'\)/)
assert.match(permission, /sessionExit\.finish = async[\s\S]*clearSession\(\)[\s\S]*router\.replace\(\{ path: '\/login', query: \{ redirect \} \}\)/)
assert.match(store, /clearSession\(\)\s*\{[\s\S]*removeToken\(\)[\s\S]*deleteUserCache\(\)/)
console.log('PASS: only validated renewal data is saved; confirmed expiry clears the session before redirect')
