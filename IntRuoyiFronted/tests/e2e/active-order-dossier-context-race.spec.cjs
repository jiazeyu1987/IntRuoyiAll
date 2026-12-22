const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { test } = require('node:test')
const { parse } = require('vue/compiler-sfc')

const panelPath = path.resolve(
  __dirname,
  '../../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue'
)
const source = fs.readFileSync(panelPath, 'utf8')
const ast = ts.createSourceFile('actual-dossier-panel.ts', parse(source).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)

const compile = (value) => ts.transpileModule(value, {
  compilerOptions: { target: ts.ScriptTarget.ES2020 }
}).outputText

const createHarness = ({ mutations = false, confirm = () => Promise.resolve() } = {}) => {
  const pendingLoads = []
  const pendingUploads = []
  const pendingDeletes = []
  const messages = { success: [], error: [] }
  const lifecycle = []
  const dossierFiles = { value: undefined }
  const dossierFileLoading = { value: false }
  const dossierFileError = { value: '' }
  const dossierFileUploadCounts = { value: {} }
  const dossierUploadErrors = { value: {} }
  const dossierPreviewDialogVisible = { value: false }
  const selectedDossierPreviewSource = { value: { fileId: 'A' } }
  const selectedDossierPreviewTitle = { value: 'A.pdf' }
  const props = {
    detail: { activeOrderId: 'A' },
    pqcReleaseApplicationId: 'APP-A'
  }
  const context = {
    props,
    buildMesActiveOrderDossierFilePreviewSource: fileId => ({ type: 'MES_ACTIVE_ORDER_DOSSIER_FILE', fileId }),
    uploadOnly: { value: false },
    activeTab: { value: '' },
    buildDossierFileTabName: key => `dossierFile:${key}`,
    computed: (fn) => ({ get value() { return fn() } }),
    useRouter: () => ({}),
    onBeforeUnmount: (callback) => lifecycle.push(callback),
    dossierFiles,
    dossierFileLoading,
    dossierFileError,
    dossierFileUploadCounts,
    dossierUploadErrors,
    dossierUploadQueue: new Map(),
    dossierPreviewDialogVisible,
    selectedDossierPreviewSource,
    selectedDossierPreviewTitle,
    getReviewDossierFiles: (reviewId) => new Promise((resolve, reject) => { pendingLoads.push({ request: { reviewId }, resolve, reject }) }),
    getActiveOrderDossierFiles: (request) => new Promise((resolve, reject) => {
      pendingLoads.push({ request, resolve, reject })
    }),
    uploadActiveOrderDossierFile: (request) => new Promise((resolve, reject) => {
      pendingUploads.push({ request, resolve, reject })
    }),
    deleteActiveOrderDossierFile: (request) => new Promise((resolve, reject) => {
      pendingDeletes.push({ request, resolve, reject })
    }),
    ElMessage: {
      success: (message) => messages.success.push(message),
      error: (message) => messages.error.push(message)
    },
    ElMessageBox: { confirm }
  }
  vm.createContext(context)
  const names = ['createDossierRequestContext', 'dossierRequestContext', 'recordScope', 'auditScopeTypeValue', 'auditScopeIdValue', 'resolveDossierReadContext', 'loadDossierFiles', 'previewDossierFile',
    ...(mutations ? ['activeOrderDossierMutationLockReason', 'activeOrderDossierMutationLocked', 'uploadDossierFile', 'deleteDossierFile'] : [])]
  const statements = ast.statements.filter(statement => ts.isVariableStatement(statement) && statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(ast))))
  assert.equal(statements.length, names.length, '必须提取实际资料上下文和读写函数，不能复制实现替代测试')
  const unmount = ast.statements.find(statement => ts.isExpressionStatement(statement) && statement.getText(ast).startsWith('onBeforeUnmount(') && statement.getText(ast).includes('dossierRequestContext.invalidate()'))
  assert.ok(unmount, '必须提取实际资料卸载回调')
  const exposed = [
    'globalThis.loadDossierFiles = loadDossierFiles;',
    'globalThis.previewDossierFile = previewDossierFile;',
    ...(mutations ? [
      'globalThis.uploadDossierFile = uploadDossierFile;',
      'globalThis.deleteDossierFile = deleteDossierFile;'
    ] : []),
    'globalThis.invalidateDossierContext = () => dossierRequestContext.invalidate();'
  ].join('\n')
  vm.runInContext(compile(`${statements.map(statement => statement.getText(ast)).join('\n')}\n${exposed}`), context)
  vm.runInContext(compile(unmount.getText(ast)), context)
  return {
    ...context,
    // el-upload 通过 http-request 的 Promise 触发一次成功/失败回调。
    uploadDossierFile: (category, options, task) =>
      context.uploadDossierFile(category, options, task).then(options.onSuccess, options.onError),
    pendingLoads,
    pendingUploads,
    pendingDeletes,
    messages,
    lifecycle,
    refs: {
      dossierFiles,
      dossierFileLoading,
      dossierFileError,
      dossierFileUploadCounts,
      dossierPreviewDialogVisible,
      selectedDossierPreviewSource,
      selectedDossierPreviewTitle
    }
  }
}

