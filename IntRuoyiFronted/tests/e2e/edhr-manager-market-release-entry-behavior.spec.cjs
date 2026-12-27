const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const vue = require('vue')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const marketPreview = require('../helpers/market-release-preview.cjs')
const { requiresExplicitErpGrant } = require('../helpers/load-source-module.cjs')('src/utils/erpDataPermission.ts')

const root = path.resolve(__dirname, '../..')
const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/edhr-batch/BatchExecutionListPage.vue'), 'utf8')
const { descriptor, errors } = parse(source)
assert.deepEqual(errors, [])
const script = ts.createSourceFile('BatchExecutionListPage.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const operationTemplate = descriptor.template.content.match(/<el-table-column\b[^>]*label="操作"[^>]*>\s*<template #default="\{ row \}">([\s\S]*?)<\/template>/)?.[1]
assert.ok(operationTemplate, '实际批次列表必须有可编译的操作区插槽')

function productionFunctions(names, context) {
  const statements = script.statements.filter(statement => ts.isVariableStatement(statement) && statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(script))))
  assert.equal(statements.length, names.length, `必须找到实际页面函数 ${names.join(', ')}`)
  const code = ts.transpileModule(statements.map(statement => statement.getText(script)).join('\n'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None }
  }).outputText
  return Function(...Object.keys(context), `${code}; return { ${names.join(', ')} };`)(...Object.values(context))
}

const makeNode = (type, text = '') => ({ type, text, props: {}, children: [], parentNode: null,
  setAttribute(key, value) { this.props[key] = value }, removeAttribute(key) { delete this.props[key] }
})
function detach(node) {
  if (!node.parentNode) return
  const siblings = node.parentNode.children
  siblings.splice(siblings.indexOf(node), 1)
  node.parentNode = null
}
function attach(node, parent, anchor) {
  detach(node)
  node.parentNode = parent
  parent.removeChild = detach
  const index = anchor ? parent.children.indexOf(anchor) : -1
  if (index < 0) parent.children.push(node)
  else parent.children.splice(index, 0, node)
}
const renderer = vue.createRenderer({
  insert: attach,
  remove: detach,
  createElement: type => makeNode(type),
  createText: text => makeNode('text', text),
  createComment: text => makeNode('comment', text),
  setText: (node, text) => { node.text = text },
  setComment: (node, text) => { node.text = text },
  setElementText: (node, text) => { node.text = text; node.children = [] },
  parentNode: node => node.parentNode,
  nextSibling: node => node.parentNode?.children[node.parentNode.children.indexOf(node) + 1] || null,
  patchProp: (node, key, previous, next) => { node.props[key] = next }
})
function descendants(node) {
  return [node, ...node.children.flatMap(descendants)]
}
const visibleText = node => node.text + node.children.filter(child => child.type !== 'comment').map(visibleText).join('')

function renderOperations(row, permissions) {
  const clicked = []
  const warnings = []
  const users = { permissions: new Set(permissions) }
  const permissionSource = fs.readFileSync(path.join(root, 'src/directives/permission/hasPermi.ts'), 'utf8')
  const permissionAst = ts.createSourceFile('hasPermi.ts', permissionSource, ts.ScriptTarget.Latest, true)
  const permissionBody = permissionAst.statements.filter(statement => !ts.isImportDeclaration(statement)).map(statement => statement.getText(permissionAst)).join('\n').replace(/\bexport\s+/g, '')
  const permissionCode = ts.transpileModule(permissionBody, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None } }).outputText
  const installPermission = Function('useUserStore', 'useI18n', 'document', 'watchEffect', 'requiresExplicitErpGrant',
    `${permissionCode}; return hasPermi;`)(() => users, () => ({ t: text => text }),
    { createElement: makeNode, head: { appendChild() {} } }, vue.watchEffect, requiresExplicitErpGrant)
  const state = productionFunctions(['resolveBatchVoidOperationState'], {
    isVoidedBatchExecutionStatus: status => String(status) === '60',
    hasGoldenFingerActionBypass: vue.ref(false)
  })
  const app = renderer.createApp({
    render: vue.compile(operationTemplate),
    setup: () => ({
      row,
      uploadOnly: false,
      ...state,
      getList: () => {},
      openActiveOrderDetail: value => clicked.push(['detail', value]),
      openReleaseDialog: value => clicked.push(['release', value]),
      handleRejectClick: value => clicked.push(['reject', value]),
      handleWithdrawVoidRequest: value => clicked.push(['withdraw', value]),
      openVoidDialog: value => clicked.push(['void', value]),
      openActiveOrderOtherUploadTab: value => clicked.push(['upload', value])
    })
  })
  app.component('ElButton', { setup: (props, { attrs, slots }) => () => vue.h('button', attrs, slots.default?.()) })
  app.component('ReleaseTaskNotificationEntry', {
    props: ['workTaskId', 'batchExecutionId', 'releaseTransactionId'],
    setup: (props, { attrs }) => () => vue.h('span', attrs)
  })
  app.component('MarketReleaseHandover', {
    setup: () => () => [vue.h('button', { 'data-test-handover': true }, '交接'), vue.h('span', '交接窗口')]
  })
  app.config.warnHandler = message => warnings.push(message)
  installPermission(app)
  const container = makeNode('root')
  app.mount(container)
  return { app, clicked, warnings, buttons: descendants(container).filter(node =>
    node.type === 'button' && !Object.hasOwn(node.props, 'data-has-permi-denied')) }
}

