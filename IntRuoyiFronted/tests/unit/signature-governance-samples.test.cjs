const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../../src/views/signature-governance/components')
const read = name => fs.readFileSync(path.join(root, name), 'utf8')
const manage = 'dcc:controlled-file:signature:manage'
const allowed = 'dcc:controlled-file:query'
const audit = 'mes:pro-batch-record-execution:field-audit-query'
const row = (id, more = {}) => ({
  id, signedAt: '2026-12-24T10:00:00', fileNumber: 'DOC-' + id, controlledFileId: id + 1000, taskId: 'TASK-' + id,
  versionNo: 'V1', evidenceHash: 'proof-' + id, controlledCopyHash: 'copy-' + id,
  sourceFileHash: 'source-' + id, controlledCopyObjectKey: 'object-' + id, signerUserId: 7,
  actorNicknameSnapshot: '签名时名称', signerName: '现有名称', canReadDetail: true,
  evidenceStatus: 'VALID', meaningCode: 'ACCEPTED', taskActionResult: 'APPROVE', ...more
})

function evaluate(source, modules, globals = {}) {
  const js = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const out = {}
  new Function('require', 'exports', ...Object.keys(globals), js)(
    name => {
      if (name in modules) return modules[name]
      if (name.endsWith('.vue') || name.startsWith('@/api/') || name.startsWith('@/utils/')) return {}
      throw Error('未登记依赖 ' + name)
    }, out, ...Object.values(globals)
  )
  return out
}

function harness(name = 'CsvPackage', list = [row(31), row(32)], load, batchApi, inspect) {
  const permissions = vue.reactive(new Set([manage, allowed, audit]))
  const roles = vue.reactive(['audit_admin'])
  const store = { getPermissions: permissions, getRoles: roles }
  const downloads = [], reads = [], routes = [], errors = []
  const modules = {
    vue,
    '@/store/modules/user': { useUserStore: () => store },
    '@/directives/permission/hasPermi': { hasPermission: names => names.some(n => permissions.has(n)) },
    '@/utils/operationLogAccess': { canAccessOperationLogs: rs => rs.includes('audit_admin') },
    '@/utils/errorMessage': { toChineseErrorMessage: value => value },
    '@/api/dcc/controlledFile/signatures': {
      getDccElectronicSignaturePage: async query => {
        reads.push(query)
        return load ? await load(query) : { list, total: list.length }
      },
      getDccElectronicSignatureEvidence: async id => {
        if (inspect) return inspect(id)
        return { ...list.find(item => item.id === id), signatureId: id, verificationStatus: 'VALID' }
      },
      downloadDccSignatureEvidenceExport: async file => downloads.push(file)
    },
    '@/hooks/web/useUserTableColumns': { useUserTableColumns: () => ({}) },
    '@/hooks/web/useTableQuickFilter': { useTableQuickFilter: () => ({}) },
    './governancePresentation': { governanceLabel: String, governanceStatusLabel: String, csvChangeStatusLabel: String }
  }
  modules['@/utils/exactJavaLong'] = evaluate(read('../../../utils/exactJavaLong.ts'), modules)
  if (batchApi) modules['@/api/mes/pro/edhr/batchExecution'] = batchApi
  modules['./useDccSignatureSamples'] = evaluate(read('useDccSignatureSamples.ts'), modules)
  const filename = name + 'GovernanceListPane.vue'
  const { descriptor, errors: parseErrors } = parse(read(filename), { filename })
  assert.deepEqual(parseErrors, [])
  const instance = evaluate(compileScript(descriptor, { id: 'pane' }).content, modules, {
    ...vue, onMounted: () => {}, useRouter: () => ({ push: async route => { routes.push(route) } }),
    useMessage: () => ({ error: text => errors.push(text), success() {} })
  }).default.setup({}, { expose() {} })
  return { instance, samples: instance.samples, permissions, roles, downloads, reads, routes, errors }
}