test('旧请求的成功、异常和 finally 都不得覆盖当前订单上下文', async () => {
  const harness = createHarness()
  const first = harness.loadDossierFiles()
  await Promise.resolve()
  harness.refs.dossierPreviewDialogVisible.value = true
  harness.refs.selectedDossierPreviewSource.value = { fileId: 'A' }
  harness.refs.selectedDossierPreviewTitle.value = 'A.pdf'

  harness.props.detail = { activeOrderId: 'B' }
  harness.props.pqcReleaseApplicationId = 'APP-B'
  const second = harness.loadDossierFiles()
  await Promise.resolve()

  harness.pendingLoads[1].resolve({ context: 'B' })
  await second
  harness.pendingLoads[0].reject(new Error('A 请求失败'))
  await first

  assert.deepEqual(harness.refs.dossierFiles.value, { context: 'B' })
  assert.equal(harness.refs.dossierFileLoading.value, false)
  assert.equal(harness.refs.dossierFileError.value, '')
})

test('旧请求成功晚返回时也不得覆盖当前订单失败状态', async () => {
  const harness = createHarness()
  const first = harness.loadDossierFiles()
  await Promise.resolve()

  harness.props.detail = { activeOrderId: 'B' }
  harness.props.pqcReleaseApplicationId = 'APP-B'
  const second = harness.loadDossierFiles()
  await Promise.resolve()
  assert.equal(harness.refs.dossierFiles.value, undefined)
  assert.equal(harness.refs.dossierPreviewDialogVisible.value, false)
  assert.equal(harness.refs.selectedDossierPreviewSource.value, null)
  assert.equal(harness.refs.selectedDossierPreviewTitle.value, '')

  harness.pendingLoads[1].reject(new Error('B 请求失败'))
  await second
  harness.pendingLoads[0].resolve({ context: 'A' })
  await first

  assert.equal(harness.refs.dossierFiles.value, undefined)
  assert.equal(harness.refs.dossierFileError.value, 'Error: B 请求失败')
  assert.equal(harness.refs.dossierFileLoading.value, false)
})

test('无身份会清空资料、错误和 loading，且旧请求 finally 不能回写', async () => {
  const harness = createHarness()
  const first = harness.loadDossierFiles()
  await Promise.resolve()

  harness.refs.dossierPreviewDialogVisible.value = true
  harness.refs.selectedDossierPreviewSource.value = { fileId: 'A' }
  harness.refs.selectedDossierPreviewTitle.value = 'A.pdf'
  harness.props.detail = undefined
  await harness.loadDossierFiles()
  harness.pendingLoads[0].resolve({ context: 'A' })
  await first

  assert.equal(harness.refs.dossierFiles.value, undefined)
  assert.equal(harness.refs.dossierFileLoading.value, false)
  assert.equal(harness.refs.dossierFileError.value, '')
  assert.equal(harness.refs.dossierPreviewDialogVisible.value, false)
  assert.equal(harness.refs.selectedDossierPreviewSource.value, null)
  assert.equal(harness.refs.selectedDossierPreviewTitle.value, '')
})

