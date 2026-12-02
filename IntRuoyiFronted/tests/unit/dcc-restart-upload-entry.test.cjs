const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const filename = 'src/views/dcc/controlled-file/detail/index.vue'
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
const ast = ts.createSourceFile('detail.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = ['isRejectedUploadApplicationPage', 'restartUploadEntryRequested', 'restartUploadEntryBlocker', 'canOpenRejectedUploadRestart']
const declarations = names.map(name => ast.statements.find(s => ts.isVariableStatement(s)
  && s.declarationList.declarations.some(d => d.name.getText(ast) === name)).getText(ast)).join('\n')
function state(overrides = {}) {
  const env = { computed: vue.computed, route: { query: { management: '1', restartApplication: '1' } },
    fileDetail: vue.ref({ id: '24', status: 'WORKING', changeType: 'NEW', rejectedUploadApplicationId: '25', canEditFile: true }),
    accessExplanationError: vue.ref(''), isWorkingBrowserDetailCurrent: vue.ref(true), isCurrentFileRequester: vue.ref(true),
    pendingRevisions: vue.ref([]), showDetailManagementActions: vue.ref(true), isExternalReviewProcess: vue.ref(false),
    canPrepareFileApplication: vue.ref(false), rejectedUploadRestartOnly: vue.ref(true), fileChangesLocked: vue.ref(false),
    checkPermi: () => true, ...overrides }
  vm.runInNewContext(ts.transpileModule(declarations + '\nglobalThis.result = {' + names.join(',') + '}',
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, env)
  return env.result
}
test('old submitted body gets an explicit restart entry instead of the old detail page', () => {
  const result = state()
  assert.equal(result.restartUploadEntryRequested.value, true)
  assert.equal(result.isRejectedUploadApplicationPage.value, false)
  assert.match(result.restartUploadEntryBlocker.value, /原送审正文/)
  assert.equal(result.canOpenRejectedUploadRestart.value, true)
  assert.match(descriptor.template.content, /v-if="!isRejectedUploadApplicationPage && !restartUploadEntryRequested"/)
})
test('prepared successor still opens the new workbench', () => {
  const result = state({ fileDetail: vue.ref({ id: '26', status: 'WORKING', changeType: 'NEW', rejectedUploadApplicationId: '25', predecessorControlledFileId: '25', canEditFile: true }),
    canPrepareFileApplication: vue.ref(true), rejectedUploadRestartOnly: vue.ref(false) })
  assert.equal(result.isRejectedUploadApplicationPage.value, true)
  assert.equal(result.canOpenRejectedUploadRestart.value, false)
})
test('the correction entry cannot bypass applicant, permission or checkout restrictions', () => {
  for (const overrides of [{ isCurrentFileRequester: vue.ref(false) }, { checkPermi: () => false },
    { fileChangesLocked: vue.ref(true) }, { isWorkingBrowserDetailCurrent: vue.ref(false) }]) {
    assert.equal(state(overrides).canOpenRejectedUploadRestart.value, false)
  }
  assert.equal(state({ route: { query: { management: '1', restartApplication: '1', revisionIntent: 'PARTIAL' } } }).restartUploadEntryRequested.value, false)
  assert.match(state({ fileDetail: vue.ref({ status: 'WORKING', changeType: 'NEW' }) }).restartUploadEntryBlocker.value, /未返回原驳回申请身份/)
})
test('detail page with restart entry compiles', () => {
  const script = compileScript(descriptor, { id: 'restart-entry' })
  const compiled = compileTemplate({ source: descriptor.template.content, filename, id: 'restart-entry', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(compiled.errors, [])
})
