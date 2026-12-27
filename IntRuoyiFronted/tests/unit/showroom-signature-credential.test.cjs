const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

test('showroom signature confirmation preserves password whitespace and selected completion time', () => {
  const file = 'src/views/showroom-admin/approval/ShowroomApprovalSignatureDialog.vue'
  const source = parse(fs.readFileSync(file, 'utf8')).descriptor.scriptSetup.content
  const ast = ts.createSourceFile(file + '.ts', source, ts.ScriptTarget.Latest, true)
  const statement = ast.statements.find(node => ts.isVariableStatement(node) &&
    node.declarationList.declarations.some(declaration => declaration.name.text === 'handleConfirm'))
  assert.ok(statement)
  const sent = []
  const env = {
    password: { value: ' Valid password 42! ' },
    approvalComment: { value: '  同意发布  ' },
    signatureFields: { capture: () => ({ signatureBusinessOccurredAt: '2026-12-24T11:22:33' }) },
    emit: (name, payload) => sent.push({ name, payload })
  }
  vm.runInNewContext(ts.transpileModule(statement.getText(ast) + '\nhandleConfirm()', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText, env)
  assert.equal(sent.length, 1)
  assert.equal(sent[0].name, 'confirm')
  assert.equal(sent[0].payload.password, env.password.value)
  assert.equal(sent[0].payload.comment, '同意发布')
  assert.equal(sent[0].payload.signatureBusinessOccurredAt, '2026-12-24T11:22:33')
})
