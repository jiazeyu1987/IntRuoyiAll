const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../..')
const tick = async () => { await vue.nextTick(); for (let i = 0; i < 20; i++) await Promise.resolve() }
const deferred = () => { let resolve, reject; const promise = new Promise((done, fail) => { resolve = done; reject = fail }); return { promise, resolve, reject } }
const formalRow = (overrides = {}) => ({ applicationId: '224', pqcReleaseWorkTaskId: '2734', version: 3, viewStatus: 'PENDING', applicationStatus: 'PQC_RELEASE_PENDING', activeOrderId: '1009200409', approvalReady: true, ...overrides })
const formalDecision = (overrides = {}) => ({ applicationId: '224', pqcReleaseWorkTaskId: '2734', decision: 'APPROVE', status: 'MANAGER_RELEASE_PENDING', version: 4, signatureId: 29024, decidedBy: '9908090346', decidedAt: 1791232971334, batchExecutionId: '900000001232', sourceSnapshotHash: 'c'.repeat(64), ...overrides })
const formalVerification = (overrides = {}) => ({
  signatureId: 29024, verificationStatus: 'VALID', digestStatus: 'CONSISTENT',
  timeConsistencyStatus: 'CONSISTENT', auditBindingStatus: 'CONSISTENT',
  storedContentHash: 'content', calculatedContentHash: 'content', storedEvidenceHash: 'evidence', calculatedEvidenceHash: 'evidence',
  algorithm: 'SHA-256', keyVersion: 'v1', verificationScope: 'LOCAL_DIGEST_TIME_AND_CREATION_AUDIT',
  timeSource: 'SERVER_CLOCK', timeTrustStatus: 'NOT_BOUND', evidenceFormatVersion: 'V1', reasonCodes: [],
  verifiedAt: 1791232971334, ...overrides
})
const formalSignature = (overrides = {}) => ({ signatureId: 29024, role: 'PQC_RELEASE', signerName: '正式签署人',
  signerNameStatus: 'VERIFIED_SNAPSHOT', signedAt: 1791232971334, verification: formalVerification(), ...overrides })
