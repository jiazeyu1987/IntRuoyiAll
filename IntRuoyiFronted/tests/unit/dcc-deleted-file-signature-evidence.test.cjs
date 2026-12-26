const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../..')
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
const compile = source => ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText
const exported = {}
Function('exports', compile(read('src/views/dcc/controlled-file/signatures/deletedSignatureEvidence.ts')))(exported)
const { createDeletedSignatureEvidenceLoader: loader } = exported
const state = () => ({ loading: false, error: '', selected: undefined })
const evidence = (id, status = 'VALID') => ({
  id, signatureId: id, controlledFileId: 900, controlledFileDeleted: true,
  verificationStatus: 'SOURCE_FILE_DELETED',
  sealedSignatureVerification: { signatureId: id, verificationStatus: status }
})

test('deleted source evidence uses its signature identity and preserves the actual diagnostic status', async () => {
  for (const status of ['VALID', 'MISMATCH', 'INCOMPLETE']) {
    const s = state()
    await loader(async id => {
      assert.equal(id, '1001')
      return evidence('1001', status)
    }, s).open('1001')
    assert.equal(s.selected.verificationStatus, 'SOURCE_FILE_DELETED')
    assert.equal(s.selected.sealedSignatureVerification.verificationStatus, status)
    assert.equal(s.error, '')
    assert.equal(s.loading, false)
  }
})

test('switching signatures and closing discard stale success and failure responses', async () => {
  const pending = []
  const s = state()
  const l = loader(() => new Promise((resolve, reject) => pending.push({ resolve, reject })), s)
  const first = l.open(1001)
  const second = l.open(1002)
  pending[1].resolve(evidence(1002))
  await second
  pending[0].resolve(evidence(1001))
  await first
  assert.equal(s.selected.id, 1002)

  const third = l.open(1003)
  const fourth = l.open(1004)
  pending[3].resolve(evidence(1004))
  await fourth
  pending[2].reject(new Error('earlier request failed'))
  await third
  assert.equal(s.selected.id, 1004)
  assert.equal(s.error, '')

  const closing = l.open(1005)
  l.clear()
  pending[4].resolve(evidence(1005))
  await closing
  assert.equal(s.selected, undefined)
  assert.equal(s.loading, false)
})

test('permission errors and missing evidence stay visible without another data source', async () => {
  const s = state()
  await loader(async () => { throw new Error('没有查询权限') }, s).open(1001)
  assert.equal(s.error, '没有查询权限')
  assert.equal(s.selected, undefined)
  const l = loader(async () => ({ id: 1001, signatureId: 1001, controlledFileDeleted: false }), s)
  await l.open(1001)
  assert.match(s.error, /原件状态已变化/)
  assert.equal(s.selected, undefined)
  await loader(async () => ({ id: 1001, signatureId: 1001, controlledFileDeleted: true }), s).open(1001)
  assert.equal(s.error, '保留签名核验数据缺失')
  assert.equal(s.selected, undefined)
})

test('a response for another signature cannot be displayed', async () => {
  for (const response of [evidence(1002), {
    ...evidence(1001), sealedSignatureVerification: { signatureId: 1002 }
  }]) {
    const s = state()
    await loader(async () => response, s).open(1001)
    assert.match(s.error, /身份不一致/)
    assert.equal(s.selected, undefined)
  }
})

test('the row action distinguishes deleted sources from file read permissions', async () => {
  const source = read('src/views/dcc/controlled-file/signatures/index.vue')
  const script = parse(source).descriptor.scriptSetup.content
  const ast = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
  const handler = ast.statements.filter(ts.isVariableStatement)
    .flatMap(statement => [...statement.declarationList.declarations])
    .find(declaration => declaration.name.getText(ast) === 'openSignaturePdfPreview')
  assert.ok(handler)
  const opened = [], fetched = [], errors = []
  const dialog = {}
  const open = Function('deletedFileSignatureEvidenceDialog', 'fetchDccSignatureEvidencePdfArtifact',
    'message', 'signaturePdfPreviewDialog', 'revokeSignaturePdfPreviewUrl', 'setPreviewingControlledFile',
    'URL', 'resolveSignaturePageErrorMessage',
    compile(`const ${handler.getText(ast)}`) + '\nreturn openSignaturePdfPreview')(
    { value: { open: id => opened.push(id) } },
    async id => { fetched.push(id); throw new Error('没有文件下载权限') },
    { error: message => errors.push(message) }, dialog, () => {}, () => {}, {}, error => error.message)
  await open({ id: 1001, controlledFileId: 900, controlledFileDeleted: true, canReadDetail: false })
  assert.deepEqual(opened, [1001])
  assert.deepEqual(fetched, [])
  await open({ id: 1002, controlledFileId: 901, controlledFileDeleted: false, canReadDetail: false })
  assert.deepEqual(opened, [1001])
  assert.deepEqual(fetched, [901])
  assert.equal(dialog.inlineError, '没有文件下载权限')
  assert.deepEqual(errors, [])
})

test('the deleted source dialog compiles and presents the limited verification scope', () => {
  const filename = 'src/views/dcc/controlled-file/signatures/DeletedFileSignatureEvidenceDialog.vue'
  const source = read(filename)
  const { descriptor, errors } = parse(source, { filename })
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: 'dcc-deleted-evidence' })
  const template = compileTemplate({
    source: descriptor.template.content, filename, id: 'dcc-deleted-evidence',
    compilerOptions: { bindingMetadata: script.bindings }
  })
  assert.deepEqual(template.errors, [])
  assert.match(source, /原件已删除，签名记录仍保留/)
  assert.match(source, /无法核对当前原件或受控副本/)
  assert.match(source, /getDccElectronicSignatureEvidence/)
  assert.match(source, /@close="loader\.clear\(\)"/)
  assert.match(source, /onBeforeUnmount\(loader\.clear\)/)
  assert.doesNotMatch(source, /canonicalContentJson|getSignatureGovernanceRecordEvidence|verifyDccElectronicSignatureEvidence/)
})