test('sample picker compiles and never selects the first result implicitly', async () => {
  const filename = 'DccSignatureSamplePicker.vue'
  const { descriptor } = parse(read(filename), { filename })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'samples' }).errors, [])
  const { samples, reads } = harness()
  samples.setFileNumber('  DOC-31  ')
  await samples.loadDccSignatureCandidates(2)
  assert.deepEqual(reads, [{ pageNo: 2, pageSize: 20, fileNumber: 'DOC-31' }])
  assert.equal(samples.selected, undefined)
  await samples.select(31)
  assert.equal(samples.selected.id, 31)
  samples.setFileNumber('DOC-32')
  assert.equal(samples.selected, undefined)
  assert.equal(samples.candidates.length, 0)
})

test('permission loss clears loaded data, blocks requests and invalidates in-flight responses', async () => {
  let finish
  const { samples, permissions, reads } = harness('CsvPackage', [], () => new Promise(resolve => { finish = resolve }))
  const pending = samples.loadDccSignatureCandidates()
  permissions.delete(manage)
  finish({ list: [row(8)], total: 1 })
  await pending
  await samples.loadDccSignatureCandidates()
  assert.equal(reads.length, 1)
  assert.match(samples.error, /没有DCC电子签名管理权限/)
  assert.deepEqual(samples.candidates, [])
})

test('late pages cannot replace the active sample and failed reload cannot reuse it', async () => {
  const requests = []
  const { samples } = harness('CsvPackage', [row(41)], () => new Promise((resolve, reject) => requests.push({ resolve, reject })))
  const first = samples.loadDccSignatureCandidates()
  const next = samples.loadDccSignatureCandidates(2)
  requests[1].resolve({ list: [row(41)], total: 21 })
  await next
  await samples.select(41)
  requests[0].resolve({ list: [row(22)], total: 21 })
  await first
  assert.equal(samples.selected.id, 41)
  const retry = samples.loadDccSignatureCandidates()
  assert.equal(samples.selected, undefined)
  requests[2].reject(new Error('读取失败'))
  await retry
  assert.equal(samples.error, '读取失败')
  assert.equal(samples.selected, undefined)
  assert.deepEqual(samples.candidates, [])
})

for (const [name, evidence] of [
  ['CsvPackage', ctx => ctx.csvForm.qaApproval.signatureEvidenceRef],
  ['PeriodicReview', ctx => ctx.reviewForm.projections[0].sourceHash],
  ['Retention', ctx => ctx.dccReceiptForm.evidenceHash]
]) {
  test(name + ' uses only explicit signature evidence and clears stale form associations synchronously', async () => {
    const { instance, samples } = harness(name, [
      row(31), row(32), row(33, { evidenceHash: '' }), row(34, { evidenceStatus: 'INVALID' }),
      row(35, { controlledFileId: Number.MAX_SAFE_INTEGER + 1 })
    ])
    await samples.loadDccSignatureCandidates()
    assert.equal(evidence(instance), '')
    await samples.select(32)
    instance.applySelectedDccSignatureCandidate()
    assert.equal(evidence(instance), 'proof-32')
    if (name === 'CsvPackage') assert.equal(instance.csvForm.qaApproval.approver, '签名时名称')
    await samples.select(31)
    assert.equal(evidence(instance), '')
    instance.applySelectedDccSignatureCandidate()
    assert.equal(evidence(instance), 'proof-31')
    for (const id of [33, 34, 35]) {
      await samples.select(id)
      instance.applySelectedDccSignatureCandidate()
      assert.equal(samples.selected, undefined)
      assert.equal(evidence(instance), '')
    }
  })
}