const formalDetail = (overrides = {}) => ({ detail: { activeOrderId: '1009200409', workOrderId: '990274', activeOrderStatus: { status: 'RELEASED' }, pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING', signature: formalSignature() }, ...overrides }, productionMaterialLists: [] })

function pageHarness(overrides = {}, query = { applicationId: '224', workTaskId: '2734' }) {
  const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/production-release/PqcProductionReleasePage.vue'), 'utf8')
  const { descriptor } = parse(source)
  const ast = ts.createSourceFile('page.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const names = new Set(['loading', 'loadError', 'list', 'total', 'activeView', 'releaseDialogVisible', 'releaseSubmitting', 'releaseError', 'selectedRow', 'releaseResult', 'releaseOutcomeUncertain', 'releaseIdempotencyKeys', 'listRequestSequence', 'queryParams', 'releaseForm', 'resolveErrorMessage', 'getList', 'releaseDialogGeneration', 'openReleaseDialog', 'resetReleaseDialog', 'readPqcReleaseRouteContext', 'openPqcReleaseFromRoute', 'pqcReleaseRouteGeneration', 'detailVisible', 'detailLoading', 'detailError', 'detailRow', 'detailApplicationId', 'detailReadOnly', 'orderDetail', 'detailRequestSequence', 'clearOrderDetail', 'isExactPositiveId', 'isFormalSignedTime', 'requirePqcReleaseAuthority', 'requireCompletedPqcReleaseDetail', 'openCompletedPqcReleaseDetail', 'hasActiveOrderDetail', 'openActiveOrderDetail', 'retryOrderDetail', 'invalidatePqcReleasePage', 'navigatePqcReleaseSelection', 'selectionNavigationGeneration', 'selectionNavigationPending', 'loadActiveOrderDetail'])
  for (const name of ['revokeVisible', 'revokeRow', 'revoking', 'canRevoke', 'handleTabChange', 'handleQuery', 'resetQuery', 'handleDetailBack', 'rejectedDecision', 'listReturnState', 'selectReleaseForApproval']) names.add(name)
  const statements = ast.statements.filter(statement => ts.isVariableStatement(statement)
    ? statement.declarationList.declarations.some(declaration => names.has(declaration.name.getText(ast)) || ['releaseRequestStates', 'releaseRequestScopeKey'].includes(declaration.name.getText(ast)))
    : ts.isExpressionStatement(statement) && /^(onMounted|watch|onBeforeUnmount|onDeactivated)\(/.test(statement.getText(ast)))
  const mounted = [], unmounted = [], reads = [], authorityReads = [], detailReads = [], writes = []
  const route = vue.reactive({ query, get fullPath() { return '/mes/production-release/pqc?' + new URLSearchParams(this.query).toString() } })
  const context = {
    releaseRequestOwner: { pqcReleaseRequests: { keys: new Map(), states: new Map(), requests: new Map() } },
    router: { replace: async ({ query }) => { route.query = query } },
    route, ...vue, approvalInvalidation: { syncSession: () => ({ key: 'test-tenant-session' }) },
    preferredOption: (_key, _options, initial) => initial,
    toChineseErrorMessage: value => String(value),
    userStore: { permissions: new Set(['mes:pro-production-release:query', 'mes:pro-production-release:pqc-approve']) },
    getPqcProductionRelease: async applicationId => { authorityReads.push(applicationId); return { applicationId, pqcReleaseWorkTaskId: route.query.workTaskId, status: 'PQC_RELEASE_PENDING' } },
    getPqcProductionReleaseOrderDetail: async applicationId => { detailReads.push(applicationId); return formalDetail() },
    getPqcProductionReleasePage: async query => { reads.push(query); return { list: [formalRow()], total: 1 } },
    approvePqcProductionRelease: async request => { writes.push(request); throw Error('route entry must never approve') },
    PQC_RELEASE_VIEW_PENDING: 'PENDING', PQC_RELEASE_VIEW_PRODUCTION_RELEASED: 'PRODUCTION_RELEASED', PQC_RELEASE_VIEW_COMPLETED: 'COMPLETED', PQC_RELEASE_VIEW_RELEASED: 'RELEASED', PQC_RELEASE_VIEW_VOIDED: 'VOIDED', PQC_RELEASE_VIEW_REWORKED: 'REWORKED', PQC_RELEASE_VIEW_CONCESSION_RELEASED: 'CONCESSION_RELEASED',
    message: { error() {}, warning() {}, success() {} },
    onMounted: fn => mounted.push(fn), onBeforeUnmount: fn => unmounted.push(fn), onDeactivated() {}, ...overrides
  }
  const code = ts.transpileModule(statements.map(statement => statement.getText(ast)).join('\n'), { compilerOptions: { module: ts.ModuleKind.None, target: ts.ScriptTarget.ES2022 } }).outputText
  const page = Function(...Object.keys(context), `${code}; return { canRevoke, loading, loadError, list, total, selectedRow, releaseDialogVisible, releaseForm, getList, activeView, queryParams, handleTabChange, handleQuery, resetQuery, handleDetailBack, detailVisible, detailLoading, detailError, detailApplicationId, detailReadOnly, rejectedDecision, orderDetail, openPqcReleaseFromRoute, selectReleaseForApproval, openActiveOrderDetail, retryOrderDetail };`)(...Object.values(context))
  return { page, route, reads, authorityReads, detailReads, writes, mount: async () => { for (const fn of mounted) await fn(); await tick() }, unmount: () => unmounted.forEach(fn => fn()) }
}

test('PQC exact task route queries both formal IDs before opening original read-only dialog', async () => {
  const h = pageHarness()
  await h.mount()
  assert.equal(h.reads.length, 1)
  assert.equal(h.reads[0].applicationId, '224')
  assert.equal(h.reads[0].pqcReleaseWorkTaskId, '2734')
  assert.equal(h.page.selectedRow.value?.applicationId, '224')
  assert.equal(h.page.selectedRow.value?.pqcReleaseWorkTaskId, '2734')
  assert.equal(h.page.releaseDialogVisible.value, true)
  assert.equal(h.page.releaseForm.signaturePassword, '')
  assert.equal(h.writes.length, 0)
})

test('PQC detail back clears selection route IDs and restores the ordinary list route', async () => {
  const h = pageHarness({}, { applicationId: '224', workTaskId: '2734', releaseMode: 'detail', workOrderCode: 'WO-RETURN' })
  await h.mount()
  const initialReadCount = h.reads.length
  await h.page.handleDetailBack()
  await tick()
  assert.deepEqual(h.route.query, { workOrderCode: 'WO-RETURN' })
  assert.equal(h.page.detailVisible.value, false)
  assert.equal(h.reads.length, initialReadCount + 1)
  assert.equal(h.reads.at(-1).workOrderCode, 'WO-RETURN')
  assert.equal(h.reads.at(-1).applicationId, undefined)
  assert.equal(h.reads.at(-1).pqcReleaseWorkTaskId, undefined)
})

test('PQC preparation only runs for the exact approval task, never on read-only navigation', async () => {
  for (const [mode, approve, expected] of [['approval', true, '2734'], ['detail', true, undefined], ['approval', false, undefined]]) {
    const seen = []
    const permissions = new Set(['mes:pro-production-release:query'])
    if (approve) permissions.add('mes:pro-production-release:pqc-approve')
    const h = pageHarness({
      userStore: { permissions },
      getPqcProductionRelease: async (id, options) => {
        seen.push([id, options.prepareWorkTaskId])
        return { applicationId: id, pqcReleaseWorkTaskId: '2734', status: 'PQC_RELEASE_PENDING' }
      }
    }, { applicationId: '224', workTaskId: '2734', releaseMode: mode })
    await h.mount()
    assert.deepEqual(seen, [['224', expected]])
    assert.equal(h.writes.length, 0)
    assert.equal(h.page.releaseDialogVisible.value, approve && mode === 'approval')
  }
})

test('PQC completed detail return restores the original page, size and filters', async () => {
  const h = pageHarness({ getPqcProductionRelease: async () => formalDecision() }, {})
  await h.mount()
  h.page.activeView.value = 'COMPLETED'
  Object.assign(h.page.queryParams, { pageNo: 2, pageSize: 50, workOrderCode: 'WO-RETURN', batchCode: 'BATCH-RETURN' })
  await h.page.openActiveOrderDetail(formalRow())
  await tick()
  const beforeReturn = h.reads.length
  await h.page.handleDetailBack()
  await tick()
  assert.equal(h.reads.length, beforeReturn + 1)
  const restored = h.reads.at(-1)
  assert.equal(restored.pageNo, 2)
  assert.equal(restored.pageSize, 50)
  assert.equal(restored.viewStatus, 'COMPLETED')
  assert.equal(restored.workOrderCode, 'WO-RETURN')
  assert.equal(restored.batchCode, 'BATCH-RETURN')
  assert.equal(h.writes.length, 0)
})

test('PQC exact query preserves large string IDs without Number conversion', async () => {
  const row = formalRow({ applicationId: '9007199254740993', pqcReleaseWorkTaskId: '9007199254740995' })
  const reads = []
  const h = pageHarness({ getPqcProductionReleasePage: async query => { reads.push(query); return { list: [row], total: 1 } } })
  h.route.query = { applicationId: row.applicationId, workTaskId: row.pqcReleaseWorkTaskId }
  await h.mount()
  assert.equal(reads[0].applicationId, row.applicationId)
  assert.equal(reads[0].pqcReleaseWorkTaskId, row.pqcReleaseWorkTaskId)
  assert.equal(h.page.selectedRow.value?.applicationId, row.applicationId)
})

test('incomplete or multivalued PQC route fails visibly before any read or write', async () => {
  for (const query of [{ applicationId: '224' }, { workTaskId: '2734' }, { applicationId: ['224', '225'], workTaskId: '2734' }, { applicationId: '224', workTaskId: ['2734', '2735'] }, { applicationId: '0', workTaskId: '2734' }]) {
    const h = pageHarness()
    h.route.query = query
    await h.mount()
    assert.equal(h.reads.length, 0, '非法精确入口不得退回普通列表查询')
    assert.equal(h.page.releaseDialogVisible.value, false)
    assert.ok(h.page.loadError.value, '入口合同错误须在当前页面可见')
    assert.equal(h.writes.length, 0)
  }
})

test('PQC query does not select other applications, wrong tasks, duplicate or missing rows', async () => {
  for (const rows of [[formalRow({ applicationId: '225' })], [formalRow({ pqcReleaseWorkTaskId: '2735' })], [formalRow(), formalRow()], []]) {
    const h = pageHarness({ getPqcProductionReleasePage: async () => ({ list: rows, total: rows.length }) })
    await h.mount()
    assert.equal(h.page.selectedRow.value, undefined)
    assert.equal(h.page.releaseDialogVisible.value, false)
    assert.ok(h.page.loadError.value, '正式查询身份冲突或缺失不得当作成功入口')
    assert.equal(h.writes.length, 0)
  }
})

test('PQC automatic entry retains permission and explicit approval blocker guards', async () => {
  for (const row of [formalRow({ viewStatus: 'RELEASED', applicationStatus: 'REPORT_UPLOAD_PENDING' })]) {
    const h = pageHarness({ getPqcProductionReleasePage: async () => ({ list: [row], total: 1 }) })
    await h.mount()
    assert.equal(h.page.releaseDialogVisible.value, false)
    assert.ok(h.page.loadError.value)
  }
  const denied = pageHarness({ userStore: { permissions: new Set() } })
  await denied.mount()
  assert.equal(denied.page.releaseDialogVisible.value, false)
  assert.ok(denied.page.loadError.value)
})

test('PQC under-review task stays visible without opening ordinary approval', async () => {
  const row = formalRow({ underReview: true })
  const h = pageHarness({ getPqcProductionReleasePage: async () => ({ list: [row], total: 1 }) })
  await h.mount()
  assert.equal(h.page.loadError.value, '')
  assert.equal(h.page.list.value[0].applicationId, '224')
  assert.equal(h.page.total.value, 1)
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.page.selectedRow.value, undefined)
  assert.equal(h.writes.length, 0)
})

test('task entry IDs do not leak into tabs, search, reset or pagination', async () => {
  const reads = []
  const h = pageHarness({ getPqcProductionReleasePage: async query => {
    reads.push(query)
    return query.applicationId ? { list: [formalRow({ underReview: true })], total: 1 } : { list: [], total: 0 }
  } })
  await h.mount()
  assert.equal(reads[0].applicationId, '224')
  assert.equal(reads[0].pqcReleaseWorkTaskId, '2734')
  h.page.activeView.value = 'COMPLETED'
  h.page.handleTabChange()
  await tick()
  assert.equal(reads[1].viewStatus, 'COMPLETED')
  assert.equal(h.page.loadError.value, '')
  assert.equal(h.page.total.value, 0)
  assert.deepEqual(h.page.list.value, [])
  h.page.activeView.value = 'PENDING'
  h.page.handleTabChange()
  await tick()
  h.page.queryParams.workOrderCode = 'OTHER-WO'
  h.page.queryParams.batchCode = 'OTHER-BATCH'
  h.page.handleQuery()
  await tick()
  assert.equal(reads.at(-1).workOrderCode, 'OTHER-WO')
  assert.equal(reads.at(-1).batchCode, 'OTHER-BATCH')
  h.page.resetQuery()
  await tick()
  assert.equal(reads.at(-1).workOrderCode, undefined)
  assert.equal(reads.at(-1).batchCode, undefined)
  h.page.queryParams.pageNo = 2
  await h.page.getList()
  assert.equal(reads.at(-1).pageNo, 2)
  for (const query of reads.slice(1)) {
    assert.equal(query.applicationId, undefined)
    assert.equal(query.pqcReleaseWorkTaskId, undefined)
  }
  assert.equal(h.page.loadError.value, '')
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.writes.length, 0)
})

test('browsing cancels late automatic task entry results and failures', async () => {
  for (const phase of ['authority', 'list']) {
    for (const fails of [false, true]) {
      const old = deferred()
      const h = pageHarness({
        getPqcProductionRelease: async () => phase === 'authority' ? old.promise : { applicationId: '224', pqcReleaseWorkTaskId: '2734', status: 'PQC_RELEASE_PENDING' },
        getPqcProductionReleasePage: async query => phase === 'list' && query.applicationId ? old.promise : { list: [], total: 0 }
      })
      const mounted = h.mount()
      await tick()
      h.page.activeView.value = 'COMPLETED'
      h.page.handleTabChange()
      await tick()
      if (fails) old.reject(new Error('old task failed'))
      else old.resolve(phase === 'authority'
        ? { applicationId: '224', pqcReleaseWorkTaskId: '2734', status: 'PQC_RELEASE_PENDING' }
        : { list: [formalRow()], total: 1 })
      await mounted
      assert.equal(h.page.activeView.value, 'COMPLETED')
      assert.equal(h.page.loadError.value, '')
      assert.equal(h.page.loading.value, false)
      assert.equal(h.page.total.value, 0)
      assert.equal(h.page.releaseDialogVisible.value, false)
      assert.equal(h.writes.length, 0)
    }
  }
})

test('ordinary list service failures remain visible after task entry', async () => {
  const h = pageHarness({ getPqcProductionReleasePage: async query => {
    if (query.applicationId) return { list: [formalRow({ underReview: true })], total: 1 }
    throw new Error('列表读取被拒绝')
  } })
  await h.mount()
  await assert.rejects(h.page.getList(), /列表读取被拒绝/)
  assert.equal(h.page.loadError.value, '列表读取被拒绝')
  assert.equal(h.page.releaseDialogVisible.value, false)
})

test('PQC fast page omitted approvalReady keeps existing entry behavior', async () => {
  const row = formalRow()
  delete row.approvalReady
  const h = pageHarness({ getPqcProductionReleasePage: async () => ({ list: [row], total: 1 }) })
  await h.mount()
  assert.equal(h.page.releaseDialogVisible.value, true)
  assert.equal(h.page.selectedRow.value?.applicationId, '224')
})

test('ordinary work-order list route remains independent and does not auto-select a row', async () => {
  const h = pageHarness({}, { workOrderCode: 'FORMAL-WO' })
  await h.mount()
  assert.equal(h.reads[0].workOrderCode, 'FORMAL-WO')
  assert.equal(h.reads[0].applicationId, undefined)
  assert.equal(h.page.releaseDialogVisible.value, false)
})

test('late old PQC route response cannot replace the new exact task dialog', async () => {
  const old = deferred(), reads = []
  const h = pageHarness({ getPqcProductionReleasePage: async query => { reads.push(query); return reads.length === 1 ? old.promise : { list: [formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' })], total: 1 } } })
  const mounted = h.mount()
  await tick()
  h.route.query = { applicationId: '225', workTaskId: '2736' }
  await tick()
  old.resolve({ list: [formalRow()], total: 1 })
  await mounted
  await tick()
  assert.equal(h.page.selectedRow.value?.applicationId, '225')
  assert.equal(h.page.selectedRow.value?.pqcReleaseWorkTaskId, '2736')
  assert.equal(h.page.releaseDialogVisible.value, true)
  assert.equal(h.writes.length, 0)
})

test('late PQC route response after unmount cannot open a dialog', async () => {
  const response = deferred()
  const h = pageHarness({ getPqcProductionReleasePage: () => response.promise })
  const mounted = h.mount()
  await tick()
  h.unmount()
  response.resolve({ list: [formalRow()], total: 1 })
  await mounted
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.page.selectedRow.value, undefined)
})

test('formal PQC notification path is in the shared exact-path allowlist', () => {
  const source = fs.readFileSync(path.join(root, 'src/utils/edhrWorkTaskNavigation.ts'), 'utf8')
  const exports = {}
  const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  Function('require', 'exports', code)(() => ({ openEdhrBatchTask: async () => { throw Error('PQC must not open FILL') } }), exports)
  assert.equal(exports.EDHR_WORK_TASK_NOTIFY_PATHS.has('/mes/production-release/pqc'), true)
  assert.equal(exports.EDHR_WORK_TASK_NOTIFY_PATHS.has('/mes/production-release/pqc/forged'), false)
})

function doneHarness(overrides = {}, query = { applicationId: '224', workTaskId: '2734' }) {
  const authorityReads = [], detailReads = []
  const h = pageHarness({
    userStore: { permissions: new Set(['mes:pro-production-release:query']) },
    getPqcProductionRelease: async id => { authorityReads.push(id); return formalDecision() },
    getPqcProductionReleaseOrderDetail: async id => { detailReads.push(id); return formalDetail() },
    ...overrides
  }, query)
  return { ...h, authorityReads, detailReads }
}

test('DONE candidate opens official read-only detail using original receipt and actual current order status', async () => {
  // The official PQC detail summary is the frozen decision; the order status is current.
  const h = doneHarness()
  await h.mount()
  assert.deepEqual(h.authorityReads, ['224'])
  assert.deepEqual(h.detailReads, ['224'])
  assert.equal(h.reads.length, 0, '已办入口不得猜已放行标签或执行待放行列表查询')
  assert.equal(h.page.detailVisible.value, true)
  assert.equal(h.page.detailReadOnly.value, true)
  assert.equal(h.page.detailApplicationId.value, '224')
  assert.equal(h.page.orderDetail.value.detail.activeOrderStatus.status, 'RELEASED')
  assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.status, 'MANAGER_RELEASE_PENDING')
  assert.equal(h.page.activeView.value, 'PENDING', '原回执状态不能推导当前列表标签')
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.page.selectedRow.value, undefined)
  assert.equal(h.page.detailError.value, '')
  assert.equal(h.writes.length, 0)
})

test('DONE candidate may read a different candidate signer without approval permission', async () => {
  const h = doneHarness({
    userStore: { permissions: new Set(['mes:pro-production-release:query']), user: { id: '9908090999' } },
    getPqcProductionRelease: async () => formalDecision({ decidedBy: '9908090346' })
  })
  await h.mount()
  assert.equal(h.page.detailVisible.value, true)
  assert.ok(h.page.orderDetail.value)
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.writes.length, 0)
})

test('released tab uses a server page and preserves its filters on detail return', async () => {
  const h = doneHarness({}, {})
  await h.mount()
  h.page.activeView.value = 'PRODUCTION_RELEASED'
  Object.assign(h.page.queryParams, { pageNo: 2, workOrderCode: 'WO-HISTORY', batchCode: 'B-HISTORY' })
  await h.page.getList()
  assert.equal(h.reads.at(-1).viewStatus, 'PRODUCTION_RELEASED')
  assert.equal(h.reads.at(-1).pageNo, 2)
  await h.page.openActiveOrderDetail(formalRow({ viewStatus: 'RELEASED' }))
  await tick()
  assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.signature.signerName, '正式签署人')
  assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.signature.signedAt, 1791232971334)
  await h.page.handleDetailBack()
  await tick()
  assert.equal(h.reads.at(-1).viewStatus, 'PRODUCTION_RELEASED')
  assert.equal(h.reads.at(-1).pageNo, 2)
  assert.equal(h.reads.at(-1).workOrderCode, 'WO-HISTORY')
  assert.equal(h.reads.at(-1).batchCode, 'B-HISTORY')
  assert.equal(h.writes.length, 0)
})

test('released orders keep exact long identifiers when opening their details', async () => {
  const activeOrderId = '9007199254740993'
  const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail({ activeOrderId }) }, {})
  await h.mount()
  await h.page.openActiveOrderDetail(formalRow({ viewStatus: 'RELEASED', activeOrderId }))
  await tick()
  assert.equal(h.page.orderDetail.value.detail.activeOrderId, activeOrderId)
  assert.equal(h.writes.length, 0)
})

