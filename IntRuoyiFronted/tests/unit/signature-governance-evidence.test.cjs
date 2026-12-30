const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const file = path.resolve(__dirname, '../../src/views/signature-governance/components/signatureRecordEvidence.ts')
const js = ts.transpileModule(fs.readFileSync(file, 'utf8'), { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
const out = {}; Function('exports', js)(out)
const { createSignatureRecordEvidenceLoader: loader, signatureRecordVerificationDisplay: display, signatureRecordSignedAt: signedAt } = out
const evidence = id => ({ globalId: `UNIFIED-${id}`, evidence: { id, actionCode: 'TEAM_LEADER_REVIEW' }, verification: { signatureId: id, verificationStatus: 'VALID', auditBindingStatus: 'DEVELOPMENT_DISABLED', timeTrustStatus: 'NOT_BOUND', verificationScope: 'LOCAL_DIGEST_TIME_AND_CREATION_AUDIT', reasonCodes: ['GXP_AUDIT_DEVELOPMENT_DISABLED'] } })
const state = () => ({ loading: false, error: '', selected: undefined })

test('review signature details load without any business detail path', async () => {
  for (const id of [64344, 64351]) {
    const s = state(); const l = loader(async key => { assert.equal(key, `UNIFIED-${id}`); return evidence(id) }, s)
    await l.open(`UNIFIED-${id}`); assert.equal(s.selected.evidence.id, id); assert.equal(s.error, '')
  }
})
test('签名证据读取失败只在弹窗内报错，清除旧证据并允许重新打开', async () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../../src/api/signature-governance/records.ts'), 'utf8')
  const code = ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText
  const api = {}, requests = []
  const get = async options => {
    requests.push(options)
    if (requests.length === 1) throw new Error('网络连接异常')
    return evidence(64351)
  }
  Function('exports', 'require', code)(api, name => name === '@/config/axios' ? { default: { get } } : {})
  const s = { ...state(), selected: evidence(64344) }
  const l = loader(api.getSignatureGovernanceRecordEvidence, s)
  await l.open('UNIFIED-64351')
  assert.equal(requests[0].ignoreErrorMessage, true)
  assert.equal(s.error, '网络连接异常')
  assert.equal(s.selected, undefined)
  assert.equal(s.loading, false)
  await l.open('UNIFIED-64351')
  assert.equal(s.selected.evidence.id, 64351)
  assert.equal(s.error, '')
})
test('stale success or failure and close cannot repopulate the dialog', async () => {
  const pending = []; const s = state(); const l = loader(() => new Promise((resolve, reject) => pending.push({ resolve, reject })), s)
  const first = l.open('UNIFIED-64344'); const second = l.open('UNIFIED-64351')
  pending[1].resolve(evidence(64351)); await second
  pending[0].reject(new Error('old failure')); await first
  assert.equal(s.selected.evidence.id, 64351); assert.equal(s.error, '')
  const third = l.open('UNIFIED-64344'); l.clear(); pending[2].resolve(evidence(64344)); await third
  assert.equal(s.selected, undefined); assert.equal(s.loading, false)
})
test('mismatching global, evidence and verification identities fail visibly', async () => {
  for (const result of [evidence(64351), { ...evidence(64344), verification: { signatureId: 64351 } }]) {
    const s = state(); await loader(async () => result, s).open('UNIFIED-64344')
    assert.match(s.error, /身份不一致/); assert.equal(s.selected, undefined)
  }
  const s = state(); await loader(async () => { throw new Error('没有查询权限') }, s).open('UNIFIED-64344')
  assert.equal(s.error, '没有查询权限')
})
test('disabled audit, incomplete, mismatch and unknown diagnostics remain explicit', () => {
  const v = evidence(64344).verification
  assert.match(display(v).status, /审计已停用/); assert.match(display(v).scope, /创建审计已停用/)
  assert.match(display(v).reasons, /本地开发环境已停用创建审计/)
  assert.equal(display({ ...v, verificationStatus: 'INCOMPLETE' }).status, '证据未完整')
  assert.equal(display({ ...v, verificationStatus: 'MISMATCH' }).status, '不一致')
  assert.equal(display({ ...v, verificationStatus: 'UNRECOGNIZED', reasonCodes: ['NEW_REASON'] }).status, 'UNRECOGNIZED')
  assert.equal(display({ ...v, reasonCodes: ['NEW_REASON'] }).reasons, 'NEW_REASON')
})
test('signature time uses Shanghai business zone for epoch and local datetime', () => {
  assert.equal(signedAt(Date.UTC(2026, 11, 22, 16, 30), false), '2026-12-23 00:30:00')
  assert.equal(signedAt('2026-12-23T00:30:00', false), '2026-12-23 00:30:00')
  assert.equal(signedAt(Date.UTC(2026, 10, 16, 0, 0, 0)), '2026-11-16 08:00:00（Asia/Shanghai）')
  assert.equal(signedAt('2026-11-16T08:00:00'), '2026-11-16 08:00:00（Asia/Shanghai）')
})

test('normal details open exact unified evidence without a business path; business navigation remains separate', () => {
  const pane = fs.readFileSync(path.resolve(__dirname, '../../src/views/signature-governance/components/SignatureGovernanceRecordsPane.vue'), 'utf8')
  const ast = ts.createSourceFile('pane.ts', pane.match(/<script lang="ts" setup>([\s\S]*?)<\/script>/)[1], ts.ScriptTarget.Latest, true)
  const handlers = ast.statements.filter(ts.isVariableStatement).flatMap(statement => [...statement.declarationList.declarations])
    .filter(d => ['openRecordDetail', 'openBusinessDetail'].includes(d.name.getText(ast))).map(d => `const ${d.getText(ast)}`).join('\n')
  const compiled = ts.transpileModule(handlers, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const opened = [], pushed = [], errors = []
  const { openRecordDetail, openBusinessDetail } = Function('recordEvidenceDialog', 'router', 'message', compiled + '\nreturn {openRecordDetail,openBusinessDetail}')(
    { value: { open: id => opened.push(id) } }, { push: path => pushed.push(path) }, { error: text => errors.push(text) })
  openRecordDetail({ sourceTable: 'system_electronic_signature', globalId: 'UNIFIED-64344' })
  assert.deepEqual(opened, ['UNIFIED-64344']); assert.deepEqual(pushed, []); assert.deepEqual(errors, [])
  openBusinessDetail({ detailPath: '/mes/review?reviewId=123' })
  const dcc = { sourceTable: 'system_electronic_signature', sourceCode: 'DCC', globalId: 'UNIFIED-64345', detailPath: '/dcc/file?id=77' }
  openRecordDetail(dcc)
  assert.deepEqual(opened, ['UNIFIED-64344', 'UNIFIED-64345'])
  assert.deepEqual(pushed, ['/mes/review?reviewId=123'])
  openBusinessDetail(dcc)
  assert.deepEqual(pushed, ['/mes/review?reviewId=123', '/dcc/file?id=77'])
  openBusinessDetail({ ...dcc, detailPath: undefined })
  assert.deepEqual(errors, ['当前签名记录缺少详情路径'])
})

test('completion and signing date filters use separate inclusive Beijing calendar days', () => {
  const query = path.join(path.dirname(file), 'signatureRecordQuery.ts')
  const code = ts.transpileModule(fs.readFileSync(query, 'utf8'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText
  const module = {}
  Function('exports', code)(module)
  const filters = { pageNo: 1, pageSize: 20, businessOccurredAt: ['2026-12-23', '2026-12-23'] }
  const { params } = module.buildSignatureRecordQuery(filters)
  assert.deepEqual(params.businessOccurredAt, ['2026-12-23 00:00:00', '2026-12-23 23:59:59'])
  assert.equal(params.signedAt, undefined)
  const both = module.buildSignatureRecordQuery({ ...filters, signedAt: ['2026-12-24', '2026-12-24'] })
  assert.deepEqual(both.params.businessOccurredAt, params.businessOccurredAt)
  assert.deepEqual(both.params.signedAt, ['2026-12-24 00:00:00', '2026-12-24 23:59:59'])
})

// Exercise the pane's Vue watcher as well as both completion paths of its asynchronous loader.
const previewFixture = () => {
  const { ref, reactive, watch } = require('vue')
  const pane = fs.readFileSync(path.join(path.dirname(file), 'SignatureGovernanceRecordsPane.vue'), 'utf8')
  const section = (start, end) => {
    const from = pane.indexOf(start)
    const to = pane.indexOf(end, from)
    assert.ok(from >= 0 && to > from)
    return pane.slice(from, to)
  }
  const source = section('let previewGeneration', 'const recordQuickFilterDefinitions') +
    section('const revokeRecordPdfPreviewUrl', 'const handleRecordPdfDownload')
  const body = ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const requests = []
  const fetchArtifact = () => new Promise((resolve, reject) => requests.push({ resolve, reject }))
  const api = Function('ref', 'reactive', 'watch', 'fetchSignatureGovernanceRecordPdfArtifact', 'toChineseErrorMessage',
    body + '\nreturn {open: openRecordPdfPreview, dialog: signatureRecordPdfPreviewDialog, dispose: clearRecordPdfPreview, busy: isPreviewingRecord}'
  )(ref, reactive, watch, fetchArtifact, String)
  return { ...api, requests }
}

test('PDF preview keeps the second file if the first request finishes last and releases its URL on close', async () => {
  const { resolveObjectURL } = require('node:buffer')
  const { open, dialog, requests } = previewFixture()
  const first = open({ globalId: 'UNIFIED-1' })
  dialog.visible = false
  const second = open({ globalId: 'UNIFIED-2' })
  requests[1].resolve({ fileName: 'second.pdf', blob: new Blob(['second']) })
  await second
  const url = dialog.objectUrl
  requests[0].resolve({ fileName: 'first.pdf', blob: new Blob(['first']) })
  await first
  assert.equal(dialog.fileName, 'second.pdf')
  assert.equal(dialog.objectUrl, url)
  assert.equal(await resolveObjectURL(url).text(), 'second')
  dialog.visible = false
  assert.equal(resolveObjectURL(url), undefined)
  assert.equal(dialog.target, undefined)
})

test('reopening the same record ignores stale errors and loading, disposing rejects late results', async () => {
  const { open, dialog, requests, busy, dispose } = previewFixture()
  const row = { globalId: 'UNIFIED-1' }
  const first = open(row)
  dialog.visible = false
  const second = open(row)
  requests[0].reject(new Error('stale error'))
  await first
  assert.equal(dialog.inlineError, '')
  assert.equal(busy(row.globalId), true)
  requests[1].reject(new Error('current error'))
  await second
  assert.equal(dialog.inlineError, 'current error')
  assert.equal(busy(row.globalId), false)
  const third = open(row)
  dispose()
  requests[2].resolve({ fileName: 'disposed.pdf', blob: new Blob(['disposed']) })
  await third
  assert.equal(dialog.objectUrl, '')
  assert.equal(dialog.fileName, '')
})

test('文控和统一签名页在跨日补签时按北京时间分开显示签名时间与选填的完成时间', () => {
  const signed = Date.UTC(2026, 11, 23, 16, 30)
  const completed = '2026-12-23 21:59:59'
  assert.deepEqual(out.signatureTimeLines(signed, completed), [
    '签名时间（北京时间） 2026-12-24 00:30:00',
    '实际完成时间（北京时间） 2026-12-23 21:59:59'
  ])
  assert.deepEqual(out.signatureTimeLines([2026, 12, 24, 0, 30], [2026, 12, 23, 21, 59, 59]),
    out.signatureTimeLines(signed, completed))
  assert.deepEqual(out.signatureTimeLines(signed, null), [
    '签名时间（北京时间） 2026-12-24 00:30:00',
    '实际完成时间（北京时间） 2026-12-24 00:30:00（按电子签名时间）'
  ])
  assert.deepEqual(out.signatureTimeLines(null, null), ['签名时间（北京时间） 未记录'])
  assert.equal(signedAt([2026, 12, 24, 0, 30, 0, 123456000], false), '2026-12-24 00:30:00.123456')
  assert.equal(signedAt([2026, 2, 30, 0, 30], false), '时间格式无效')
})
