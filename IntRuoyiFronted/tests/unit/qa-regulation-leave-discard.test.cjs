const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync('src/views/mes/pro/processpool/QaRegulationPage.vue', 'utf8')
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('qa.ts', script, ts.ScriptTarget.Latest, true)
const guard = ast.statements.find(s => ts.isExpressionStatement(s) &&
  ts.isCallExpression(s.expression) && s.expression.expression.getText(ast) === 'onBeforeRouteLeave')
function harness() {
  const calls = []
  const ctx = {
    onBeforeRouteLeave: fn => { ctx.leave = fn },
    qaEquipmentDirtyRows: new Set(), qaContentDirty: { value: true },
    confirmDiscardQaContent: () => true,
    loadedQaVersionId: { value: 7 }, qaRegulationDraft: { dccProjectCodeId: '10' },
    qaCurrentConfigurationLoadError: { value: '' }, resolveDccProjectId: String,
    handleQaRegulationVersionChange: async (...args) => { calls.push(args) },
    loadCurrentQaRegulation: async id => { calls.push(id) },
    ElMessage: { warning: text => calls.push(text) }
  }
  vm.runInNewContext(ts.transpileModule(guard.getText(ast), {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText, ctx)
  return { ctx, calls }
}
test('cancelled navigation preserves cached edits without reloading', async () => {
  const { ctx, calls } = harness()
  ctx.confirmDiscardQaContent = () => false
  assert.equal(await ctx.leave(), false)
  assert.equal(calls.length, 0)
})
test('confirmed navigation awaits restoration of the same selected version', async () => {
  const { ctx, calls } = harness()
  let finish
  ctx.handleQaRegulationVersionChange = (id, confirmed) => {
    calls.push([id, confirmed])
    return new Promise(resolve => { finish = resolve })
  }
  let completed = false
  const pending = ctx.leave().then(result => { completed = true; return result })
  assert.equal(completed, false)
  assert.deepEqual(calls, [[7, true]])
  finish()
  assert.equal(await pending, true)
})
test('restoration failure does not allow navigation as though discard succeeded', async () => {
  const { ctx } = harness()
  ctx.handleQaRegulationVersionChange = async () => { throw Error('version unavailable') }
  await assert.rejects(ctx.leave(), /version unavailable/)
})
test('unsaved first draft reloads current configuration; loading errors remain visible', async () => {
  const { ctx, calls } = harness()
  ctx.loadedQaVersionId.value = undefined
  assert.equal(await ctx.leave(), true)
  assert.deepEqual(calls, ['10'])
  ctx.qaCurrentConfigurationLoadError.value = 'load failed'
  await assert.rejects(ctx.leave(), /load failed/)
})
test('clean page needs no reload, while unsaved equipment still blocks leaving', async () => {
  const { ctx, calls } = harness()
  ctx.qaContentDirty.value = false
  assert.equal(await ctx.leave(), true)
  assert.equal(calls.length, 0)
  ctx.qaEquipmentDirtyRows.add({})
  assert.equal(await ctx.leave(), false)
  assert.equal(calls.length, 1)
})

test('forced reload reads the same saved version and restores equipment without a second prompt', async () => {
  const declaration = ast.statements.find(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations[0].name.getText(ast) === 'handleQaRegulationVersionChange')
  const calls = []
  const configuration = { publishedVersionId: 7, lifecycleStatus: 'DRAFT' }
  const ctx = {
    qaEquipmentDirtyRows: new Set(), selectedQaRegulationVersionId: { value: 7 },
    loadedQaVersionId: { value: 7 }, selectedDccProjectCode: { value: { id: '10' } },
    qaRegulationVersionOptions: { value: [{ versionId: 7 }] },
    qaCurrentConfigurationLoading: { value: false }, qaCurrentConfigurationLoadError: { value: '' },
    confirmDiscardQaContent: () => { throw Error('second prompt') }, resolveDccProjectId: String,
    QcTemplateApi: { getPublishedQaRegulationVersion: async (...args) => { calls.push(args); return configuration } },
    loadCurrentCommonRegulationBinding: async id => calls.push(['binding', id]),
    applyQaRegulationConfiguration: value => calls.push(['apply', value]),
    shouldLoadQaEquipmentBindingsForSelectedVersion: () => true,
    loadQaEquipmentBindings: async id => calls.push(['equipment', id]),
    ElMessage: { error: text => { throw Error(text) } }, resolveDccProjectCodeErrorMessage: String
  }
  vm.runInNewContext(ts.transpileModule(declaration.getText(ast) + '\nglobalThis.reload = handleQaRegulationVersionChange', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText, ctx)
  await ctx.reload(7)
  assert.equal(calls.length, 0)
  await ctx.reload(7, true)
  assert.deepEqual(calls, [['10', 7], ['binding', '10'], ['apply', configuration], ['equipment', '10']])
  assert.equal(ctx.qaCurrentConfigurationLoading.value, false)
})
