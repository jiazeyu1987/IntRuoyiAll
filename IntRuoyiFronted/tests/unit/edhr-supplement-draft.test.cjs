const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/edhr/RecordChangePage.vue'), 'utf8')
const { descriptor } = require('vue/compiler-sfc').parse(source)
const ast = ts.createSourceFile('page.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const action = ast.statements.find(node => ts.isVariableStatement(node) &&
  node.declarationList.declarations.some(item => item.name.getText(ast) === 'performAction'))
const code = ts.transpile(action.getText(ast), { target: ts.ScriptTarget.ES2022 })

function harness(password) {
  const calls = []
  const actionForm = {
    batchExecutionId: '81', executionId: '82', reasonCategory: 'DATA', reasonText: '补录说明',
    comment: '备注', password, changeType: 'SUPPLEMENT', targetScope: 'EXECUTION'
  }
  const context = {
    actionForm, actionMode: { value: 'request' }, actionError: { value: '' }, actionVisible: { value: true },
    actionLoading: { value: false }, detailDialogVisible: { value: false },
    parsePositiveRouteQueryId: value => Number(value) > 0,
    actionFields: { capture() { calls.push('capture'); return { signatureBusinessOccurredAt: '2026-12-23T08:30:00' } } },
    saveSupplementDraft: async data => calls.push(['draft', { ...data }]),
    requestSupplement: async data => calls.push(['submit', { ...data }]),
    message: { success() {} }, getList: async () => {}, resolveErrorMessage: e => e.message
  }
  const perform = vm.runInNewContext(code + '\nperformAction', context)
  return { calls, perform, context }
}

test('补录草稿无需凭据或审核人，已输入的凭据、审批人和实际完成时间也不随草稿发送', async () => {
  for (const value of ['', ' 已输入凭据 ']) {
    const { perform, calls, context } = harness(value)
    if (value) context.actionForm.approverUserId = 7
    await perform(true)
    assert.equal(context.actionError.value, '')
    assert.deepEqual(calls, [['draft', {
      batchExecutionId: '81', executionId: '82', reasonCategory: 'DATA', reasonText: '补录说明', comment: '备注'
    }]])
    assert.equal(context.actionForm.password, '')
  }
})

test('草稿仍检查目标和原因，其他变更操作不能走补录草稿入口', async () => {
  for (const patch of [{ executionId: '' }, { reasonText: ' ' }, { changeType: 'VOID' }]) {
    const { perform, calls, context } = harness('')
    Object.assign(context.actionForm, patch)
    await perform(true)
    assert.deepEqual(calls, [])
    assert.ok(context.actionError.value)
  }
})

test('正式补录必须选择审批人和签名，提交时保留原凭据及实际完成时间', async () => {
  const { perform, calls, context } = harness('')
  await perform(false)
  assert.match(context.actionError.value, /凭据/)
  context.actionForm.password = ' 输入内容 '
  await perform(false)
  assert.match(context.actionError.value, /审批人/)
  assert.deepEqual(calls, [])
  context.actionForm.approverUserId = 7
  await perform(false)
  assert.equal(context.actionError.value, '')
  assert.equal(calls[0], 'capture')
  assert.equal(calls[1][0], 'submit')
  assert.equal(calls[1][1].password, ' 输入内容 ')
  assert.equal(calls[1][1].signatureBusinessOccurredAt, '2026-12-23T08:30:00')
})
