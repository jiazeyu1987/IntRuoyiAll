const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/QaRegulationPage.vue'), 'utf8')

test('project selectors bind exact normalized IDs to the string-valued selection model', () => {
  assert.equal((source.match(/:value="resolveDccProjectId\(project\.id\)"/g) || []).length, 2)
})

test('QA Word import rejects duplicate submits and explains the equipment-save guard', () => {
  const start = source.indexOf('const submitQaWordImport = async () => {')
  const end = source.indexOf('\nconst ', start + 10)
  const handler = source.slice(start, end)
  assert.ok(handler.indexOf('if (qaWordImportSubmitting.value) return') < handler.indexOf('qaWordImportSubmitting.value = true'))
  assert.match(handler, /if \(qaEquipmentAutoSaving\.value\)\s*\{\s*ElMessage\.warning\(/)
})

test('QA publish confirmation shows regulation identity, source/target versions and common links', () => {
  const start = source.indexOf('const runQaPublishPrecheck = async () => {')
  const end = source.indexOf('\nconst ', start + 10)
  const handler = source.slice(start, end)
  assert.match(handler, /payload\.regulationCode/)
  assert.match(handler, /源版本：[\s\S]*loadedVersionNo/)
  assert.match(handler, /目标版本：[\s\S]*payload\.versionNo/)
  assert.match(handler, /getCommonRegulationPublishedVersion\(versionId\)/)
  assert.match(handler, /关联通用规程版本详情与指定版本不一致/)
  assert.match(handler, /resolveRequiredText\(snapshot\.versionNo, '关联通用规程版本'\)/)
})

test('browser reload warns for unsaved regulation content or equipment and unload listener is removed on unmount', () => {
  const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const ast = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
  const declaration = ast.statements.find(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(item => item.name.getText(ast) === 'warnBeforeQaEquipmentUnload'))
  const ctx = { qaContentDirty: { value: false }, qaEquipmentDirtyRows: new Set() }
  vm.runInNewContext(ts.transpileModule(declaration.getText(ast), {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText + '\nglobalThis.warn = warnBeforeQaEquipmentUnload', ctx)
  let prevented = 0
  const event = { preventDefault: () => prevented++, returnValue: undefined }
  ctx.warn(event)
  assert.equal(prevented, 0)
  ctx.qaEquipmentDirtyRows.add({})
  ctx.warn(event)
  assert.equal(prevented, 1)
  ctx.qaEquipmentDirtyRows.clear()
  ctx.qaContentDirty.value = true
  ctx.warn(event)
  assert.equal(prevented, 2)
  assert.equal(event.returnValue, '')
  assert.match(source, /onBeforeUnmount\(\(\) => window\.removeEventListener\('beforeunload', warnBeforeQaEquipmentUnload\)\)/)
})

test('QA content guard preserves cancelled edits, ignores independently saved equipment, and clears after saving', () => {
  const ast = ts.createSourceFile('page.ts', source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1], ts.ScriptTarget.Latest, true)
  const names = ['qaContentSnapshot', 'savedQaContent', 'qaContentDirty', 'confirmDiscardQaContent']
  const code = ast.statements.filter(s => ts.isVariableStatement(s) &&
    names.includes(s.declarationList.declarations[0].name.getText(ast))).map(s => s.getText(ast)).join('\n')
  let accepted = false, prompts = 0
  const ctx = { ref: value => ({ value }), computed: fn => ({ get value() { return fn() } }),
    commonRegulationBindingRows: { value: [] }, qaRegulationDraft: {}, qaInspectionTypeRules: [], qaRegulationItems: { value: [] },
    window: { confirm() { prompts++; return accepted } } }
  vm.runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText +
    '\nglobalThis.guard = confirmDiscardQaContent; globalThis.save = () => savedQaContent.value = qaContentSnapshot()', ctx)
  assert.equal(ctx.guard(), true)
  const row = { standardText: 'A', inspectionMethod: 'B', samplingPlanText: 'C' }
  ctx.qaRegulationItems.value.push(row)
  assert.equal(ctx.guard(), false)
  accepted = true
  assert.equal(ctx.guard(), true)
  ctx.save()
  row.equipmentOptions = [{ equipmentId: 1 }]
  assert.equal(ctx.guard(), true)
  assert.equal(prompts, 2)
  accepted = false
  for (const field of ['standardText', 'inspectionMethod', 'samplingPlanText', 'equipmentUnboundReason']) {
    row[field] += '2'
    assert.equal(ctx.guard(), false)
    ctx.save()
    assert.equal(ctx.guard(), true)
  }
  ctx.commonRegulationBindingRows.value.push({ commonRegulationVersionId: 10 })
  assert.equal(ctx.guard(), false)
  ctx.save()
  ctx.commonRegulationBindingRows.value[0].rowKey = 9
  assert.equal(ctx.guard(), true)

})

test('equipment hydration clears stale unbound reason without marking concurrent content edits saved', async () => {
  const ast = ts.createSourceFile('page.ts', source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1], ts.ScriptTarget.Latest, true)
  const names = ['qaContentSnapshot', 'savedQaContent', 'getQaItemNameGroup', 'applyQaEquipmentOptionsToItemNameGroup', 'loadQaEquipmentBindings', 'resolvePositiveId']
  const code = ast.statements.filter(s => ts.isVariableStatement(s) &&
    names.includes(s.declarationList.declarations[0].name.getText(ast))).map(s => s.getText(ast)).join('\n')
  let finish
  const calls = []
  const row = { itemCode: 'A', itemName: 'Dimension', equipmentOptions: [], equipmentUnboundReason: 'Old', standardText: 'Original' }
  const ctx = { loadedQaVersionId: {value: 303}, resolvePositiveId: Number, ref: value => ({ value }), qaRegulationDraft: {}, qaInspectionTypeRules: [], commonRegulationBindingRows: { value: [] },
    qaRegulationItems: { value: [row] }, qaEquipmentBindingLoadError: {}, resolveDccProjectCodeErrorMessage: String,
    toQaEquipmentOptions: x => x, QcTemplateApi: { getPqcItemEquipmentConfigBatch: (...args) => { calls.push(args); return new Promise(r => { finish = r }) } } }
  vm.runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText +
    '\nglobalThis.load = loadQaEquipmentBindings; globalThis.dirty = () => qaContentSnapshot() !== savedQaContent.value', ctx)
  const loading = ctx.load('1')
  assert.equal(calls[0][0], '1')
  assert.deepEqual(Array.from(calls[0][1]), ['A'])
  assert.equal(calls[0][2], 303)
  row.standardText = 'Changed'
  finish([{ equipmentId: 1 }])
  await loading
  assert.equal(row.equipmentUnboundReason, undefined)
  assert.equal(ctx.dirty(), true)
  row.standardText = 'Original'
  assert.equal(ctx.dirty(), false)
  ctx.loadedQaVersionId.value = undefined
  await assert.rejects(() => ctx.load('1'), /版本/)
  assert.equal(calls.length, 1)
  assert.match(ctx.qaEquipmentBindingLoadError.value, /加载失败/)
})