const ownedBatch = () => ({ id: '900000001225', activeOrderId: '1009200409', batchExecutionCode: 'EDHR-OWNED-1225',
  workOrderId: 12, workOrderCode: 'WO-12', batchCode: 'LOT-1225', releaseTransactionId: 226,
  status: 15, releaseActionLocked: true })
const approvePermission = 'mes:pro-edhr-release:approve'

test('batch operations exclude the removed handover action and runtime directive warnings', () => {
  const view = renderOperations(ownedBatch(), [approvePermission, 'mes:pro-edhr-release:query'])
  try {
    assert.equal(view.buttons.filter(button => button.props['data-test-handover']).length, 0)
    assert.equal(view.warnings.some(warning => warning.includes('Runtime directive used on component')), false)
  } finally { view.app.unmount() }
})

test('MANAGER-ENTRY01: release-locked owned batch exposes formal market-release entry and exact clicked identity', () => {
  const row = ownedBatch()
  const view = renderOperations(row, [approvePermission])
  const release = view.buttons.find(button => button.props['data-edhr-batch-action'] === 'release')
  assert.ok(release, '放行审批中不能因为 releaseActionLocked 隐藏已有正式上市放行入口')
  assert.equal(visibleText(release).trim(), '放行')
  release.props.onClick()
  assert.equal(view.clicked.length, 1)
  assert.equal(view.clicked[0][0], 'release')
  assert.equal(view.clicked[0][1], row, '入口必须传入当前批次整行，不得选择其他批次')
  view.app.unmount()
})

test('formal market-release entry remains protected by existing approve permission', () => {
  const view = renderOperations(ownedBatch(), [])
  assert.deepEqual(view.buttons.map(visibleText).map(text => text.trim()), ['详情'])
  view.app.unmount()
})

test('release lock blocks void and preserves the authorized formal dossier upload entry', () => {
  const view = renderOperations(ownedBatch(), [approvePermission, 'mes:pro-edhr-change:void', 'mes:pro-edhr-batch-execution:upload'])
  const upload = view.buttons.find(button => button.props['data-edhr-batch-action'] === 'upload')
  assert.ok(upload, '待上市放行仍须允许已有资料权限上传，实际生命周期由正式上传页面和后端核对')
  upload.props.onClick()
  assert.equal(view.clicked[0][0], 'upload')
  assert.equal(view.buttons.some(button => visibleText(button).trim() === '作废'), false)
  view.app.unmount()
})