test('A 到 B 再回 A 时只接受最后一轮 A 响应', async () => {
  const harness = createHarness()
  const first = harness.loadDossierFiles()
  await Promise.resolve()
  harness.props.detail = { activeOrderId: 'B' }
  harness.props.pqcReleaseApplicationId = 'APP-B'
  const second = harness.loadDossierFiles()
  await Promise.resolve()
  harness.props.detail = { activeOrderId: 'A' }
  harness.props.pqcReleaseApplicationId = 'APP-A'
  const third = harness.loadDossierFiles()
  await Promise.resolve()

  assert.equal(harness.pendingLoads.length, 3)
  harness.pendingLoads[2].resolve({ context: 'A-latest' })
  await third
  harness.pendingLoads[1].resolve({ context: 'B' })
  await second
  harness.pendingLoads[0].resolve({ context: 'A-old' })
  await first

  assert.deepEqual(harness.refs.dossierFiles.value, { context: 'A-latest' })
  assert.equal(harness.refs.dossierFileLoading.value, false)
})

test('同订单切换放行申请时也按申请上下文隔离资料', async () => {
  const harness = createHarness()
  const first = harness.loadDossierFiles()
  await Promise.resolve()
  harness.props.pqcReleaseApplicationId = 'APP-B'
  const second = harness.loadDossierFiles()
  await Promise.resolve()

  assert.equal(harness.pendingLoads.length, 2)
  assert.equal(harness.refs.dossierFiles.value, undefined)
  harness.pendingLoads[1].resolve({ context: 'APP-B' })
  await second
  harness.pendingLoads[0].resolve({ context: 'APP-A' })
  await first

  assert.deepEqual(harness.refs.dossierFiles.value, { context: 'APP-B' })
  assert.equal(harness.refs.dossierFileLoading.value, false)
})

test('组件卸载会失效请求身份，卸载后的响应不能重新填充资料', async () => {
  const harness = createHarness()
  const request = harness.loadDossierFiles()
  await Promise.resolve()
  assert.equal(harness.lifecycle.length, 1)
  harness.lifecycle[0]()
  harness.pendingLoads[0].resolve({ context: 'unmounted' })
  await request

  assert.equal(harness.refs.dossierFiles.value, undefined)
  assert.equal(harness.refs.dossierFileLoading.value, false)
  assert.equal(harness.refs.dossierFileError.value, '')
  assert.equal(harness.refs.dossierPreviewDialogVisible.value, false)
  assert.equal(harness.refs.selectedDossierPreviewSource.value, null)
  assert.equal(harness.refs.selectedDossierPreviewTitle.value, '')
})

test('同订单上传成功后可以刷新资料并清理上传 loading', async () => {
  const harness = createHarness({ mutations: true })
  const initial = harness.loadDossierFiles()
  await Promise.resolve()
  harness.pendingLoads[0].resolve({ context: 'A-before-upload' })
  await initial

  let successCount = 0
  const upload = harness.uploadDossierFile('OTHER_FILE', {
    file: { name: 'a.pdf' },
    onSuccess: () => { successCount += 1 },
    onError: () => {}
  })
  await Promise.resolve()
  harness.pendingUploads[0].resolve()
  await new Promise((resolve) => setImmediate(resolve))
  assert.equal(harness.pendingLoads.length, 2)
  harness.pendingLoads[1].resolve({ context: 'A-after-upload' })
  await upload

  assert.equal(successCount, 1)
  assert.deepEqual(harness.refs.dossierFiles.value, { context: 'A-after-upload' })
  assert.equal(harness.refs.dossierFileUploadCounts.value.OTHER_FILE, 0)
  assert.deepEqual(harness.messages.success, ['资料文件已上传'])
})

