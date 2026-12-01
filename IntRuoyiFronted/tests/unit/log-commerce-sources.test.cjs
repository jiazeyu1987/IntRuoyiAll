const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')
const path = require('node:path')
function setup(response) {
  const calls = []
  const request = { get: async (args) => { calls.push(args); if (response instanceof Error) throw response; return response } }
  const load = (file, requireFn) => {
    const exports = {}
    vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.join(__dirname, '../../src/views/system/operatelog', file), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText, { exports, require: requireFn })
    return exports
  }
  const types = load('logSourceTypes.ts', () => ({ default: request }))
  const { commerceLogSources: sources } = load('sources/commerce.ts', (name) => name === '../logSourceTypes' ? types : { default: request })
  return { sources, calls }
}
const rows = Array.from({ length: 25 }, (_, id) => ({ id }))
test('payment keeps server page intact and requests selected task detail', async () => {
  const response = { list: rows.slice(10, 20), total: 25 }
  const { sources, calls } = setup(response)
  const payment = sources.find(s => s.id === 'payment')
  assert.equal(await payment.read({ pageNo: 2, pageSize: 10 }), response)
  assert.equal(calls[0].url, '/pay/notify/page')
  assert.equal(calls[0].params.pageNo, 2)
  await payment.detail({ id: 987 }, {})
  assert.equal(calls[1].url, '/pay/notify/get-detail')
  assert.equal(calls[1].params.id, 987)
})
test('all eight CRM sources page full response exactly once and preserve business ID', async () => {
  const { sources, calls } = setup({ list: rows, total: 25 })
  const crm = sources.filter(s => s.id.startsWith('crm-'))
  assert.equal(crm.length, 8)
  for (const [index, source] of crm.entries()) {
    const result = await source.read({ pageNo: 2, pageSize: 10, bizId: 71 })
    assert.deepEqual(result.list, rows.slice(10, 20))
    assert.equal(result.total, 25)
    assert.equal(calls.at(-1).url, '/crm/operate-log/page')
    assert.equal(calls.at(-1).params.bizType, index + 1)
    assert.equal(calls.at(-1).params.bizId, 71)
  }
})
test('order and after-sale extract logs and retain last partial page', async () => {
  const { sources, calls } = setup({ id: 8, logs: rows })
  for (const [id, url] of [['trade-order', '/trade/order/get-detail'], ['after-sale', '/trade/after-sale/get-detail']]) {
    const result = await sources.find(s => s.id === id).read({ id: 8, pageNo: 3, pageSize: 10 })
    assert.deepEqual(result.list, rows.slice(20))
    assert.equal(result.total, 25)
    assert.equal(calls.at(-1).url, url)
    assert.equal(calls.at(-1).params.id, 8)
  }
})
test('all read requests and payment detail propagate original failure', async () => {
  const failure = new Error('original transport failure')
  const { sources } = setup(failure)
  for (const source of sources) {
    await assert.rejects(source.read({ pageNo: 1, pageSize: 10, id: 8, bizId: 71 }), error => error === failure)
  }
  await assert.rejects(sources.find(s => s.id === 'payment').detail({ id: 8 }, {}), error => error === failure)
})