test('reopening the same released detail rechecks receipt and signature while retaining dossier editing', async () => {
  let valid = true
  const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail(valid ? {} : {
    pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING', signature: formalSignature({ signatureId: 29025 }) }
  }) }, { applicationId: '224', workTaskId: '2734', releaseMode: 'detail' })
  await h.mount()
  assert.equal(h.page.detailReadOnly.value, false)
  assert.ok(h.page.orderDetail.value)
  valid = false
  await h.page.openActiveOrderDetail(formalRow({ viewStatus: 'RELEASED' }))
  assert.equal(h.authorityReads.length, 2)
  assert.equal(h.page.orderDetail.value, undefined)
  assert.match(h.page.detailError.value, /签名.*不一致/)
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.writes.length, 0)
})

test('query-only permission retains the exact pending row without opening the approval dialog', async () => {
  const h = pageHarness({ userStore: { permissions: new Set(['mes:pro-production-release:query']) } })
  await h.mount()
  assert.deepEqual(h.authorityReads, ['224'])
  assert.equal(h.reads.length, 1)
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.page.loadError.value, '')
  assert.equal(h.page.list.value.length, 1)
  assert.equal(h.page.list.value[0].applicationId, '224')
  assert.equal(h.page.total.value, 1)
  assert.equal(h.page.selectedRow.value, undefined)
  assert.equal(h.detailReads.length, 0)
  assert.equal(h.writes.length, 0)
})