test('formal dossier upload entry uses the three existing writer permissions without granting unrelated readers access', () => {
  const writerPermissions = [
    'mes:pro-process-pool-team-leader:maintain',
    'mes:pro-production-release:pqc-approve',
    'mes:pro-edhr-batch-execution:upload'
  ]
  const readerPermissions = [[], ['mes:pro-edhr-batch-execution:query'], [approvePermission],
    ['mes:pro-edhr-batch-execution:report-upload'], ['mes:pro-production-release:pqc-query']]
  for (const releaseActionLocked of [false, true]) {
    for (const permission of writerPermissions) {
      const row = { ...ownedBatch(), releaseActionLocked }
      const view = renderOperations(row, [permission])
      try {
        const uploads = view.buttons.filter(button => button.props['data-edhr-batch-action'] === 'upload')
        assert.equal(uploads.length, 1, permission)
        uploads[0].props.onClick()
        assert.equal(view.clicked[0][0], 'upload')
        assert.equal(view.clicked[0][1], row)
      } finally { view.app.unmount() }
    }
    for (const permissions of readerPermissions) {
      const view = renderOperations({ ...ownedBatch(), releaseActionLocked }, permissions)
      try {
        assert.equal(view.buttons.some(button => button.props['data-edhr-batch-action'] === 'upload'), false)
      } finally { view.app.unmount() }
    }
  }
  for (const state of [{ pendingVoidChangeEventId: '99', canWithdrawVoidRequest: true },
    { pendingVoidChangeEventId: '99', canWithdrawVoidRequest: false }, { status: 60 }]) {
    const view = renderOperations({ ...ownedBatch(), ...state }, writerPermissions)
    try {
      assert.equal(view.buttons.some(button => button.props['data-edhr-batch-action'] === 'upload'), false)
    } finally { view.app.unmount() }
  }
})

test('pending void and voided batches do not expose market-release entry', () => {
  for (const extra of [{ pendingVoidChangeEventId: '99', canWithdrawVoidRequest: true }, { pendingVoidChangeEventId: '99', canWithdrawVoidRequest: false }, { status: 60 }]) {
    const view = renderOperations({ ...ownedBatch(), ...extra }, [approvePermission])
    assert.equal(view.buttons.some(button => button.props['data-edhr-batch-action'] === 'release'), false)
    view.app.unmount()
  }
})

test('normal batch retains the existing formal market-release entry', () => {
  const view = renderOperations({ ...ownedBatch(), releaseActionLocked: false }, [approvePermission])
  assert.equal(view.buttons.filter(button => button.props['data-edhr-batch-action'] === 'release').length, 1)
  view.app.unmount()
})

function releaseHarness(rows, overrides = {}) {
  const writes = [], queries = [], navigation = [], invalidations = []
  const sessionKey = 'ordinary-test-tenant-session'
  const context = {
    marketRehearsal: vue.ref(), releaseFields: { capture: () => ({}) },
    selectedReleaseBatch: vue.ref(), releaseContext: vue.ref(), releasePreview: vue.ref(), releaseCompletedReadOnly: vue.ref(false), releaseTransactionMissing: vue.ref(false), releaseError: vue.ref(''), releaseAccessError: vue.ref(''),
    releaseResultUncertain: vue.ref(false), uncertainPrepareId: vue.ref(), confirmedMarketReceipt: vue.ref(),
    releaseForm: vue.reactive({ password: '', reason: '', idempotencyKey: '' }), releaseDialogVisible: vue.ref(false), releaseContextLoading: vue.ref(false), releaseLoading: vue.ref(false),
    releaseNegativeBusy: vue.ref(false), releaseNegativeUncertain: vue.ref(false), loadError: vue.ref(''),
    message: { error() {}, success() {}, warning() {} }, createSecureUuid: () => '409ca1df-f5b1-4c8e-b506-dca2a21a0f65',
    route: { fullPath: '/mes/pro/feedback/edhr-batch-execution', query: { action: 'marketRelease',
      batchExecutionId: '900000001225', releaseTransactionId: '226', workTaskId: '2735' } },
    userStore: { permissions: new Set([approvePermission]) }, isVoidedBatchExecutionStatus: status => status === 60,
    getEdhrBatchExecution: async id => { assert.equal(id, ownedBatch().id); return ownedBatch() },
    getEdhrRelease: async id => rows.find(row => row.releaseTransactionId === id),
    approvalInvalidation: {
      syncSession: () => ({ key: sessionKey }),
      isCurrent: key => key === sessionKey,
      captureEdhrSuccess: source => ({ ...source, session: { key: sessionKey } }),
      publishEdhrSuccess: event => invalidations.push(event)
    },
    getEdhrReleasePage: async query => { queries.push(query); return { list: rows } },
    getApprovalReviewPreview: async ({ sourceTaskId }) => marketPreview(rows.find(row => row.releaseApprovalWorkTaskId === sourceTaskId)),
    reviewApprovalTask: async request => { writes.push(request); return { receiptId: 'receipt-1', signatureId: 'signature-1', prepareId: request.prepareId, idempotencyKey: request.idempotencyKey } }, router: { push: async route => { navigation.push(route) } },
    resolveErrorMessage: (error, defaultMessage) => error.message || defaultMessage, ...overrides
  }
  return { ...productionFunctions(['marketReleaseRouteGeneration', 'marketReleaseWrites', 'marketReleaseWriteScope',
    'readMarketReleaseTarget', 'matchesMarketReleaseTarget', 'readMarketReleaseRouteContext', 'openMarketReleaseFromRoute',
    'isDefinitiveMarketReleaseFailure', 'resetMarketReleaseDialog', 'openReleaseDialog', 'confirmMarketReceipt',
    'loadMarketReleasePreview', 'allowVerifiedMarketReleaseRetry', 'submitRelease'], context),
    context, writes, queries, navigation, invalidations }
}
const formalContext = () => ({ batchExecutionId: '900000001225', releaseTransactionId: '226', releaseApprovalWorkTaskId: '2735',
  releaseStatus: 'PENDING_APPROVAL', workOrderId: '12', workOrderCode: 'WO-12', batchCode: 'LOT-1225',
  version: 7, approvalSignoffEvidenceHash: 'formal-signoff-hash' })

