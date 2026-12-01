const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const root = path.join(__dirname, '../../src/views/system/operatelog')
function load(file, dependencies) {
  const context = { exports: {}, require: (name) => {
    if (!(name in dependencies)) throw new Error(`Unexpected dependency: ${name}`)
    return dependencies[name]
  } }
  vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.join(root, file), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS }
  }).outputText, context)
  return context.exports
}
function setup(response) {
  const calls = []
  const types = load('logSourceTypes.ts', { '@/config/axios': { default: { get: async (request) => {
    calls.push(request)
    if (response instanceof Error) throw response
    return response
  } } } })
  const { dccLogSources } = load('sources/dcc.ts', {
    '../logSourceTypes': types, vue: { defineAsyncComponent: loader => ({ loader }) }
  })
  return { calls, sources: dccLogSources, find: id => dccLogSources.find(s => s.id === id) }
}
test('DCC sources are independent of GxP switch and component loads lazily', () => {
  const { sources, find } = setup([])
  assert.equal(sources.length, 7)
  assert.deepEqual(Array.from(find('certificate-download-audit').permissions), ['system:operate-log:query'])
  assert.ok(sources.every(s => !s.audit))
  assert.equal(typeof find('dcc').component.loader, 'function')
})
test('certificateId deep links and version filter reach history endpoint with local pagination', async () => {
  const { find, calls } = setup([{ id: 1 }, { id: 2 }, { id: 3 }])
  const source = find('certificate-history')
  assert.ok(source.fields.some(f => f.key === 'certificateId' && f.required))
  const params = { certificateId: '42', versionId: '9', pageNo: 2, pageSize: 2 }
  const result = await source.read(params)
  assert.equal(calls[0].url, '/dcc/registration-certificates/42/history')
  assert.equal(calls[0].params.versionId, '9')
  assert.equal(result.total, 3)
  assert.equal(result.list[0].id, 3)
})
test('time audit adapters preserve file identity and original read permission', async () => {
  for (const kind of ['published', 'obsoleted']) {
    const { find, calls } = setup([])
    const source = find(`dcc-${kind}-time`)
    await source.read({ controlledFileId: '88', pageNo: 1, pageSize: 10 })
    assert.equal(source.permissions[0], `intern-user:time-maintenance:dcc-${kind}-time-audit:query`)
    assert.equal(calls[0].url, `/intern-user/time-maintenance/dcc/${kind}-time/audits`)
    assert.equal(calls[0].params.controlledFileId, '88')
  }
})
test('signature authorization uses original paged endpoint and errors propagate', async () => {
  const { find, calls } = setup({ list: [{ id: 4 }], total: 1 })
  const source = find('signature-authorization')
  assert.equal(source.permissions[0], 'dcc:controlled-file:signature:manage')
  assert.equal((await source.read({ userId: '12', pageNo: 1, pageSize: 10 })).total, 1)
  assert.equal(calls[0].url, '/dcc/electronic-signature-authorizations/12/audits/page')
  await assert.rejects(setup(new Error('Forbidden')).find('signature-authorization').read({ userId: 12 }), /Forbidden/)
  await assert.rejects(setup({}).find('certificate-history').read({ certificateId: 42 }), /日志列表响应无效/)
})

test('access audit retains separate permission, trace filters and time range', async () => {
  const { find, calls } = setup({ list: [], total: 0 })
  const source = find('dcc-access-audit')
  assert.equal(source.permissions[0], 'dcc:controlled-file:audit:query')
  await source.read({ accessEventCode: 'event', watermarkTraceCode: 'trace', requestId: 'req',
    occurredAtStart: '2026-01-01 00:00:00', occurredAtEnd: '2026-01-02 00:00:00', pageNo: 1, pageSize: 10 })
  assert.equal(calls[0].url, '/dcc/controlled-file-audits/page')
  assert.equal(calls[0].params.watermarkTraceCode, 'trace')
  assert.equal(calls[0].params.accessEventCode, 'event')
  assert.equal(calls[0].params.requestId, 'req')
  assert.equal(calls[0].params.occurredAt.length, 2)
  assert.equal(calls[0].params.occurredAtStart, undefined)
  assert.throws(() => source.read({ occurredAtStart: '2026-01-01' }), /同时填写/)
})
