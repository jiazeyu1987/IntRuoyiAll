const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse, compileTemplate } = require('vue/compiler-sfc')

const filename = 'src/views/dcc/controlled-file/browser/index.vue'
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
function fixture(userId = '99', permitted = true, restartError) {
  const source = ts.createSourceFile('browser.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const names = ['isRejectedUpload', 'canEditVersion', 'canCheckoutVersion', 'canRestartRejectedUpload',
    'applicationRestartLoadingId', 'restartRejectedUpload', 'getCheckoutActionBlockReason',
    'hasRevisionBaseline', 'showRevisionActions', 'canStartRevision']
  const declarations = names.map(name => {
    const statement = source.statements.find(s => ts.isVariableStatement(s)
      && s.declarationList.declarations.some(d => d.name.getText(source) === name))
    assert.ok(statement, name)
    return statement.getText(source)
  }).join('\n')
  const calls = []
  const env = {
    ref: value => ({ value }), userStore: { getUser: { id: userId } },
    isValidBrowserOptionId: id => Boolean(id), checkPermi: () => permitted,
    isDccControlledFileActionAllowed: () => true, getDccVersionDisplayText: () => '草稿',
    isCheckedOutByCurrentUser: file => !!file.checkedOutBy && file.checkedOutBy === userId,
    ElMessageBox: { confirm: async () => calls.push(['confirm']) },
    cancelCheckoutControlledFile: async id => { calls.push(['cancel', id]); return { id } },
    applyCheckoutProjection() {},
    prepareControlledFileApplicationRestart: async id => {
      calls.push(['prepare', id])
      if (restartError) throw restartError
      return '43'
    },
    openManagement: (...args) => calls.push(['open', ...args])
  }
  vm.runInNewContext(ts.transpileModule(`${declarations}\nglobalThis.actions = {${names.join(',')}}`,
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, env)
  return { actions: env.actions, calls }
}
const rejected = { id: '42', status: 'REJECTED', changeType: 'NEW', versionNo: '草稿',
  requesterId: '99', canEditFile: true }

test('rejected upload blocks checkout, checkin and revision even with editing permissions', () => {
  const { actions: a } = fixture()
  assert.equal(a.canCheckoutVersion(rejected), false)
  assert.equal(a.showRevisionActions(rejected), false)
  assert.equal(a.canStartRevision(rejected, 'PARTIAL'), false)
  for (const action of ['CHECKOUT', 'CHECKIN', 'CANCEL_CHECKOUT']) {
    assert.match(a.getCheckoutActionBlockReason(rejected, action), /只能重新发起本次申请/)
  }
  assert.equal(a.canCheckoutVersion({ ...rejected, status: 'WORKING' }), true)
  assert.equal(a.showRevisionActions({ ...rejected, status: 'ACTIVE', changeType: 'REVISION' }), true)
})

test('restart uses the original application and opens its prepared successor', async () => {
  const { actions: a, calls } = fixture()
  await a.restartRejectedUpload(rejected)
  assert.equal(JSON.stringify(calls), JSON.stringify([
    ['prepare', '42'], ['open', '43', { restartApplication: '1' }]
  ]))
  assert.equal(a.applicationRestartLoadingId.value, undefined)
})

test('only the authorized applicant can restart the rejected upload', async () => {
  for (const state of [fixture('100'), fixture('99', false)]) {
    await state.actions.restartRejectedUpload(rejected)
    assert.equal(state.calls.length, 0)
  }
})

test('working copy routes back to its rejected upload instead of checking out the draft', async () => {
  const { actions: a, calls } = fixture()
  const draft = { ...rejected, id: '43', status: 'WORKING', rejectedUploadApplicationId: '42' }
  assert.equal(a.canCheckoutVersion(draft), false)
  assert.equal(a.showRevisionActions(draft), false)
  await a.restartRejectedUpload(draft)
  assert.deepEqual(calls[0], ['prepare', '42'])
})

test('restart failure is reported and never navigates to a success page', async () => {
  const { actions: a, calls } = fixture('99', true, new Error('restart failed'))
  await assert.rejects(a.restartRejectedUpload(rejected), /restart failed/)
  assert.equal(JSON.stringify(calls), JSON.stringify([['prepare', '42']]))
  assert.equal(a.applicationRestartLoadingId.value, undefined)
})

test('an existing checkout by the applicant can be released from the restart action', async () => {
  const { actions, calls } = fixture()
  await actions.restartRejectedUpload({ ...rejected, checkedOut: true, checkedOutBy: '99' })
  assert.deepEqual(calls.slice(0, 3), [['confirm'], ['cancel', '42'], ['prepare', '42']])
})

test('rejected upload has a separate action branch and browser template compiles', () => {
  assert.match(descriptor.template.content, /<template v-if="isRejectedUpload\(getSelectedVersion\(row\)\)">[\s\S]*?重新发起本次申请[\s\S]*?<\/template>\s*<template v-else>/)
  const compiled = compileTemplate({ source: descriptor.template.content, filename, id: 'rejected-upload' })
  assert.deepEqual(compiled.errors, [])
})