const rejectedReceipt = (overrides = {}) => formalDecision({
  decision: 'REJECT', status: 'PQC_RELEASE_REJECTED', rejectReason: '检验未通过，需补正',
  signatureId: undefined, batchExecutionId: undefined, ...overrides
})

test('DONE rejected task displays its own read-only receipt without an approval signature or a list query', async () => {
  const receipt = rejectedReceipt()
  const h = pageHarness({
    userStore: { permissions: new Set(['mes:pro-production-release:query']) },
    getPqcProductionRelease: async () => receipt
  })
  await h.mount()
  assert.equal(h.page.loadError.value, '')
  assert.equal(h.page.detailVisible.value, true)
  assert.equal(h.page.detailReadOnly.value, true)
  assert.equal(h.page.detailApplicationId.value, '224')
  assert.equal(h.page.rejectedDecision.value.rejectReason, receipt.rejectReason)
  assert.equal(h.page.rejectedDecision.value.decidedBy, receipt.decidedBy)
  assert.equal(h.page.rejectedDecision.value.decidedAt, receipt.decidedAt)
  assert.equal(h.page.rejectedDecision.value.signatureId, undefined)
  assert.equal(h.page.orderDetail.value, undefined)
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.page.selectedRow.value, undefined)
  assert.equal(h.reads.length, 0)
  assert.equal(h.detailReads.length, 0)
  assert.equal(h.writes.length, 0)
})