test('market-release dialog cannot close while a signing request is in flight', () => {
  const releaseLoading = vue.ref(true)
  const { beforeMarketReleaseDialogClose } = productionFunctions(['beforeMarketReleaseDialogClose'], { releaseLoading, releaseNegativeBusy: vue.ref(false) })
  let closed = 0
  beforeMarketReleaseDialogClose(() => { closed++ })
  assert.equal(closed, 0, '遮罩、关闭按钮及 Escape 均不得关闭进行中的签署')
  releaseLoading.value = false
  beforeMarketReleaseDialogClose(() => { closed++ })
  assert.equal(closed, 1, '请求结束后允许正常关闭')
})

test('market-release dialog binds its close guard and disables cancel during signing', () => {
  assert.match(descriptor.template.content, /:before-close="beforeMarketReleaseDialogClose"/)
  assert.match(descriptor.template.content, /<el-button\s+:disabled="releaseLoading \|\| releaseNegativeBusy"\s+@click="releaseDialogVisible = false">/)
})

test('market-release dialog automatically prepares signing content without a re-preview button', () => {
  assert.doesNotMatch(descriptor.template.content, /重新预览|refreshReleasePreview/)
  assert.match(dialog, /:confirm-action="submitRelease"/)
  assert.match(dialog, /@click="confirm"/)
})

test('formal dialog signs the exact task and preview content after collecting the opinion', async () => {
  const h = releaseHarness([{ ...formalContext(), batchExecutionId: 'other', releaseTransactionId: 'wrong', releaseApprovalWorkTaskId: '99' }, formalContext()])
  await h.openReleaseDialog(ownedBatch())
  assert.equal(h.context.releaseContext.value.releaseTransactionId, '226')
  assert.equal(h.writes.length, 0, '打开入口只能读取，不得批准')
  h.context.releaseForm.password = 'test-only-password'
  h.context.releaseForm.reason = '  核对资料后同意放行  '
  await h.submitRelease()
  assert.deepEqual(h.writes, [{ moduleCode: 'EDHR', sourceTaskType: 'EDHR_WORK_TASK', sourceTaskId: '2735', result: 'APPROVE', reason: '核对资料后同意放行', idempotencyKey: '409ca1df-f5b1-4c8e-b506-dca2a21a0f65', signaturePassword: 'test-only-password', prepareId: 'prepared-2735', expectedSubjectVersion: 'version-7', expectedContentHash: 'preview-hash', contentPolicyVersion: 'approval-content-active-order-v2' }])
  assert.equal(h.navigation[0].query.batchExecutionId, '900000001225')
  assert.equal(h.invalidations.length, 1)
  assert.equal(h.invalidations[0].sourceTaskId, '2735', '成功后必须失效同一正式审批待办')
  assert.equal(h.context.releaseForm.password, '', '成功后清除签名密码')
  await h.submitRelease()
  assert.equal(h.writes.length, 1, '已关闭的成功对话框不得重复批准')
})