test('CSV export uses the selected document only, requiring file access even after the list was loaded', async () => {
  const { instance, samples, downloads, permissions, reads } = harness('CsvPackage', [
    row(31), row(32, { controlledFileId: '9007199254740993' }), row(33, { canReadDetail: false })
  ])
  const download = () => instance.exportDccSignatureEvidenceFromCsv()
  await samples.loadDccSignatureCandidates()
  await assert.rejects(download, /选择签名样本/)
  await samples.select(33)
  await assert.rejects(download, /无权/)
  await samples.select(32)
  permissions.delete(allowed)
  await assert.rejects(download, /无权/)
  permissions.add('dcc:controlled-file:download')
  await download()
  await samples.select(undefined)
  await assert.rejects(download, /选择签名样本/)
  assert.deepEqual(downloads, ['9007199254740993'])
  assert.equal(reads.length, 1)
})

test('field audit opens only its protected log source with role and source query permission', async () => {
  const { instance, permissions, roles, routes, errors } = harness()
  const entry = instance.approvalEvidenceEntrypoints.find(row => row.id === 'edhr-field-audit-evidence')
  const open = () => instance.handleApprovalEvidenceEntrypoint(entry)
  permissions.delete(audit)
  await open()
  permissions.add(audit)
  roles.pop()
  await open()
  assert.equal(errors.length, 2)
  assert.deepEqual(routes, [])
  roles.push('audit_admin')
  await open()
  assert.deepEqual(routes, [{ path: '/system/log/operate-log', query: { logSource: 'field' } }])
})

function archiveHarness() {
  const code = 'BATCH-07'
  const batch = { id: '9007199254740993', batchExecutionCode: code, status: 40 }
  const archive = {
    id: '9007199254740995', batchExecutionId: batch.id, fileName: 'seven.pdf',
    artifactType: 'BATCH_FINAL_PDF', archiveStatus: 'SEALED'
  }
  const page = { list: [batch], total: 1 }
  const calls = []
  const api = {
    EDHR_BATCH_STATUS_ARCHIVED: 40,
    EDHR_BATCH_ARCHIVE_ARTIFACT_FINAL_PDF: 'BATCH_FINAL_PDF',
    async getEdhrBatchExecutionPage(params) { calls.push(params); return page },
    async getLatestEdhrBatchArchive(id) { calls.push(id); return archive },
    async downloadEdhrBatchArchive(...args) { calls.push(args) }
  }
  const { instance, permissions } = harness('CsvPackage', [], undefined, api)
  for (const perm of ['execution:query', 'execution-archive:query', 'execution-archive:download']) {
    permissions.add('mes:pro-edhr-batch-' + perm)
  }
  const card = instance.approvalEvidenceEntrypoints.find(entry => entry.id === 'edhr-archive-evidence')
  return { calls, batch, code, page, archive, api, permissions, input: instance.archiveBatchCode,
    exportPdf: instance.exportEdhrArchiveEvidenceFromCsv, click: () => instance.handleApprovalEvidenceEntrypoint(card) }
}

test('CSV batch evidence requires an explicit exact batch code and preserves full batch and archive identifiers', async () => {
  const { input, exportPdf, click, code, calls, batch, archive } = archiveHarness()
  await assert.rejects(exportPdf(), /完整批次执行编码/)
  assert.deepEqual(calls, [])
  input.value = '  ' + code + '  '
  await click()
  assert.deepEqual(calls, [
    { pageNo: 1, pageSize: 2, batchExecutionCode: code, status: 40 },
    batch.id, [archive.id, 'seven.pdf', 'BATCH_FINAL_PDF']
  ])
})

