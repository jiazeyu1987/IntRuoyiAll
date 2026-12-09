const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const { ref, computed } = require('vue')
const source = parse(fs.readFileSync(require('node:path').join(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
function declaration(name) {
  const statement = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === name))
  assert.ok(statement, name)
  return statement.getText(ast)
}
function load(names, deps) {
  return new Function(...Object.keys(deps), ts.transpileModule(names.map(declaration).join('\n') + '\nreturn {' + names.join(',') + '}',
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText)(...Object.values(deps))
}

test('background reads do not lock workspace or a pending task; writes, signatures and uncertain writes still lock', () => {
  const deps = { computed, isPqcInteractionPending: ref(false), pqcSignatureDialogVisible: ref(false),
    pqcSelectedTaskReadonly: ref(false), payloadLoading: ref(false), pqcPatrolRoundCreating: ref(false),
    hasReturnNotification: ref(false), isInitialHandoffBlocked: ref(false), pqcSubmitResultUncertain: ref(false),
    deviceState: { selectedEmployee: { userId: 1 } }, activePqcTaskOption: ref({ pqcTaskId: 7 }), activePqcTaskOptionId: ref(7) }
  const h = load(['isPqcWorkspaceLocked', 'isPqcSubmitBlocked'], deps)
  assert.equal(h.isPqcWorkspaceLocked.value, false)
  assert.equal(h.isPqcSubmitBlocked.value, false)
  deps.isPqcInteractionPending.value = true
  assert.equal(h.isPqcWorkspaceLocked.value, true)
  deps.isPqcInteractionPending.value = false
  deps.pqcSignatureDialogVisible.value = true
  assert.equal(h.isPqcWorkspaceLocked.value, true)
  for (const key of ['payloadLoading', 'pqcSubmitResultUncertain', 'pqcSelectedTaskReadonly']) {
    deps[key].value = true
    assert.equal(h.isPqcSubmitBlocked.value, true)
    deps[key].value = false
    assert.equal(h.isPqcSubmitBlocked.value, false)
  }
})

test('PQC success starts independent background work with no success popup or forced refresh', () => {
  const handler = declaration('handleConfirmPqcSubmit')
  assert.match(handler, /void syncPqcSubmittedInspectionInBackground\(orderId, submitReceipts\)/)
  assert.doesNotMatch(handler, /message\.success|await syncPqcSubmittedInspectionInBackground|pqcPostSubmitRefreshing/)
  for (const name of ['handleSelectProcess', 'handleSelectActiveOrder', 'isPqcWorkspaceLocked', 'isPqcSubmitBlocked']) {
    assert.doesNotMatch(declaration(name), /pqcPostSubmitRefreshing/)
  }
  const template = fs.readFileSync(require('node:path').join(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8').split('<script')[0]
  assert.match(template, /<p v-else role="status">已提交，待复核。<\/p>/)
  assert.doesNotMatch(template, /已提交记录缺少当前卡片的正式检验数据/)
})