const dialog = descriptor.template.content.match(/<ElectronicSignatureDialog [^>]*title="上市放行确认"[\s\S]*?<\/ElectronicSignatureDialog>/)[0]
const summary = dialog.match(/<dl [^>]*aria-label="上市放行对象"[\s\S]*?<\/dl>/)[0]
function targetText(h) {
  const container = makeNode('root')
  const target = productionFunctions(['releaseTarget'], { ...h.context, computed: vue.computed })
  const app = renderer.createApp({ render: vue.compile(summary), setup: () => ({ ...h.context, ...target }) })
  app.mount(container)
  try { return visibleText(container) } finally { app.unmount() }
}

for (const entry of ['待办', '行内']) {
  test(`${entry}：签名前显示正式订单号和批次号，提交同一任务与预览`, async () => {
    const h = releaseHarness([formalContext()])
    if (entry === '待办') {
      Object.assign(h.context.route.query, { workOrderCode: '错误单号', batchCode: '错误批号' })
      await h.openMarketReleaseFromRoute()
      assert.equal(h.queries.length, 0)
    } else {
      await h.openReleaseDialog(ownedBatch())
      assert.equal(h.queries[0].batchExecutionCode, 'EDHR-OWNED-1225')
    }
    assert.match(dialog, /v-model:credential="releaseForm.password"/)
    assert.doesNotMatch(summary, /申请编号|工单号|<dt>批号<\/dt>/)
    assert.equal(targetText(h), '订单号WO-12批次号LOT-1225')
    assert.equal(h.writes.length, 0)
    h.context.releaseForm.password = 'test-only-password'
    await h.submitRelease()
    assert.deepEqual(h.writes.map(w => [w.sourceTaskId, w.prepareId]), [['2735', 'prepared-2735']])
  })
}

test('不以行数据兜底：签署快照缺失、损坏或身份不符时不显示对象、不提交', async () => {
  for (const change of [
    { workOrderCode: ' ' }, { batchCode: null }, { workOrderCode: 'WO-13' }, { batchCode: 'LOT-1226' },
    { batchExecutionId: '900000001226' }, { workOrderId: '13' }, { releaseTransactionId: '227' },
    { releaseApprovalWorkTaskId: '2736' }, { version: 8 }, 'malformed', 'wrong-task'
  ]) {
    const preview = marketPreview({ ...formalContext(), ...change })
    if (change === 'malformed') preview.content.canonicalBusinessContentJson = '{'
    if (change === 'wrong-task') {
      const snapshot = JSON.parse(preview.content.canonicalBusinessContentJson)
      snapshot.identity.sourceTaskId = '2736'
      preview.content.canonicalBusinessContentJson = JSON.stringify(snapshot)
    }
    const h = releaseHarness([formalContext()], { getApprovalReviewPreview: async () => preview })
    await h.openMarketReleaseFromRoute()
    assert.match(h.context.releaseError.value, /缺少订单号或批次号|不一致|无法解析/)
    assert.equal(targetText(h), '')
    h.context.releaseForm.password = 'test-only-password'
    await h.submitRelease()
    assert.equal(h.writes.length, 0)
  }
})

test('行内入口的工单、批号或事务和详情不一致时阻止签署，提交时再次检查任务', async () => {
  const h = releaseHarness([formalContext()])
  for (const change of [{ workOrderCode: 'WO-13' }, { batchCode: 'LOT-1226' }, { releaseTransactionId: 227 }]) {
    await h.openReleaseDialog({ ...ownedBatch(), ...change })
    assert.match(h.context.releaseError.value, /不一致/)
    assert.equal(targetText(h), '')
  }
  await h.openReleaseDialog(ownedBatch())
  h.context.releaseForm.password = 'test-only-password'
  h.context.releaseContext.value.releaseApprovalWorkTaskId = '2736'
  await h.submitRelease()
  assert.match(h.context.releaseError.value, /对象已变化/)
  assert.equal(h.context.releaseForm.password, '')
  assert.equal(targetText(h), '')
  assert.equal(h.writes.length, 0)
})

const other = { ...formalContext(), batchExecutionId: '900000001226', releaseTransactionId: '227',
  releaseApprovalWorkTaskId: '2736', workOrderId: '13', workOrderCode: 'WO-13', batchCode: 'LOT-1226' }
const otherBatch = { ...ownedBatch(), id: other.batchExecutionId, batchExecutionCode: 'EDHR-OWNED-1226',
  workOrderId: 13, workOrderCode: 'WO-13', batchCode: 'LOT-1226', releaseTransactionId: 227 }