test('CSV archive rejects ambiguous, partial and stale batches, wrong files and unsealed results', async () => {
  const { input, code, calls, page, batch, archive, exportPdf } = archiveHarness()
  input.value = code
  page.total = 2
  await assert.rejects(exportPdf(), /唯一/)
  page.total = 1
  for (const item of [{ ...batch, batchExecutionCode: code + '-2' }, { ...batch, status: 30 },
    { ...batch, id: Number.MAX_SAFE_INTEGER + 1 }]) {
    page.list = [item]
    await assert.rejects(exportPdf(), /不符|精确标识/)
  }
  assert.equal(calls.length, 4)
  page.list = [batch]
  for (const [key, bad] of [['id', ''], ['batchExecutionId', '9007199254740992'], ['archiveStatus', 'FAILED'],
    ['artifactType', 'OTHER'], ['fileName', ' ']]) {
    const before = archive[key]
    archive[key] = bad
    await assert.rejects(exportPdf(), /归档/)
    archive[key] = before
  }
  assert.ok(!calls.some(Array.isArray))
})

test('CSV batch evidence stops when input or download rights change before resolving the archive', async () => {
  const { input, code, api, calls, permissions, archive, exportPdf } = archiveHarness()
  input.value = code
  const downloadPermission = 'mes:pro-edhr-batch-execution-archive:download'
  permissions.delete(downloadPermission)
  await assert.rejects(exportPdf(), /权限/)
  assert.deepEqual(calls, [])
  permissions.add(downloadPermission)
  const pending = exportPdf()
  input.value = 'BATCH-08'
  await assert.rejects(pending, /完整批次执行编码/)
  assert.equal(calls.length, 1)
  input.value = code
  api.getLatestEdhrBatchArchive = async () => { permissions.delete(downloadPermission); return archive }
  await assert.rejects(exportPdf(), /权限/)
  assert.ok(!calls.some(Array.isArray))
})

test('核验失败、编号错配和签署时间变化时禁止应用或下载，不能用列表中的有效状态代替核验', async () => {
  for (const patch of [
    { verificationStatus: 'INVALID' }, { signatureId: 97 }, { controlledFileId: 1097 },
    { evidenceHash: 'other' }, { fileNumber: 'OTHER' }, { versionNo: 'V2' }, { signerUserId: 8 },
    { signedAt: '2026-12-23T10:00:00' }, { businessOccurredAt: '2026-12-23T10:00:00' }
  ]) {
    const { samples, instance, downloads } = harness('CsvPackage', [row(31)], undefined, undefined,
      async id => ({ ...row(id), verificationStatus: 'VALID', signatureId: id, ...patch }))
    await samples.loadDccSignatureCandidates()
    await samples.select(31)
    assert.match(samples.error, /未通过证据核验|与列表不一致/)
    assert.equal(samples.selected, undefined)
    await assert.rejects(instance.exportDccSignatureEvidenceFromCsv(), /选择签名样本/)
    assert.deepEqual(downloads, [])
  }
})

test('选择样本后只接受本次核验，换样本、清空条件或失去权限均会撤销旧核验', async () => {
  const pending = []
  const { samples, permissions } = harness('CsvPackage', [row(31), row(32)], undefined, undefined,
    id => new Promise((resolve, reject) => pending.push({
      ok: () => resolve({ ...row(id), verificationStatus: 'VALID', signatureId: id }), reject
    })))
  await samples.loadDccSignatureCandidates()
  const first = samples.select(31)
  const second = samples.select(32)
  assert.equal(samples.selected, undefined)
  assert.equal(samples.checking, true)
  pending[1].ok()
  await second
  pending[0].ok()
  await first
  assert.equal(samples.selected.id, 32)
  const third = samples.select(31)
  assert.equal(samples.selected, undefined)
  pending[2].reject(new Error('签名记录不可读'))
  await third
  assert.equal(samples.error, '签名记录不可读')
  assert.equal(samples.selected, undefined)
  const fourth = samples.select(32)
  samples.setFileNumber('DOC-31')
  pending[3].ok()
  await fourth
  assert.equal(samples.selected, undefined)
  await samples.loadDccSignatureCandidates()
  const fifth = samples.select(31)
  permissions.delete(manage)
  pending[4].ok()
  await fifth
  assert.equal(samples.selected, undefined)
  assert.equal(samples.checking, false)
})
