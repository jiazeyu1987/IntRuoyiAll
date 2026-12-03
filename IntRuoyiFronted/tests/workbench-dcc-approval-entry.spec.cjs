const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), ts = require('typescript')
const root = path.resolve(__dirname, '..')
const load = (file, deps = {}) => {
  const module = { exports: {} }
  const source = ts.transpileModule(fs.readFileSync(path.join(root, file), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  Function('require', 'module', 'exports', source)(id => {
    assert.ok(Object.hasOwn(deps, id), `Unexpected import ${id}`)
    return deps[id]
  }, module, module.exports)
  return module.exports
}
const longs = load('src/utils/exactJavaLong.ts')
const navigation = load('src/workbench-sources/dcc/approvalNavigation.ts', { '../../utils/exactJavaLong': longs })
const source = load('src/workbench-sources/dcc/registration.ts', {
  '@/utils/exactJavaLong': longs,
  '@/utils/dccDistributionNavigation': load('src/utils/dccDistributionNavigation.ts'),
  './approvalNavigation': navigation
}).default.sources.find(source => source.descriptor.sourceId === 'DCC_APPROVAL')
const payload = () => ({ controlledFileId: '2054545668044070448', taskId: 'task-1',
  processInstanceId: 'round-1', processDefinitionKey: 'dcc-external-file-review' })

test('actual workbench DCC action opens the exact authorized file and task through the existing approval entry', async () => {
  for (const key of ['dcc-external-file-review', 'dcc-controlled-file-upload', 'dcc-controlled-file-revision',
    'dcc-controlled-file-approval', 'dcc-controlled-file-obsolete', 'dcc-controlled-file-obsolete-approval']) {
    const routes = []
    await source.open({ push: route => routes.push(route) }, { ...payload(), processDefinitionKey: key }, () => true)
    assert.deepEqual(routes, [{ path: '/dcc/controlled-file/detail/2054545668044070448',
      query: { handling: 'approval', from: 'approval-center', processInstanceId: 'round-1', taskId: 'task-1' } }])
  }
})

test('malformed identities, unsupported definitions and mixed URL payloads never navigate', async () => {
  const invalid = [
    { controlledFileId: '9223372036854775808' }, { controlledFileId: 2054545668044070448 },
    { controlledFileId: ' 123' }, { taskId: '' }, { taskId: ' task-1' },
    { taskId: 't'.repeat(65) }, { processInstanceId: 'round\n1' },
    { processDefinitionKey: 'another-workflow' }, { url: 'https://untrusted.test' }
  ]
  for (const changed of invalid) {
    let navigations = 0
    await assert.rejects(source.open({ push: () => { navigations++ } }, { ...payload(), ...changed }, () => true))
    assert.equal(navigations, 0)
  }
  for (const field of Object.keys(payload())) {
    const incomplete = payload(); delete incomplete[field]
    await assert.rejects(source.open({ push: () => assert.fail('Unexpected navigation') }, incomplete, () => true))
  }
})

test('stale account/tenant context cannot open a DCC task', async () => {
  await assert.rejects(source.open({ push: () => assert.fail('Unexpected navigation') }, payload(), () => false), /上下文/)
  assert.equal(navigation.dccApprovalTaskLocation({ ...payload(), controlledFileId: '9223372036854775807' }).path,
    '/dcc/controlled-file/detail/9223372036854775807')
})