test('待办预览晚于行内新单返回时，旧预览不能覆盖新单或改变签名任务', async () => {
  const started = Promise.withResolvers(), old = Promise.withResolvers()
  const h = releaseHarness([formalContext(), other], {
    getApprovalReviewPreview: async ({ sourceTaskId }) => {
      if (sourceTaskId === '2736') return marketPreview(other)
      started.resolve()
      return old.promise
    }
  })
  const pending = h.openMarketReleaseFromRoute()
  await started.promise
  assert.equal(targetText(h), '')
  await h.openReleaseDialog(otherBatch)
  h.context.releaseForm.password = 'test-only-password'
  old.resolve(marketPreview(formalContext()))
  await pending
  assert.equal(targetText(h), '订单号WO-13批次号LOT-1226')
  await h.submitRelease()
  assert.deepEqual(h.writes.map(w => [w.sourceTaskId, w.prepareId]), [['2736', 'prepared-2736']])
})

test('已签请求返回前切换对象：清除旧凭据，旧回执只确认原任务，不关闭或跳转新单', async () => {
  const receipt = Promise.withResolvers()
  let key = 0
  const h = releaseHarness([formalContext(), other], {
    createSecureUuid: () => `key-${++key}`, reviewApprovalTask: () => receipt.promise
  })
  await h.openMarketReleaseFromRoute()
  h.context.releaseForm.password = 'test-only-password'
  const signing = h.submitRelease()
  const opening = h.openReleaseDialog(otherBatch)
  assert.equal(targetText(h), '')
  assert.equal(h.context.releaseForm.password, '')
  await opening
  receipt.resolve({ receiptId: 'r', signatureId: 's', prepareId: 'prepared-2735', idempotencyKey: 'key-1' })
  await signing
  assert.equal(h.invalidations[0].sourceTaskId, '2735')
  assert.equal(h.context.releaseDialogVisible.value, true)
  assert.equal(targetText(h), '订单号WO-13批次号LOT-1226')
  assert.equal(h.navigation.length, 0)
})

test('missing exact formal batch context and missing signature credential cannot submit an approval', async () => {
  const missing = releaseHarness([{ ...formalContext(), batchExecutionId: 'other' }])
  await missing.openReleaseDialog(ownedBatch())
  assert.match(missing.context.releaseError.value, /未查询到此批次/)
  missing.context.releaseForm.password = 'test-only-password'
  await missing.submitRelease()
  assert.equal(missing.writes.length, 0)
  const noPassword = releaseHarness([formalContext()])
  await noPassword.openReleaseDialog(ownedBatch())
  noPassword.context.releaseForm.reason = '同意放行'
  await noPassword.submitRelease()
  assert.equal(noPassword.context.releaseError.value, '请输入所选签名方式的六位 PIN 码或密码。')
  assert.equal(noPassword.writes.length, 0)
})

test('missing preview blocks signing and a malformed receipt never claims success', async () => {
  const h = releaseHarness([formalContext()])
  await h.openReleaseDialog(ownedBatch())
  h.context.releaseForm.password = 'test-only-password'
  const prepared = h.context.releasePreview.value
  h.context.releasePreview.value = undefined
  await h.submitRelease()
  assert.match(h.context.releaseError.value, /完整放行资料/)
  assert.equal(h.writes.length, 0)
  h.context.releasePreview.value = prepared
  h.context.reviewApprovalTask = async () => true
  // Recreate with the actual production function and a response without a signed receipt.
  const action = productionFunctions(['matchesMarketReleaseTarget', 'submitRelease'], { ...h.context, marketReleaseWrites: new Map(), marketReleaseRouteGeneration: 0, marketReleaseWriteScope: () => 'task-2735', isDefinitiveMarketReleaseFailure: () => false })
  await action.submitRelease()
  assert.equal(h.context.releaseDialogVisible.value, true)
  assert.equal(h.navigation.length, 0)
  assert.equal(h.invalidations.length, 0)
  assert.match(h.context.releaseError.value, /回执未确认成功/)
})