test('rejected receipt still requires exact task identity and complete actual rejection facts', async () => {
  for (const invalid of [
    { applicationId: '225' }, { pqcReleaseWorkTaskId: '2735' },
    { status: 'PQC_RELEASE_PENDING' }, { status: 'MANAGER_RELEASE_PENDING' },
    { rejectReason: '' }, { rejectReason: '  ' }, { rejectReason: undefined },
    { decidedBy: undefined }, { decidedBy: 0 }, { batchExecutionId: 0 },
    { decidedAt: null }, { decidedAt: 'not-a-time' }, { version: 0 }, { version: '4' }
  ]) {
    const h = pageHarness({ getPqcProductionRelease: async () => rejectedReceipt(invalid) })
    await h.mount()
    assert.ok(h.page.loadError.value, JSON.stringify(invalid))
    assert.equal(h.page.detailVisible.value, false)
    assert.equal(h.page.rejectedDecision.value, undefined)
    assert.equal(h.page.releaseDialogVisible.value, false)
    assert.equal(h.reads.length, 0)
    assert.equal(h.writes.length, 0)
  }
})

test('changing task route clears the previous rejection receipt before authorizing another task', async () => {
  const h = pageHarness({ getPqcProductionRelease: async () => rejectedReceipt() })
  await h.mount()
  assert.ok(h.page.rejectedDecision.value)
  h.route.query = { applicationId: '225', workTaskId: '2735' }
  await tick()
  assert.equal(h.page.rejectedDecision.value, undefined)
  assert.equal(h.page.detailVisible.value, false)
  assert.ok(h.page.loadError.value)
  assert.equal(h.writes.length, 0)
})

test('DONE invalid original authority fails before detail and never queries a fallback list', async () => {
  for (const invalid of [
    { applicationId: '225' }, { pqcReleaseWorkTaskId: '2735' },
    { applicationId: 9007199254740992 }, { decision: 'NONCONFORMANCE_VOID' },
    { status: 'PQC_RELEASE_PENDING' }, { status: 'PQC_RELEASE_REJECTED' },
    { signatureId: null }, { signatureId: 0 }, { decidedBy: undefined },
    { batchExecutionId: undefined }, { decidedAt: null }, { decidedAt: 'not-a-time' },
    { version: 0 }, { version: '4' }, { sourceSnapshotHash: '' }
  ]) {
    const h = doneHarness({ getPqcProductionRelease: async () => formalDecision(invalid) })
    await h.mount()
    assert.equal(h.detailReads.length, 0, JSON.stringify(invalid))
    assert.equal(h.reads.length, 0)
    assert.equal(h.page.detailVisible.value, false)
    assert.ok(h.page.loadError.value)
    assert.equal(h.writes.length, 0)
  }
})

test('query permission denial and failed formal authority stay visible without a page fallback', async () => {
  const denied = doneHarness({ userStore: { permissions: new Set(['mes:pro-production-release:pqc-approve']) } })
  await denied.mount()
  assert.equal(denied.authorityReads.length, 0)
  assert.equal(denied.detailReads.length, 0)
  assert.equal(denied.reads.length, 0)
  assert.match(denied.page.loadError.value, /查询权限/)
  const failed = doneHarness({ getPqcProductionRelease: async () => { throw Error('候选池读取拒绝') } })
  await failed.mount()
  assert.equal(failed.page.loadError.value, '候选池读取拒绝')
  assert.equal(failed.detailReads.length, 0)
  assert.equal(failed.reads.length, 0)
})

test('official DONE detail with explicitly MISSING time remains readable without inventing a signing time', async () => {
  const verification = formalVerification({ verificationStatus: 'INCOMPLETE', timeConsistencyStatus: 'MISSING',
    timeSource: 'UNKNOWN', reasonCodes: ['SIGNED_AT_MISSING'] })
  const missingTime = formalDetail({ pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING',
    signature: formalSignature({ signedAt: null, signerNameStatus: 'UNVERIFIED_SNAPSHOT', signerName: '签时姓名未核验', verification }) } })
  const detailReads = []
  const h = doneHarness({ getPqcProductionReleaseOrderDetail: async id => { detailReads.push(id); return missingTime } })
  await h.mount()
  assert.equal(h.page.detailVisible.value, true)
  assert.equal(h.page.detailReadOnly.value, true)
  assert.equal(h.page.detailError.value, '')
  assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.signature.signedAt, null)
  assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.signature.verification.timeConsistencyStatus, 'MISSING')
  assert.deepEqual(h.authorityReads, ['224'])
  assert.deepEqual(detailReads, ['224'])
  assert.equal(h.reads.length, 0)
  assert.equal(h.writes.length, 0)
})

test('official V2 DONE detail opens with formal audit or explicitly disabled development audit', async () => {
  for (const auditBindingStatus of ['CONSISTENT', 'DEVELOPMENT_DISABLED']) {
    const verification = formalVerification({ evidenceFormatVersion: 'V2', keyVersion: 'digest-format-v2',
      storedContentHash: 'c'.repeat(64), calculatedContentHash: 'c'.repeat(64),
      storedEvidenceHash: 'e'.repeat(64), calculatedEvidenceHash: 'e'.repeat(64), auditBindingStatus,
      reasonCodes: auditBindingStatus === 'DEVELOPMENT_DISABLED' ? ['GXP_AUDIT_DEVELOPMENT_DISABLED'] : [] })
    const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail({
      pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING', signature: formalSignature({ verification }) }
    }) })
    await h.mount()
    assert.equal(h.page.detailError.value, '')
    assert.equal(h.page.detailVisible.value, true)
    assert.equal(h.page.detailReadOnly.value, true)
    assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.signature.verification.auditBindingStatus, auditBindingStatus)
    assert.equal(h.writes.length, 0)
  }
})

test('V2 detail rejects unknown versions, unbound development status, altered hashes and false valid results', async () => {
  for (const invalid of [
    { evidenceFormatVersion: 'V3' },
    { auditBindingStatus: 'DEVELOPMENT_DISABLED', reasonCodes: [] },
    { auditBindingStatus: 'UNKNOWN', reasonCodes: ['GXP_AUDIT_DEVELOPMENT_DISABLED'] },
    { digestStatus: 'DEVELOPMENT_DISABLED', reasonCodes: ['GXP_AUDIT_DEVELOPMENT_DISABLED'] },
    { calculatedEvidenceHash: 'altered' },
    { calculatedContentHash: 'altered' },
    { auditBindingStatus: 'MISSING' },
    { auditBindingStatus: 'MISMATCH' },
    { timeConsistencyStatus: 'MISSING' },
    { reasonCodes: null }
  ]) {
    const verification = formalVerification({ evidenceFormatVersion: 'V2', keyVersion: 'digest-format-v2', ...invalid })
    const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail({
      pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING', signature: formalSignature({ verification }) }
    }) })
    await h.mount()
    assert.match(h.page.detailError.value, /签名.*(不一致|核验)/, JSON.stringify(invalid))
    assert.equal(h.page.orderDetail.value, undefined)
    assert.equal(h.writes.length, 0)
  }
})

