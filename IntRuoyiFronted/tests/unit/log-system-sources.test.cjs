const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const source = fs.readFileSync(path.join(__dirname, '../../src/views/system/operatelog/sources/system.ts'), 'utf8')
const calls = []
const moduleResult = { exports: {} }
const helpers = {
  field: (key, label, required = false) => ({ key, label, required }),
  page: url => async params => { calls.push({ url, params }); return { list: [], total: 0 } },
  list: url => async params => { calls.push({ url, params }); return { list: [], total: 0 } }
}
const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
new Function('require', 'module', 'exports', code)(name => {
  if (name === 'vue') return { defineAsyncComponent: loader => loader }
  if (name === '../logSourceTypes') return helpers
  if (name === '@/config/axios') return { default: { get: async args => { calls.push(args); return args } } }
  throw new Error(`Unexpected import: ${name}`)
}, moduleResult, moduleResult.exports)
const sources = moduleResult.exports.systemLogSources
const byId = id => sources.find(item => item.id === id)
test('only unified and historical GxP sources follow the GxP flag', () => {
  assert.deepEqual(sources.filter(item => item.audit).map(item => item.id).sort(), ['gxp', 'permission'])
  assert.equal(sources[0].id, 'system')
  assert.deepEqual(byId('system').permissions, ['system:operate-log:query'])
  assert.match(byId('system').label, /权限分配/)
  assert.match(byId('permission').description, /系统操作/)
})
test('historical permission source rejects missing and foreign operations before requesting', async () => {
  for (const operationId of [undefined, '', 'system.user.update']) {
    const before = calls.length
    assert.throws(() => byId('permission').read({ operationId }), /有效/)
    assert.equal(calls.length, before)
  }
  for (const option of byId('permission').fields[0].options) {
    await byId('permission').read({ operationId: option.value, subjectId: '123' })
    assert.deepEqual(calls.at(-1), { url: '/system/gxp-audit-event/page', params: { operationId: option.value, subjectId: '123' } })
  }
})
test('temporary role remains independently queryable and GxP detail uses id', async () => {
  await byId('temporary-role').read({ grantId: 12 })
  assert.deepEqual(calls.at(-1), { url: '/system/temporary-role-grant/audit-list', params: { grantId: 12 } })
  await byId('gxp').detail({ id: 45 })
  assert.deepEqual(calls.at(-1), { url: '/system/gxp-audit-event/get', params: { id: 45 } })
})
