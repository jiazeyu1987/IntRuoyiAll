const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/edhr/RecordChangePage.vue'), 'utf8')
const { descriptor } = require('vue/compiler-sfc').parse(source)
const ast = ts.createSourceFile('page.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
function readHandler(script, name, context) {
  const statement = script.statements.find(node => ts.isVariableStatement(node) &&
    node.declarationList.declarations.some(item => item.name.getText(script) === name))
  const code = ts.transpile(statement.getText(script), { target: ts.ScriptTarget.ES2022 })
  return vm.runInNewContext(code + '\n' + name, context)
}
const messages = {}
const messageSource = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/edhr/shared/recordChangeMessages.ts'), 'utf8')
vm.runInNewContext(ts.transpile(messageSource, { module: ts.ModuleKind.CommonJS }), { exports: messages })

function harness(password) {
  const calls = []
  const actionForm = {
    batchExecutionId: '81', executionId: '82', reasonCategory: 'DATA', reasonText: '补录说明',
    comment: '备注', password, changeType: 'SUPPLEMENT', targetScope: 'EXECUTION'
  }
  const context = {
    ...messages,
    actionForm, actionMode: { value: 'request' }, actionError: { value: '' }, actionVisible: { value: true },
    actionLoading: { value: false }, detailDialogVisible: { value: false },
    parsePositiveRouteQueryId: value => Number(value) > 0,
    actionFields: { capture() { calls.push('capture'); return { signatureBusinessOccurredAt: '2026-12-23T08:30:00' } } },
    saveSupplementDraft: async data => calls.push(['draft', { ...data }]),
    requestSupplement: async data => calls.push(['submit', { ...data }]),
    message: { success() {} }, getList: async () => {}, resolveErrorMessage: e => e.message
  }
  const perform = readHandler(ast, 'performAction', context)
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

test('三个单张入口指出缺少的执行记录 ID，补录草稿和正式签名均不发送错误对象', async () => {
  for (const changeType of ['SUPPLEMENT', 'REOPEN', 'VOID']) {
    const { perform, calls, context } = harness('已输入')
    Object.assign(context.actionForm, { changeType, approverUserId: 7, executionId: '' })
    await perform(false)
    assert.match(context.actionError.value, /已批准的单张执行记录 ID/)
    if (changeType === 'SUPPLEMENT') {
      await perform(true)
      assert.match(context.actionError.value, /已批准的单张执行记录 ID/)
    }
    assert.deepEqual(calls, [])
  }
})

test('批次重开不要求单张 ID，同一状态码在单张重开时不会提示批次规则', async () => {
  for (const targetScope of ['BATCH', 'EXECUTION']) {
    const { perform, context } = harness('已输入')
    Object.assign(context.actionForm, { changeType: 'REOPEN', targetScope, approverUserId: 7 })
    if (targetScope === 'BATCH') context.actionForm.executionId = undefined
    const fail = async () => { throw Object.assign(new Error('当前执行状态不允许该操作'), { code: 1040750202 }) }
    context.requestReopenBatch = fail
    context.requestReopenExecution = fail
    await perform(false)
    if (targetScope === 'BATCH') assert.match(context.actionError.value, /已关闭但未归档.*质量拒收/)
    else assert.equal(context.actionError.value, '当前执行状态不允许该操作')
    assert.equal(context.actionVisible.value, true)
    assert.equal(context.actionLoading.value, false)
  }
  assert.equal(messages.batchReopenErrorMessage({ code: 403 }, '无权办理'), '无权办理')
})

test('切换变更类型、范围或对象会重置签名和报错，修改原因和备注不重置', () => {
  const fields = []
  let contextBinding
  function visit(node) {
    if (node.tag === 'ElectronicSignatureDialog') {
      contextBinding = node.props.find(prop => prop.name === 'bind' && prop.arg?.content === 'context-key')?.exp.content
    }
    if (node.props?.some(prop => prop.name === 'on' && prop.arg?.content === 'change' &&
      prop.exp?.content === 'resetRequestSignature')) {
      fields.push(node.props.find(prop => prop.name === 'model').exp.content)
    }
    node.children?.forEach(visit)
  }
  visit(descriptor.template.ast)
  assert.deepEqual(fields.sort(), ['batchExecutionId', 'changeType', 'executionId', 'targetScope'].map(key => 'actionForm.' + key))
  assert.equal(contextBinding, 'requestSignatureKey')
  const { context } = harness('已输入')
  context.requestSignatureKey = { value: 2 }
  context.actionError.value = '缺少执行记录 ID'
  readHandler(ast, 'resetRequestSignature', context)()
  assert.equal(context.requestSignatureKey.value, 3)
  assert.equal(context.actionError.value, '')
})

test('批次详情重开时缺审批人不发送请求，选人只清除审批人提示，状态错误保留', async () => {
  const page = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/edhr-batch/BatchExecutionDetailPage.vue'), 'utf8')
  const { descriptor: batch } = require('vue/compiler-sfc').parse(page)
  const script = ts.createSourceFile('detail.ts', batch.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const calls = []
  const ctx = {
    ...messages, ensureViewedReleaseStageWritable: () => true, detail: { value: { id: '81' } },
    reopenForm: { reasonCategory: 'DATA', reasonText: '重开说明', password: '已输入', comment: '' },
    reopenFields: { capture: () => ({ signatureBusinessOccurredAt: '2026-12-23T08:30:00' }) },
    reopenApproverUserId: { value: undefined }, reopenLoading: { value: false }, reopenError: { value: '' },
    resolveErrorMessage: error => error.message, message: { error() {} },
    requestReopenBatch: async data => {
      calls.push(data)
      throw Object.assign(new Error('状态无效'), { code: '1040750202' })
    }
  }
  const submit = readHandler(script, 'submitReopenBatch', ctx)
  const clear = readHandler(script, 'clearReopenApproverError', ctx)
  await submit()
  assert.equal(ctx.reopenError.value, messages.RECORD_CHANGE_APPROVER_REQUIRED)
  assert.equal(calls.length, 0)
  ctx.reopenApproverUserId.value = 7
  clear()
  assert.equal(ctx.reopenError.value, '')
  await submit()
  assert.equal(calls.length, 1)
  assert.equal(calls[0].approverUserId, 7)
  assert.equal(calls[0].signatureBusinessOccurredAt, '2026-12-23T08:30:00')
  clear()
  assert.match(ctx.reopenError.value, /已关闭但未归档.*质量拒收/)
  assert.equal(ctx.reopenLoading.value, false)
})