test('V2 missing evidence matches the server INCOMPLETE result and retains an unverified name', async () => {
  const verification = formalVerification({ evidenceFormatVersion: 'V2', keyVersion: 'digest-format-v2',
    auditBindingStatus: 'MISSING', verificationStatus: 'INCOMPLETE', reasonCodes: ['AUDIT_LINK_MISSING'] })
  const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail({
    pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING', signature: formalSignature({ verification,
      signerNameStatus: 'UNVERIFIED_SNAPSHOT', signerName: '签时姓名未核验' }) }
  }) })
  await h.mount()
  assert.equal(h.page.detailError.value, '')
  assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.signature.verification.verificationStatus, 'INCOMPLETE')
  assert.equal(h.writes.length, 0)
})

test('V2 diagnostic detail keeps each missing dimension visible without declaring a valid signature', async () => {
  for (const dimension of ['digestStatus', 'timeConsistencyStatus', 'auditBindingStatus']) {
    const verification = formalVerification({ evidenceFormatVersion: 'V2', keyVersion: 'digest-format-v2',
      [dimension]: 'MISSING', verificationStatus: 'INCOMPLETE', reasonCodes: ['EVIDENCE_MISSING'] })
    const signature = formalSignature({ verification, signerNameStatus: 'UNVERIFIED_SNAPSHOT', signerName: '签时姓名未核验' })
    const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail({
      pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING', signature }
    }) })
    await h.mount()
    assert.equal(h.page.detailError.value, '', dimension)
    assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.signature.verification[dimension], 'MISSING')
    assert.equal(h.page.orderDetail.value.detail.pqcProductionRelease.signature.signerName, '签时姓名未核验')
    assert.equal(h.writes.length, 0)
  }
})

test('V2 missing evidence rejects a contradictory overall status or trusted signer name', async () => {
  for (const [verificationStatus, signerNameStatus, signerName] of [
    ['MISMATCH', 'UNVERIFIED_SNAPSHOT', '签时姓名未核验'],
    ['INCOMPLETE', 'VERIFIED_SNAPSHOT', '正式签署人']
  ]) {
    const verification = formalVerification({ evidenceFormatVersion: 'V2', auditBindingStatus: 'MISSING', verificationStatus })
    const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail({
      pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING', signature: formalSignature({ verification, signerNameStatus, signerName }) }
    }) })
    await h.mount()
    assert.match(h.page.detailError.value, /签名.*不一致/)
    assert.equal(h.page.orderDetail.value, undefined)
  }
})

test('official DONE detail rejects foreign identity and illegal CONSISTENT time with null signedAt', async () => {
  const valid = formalDetail().detail.pqcProductionRelease
  for (const detail of [
    { activeOrderId: null }, { workOrderId: null },
    { pqcProductionRelease: { ...valid, status: 'RELEASED' } },
    { pqcProductionRelease: { ...valid, signature: { ...valid.signature, signatureId: 29025 } } },
    { pqcProductionRelease: { ...valid, signature: { ...valid.signature, role: 'MARKET_RELEASE' } } },
    { pqcProductionRelease: { ...valid, signature: { ...valid.signature, signerName: '' } } },
    { pqcProductionRelease: { ...valid, signature: { ...valid.signature, signedAt: null } } }
  ]) {
    const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail(detail) })
    await h.mount()
    assert.equal(h.page.detailVisible.value, true)
    assert.equal(h.page.detailReadOnly.value, true)
    assert.equal(h.page.orderDetail.value, undefined)
    assert.match(h.page.detailError.value, /签名.*(不一致|核验)/)
    assert.equal(h.reads.length, 0)
    assert.equal(h.writes.length, 0)
  }
})

test('failed official detail retains a read-only error view and retry re-authorizes the same route', async () => {
  let attempts = 0
  const h = doneHarness({ getPqcProductionReleaseOrderDetail: async () => {
    if (++attempts === 1) throw Error('正式签名核验失败')
    return formalDetail()
  } })
  await h.mount()
  assert.equal(h.page.detailError.value, '正式签名核验失败')
  assert.equal(h.page.orderDetail.value, undefined)
  assert.equal(h.page.detailReadOnly.value, true)
  h.page.retryOrderDetail()
  await tick()
  assert.deepEqual(h.authorityReads, ['224', '224'])
  assert.equal(attempts, 2)
  assert.equal(h.page.detailReadOnly.value, true)
  assert.equal(h.page.detailError.value, '')
  assert.ok(h.page.orderDetail.value)
  assert.equal(h.reads.length, 0)
  assert.equal(h.writes.length, 0)
})