test('上传角色自动打开待办类别并携带独立任务编号上传', async () => {
  const harness = createHarness({ mutations: true })
  harness.uploadOnly.value = true
  harness.props.readOnly = true
  harness.activeTab.value = 'production'
  const initial = harness.loadDossierFiles()
  await Promise.resolve()
  harness.pendingLoads[0].resolve({ applicationId: 'APP-A', uploadTasks: [
    { workTaskId: '201', categoryKey: 'FINISHED_PRODUCT_FILE', label: '成品检报告' },
    { workTaskId: '202', categoryKey: 'FINISHED_PRODUCT_FILE', label: '成品检记录' }
  ] })
  await initial
  assert.equal(harness.activeTab.value, 'dossierFile:FINISHED_PRODUCT_FILE')
  const upload = harness.uploadDossierFile('FINISHED_PRODUCT_FILE', {
    file: { name: 'report.pdf' }, onSuccess: () => {}, onError: error => assert.fail(String(error))
  }, '201')
  await Promise.resolve()
  assert.equal(harness.pendingUploads[0].request.workTaskId, '201')
  assert.equal(harness.pendingUploads[0].request.applicationId, 'APP-A')
  assert.equal(harness.refs.dossierFileUploadCounts.value['201'], 1)
  harness.pendingUploads[0].resolve()
  await new Promise(resolve => setImmediate(resolve))
  harness.pendingLoads[1].resolve({ applicationId: 'APP-A', uploadTasks: [
    { workTaskId: '202', categoryKey: 'FINISHED_PRODUCT_FILE', label: '成品检记录' }
  ] })
  await upload
  assert.equal(harness.refs.dossierFiles.value.uploadTasks[0].workTaskId, '202')
})

const readyForReports = async () => {
  const h = createHarness({ mutations: true })
  h.props.readOnly = true
  h.uploadOnly.value = true
  const initial = h.loadDossierFiles()
  h.pendingLoads[0].resolve({ applicationId: 'APP-A', uploadTasks: ['201', '202'].map(workTaskId =>
    ({ workTaskId, categoryKey: 'FINISHED_PRODUCT_FILE' })) })
  await initial
  return h
}
const sendFile = (h, name, id) =>
  h.uploadDossierFile('FINISHED_PRODUCT_FILE', { file: { name } }, id)
const flushUploads = () => new Promise(resolve => setImmediate(resolve))

test('同单成品检报告与记录按顺序各提交一次，较早的刷新不能覆盖最终列表', async () => {
  const h = await readyForReports()
  const first = sendFile(h, 'report.pdf', '201')
  const second = sendFile(h, 'record.pdf', '202')
  assert.equal(h.pendingUploads.length, 1)
  assert.equal(h.dossierFileUploadCounts.value['202'], 1)
  h.pendingUploads[0].resolve()
  await flushUploads()
  assert.deepEqual(h.pendingUploads.map(({request: r}) => [r.applicationId, r.workTaskId, r.file.name]),
    [['APP-A', '201', 'report.pdf'], ['APP-A', '202', 'record.pdf']])
  h.pendingUploads[1].resolve()
  await flushUploads()
  h.pendingLoads[2].resolve({ applicationId: 'APP-A', files: ['report.pdf', 'record.pdf'] })
  await second
  h.pendingLoads[1].resolve({ applicationId: 'APP-A', files: ['report.pdf'] })
  await first
  assert.deepEqual(h.dossierFiles.value.files, ['report.pdf', 'record.pdf'])
  assert.equal(h.dossierUploadQueue.size, 0)
  assert.equal(h.dossierFileUploadCounts.value['202'], 0)
  assert.equal(h.messages.success.length, 2)
})

test('报告失败不拦截记录，记录刷新后仍能看到失败文件名', async () => {
  const h = await readyForReports()
  const first = sendFile(h, 'report.pdf', '201')
  const second = sendFile(h, 'record.pdf', '202')
  h.pendingUploads[0].reject(new Error('报告任务已转交'))
  await assert.rejects(first, /报告任务已转交/)
  assert.equal(h.pendingUploads[1].request.workTaskId, '202')
  h.pendingUploads[1].resolve()
  await flushUploads()
  h.pendingLoads[1].resolve({ applicationId: 'APP-A', files: ['record.pdf'] })
  await second
  assert.match(Object.values(h.dossierUploadErrors.value)[0], /report.pdf.*任务已转交/)
  assert.equal(h.messages.success.length, 1)
})

