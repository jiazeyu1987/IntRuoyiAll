const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

const signatureTimePath = 'src/components/SignatureCredentialInput/signatureTime.ts'
const submissionPath = 'src/views/showroom-admin/approval/submitApproval.ts'
const loadModule = (file, imports = {}) => {
  const exports = {}
  vm.runInNewContext(ts.transpileModule(fs.readFileSync(file, 'utf8'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText, { exports, require: name => {
    assert.ok(Object.hasOwn(imports, name), `unexpected import ${name}`)
    return imports[name]
  } })
  return exports
}
const loadSubmitter = api => loadModule(submissionPath, {
  '@/api/showroom-admin': { ShowroomAdminApi: api },
  '@/components/SignatureCredentialInput/signatureTime': loadModule(signatureTimePath)
}).submitShowroomApproval

const entries = [
  { file: 'src/views/showroom-admin/approval/ApprovalTaskPanel.vue', handler: 'handleSignatureConfirm', detail: 'activeDetail', loading: 'actionLoading' },
  { file: 'src/views/showroom-admin/product/ProductDetailDialog.vue', handler: 'handleApprovalSignatureConfirm', detail: 'approvalDetail', loading: 'approvalSubmitting' }
]
const loadHandler = (entry, env) => {
  const source = parse(fs.readFileSync(entry.file, 'utf8')).descriptor.scriptSetup.content
  const ast = ts.createSourceFile(entry.file + '.ts', source, ts.ScriptTarget.Latest, true)
  const statement = ast.statements.find(node => ts.isVariableStatement(node) &&
    node.declarationList.declarations.some(declaration => declaration.name.text === entry.handler))
  assert.ok(statement)
  const helperImport = ast.statements.find(node => ts.isImportDeclaration(node) &&
    node.moduleSpecifier.text.endsWith('/submitApproval'))
  assert.ok(helperImport?.importClause.namedBindings.elements.some(node => node.name.text === 'submitShowroomApproval'))
  return vm.runInNewContext(ts.transpileModule(statement.getText(ast) + `\n${entry.handler}`, {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText, env)
}

for (const entry of entries) {
  for (const status of ['PENDING_SUPERVISOR_REVIEW', 'PENDING_GAOXIN_APPROVAL']) {
    for (const mode of ['approve', 'reject']) {
      for (const completion of [undefined, '2026-12-24T11:22:33']) {
        test(`${entry.handler} submits ${status} ${mode} with ${completion ? 'selected' : 'absent'} completion time`, async () => {
          const sent = []
          const api = Object.fromEntries(['supervisorApprove', 'supervisorReject', 'gaoxinApprove', 'gaoxinReject']
            .map(name => [name, async data => sent.push({ name, data })]))
          const success = []
          const events = []
          const env = {
            [entry.detail]: { value: { changeRequest: { changeRequestId: 71, status } } },
            [entry.loading]: { value: false }, currentUserId: { value: 99 },
            signatureDialogMode: { value: mode }, signatureDialogVisible: { value: true },
            dialogVisible: { value: true }, refreshAfterAction: async () => events.push('refresh'),
            emit: event => events.push(event),
            message: { error: text => assert.fail(text), success: text => success.push(text) },
            submitShowroomApproval: loadSubmitter(api)
          }
          const payload = { password: ' Password with spaces! ', comment: mode === 'reject' ? '退回原因\n第二行' : '' }
          if (completion) payload.signatureBusinessOccurredAt = completion
          await loadHandler(entry, env)(payload)
          assert.equal(sent.length, 1)
          assert.equal(sent[0].name, (status === 'PENDING_GAOXIN_APPROVAL' ? 'gaoxin' : 'supervisor') + (mode === 'reject' ? 'Reject' : 'Approve'))
          assert.equal(sent[0].data.id, 71)
          assert.equal(sent[0].data.reviewerUserId, 99)
          assert.equal(sent[0].data.password, payload.password)
          assert.equal(sent[0].data.signatureBusinessOccurredAt, completion)
          assert.equal(Object.hasOwn(sent[0].data, 'signatureBusinessOccurredAt'), completion !== undefined)
          assert.equal(sent[0].data[mode === 'reject' ? 'reason' : 'comment'], payload.comment || undefined)
          assert.equal(success.length, 1)
          assert.equal(env.signatureDialogVisible.value, false)
          assert.equal(env[entry.loading].value, false)
          assert.deepEqual(events, [entry.handler === 'handleSignatureConfirm' ? 'refresh' : 'approval-completed'])
        })
      }
    }
  }

  test(`${entry.handler} leaves the dialog open and permits retry after submission fails`, async () => {
    const failure = new Error('签名失败')
    let calls = 0
    const env = {
      [entry.detail]: { value: { changeRequest: { changeRequestId: 71, status: 'PENDING_SUPERVISOR_REVIEW' } } },
      [entry.loading]: { value: false }, currentUserId: { value: 99 },
      signatureDialogMode: { value: 'approve' }, signatureDialogVisible: { value: true },
      dialogVisible: { value: true }, refreshAfterAction: async () => assert.fail('must not refresh'),
      emit: () => assert.fail('must not complete'),
      message: { error: text => assert.fail(text), success: () => assert.fail('must not show success') },
      submitShowroomApproval: loadSubmitter({ supervisorApprove: async () => { calls++; throw failure } })
    }
    const handler = loadHandler(entry, env)
    const payload = { password: 'credential', comment: '', signatureBusinessOccurredAt: '2026-12-24T11:22:33' }
    await assert.rejects(handler(payload), error => error === failure)
    await assert.rejects(handler(payload), error => error === failure)
    assert.equal(calls, 2)
    assert.equal(env.signatureDialogVisible.value, true)
    assert.equal(env.dialogVisible.value, true)
    assert.equal(env[entry.loading].value, false)
  })
}

test('shared showroom submission refuses a completed workflow before sending a signature', async () => {
  const submit = loadSubmitter({ supervisorApprove: async () => assert.fail('must not submit') })
  await assert.rejects(submit({ changeRequestId: 71, status: 'PUBLISHED' }, 99, 'approve', {
    password: 'credential', comment: ''
  }), /不在待审批阶段/)
})