test('late DONE authority success or error cannot replace a newer exact pending route', async () => {
  for (const fail of [false, true]) {
    const old = deferred()
    const h = doneHarness({
      userStore: { permissions: new Set(['mes:pro-production-release:query', 'mes:pro-production-release:pqc-approve']) },
      getPqcProductionRelease: id => id === '224' ? old.promise : Promise.resolve({ applicationId: id, pqcReleaseWorkTaskId: '2736', status: 'PQC_RELEASE_PENDING' }),
      getPqcProductionReleasePage: async () => ({ list: [formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' })], total: 1 })
    })
    const mounted = h.mount()
    await tick()
    h.route.query = { applicationId: '225', workTaskId: '2736' }
    await tick()
    fail ? old.reject(Error('旧权限拒绝')) : old.resolve(formalDecision())
    await mounted
    assert.equal(h.page.selectedRow.value?.applicationId, '225')
    assert.equal(h.page.releaseDialogVisible.value, true)
    assert.equal(h.page.detailVisible.value, false)
    assert.equal(h.page.loadError.value, '')
    assert.equal(h.detailReads.length, 0)
  }
})

test('late DONE detail success or error cannot overwrite a newer DONE detail', async () => {
  for (const fail of [false, true]) {
    const old = deferred()
    const current = formalDetail({ activeOrderId: '1009200410', pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING', signature: formalSignature({ signatureId: 29025, signerName: '新签署人', verification: formalVerification({ signatureId: 29025 }) }) } })
    const h = doneHarness({
      getPqcProductionRelease: async id => formalDecision({ applicationId: id, pqcReleaseWorkTaskId: id === '224' ? '2734' : '2736', signatureId: id === '224' ? 29024 : 29025 }),
      getPqcProductionReleaseOrderDetail: id => id === '224' ? old.promise : Promise.resolve(current)
    })
    const mounted = h.mount()
    await tick()
    assert.equal(h.page.detailLoading.value, true)
    h.route.query = { applicationId: '225', workTaskId: '2736' }
    await tick()
    fail ? old.reject(Error('旧详情失败')) : old.resolve(formalDetail())
    await mounted
    assert.equal(h.page.detailApplicationId.value, '225')
    assert.equal(h.page.orderDetail.value.detail.activeOrderId, '1009200410')
    assert.equal(h.page.detailError.value, '')
    assert.equal(h.page.detailLoading.value, false)
    assert.equal(h.page.detailReadOnly.value, true)
  }
})

test('unmount clears DONE detail and invalidates outstanding authority and detail responses', async () => {
  for (const phase of ['authority', 'detail']) {
    const old = deferred()
    const h = doneHarness(phase === 'authority'
      ? { getPqcProductionRelease: () => old.promise }
      : { getPqcProductionReleaseOrderDetail: () => old.promise })
    const mounted = h.mount()
    await tick()
    h.unmount()
    old.resolve(phase === 'authority' ? formalDecision() : formalDetail())
    await mounted
    assert.equal(h.page.detailVisible.value, false)
    assert.equal(h.page.orderDetail.value, undefined)
    assert.equal(h.page.detailApplicationId.value, undefined)
    assert.equal(h.page.detailReadOnly.value, false)
    assert.equal(h.page.detailLoading.value, false)
    assert.equal(h.page.detailError.value, '')
    assert.equal(h.page.loading.value, false)
  }
})

test('normal detail invalidates outstanding DONE authority or detail and preserves editable entry', async () => {
  for (const phase of ['authority', 'detail']) {
    const old = deferred()
    const normal = formalDetail({ activeOrderId: '1009200410', activeOrderStatus: { status: 'REPORT_UPLOAD_PENDING' } })
    const h = doneHarness({
      getPqcProductionRelease: id => id === '225' ? Promise.resolve({ applicationId: '225', pqcReleaseWorkTaskId: '2734', status: 'PQC_RELEASE_PENDING' }) : phase === 'authority' ? old.promise : Promise.resolve(formalDecision()),
      getPqcProductionReleaseOrderDetail: id => id === '225' ? Promise.resolve(normal) : old.promise
    })
    const mounted = h.mount()
    await tick()
    await h.page.openActiveOrderDetail(formalRow({ applicationId: '225', activeOrderId: '1009200410' }))
    old.resolve(phase === 'authority' ? formalDecision() : formalDetail())
    await mounted
    assert.equal(h.page.detailApplicationId.value, '225')
    assert.equal(h.page.orderDetail.value.detail.activeOrderId, '1009200410')
    assert.equal(h.page.detailReadOnly.value, false)
    assert.equal(h.page.detailError.value, '')
    assert.equal(h.page.loading.value, false)
    h.page.retryOrderDetail()
    await tick()
    assert.equal(h.page.detailReadOnly.value, false)
    assert.equal(h.writes.length, 0)
  }
})

test('late normal detail cannot overwrite a newer DONE route result', async () => {
  const old = deferred()
  const h = doneHarness({ getPqcProductionReleaseOrderDetail: id => id === '225' ? old.promise : Promise.resolve(formalDetail()) }, { workOrderCode: 'NORMAL' })
  await h.mount()
  const normal = h.page.openActiveOrderDetail(formalRow({ applicationId: '225' }))
  await tick()
  h.route.query = { applicationId: '224', workTaskId: '2734' }
  await tick()
  old.resolve(formalDetail({ activeOrderId: '1009200410' }))
  await normal
  assert.equal(h.page.detailApplicationId.value, '224')
  assert.equal(h.page.orderDetail.value.detail.activeOrderId, '1009200409')
  assert.equal(h.page.detailReadOnly.value, true)
  assert.equal(h.page.detailLoading.value, false)
})


test('missing management representative keeps the pending row visible without opening an approval dialog', async () => {
  const row = formalRow({ approvalReady: false, approvalBlockerReason: '未配置管理者代表，无法完成生产放行' })
  const h = pageHarness({ getPqcProductionReleasePage: async () => ({ list: [row], total: 1 }) })
  await h.mount()
  assert.equal(h.page.list.value.length, 1)
  assert.equal(h.page.list.value[0].approvalBlockerReason, row.approvalBlockerReason)
  assert.equal(h.page.total.value, 1)
  assert.equal(h.page.loadError.value, '')
  assert.equal(h.page.releaseDialogVisible.value, false)
  assert.equal(h.writes.length, 0)
})

test('menu and exact entry selections persist pending detail identity on refresh', async () => {
  for (const query of [{}, { applicationId: '224', workTaskId: '2734' }]) {
    const h = pageHarness({}, query)
    await h.mount()
    await h.page.openActiveOrderDetail(formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' }))
    await tick()
    assert.equal(h.route.query.applicationId, '225')
    assert.equal(h.route.query.workTaskId, '2736')
    assert.equal(h.route.query.releaseMode, 'detail')
    assert.equal(h.page.detailApplicationId.value, '225')
    assert.equal(h.page.releaseDialogVisible.value, false)
    await h.page.openPqcReleaseFromRoute()
    assert.equal(h.page.detailApplicationId.value, '225')
    assert.equal(h.page.detailVisible.value, true)
    assert.equal(h.page.releaseDialogVisible.value, false)
  }
})
test('ordinary approved detail preserves dossier editing and signature validation', async () => {
  const h = doneHarness({}, { applicationId: '224', workTaskId: '2734', releaseMode: 'detail' })
  await h.mount()
  assert.equal(h.page.detailReadOnly.value, false)
  assert.equal(h.page.detailError.value, '')
  const invalid = doneHarness({ getPqcProductionReleaseOrderDetail: async () => formalDetail({ pqcProductionRelease: { status: 'MANAGER_RELEASE_PENDING' } }) }, { applicationId: '224', workTaskId: '2734', releaseMode: 'detail' })
  await invalid.mount()
  assert.equal(invalid.page.detailReadOnly.value, false)
  assert.notEqual(invalid.page.detailError.value, '')
})
test('cancelled selection leaves old URL and never displays the requested foreign detail', async () => {
  const h = pageHarness({ router: { replace: async () => ({ type: 4 }) } })
  await h.mount()
  await h.page.openActiveOrderDetail(formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' }))
  await tick()
  assert.equal(h.route.query.applicationId, '224')
  assert.notEqual(h.page.detailApplicationId.value, '225')
})

test('real router cancellation and fast selection keep only latest URL and suppress old failures', async () => {
  const { createRouter, createMemoryHistory } = require('vue-router')
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/pqc', component: {} }] })
  await router.push('/pqc?applicationId=224&workTaskId=2734')
  const route = { get query() { return router.currentRoute.value.query }, get fullPath() { return router.currentRoute.value.fullPath } }
  const messages = []
  const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/production-release/PqcProductionReleasePage.vue'), 'utf8')
  const ast = ts.createSourceFile('selection.ts', parse(source).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const selected = ast.statements.filter(n => ts.isVariableStatement(n) && n.declarationList.declarations.some(d => ['selectionNavigationGeneration', 'selectionNavigationPending', 'navigatePqcReleaseSelection'].includes(d.name.getText(ast))))
  const code = ts.transpileModule(selected.map(n => n.getText(ast)).join('\n'), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const select = Function('router', 'route', 'approvalInvalidation', 'message', 'resolveErrorMessage', code + ';return navigatePqcReleaseSelection')(router, route, { syncSession: () => ({ key: 'session' }) }, { error: m => messages.push(m) }, e => e.message)
  let cancel = router.beforeEach(() => false)
  select(formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' }), 'detail')
  await new Promise(resolve => setImmediate(resolve)); await tick()
  assert.equal(route.query.applicationId, '224')
  assert.equal(messages.length, 1)
  cancel(); messages.length = 0
  const held = deferred()
  let entered = deferred()
  cancel = router.beforeEach(to => {
    if (to.query.applicationId === '225') { entered.resolve(); return held.promise }
  })
  select(formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' }), 'detail')
  await entered.promise
  select(formalRow({ applicationId: '226', pqcReleaseWorkTaskId: '2737' }), 'detail')
  await new Promise(resolve => setImmediate(resolve)); await tick()
  held.resolve(false)
  await new Promise(resolve => setImmediate(resolve)); await tick()
  assert.equal(route.query.applicationId, '226')
  assert.equal(route.query.releaseMode, 'detail')
  assert.deepEqual(messages, [])
  cancel()
  for (const mode of ['approval', 'detail']) {
    await router.replace({ path: '/pqc', query: { applicationId: '224', workTaskId: '2734', ...(mode === 'detail' ? { releaseMode: 'detail' } : {}) } })
    const gate = deferred(), started = deferred()
    const remove = router.beforeEach(to => {
      if (to.query.applicationId === '225') { started.resolve(); return gate.promise }
    })
    select(formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' }), mode)
    await started.promise
    select(formalRow(), mode)
    await new Promise(resolve => setImmediate(resolve)); await tick()
    gate.resolve(true)
    await new Promise(resolve => setImmediate(resolve)); await tick()
    assert.equal(route.query.applicationId, '224')
    assert.equal(route.query.workTaskId, '2734')
    assert.deepEqual(messages, [])
    remove()
  }
})

test('approval selection replaces both exact IDs and refresh reopens only selected approval', async () => {
  const row = formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' })
  const h = pageHarness({ getPqcProductionReleasePage: async q => ({ list: [q.applicationId === '225' ? row : formalRow()], total: 1 }) })
  await h.mount()
  h.page.selectReleaseForApproval(row)
  await tick()
  assert.equal(h.route.query.applicationId, '225')
  assert.equal(h.route.query.workTaskId, '2736')
  assert.equal(h.route.query.releaseMode, 'approval')
  await h.page.openPqcReleaseFromRoute()
  assert.equal(h.page.selectedRow.value.applicationId, '225')
  assert.equal(h.page.selectedRow.value.pqcReleaseWorkTaskId, '2736')
  assert.equal(h.page.releaseDialogVisible.value, true)
})
test('invalid or repeated display mode fails explicitly without reads', async () => {
  for (const releaseMode of ['unknown', ['detail', 'approval'], null]) {
    const h = pageHarness({}, { applicationId: '224', workTaskId: '2734', releaseMode })
    await h.mount()
    assert.notEqual(h.page.loadError.value, '')
    assert.equal(h.authorityReads.length, 0)
    assert.equal(h.detailReads.length, 0)
  }
})

test('returning to current selection reopens its closed view while cancelling a pending selection', async () => {
  for (const mode of ['approval', 'detail']) {
    const pending = deferred()
    const h = pageHarness({ router: { replace: () => pending.promise } }, { applicationId: '224', workTaskId: '2734', releaseMode: mode })
    await h.mount()
    h.page.releaseDialogVisible.value = false
    h.page.detailVisible.value = false
    const other = formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' })
    if (mode === 'approval') {
      h.page.selectReleaseForApproval(other)
      h.page.selectReleaseForApproval(formalRow())
      await tick()
      assert.equal(h.page.releaseDialogVisible.value, true)
      assert.equal(h.page.selectedRow.value.applicationId, '224')
    } else {
      await h.page.openActiveOrderDetail(other)
      await h.page.openActiveOrderDetail(formalRow())
      assert.equal(h.page.detailVisible.value, true)
      assert.equal(h.page.detailApplicationId.value, '224')
    }
    pending.resolve({ type: 16 })
    await tick()
  }
})
test('unmounted selection navigation failure cannot report into another page', async () => {
  const pending = deferred(), errors = []
  const h = pageHarness({ router: { replace: () => pending.promise }, message: { error: value => errors.push(value) } })
  await h.mount()
  h.page.selectReleaseForApproval(formalRow({ applicationId: '225', pqcReleaseWorkTaskId: '2736' }))
  h.unmount()
  pending.reject(Error('late navigation failure'))
  await tick()
  assert.deepEqual(errors, [])
})

test('explicit display mode requires both exact IDs before all business reads', async () => {
  for (const releaseMode of ['detail', 'approval']) {
    for (const ids of [{}, { applicationId: '224' }, { workTaskId: '2734' }]) {
      const h = pageHarness({}, { releaseMode, ...ids })
      await h.mount()
      assert.notEqual(h.page.loadError.value, '')
      assert.equal(h.authorityReads.length, 0)
      assert.equal(h.reads.length, 0)
      assert.equal(h.detailReads.length, 0)
    }
  }
})

test('revocation visibility requires a recorded signer but does not require the viewer to be that signer', () => {
  const { page } = pageHarness({ userStore: { getUser: { id: 7 } } })
  const row = formalRow({ decidedBy: '7', applicationStatus: 'MANAGER_RELEASE_PENDING' })
  assert.equal(page.canRevoke(row), true)
  assert.equal(page.canRevoke({ ...row, applicationStatus: 'REPORT_UPLOAD_PENDING' }), true)
  assert.equal(page.canRevoke({ ...row, decidedBy: '8' }), true)
  for (const change of [{ decidedBy: null }, { decidedBy: '0' }, { underReview: true }, { signatureFlow: {} },
    { applicationStatus: 'RELEASED' }, { applicationStatus: 'PQC_APPROVAL_REVOKED' },
    { applicationStatus: 'PQC_RELEASE_PENDING' }, { applicationStatus: 'MARKET_RELEASE_REJECTED' }]) {
    assert.equal(page.canRevoke({ ...row, ...change }), false)
  }
})