test('切单后新订单可独立上传，原订单排队中的文件不得发送', async () => {
  const h = await readyForReports()
  const first = sendFile(h, 'report.pdf', '201')
  const queued = sendFile(h, 'record.pdf', '202')
  h.props.detail = { activeOrderId: 'B' }
  h.props.pqcReleaseApplicationId = 'APP-B'
  const next = h.loadDossierFiles()
  h.pendingLoads[1].resolve({ applicationId: 'APP-B', uploadTasks: [{workTaskId: '301', categoryKey: 'FINISHED_PRODUCT_FILE'}] })
  await next
  const other = sendFile(h, 'other.pdf', '301')
  assert.equal(h.pendingUploads[1].request.activeOrderId, 'B')
  h.pendingUploads[0].resolve()
  await Promise.all([first, assert.rejects(queued, /切换/)])
  assert.equal(h.pendingUploads.length, 2)
  assert.equal(Object.keys(h.dossierUploadErrors.value).length, 0)
  assert.equal(h.dossierFileUploadCounts.value['301'], 1)
  h.pendingUploads[1].resolve()
  await flushUploads()
  h.pendingLoads[2].resolve({ applicationId: 'APP-B' })
  await other
  assert.equal(h.dossierUploadQueue.size, 0)
})

test('同订单并发刷新不会让上传回调被误判为旧上下文', async () => {
  const harness = createHarness({ mutations: true })
  const initial = harness.loadDossierFiles()
  await Promise.resolve()
  harness.pendingLoads[0].resolve({ context: 'A-before-upload' })
  await initial

  const upload = harness.uploadDossierFile('OTHER_FILE', {
    file: { name: 'a.pdf' },
    onSuccess: () => {},
    onError: () => {}
  })
  await Promise.resolve()
  const externalRefresh = harness.loadDossierFiles()
  await Promise.resolve()
  harness.pendingUploads[0].resolve()
  await new Promise((resolve) => setImmediate(resolve))
  assert.equal(harness.pendingLoads.length, 3)
  harness.pendingLoads[1].resolve({ context: 'A-external-refresh' })
  harness.pendingLoads[2].resolve({ context: 'A-upload-refresh' })
  await externalRefresh
  await upload

  assert.deepEqual(harness.refs.dossierFiles.value, { context: 'A-upload-refresh' })
  assert.equal(harness.refs.dossierFileUploadCounts.value.OTHER_FILE, 0)
})

test('上传回调切换到新订单后不得写错误、成功提示或旧 loading', async () => {
  const harness = createHarness({ mutations: true })
  const initial = harness.loadDossierFiles()
  await Promise.resolve()
  harness.pendingLoads[0].resolve({ context: 'A' })
  await initial

  const upload = harness.uploadDossierFile('OTHER_FILE', {
    file: { name: 'a.pdf' },
    onSuccess: () => {},
    onError: () => {}
  })
  await Promise.resolve()
  harness.props.detail = { activeOrderId: 'B' }
  harness.props.pqcReleaseApplicationId = 'APP-B'
  const current = harness.loadDossierFiles()
  await Promise.resolve()
  harness.pendingUploads[0].resolve()
  await upload

  assert.equal(harness.refs.dossierFileUploadCounts.value.OTHER_FILE, undefined)
  assert.equal(harness.refs.dossierFileError.value, '')
  assert.deepEqual(harness.messages.success, [])
  harness.pendingLoads[1].resolve({ context: 'B' })
  await current
})

test('删除回调切换到新订单后不得写错误或成功提示', async () => {
  const harness = createHarness({ mutations: true })
  const initial = harness.loadDossierFiles()
  await Promise.resolve()
  harness.pendingLoads[0].resolve({ context: 'A' })
  await initial

  const deletion = harness.deleteDossierFile('OTHER_FILE', {
    attachmentId: 'ATT-A',
    fileName: 'a.pdf'
  })
  await new Promise((resolve) => setImmediate(resolve))
  harness.props.detail = { activeOrderId: 'B' }
  harness.props.pqcReleaseApplicationId = 'APP-B'
  const current = harness.loadDossierFiles()
  await Promise.resolve()
  assert.equal(harness.pendingDeletes.length, 1)
  harness.pendingDeletes[0].reject(new Error('A 删除失败'))
  await deletion

  assert.equal(harness.refs.dossierFileError.value, '')
  assert.deepEqual(harness.messages.success, [])
  harness.pendingLoads[1].resolve({ context: 'B' })
  await current
})

