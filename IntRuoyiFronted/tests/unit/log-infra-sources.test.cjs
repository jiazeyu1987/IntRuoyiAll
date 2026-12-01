const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const root = path.resolve(__dirname, '../..')
const calls = []
let response
const request = { get: async args => { calls.push(args); return response } }
function load(relative, dependencies) {
  const source = fs.readFileSync(path.join(root, relative), 'utf8')
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const exports = {}
  vm.runInNewContext(code, { exports, require: name => {
    assert.ok(name in dependencies, `Unexpected import: ${name}`)
    return dependencies[name]
  } })
  return exports
}
const types = load('src/views/system/operatelog/logSourceTypes.ts', { '@/config/axios': { default: request } })
const { infraLogSources } = load('src/views/system/operatelog/sources/infra.ts', {
  vue: { defineAsyncComponent: fn => fn }, '@/config/axios': { default: request }, '../logSourceTypes': types
})
const get = id => infraLogSources.find(source => source.id === id)
test('NAS reads paged results from its original endpoint', async () => {
  response = { list: [{ id: 1 }], total: 10 }
  const params = { pageNo: 2, pageSize: 1 }
  assert.equal(await get('nas-table-sync').read(params), response)
  assert.equal(calls.at(-1).url, '/erp/nas-table-sync/run/page')
  assert.equal(calls.at(-1).params, params)
})
test('file audit stays available independently of Gxp and paginates original list', async () => {
  assert.notEqual(get('file-time').audit, true)
  response = [{ id: 1 }, { id: 2 }]
  const result = await get('file-time').read({ fileId: 42, pageNo: 2, pageSize: 1 })
  assert.equal(result.list[0].id, 2)
  assert.equal(result.total, 2)
  assert.equal(calls.at(-1).url, '/intern-user/time-maintenance/file/upload-time/audits')
  assert.equal(calls.at(-1).params.fileId, 42)
})
test('runtime log encodes operation identity and rejects malformed arrays', async () => {
  response = { content: 'completed' }
  const result = await get('runtime-operation').read({ operationId: 'a/b' })
  assert.equal(result.list[0], response)
  assert.equal(calls.at(-1).url, '/infra/runtime-control/operations/a%2Fb/log')
  assert.equal(calls.at(-1).params.maxBytes, 65536)
  response = []
  await assert.rejects(get('runtime-operation').read({ operationId: 'x' }), /运维日志响应无效/)
})
test('runtime history paginates a list rather than requiring a page envelope', async () => {
  response = [{ operationId: 'a' }, { operationId: 'b' }]
  const result = await get('runtime-history').read({ pageNo: 2, pageSize: 1 })
  assert.equal(result.list[0].operationId, 'b')
  assert.equal(result.total, 2)
  assert.equal(calls.at(-1).url, '/infra/runtime-control/operations')
})
test('ERP retry requests scoped history and paginates the returned recent list', async () => {
  const source = get('erp-failure-retry')
  assert.equal(source.permissions[0], 'erp:kingdee-sync:query')
  assert.ok(source.fields.every(field => field.required))
  response = [{ status: 'FAIL' }, { status: 'OK' }]
  const result = await source.read({ runId: 81, failureId: 82, pageNo: 2, pageSize: 1 })
  assert.equal(result.list[0].status, 'OK')
  assert.equal(result.total, 2)
  assert.equal(calls.at(-1).url, '/erp/kingdee-sync/failure/retry')
  assert.equal(calls.at(-1).params.runId, 81)
  assert.equal(calls.at(-1).params.failureId, 82)
})
