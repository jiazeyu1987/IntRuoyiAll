const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../..')
const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/route/RouteLossCoefficient.vue'), 'utf8')
function editor() {
  const out = {}, writes = []
  vm.runInNewContext(ts.transpileModule(parse(source).descriptor.scriptSetup.content +
    '\nObject.assign(exports, { value, baseline, loaded, validate, save, hasChanges });', {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, {
    ...vue, exports: out, Error,
    defineProps: () => ({ versionId: 7, disabled: false }),
    defineExpose: () => {}, watch: () => {}, useMessage: () => ({}),
    require: () => ({ ProRouteApi: {
      getRouteLossCoefficient: async () => ({ lossCoefficient: 1.1, routeSnapshotSha256: 'current' }),
      saveRouteLossCoefficient: async data => writes.push(data)
    } })
  })
  out.loaded.value = true
  out.value.value = out.baseline.value = 1.1
  return { ...out, writes }
}
test('unchanged legal loss configuration does not block unrelated production coefficients', async () => {
  const e = editor()
  e.validate()
  await e.save()
  assert.equal(e.writes.length, 0)
})
test('empty, nonfinite and below-one loss values fail without writing', async () => {
  for (const value of [undefined, NaN, Infinity, 0.8]) {
    const e = editor()
    e.value.value = value
    assert.throws(() => e.validate(), /工序开始.*损耗系数/)
    await assert.rejects(e.save(), /工序开始.*损耗系数/)
    assert.equal(e.writes.length, 0)
  }
})
test('a valid edited loss value retains the version-lock save', async () => {
  const e = editor()
  e.value.value = 1.2
  await e.save()
  assert.equal(e.writes.length, 1)
  assert.equal(e.writes[0].lossCoefficient, 1.2)
  assert.equal(e.writes[0].expectedRouteSnapshotSha256, 'current')
})
test('parent save rejects invalid loss before graph or process persistence', async () => {
  const graph = fs.readFileSync(path.join(root, 'src/views/mes/pro/route/RouteFlowGraphDesigner.vue'), 'utf8').replace(/\r\n/g, '\n')
  const body = graph.match(/const saveFromParent = async \(\) => \{([\s\S]*?)\n\}\n\nconst persistRouteProcessDraftChanges/)[1]
  const writes = [], e = editor()
  e.value.value = undefined
  const ctx = {
    assertSopUploadComplete() {}, operationError: { value: '' }, saving: { value: false },
    lossCoefficientEditor: { value: e },
    syncRouteNodesFromFlow: () => writes.push('sync'),
    ensureSelectedProcessRouteConfigCache: async () => writes.push('load'),
    persistRouteProcessDraftChanges: async () => writes.push('graph'),
    resolveErrorMessage: error => error.message
  }
  const code = ts.transpileModule('(async () => {' + body + '\n})', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const save = vm.runInNewContext(code, ctx)
  await assert.rejects(save(), /工序开始.*损耗系数/)
  assert.deepEqual(writes, [])
  assert.equal(ctx.saving.value, false)
  assert.match(ctx.operationError.value, /损耗系数/)
})