for (const reason of ['', '   ']) {
  test(`formal market release accepts an optional opinion: ${JSON.stringify(reason)}`, async () => {
    const h = releaseHarness([formalContext()])
    await h.openReleaseDialog(ownedBatch())
    h.context.releaseForm.password = 'test-only-password'
    h.context.releaseForm.reason = reason
    await h.submitRelease()
    assert.equal(h.writes.length, 1)
    assert.equal(h.writes[0].reason, '')
    assert.equal(h.writes[0].prepareId, 'prepared-2735')
    assert.equal(h.navigation.length, 1)
  })
}

test('reopening after timeout retries only on explicit recovery and with a fresh preview', async () => {
  const calls = []
  let previews = 0
  const row = formalContext()
  const h = releaseHarness([row], {
    getApprovalReviewPreview: async () => ({ ...marketPreview(row), prepareId: 'preview-' + (++previews) }),
    reviewApprovalTask: async request => {
      calls.push(request)
      if (calls.length === 1) throw new Error('timeout')
      return { ...request, receiptId: 'receipt', signatureId: 'signature' }
    }
  })
  await h.openReleaseDialog(ownedBatch())
  h.context.releaseForm.password = 'test-only'
  await h.submitRelease()
  await h.openReleaseDialog(ownedBatch())
  assert.equal(h.context.releaseResultUncertain.value, true)
  assert.equal(previews, 1)
  await h.allowVerifiedMarketReleaseRetry()
  assert.equal(h.context.releaseContextLoading.value, false)
  assert.equal(h.context.releaseResultUncertain.value, false)
  assert.equal(h.context.releaseForm.password, '')
  assert.equal(calls.length, 1)
  h.context.releaseForm.password = 'test-only'
  await h.submitRelease()
  assert.equal(calls.length, 2)
  assert.equal(calls[1].idempotencyKey, calls[0].idempotencyKey)
  assert.equal(calls[1].prepareId, 'preview-2')
})

test('unknown signing result keeps original request for readonly verification and blocks resubmission', async () => {
  const h = releaseHarness([formalContext()])
  await h.openReleaseDialog(ownedBatch())
  h.context.releaseForm.password = 'test-only-password'
  // Compile the real action against a timed-out transport, without any backend or business mocks in E2E.
  const writes = new Map()
  const scope = JSON.stringify(['ordinary-test-tenant-session','226','2735'])
  let attempts = 0
  const context = { ...h.context, marketReleaseWrites: writes, marketReleaseRouteGeneration: 0,
    marketReleaseWriteScope: () => scope, isDefinitiveMarketReleaseFailure: () => false,
    reviewApprovalTask: async () => { attempts++; throw new Error('timeout') } }
  const action = productionFunctions(['matchesMarketReleaseTarget','submitRelease','confirmMarketReceipt'], context)
  await action.submitRelease()
  assert.equal(h.context.releaseResultUncertain.value, true)
  assert.equal(h.context.uncertainPrepareId.value,'prepared-2735')
  assert.equal(writes.get(scope).idempotencyKey,h.context.releaseForm.idempotencyKey)
  assert.equal(h.context.releaseForm.password,'')
  h.context.releaseForm.password = 'test-only-password'
  await action.submitRelease()
  assert.equal(attempts,1)
  action.confirmMarketReceipt({idempotencyKey:'other',prepareId:'prepared-2735',resultCode:'APPROVE',resultingStatus:'RELEASED'})
  assert.equal(h.context.releaseCompletedReadOnly.value,false)
  action.confirmMarketReceipt({idempotencyKey:h.context.releaseForm.idempotencyKey,prepareId:'prepared-2735',receiptId:'formal-receipt',signatureId:'formal-signature',resultCode:'APPROVE',resultingStatus:'RELEASED'})
  assert.equal(h.context.releaseCompletedReadOnly.value,true)
  assert.equal(h.context.confirmedMarketReceipt.value.receiptId,'formal-receipt')
  assert.equal(h.invalidations[0].sourceTaskId,'2735')
  assert.equal(writes.get(scope).status,'CONFIRMED')
  assert.equal(h.navigation.length,0)
})

test('gateway failures are uncertain, explicit business refusals can be corrected', () => {
  const {isDefinitiveMarketReleaseFailure: definitive} = productionFunctions(['isDefinitiveMarketReleaseFailure'],{})
  for (const error of [{response:{status:504}},{response:{status:502}},{code:500},{code:'ECONNABORTED'}]) assert.equal(definitive(error),false)
  for (const code of [400,401,403,1040760369]) assert.equal(definitive({code}),true)
})
