const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vue = require('vue')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const marketPreview = require('./market-release-preview.cjs')
const root = path.resolve(__dirname, '../..')
const source = fs.readFileSync(path.join(root, 'src/views/mes/pro/edhr-batch/BatchExecutionListPage.vue'), 'utf8')
const { descriptor, errors } = parse(source)
assert.deepEqual(errors, [])
const script = ts.createSourceFile('BatchExecutionListPage.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
function productionFunctions(names, context, lifecycle = false) {
  const statements = script.statements.filter(statement => ts.isVariableStatement(statement) && statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(script))))
  assert.equal(statements.length, names.length, `必须找到实际页面函数 ${names.join(', ')}`)
  if (lifecycle) {
    const hooks = script.statements.filter(statement => ts.isExpressionStatement(statement)
      && /^(watch\(releaseDialogVisible,|onBeforeUnmount\(.*resetMarketReleaseDialog\()/.test(statement.getText(script)))
    assert.equal(hooks.length, 2)
    statements.push(...hooks)
  }
  const code = ts.transpileModule(statements.map(statement => statement.getText(script)).join('\n'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None }
  }).outputText
  return Function(...Object.keys(context), `${code}; return { ${names.join(', ')} };`)(...Object.values(context))
}

const ownedBatch = () => ({ id: '900000001225', activeOrderId: '1009200409', batchExecutionCode: 'EDHR-OWNED-1225',
  workOrderId: 12, workOrderCode: 'WO-12', batchCode: 'LOT-1225', releaseTransactionId: 226,
  status: 15, releaseActionLocked: true })
const approvePermission = 'mes:pro-edhr-release:approve'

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
    'loadMarketReleasePreview', 'allowVerifiedMarketReleaseRetry', 'submitRelease'], context, Boolean(overrides.onBeforeUnmount)),
    context, writes, queries, navigation, invalidations }
}
const formalContext = () => ({ batchExecutionId: '900000001225', releaseTransactionId: '226', releaseApprovalWorkTaskId: '2735',
  releaseStatus: 'PENDING_APPROVAL', workOrderId: '12', workOrderCode: 'WO-12', batchCode: 'LOT-1225',
  version: 7, approvalSignoffEvidenceHash: 'formal-signoff-hash' })

const other = { ...formalContext(), batchExecutionId: '900000001226', releaseTransactionId: '227',
  releaseApprovalWorkTaskId: '2736', workOrderId: '13', workOrderCode: 'WO-13', batchCode: 'LOT-1226' }
const otherBatch = { ...ownedBatch(), id: other.batchExecutionId, batchExecutionCode: 'EDHR-OWNED-1226',
  workOrderId: 13, workOrderCode: 'WO-13', batchCode: 'LOT-1226', releaseTransactionId: 227 }

module.exports = { productionFunctions, releaseHarness, ownedBatch, formalContext, other, otherBatch, approvePermission }