test('已办只读入口同时禁用资料控件并拒绝直接上传和删除调用', async () => {
  const pageSource = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/production-release/PqcProductionReleasePage.vue'), 'utf8')
  assert.match(pageSource, /:read-only="detailReadOnly"/)
  const template = parse(source).descriptor.template.content
  assert.match(template, /<el-upload[\s\S]*?:disabled="activeOrderDossierMutationLocked"/)
  assert.match(template, /data-active-order-dossier-file-upload[\s\S]*?<el-button[\s\S]*?:disabled="activeOrderDossierMutationLocked"/)
  assert.match(template, /:disabled="activeOrderDossierMutationLocked"[\s\S]*?@click="deleteDossierFile/)
  for (const status of ['REPORT_UPLOAD_PENDING', 'MANAGER_RELEASE_PENDING']) {
    const harness = createHarness({ mutations: true })
    harness.props.readOnly = true
    harness.props.detail.activeOrderStatus = { status }
    let uploadError
    await harness.uploadDossierFile('OTHER_FILE', {
      file: { name: 'a.pdf' }, onSuccess: () => assert.fail('只读上传不得成功'), onError: error => { uploadError = error }
    })
    await harness.deleteDossierFile('OTHER_FILE', { attachmentId: 'ATT-A', fileName: 'a.pdf' })
    assert.equal(harness.pendingUploads.length, 0)
    assert.equal(harness.pendingDeletes.length, 0)
    assert.match(uploadError.message, /详情仅可查看/)
    assert.match(harness.refs.dossierFileError.value, /详情仅可查看/)
    assert.deepEqual(harness.messages.success, [])
  }
})

test('普通资料入口在 REPORT 或 MANAGER 状态仍允许原上传和删除', async () => {
  for (const status of ['REPORT_UPLOAD_PENDING', 'MANAGER_RELEASE_PENDING']) {
    const harness = createHarness({ mutations: true })
    harness.props.readOnly = false
    harness.props.detail.activeOrderStatus = { status }
    const initial = harness.loadDossierFiles()
    harness.pendingLoads[0].resolve({ applicationId: 'APP-A' })
    await initial
    const upload = harness.uploadDossierFile('OTHER_FILE', { file: { name: 'a.pdf' }, onSuccess() {}, onError() { assert.fail('普通上传不得被只读锁拒绝') } })
    assert.equal(harness.pendingUploads.length, 1)
    harness.pendingUploads[0].resolve()
    await new Promise(resolve => setImmediate(resolve))
    harness.pendingLoads[1].resolve({ applicationId: 'APP-A' })
    await upload
    const deletion = harness.deleteDossierFile('OTHER_FILE', { attachmentId: 'ATT-A', fileName: 'a.pdf' })
    await new Promise(resolve => setImmediate(resolve))
    assert.equal(harness.pendingDeletes.length, 1)
    harness.pendingDeletes[0].resolve()
    await new Promise(resolve => setImmediate(resolve))
    harness.pendingLoads[2].resolve({ applicationId: 'APP-A' })
    await deletion
    assert.deepEqual(harness.messages.success, ['资料文件已上传', '资料文件已删除'])
  }
})

test('删除确认期间切换为已办只读入口时不提交删除', async () => {
  let confirmResolve
  const confirm = new Promise(resolve => { confirmResolve = resolve })
  const harness = createHarness({ mutations: true, confirm: () => confirm })
  const initial = harness.loadDossierFiles()
  harness.pendingLoads[0].resolve({ applicationId: 'APP-A' })
  await initial
  const deletion = harness.deleteDossierFile('OTHER_FILE', { attachmentId: 'ATT-A', fileName: 'a.pdf' })
  harness.props.readOnly = true
  confirmResolve()
  await deletion
  assert.equal(harness.pendingDeletes.length, 0)
  assert.match(harness.refs.dossierFileError.value, /详情仅可查看/)
  assert.deepEqual(harness.messages.success, [])
})

test('普通已上市或已作废详情保留原资料写锁', async () => {
  for (const status of ['RELEASED', 'VOIDED']) {
    const harness = createHarness({ mutations: true })
    harness.props.readOnly = false
    harness.props.detail.activeOrderStatus = { status }
    await harness.uploadDossierFile('OTHER_FILE', { file: { name: 'a.pdf' }, onSuccess() { assert.fail('终态资料不得上传') }, onError() {} })
    await harness.deleteDossierFile('OTHER_FILE', { attachmentId: 'ATT-A', fileName: 'a.pdf' })
    assert.equal(harness.pendingUploads.length, 0)
    assert.equal(harness.pendingDeletes.length, 0)
    assert.match(harness.refs.dossierFileError.value, /仅可查看/)
  }
})


test('同订单切换NCR评审隔离旧响应并绑定新评审预览', async () => {
  const h = createHarness()
  h.props.dossierReviewId = 'R1'
  const first = h.loadDossierFiles()
  h.props.dossierReviewId = 'R2'
  const second = h.loadDossierFiles()
  assert.equal(h.pendingLoads[0].request.reviewId, 'R1')
  assert.equal(h.pendingLoads[1].request.reviewId, 'R2')
  h.pendingLoads[1].resolve({ context: 'R2' }); await second
  h.pendingLoads[0].resolve({ context: 'R1' }); await first
  assert.equal(h.refs.dossierFiles.value.context, 'R2')
  h.previewDossierFile({ fileId: 701, fileName: 'evidence.pdf' })
  assert.equal(h.refs.selectedDossierPreviewSource.value.reviewId, 'R2')
})

test('NCR预览实际函数的metadata和binary均携带reviewId', async () => {
  const text = fs.readFileSync(path.resolve(__dirname, '../../src/api/common/filePreview.ts'), 'utf8')
  const tree = ts.createSourceFile('preview.ts', text, ts.ScriptTarget.Latest, true)
  const names = ['getOnlineFilePreviewMetadata', 'previewOnlineFileWithWatermark']
  const declarations = tree.statements.filter(n => ts.isVariableStatement(n) && n.declarationList.declarations.some(d => names.includes(d.name.getText(tree))))
  assert.equal(declarations.length, 2)
  const urls = []
  const c = vm.createContext({ exports: {}, request: { get: async ({url}) => { urls.push(url); return {} } },
    axios: { get: async url => { urls.push(url); return { data: 'blob', headers: {} } } },
    axiosConfig: { base_url: '/admin-api' }, parseControlledFilePreviewMetadata: x => x,
    buildControlledFileBinaryHeaders: x => x, decodePreviewWatermark: () => ({}), getAxiosHeader: () => '',
    DCC_VIEWER_TOKEN_HEADER: 'token', DCC_VIEWER_TOKEN_ID_HEADER: 'id', DCC_VIEWER_TOKEN_NONCE_HEADER: 'nonce',
    DCC_ACCESS_EVENT_CODE_HEADER: 'event', DCC_WATERMARK_TRACE_CODE_HEADER: 'trace', CONTROLLED_FILE_PREVIEW_WATERMARK_HEADER: 'watermark' })
  vm.runInContext(compile(declarations.map(n => n.getText(tree).replace(/^export /, '')).join('\n') + '\nglobalThis.run = { getOnlineFilePreviewMetadata, previewOnlineFileWithWatermark };'), c)
  const source = { type: 'MES_ACTIVE_ORDER_DOSSIER_FILE', fileId: 701, reviewId: 'R2' }
  await c.run.getOnlineFilePreviewMetadata(source)
  await c.run.previewOnlineFileWithWatermark(source, { watermarkTraceCode: 'trace' })
  assert.deepEqual(urls, ['/dcc/file-preview/ncr-reviews/R2/files/701/preview-metadata', '/admin-api/dcc/file-preview/ncr-reviews/R2/files/701/preview'])
})
