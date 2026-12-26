import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript } from 'vue/compiler-sfc'

const read = file => readFileSync(new URL(file, import.meta.url), 'utf8')
const { descriptor } = parse(read('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'))
const ast = ts.createSourceFile('leader.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declarations = names => ast.statements.filter(statement => ts.isVariableStatement(statement) &&
  statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(ast))))
  .map(statement => statement.getText(ast)).join('\n')
const evaluate = (source, context, result) => Function(...Object.keys(context),
  ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText +
  `\nreturn ${result}`)(...Object.values(context))
const requireExactJavaLong = evaluate(read('../src/utils/exactJavaLong.ts').replace('export ', ''), {}, 'requireExactJavaLong')
const parseExactIntegerJson = evaluate(read('../src/utils/exactIntegerJson.ts').replace('export ', ''), {}, 'parseExactIntegerJson')

function report(identityDomain = 'SYSTEM_USER', submissionReviewStatus = 'REJECTED') {
  return { id: 600, routeId: 300, routeProcessId: 400, processId: 500,
    actualEmployeeUserId: 52, submissionReviewStatus, displayedRevisionId: 0, displayedPayloadHash: 'original-hash',
    expectedReviews: [{ eventId: 600, reviewId: '2121333283992751767', reviewStatus: 'REJECTED' }],
    originalPayloadJson: JSON.stringify({ activeOrderId: 100, signatureIdentityDomain: identityDomain }) }
}

function harness(event = report(), productionLeader = true, query = async () => ({ credentialType: 'PASSWORD' })) {
  const correctionEvent = vue.ref(event)
  const correctionForm = { eventId: event.id, outputQuantity: 9, changeReason: '核对原设备记录',
    signaturePassword: 'worker-signature', lossDetails: [], materialDetails: [] }
  const context = { computed: vue.computed, correctionEvent, correctionForm, isProductionLeader: vue.ref(productionLeader),
    parseExactIntegerJson,
    requireExactJavaLong, requirePositiveNumber: value => value,
    correctionChangePreview: vue.ref([{ fieldName: '完成数量', beforeValue: '10', afterValue: '9' }]),
    correctionFields: { capture: () => ({ signatureBusinessOccurredAt: '2026-12-01T08:00:00' }) },
    correctionParameterRows: () => [], getProductionReportCorrectionSignatureSettings: query }
  const handlers = evaluate(declarations(['requiresOwnProductionReturnCorrection', 'loadProductionCorrectionCredentialType',
    'isRecord', 'parsePqcOriginalPayload', 'requireCorrectionAuditFields', 'buildProductionCorrectionRequest']), context,
  '({ buildProductionCorrectionRequest, loadProductionCorrectionCredentialType, requiresOwnProductionReturnCorrection })')
  return { ...handlers, correctionEvent, correctionForm }
}

for (const domain of ['SYSTEM_USER', 'MES_EMPLOYEE_PROFILE']) {
  test(`${domain} 退回整改发送当前记录原退回轮次，保留签名与版本字段`, () => {
    const h = harness(report(domain))
    const request = h.buildProductionCorrectionRequest()
    assert.equal(request.expectedRejectedReviewId, '2121333283992751767')
    assert.equal(request.eventId, 600)
    assert.equal(request.expectedRevisionId, 0)
    assert.equal(request.expectedPayloadHash, 'original-hash')
    assert.equal(request.signaturePassword, 'worker-signature')
    assert.equal(request.signatureBusinessOccurredAt, '2026-12-01T08:00:00')
    assert.equal(request.actorUserId, undefined)
  })
}

test('退回轮次只取当前记录，普通更正保留原有请求语义', () => {
  const h = harness(report('MES_EMPLOYEE_PROFILE'))
  h.correctionEvent.value.expectedReviews.unshift({ eventId: 601, reviewId: '2121333283992751768', reviewStatus: 'REJECTED' })
  assert.equal(h.buildProductionCorrectionRequest().expectedRejectedReviewId, '2121333283992751767')
  for (const status of ['APPROVED', 'PENDING', undefined]) {
    h.correctionEvent.value.submissionReviewStatus = status
    h.correctionEvent.value.expectedReviews = []
    assert.equal(h.buildProductionCorrectionRequest().expectedRejectedReviewId, undefined)
  }
})

test('原员工签名方式只按事件查询，普通及临时员工更正保留实际签署人方式', async () => {
  const reads = []
  const h = harness(report(), true, async eventId => { reads.push(eventId); return { credentialType: 'PASSWORD' } })
  assert.equal(await h.loadProductionCorrectionCredentialType(h.correctionEvent.value), 'PASSWORD')
  for (const event of [report('MES_EMPLOYEE_PROFILE'), report('SYSTEM_USER', 'APPROVED')]) {
    assert.equal(await h.loadProductionCorrectionCredentialType(event), undefined)
  }
  assert.deepEqual(reads, [600])
  assert.equal(h.requiresOwnProductionReturnCorrection(h.correctionEvent.value), true)
  assert.equal(h.requiresOwnProductionReturnCorrection(report('MES_EMPLOYEE_PROFILE')), false)
  assert.equal(await harness(report(), false).loadProductionCorrectionCredentialType(report()), undefined)
})

test('真实生产记录无顶层周期或含无关PQC周期时仍只按事件查询，支持原载荷包装且不补猜生产范围', async () => {
  const reads = []
  for (const topLevelOrder of [undefined, 999]) {
    for (const wrapped of [false, true]) {
      const snapshot = { activeOrderId: 100, signatureIdentityDomain: 'SYSTEM_USER',
        routeId: 901, routeProcessId: 902, processId: 903, actualEmployeeId: 904 }
      const event = { ...report(), activeOrderId: topLevelOrder,
        originalPayloadJson: JSON.stringify(wrapped ? { rawPayload: snapshot } : snapshot) }
      const h = harness(event, true, async eventId => { reads.push(eventId); return { credentialType: 'PASSWORD' } })
      assert.equal(await h.loadProductionCorrectionCredentialType(event), 'PASSWORD')
    }
  }
  assert.deepEqual(reads, [600, 600, 600, 600])
  const event = { ...report(), activeOrderId: 999,
    originalPayloadJson: JSON.stringify({ signatureIdentityDomain: 'SYSTEM_USER' }) }
  assert.equal(await harness(event).loadProductionCorrectionCredentialType(event), 'PASSWORD')
})

const correctionDialog = descriptor.template.ast.children.find(node => node.type === 1 &&
  node.tag === 'ElectronicSignatureDialog' && node.props.some(prop =>
    prop.type === 7 && prop.name === 'model' && prop.exp.content === 'correctionVisible'))
assert.ok(correctionDialog)
const inputAttrs = correctionDialog.props.find(prop => prop.type === 7 && prop.name === 'bind' && prop.arg.content === 'input-attrs')
const boundInputAttrs = credentialType => Function('correctionCredentialType', `return (${inputAttrs.exp.content})`)(credentialType)

const credentialFile = '../src/components/SignatureCredentialInput/SignatureCredentialInput.vue'
const credentialScript = compileScript(parse(read(credentialFile)).descriptor, { id: 'return-signature-test' }).content
const credentialExports = {}
const signatureTime = {}
Function('exports', ts.transpileModule(read('../src/components/SignatureCredentialInput/signatureTime.ts'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText)(signatureTime)
const renderer = vue.createRenderer({ createComment: () => ({}), insert() {}, remove() {}, parentNode() {}, nextSibling() {} })
globalThis.window = new EventTarget()

function mountCredential(credentialType, leaderType) {
  const reads = []
  const modules = { vue, './signatureTime': signatureTime, './PinCodeInput.vue': {},
    '@/api/system/user/profile': { getSignatureSettings: async () => { reads.push('leader'); return { credentialType: leaderType } } },
    '@/api/mes/pro/employeeSignatureCredential': { getFrontlineSignatureSettings: async () => {
      throw new Error('组长更正不得读取一线签名配置')
    } } }
  Function('require', 'exports', ts.transpileModule(credentialScript, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText)(name => modules[name], credentialExports)
  const props = vue.reactive({ modelValue: '', signature: signatureTime.createSignature(), ...boundInputAttrs(credentialType) })
  let state, validate
  const app = renderer.createApp({ setup() {
    state = credentialExports.default.setup(props, { expose(value) { validate = value.validate }, emit() {} })
    return () => null
  } })
  app.mount({})
  return { state, props, reads, validate: () => validate(), close: () => app.unmount() }
}

for (const [workerType, leaderType] of [['PASSWORD', 'PIN'], ['PIN', 'PASSWORD']]) {
  test(`工作台弹框按原员工 ${workerType} 显示和验证凭据，组长设置为 ${leaderType}`, async () => {
    const credentialType = await harness(report(), true, async () => ({ credentialType: workerType }))
      .loadProductionCorrectionCredentialType(report())
    const h = mountCredential(credentialType, leaderType)
    try {
      await vue.nextTick()
      assert.equal(h.state.error.value, '')
      assert.equal(h.state.resolvedType.value, workerType)
      assert.deepEqual(h.reads, [])
      h.props.modelValue = workerType === 'PASSWORD' ? 'employee-password' : '012345'
      assert.doesNotThrow(h.validate)
      if (workerType === 'PIN') {
        h.props.modelValue = 'employee-password'
        assert.throws(h.validate, /六位/)
      }
    } finally { h.close() }
  })
}

test('临时员工整改和普通更正弹框继续读取实际签署人的方式', async () => {
  for (const event of [report('MES_EMPLOYEE_PROFILE'), report('SYSTEM_USER', 'APPROVED')]) {
    const h = mountCredential(await harness(event).loadProductionCorrectionCredentialType(event), 'PIN')
    try {
      await vue.nextTick()
      assert.equal(h.state.resolvedType.value, 'PIN')
      assert.deepEqual(h.reads, ['leader'])
      assert.equal(boundInputAttrs(undefined)['data-production-report-correction-signature-password'], true)
    } finally { h.close() }
  }
})

function openHarness(event, query) {
  const correctionVisible = vue.ref(true)
  const correctionCredentialType = vue.ref('PIN')
  const opened = [], errors = []
  let epoch = 0
  const context = { requireWritableHandoff: () => true, correctionSubmitting: vue.ref(false),
    correctionVisible, correctionCredentialType,
    correctionGuard: { invalidate() { epoch++ }, capture: () => { const current = epoch; return () => current === epoch } },
    requirePositiveNumber: value => value, isPqcSubmissionRow: () => false,
    canCorrectSubmission: () => true, getTeamLeaderSubmissionDetail: async id => ({ ...event, id }),
    resolveCurrentLeaderType: () => 'PRODUCTION',
    loadProductionCorrectionCredentialType: harness(event, true, query).loadProductionCorrectionCredentialType,
    openProductionCorrection: async (...args) => { opened.push(args); correctionVisible.value = true },
    ElMessage: { error: value => errors.push(value) }, resolveErrorMessage: error => error.message }
  const openCorrection = evaluate(declarations(['openCorrection']), context, 'openCorrection')
  return { openCorrection, correctionVisible, correctionCredentialType, opened, errors }
}

test('整改打开前查询原员工方式，查询失败不会打开弹框或读取组长方式', async () => {
  const event = report()
  const h = openHarness(event, async () => { throw new Error('原员工签名方式查询失败') })
  await h.openCorrection(event)
  assert.equal(h.correctionVisible.value, false)
  assert.equal(h.correctionCredentialType.value, undefined)
  assert.deepEqual(h.opened, [])
  assert.deepEqual(h.errors, ['原员工签名方式查询失败'])
})

test('成功查询后显式绑定原员工方式，普通和临时员工更正无需该查询', async () => {
  for (const [event, expected] of [[report(), 'PASSWORD'], [report('MES_EMPLOYEE_PROFILE'), undefined],
    [report('SYSTEM_USER', 'APPROVED'), undefined]]) {
    const reads = []
    const h = openHarness(event, async id => { reads.push(id); return { credentialType: 'PASSWORD' } })
    await h.openCorrection(event)
    assert.equal(h.correctionVisible.value, true)
    assert.equal(h.correctionCredentialType.value, expected)
    assert.equal(h.opened.length, 1)
    assert.deepEqual(reads, expected ? [600] : [])
    assert.deepEqual(h.errors, [])
  }
})

test('非法查询结果保持失败，不把缺失签名方式交给登录人设置查询', async () => {
  const h = openHarness(report(), async () => ({}))
  await h.openCorrection(report())
  assert.equal(h.correctionVisible.value, false)
  assert.equal(h.opened.length, 0)
  assert.match(h.errors[0], /原员工电子签名方式无效/)
})

test('普通详情入口不依赖更正签名方式，一线签名查询及运行范围不再出现在整改绑定中', () => {
  const detail = declarations(['openDetail'])
  assert.doesNotMatch(detail, /getProductionReportCorrectionSignatureSettings|loadProductionCorrectionCredentialType/)
  assert.doesNotMatch(inputAttrs.exp.content, /frontlineScope|employeeScope/)
  assert.equal(boundInputAttrs('PASSWORD').credentialType, 'PASSWORD')
  const api = read('../src/api/mes/pro/processpool/eventRevision.ts')
  assert.match(api, /production-report-correction-signature-settings/)
  assert.match(api, /params: \{ eventId \}/)
})

test('旧员工签名方式查询晚返回时不能覆盖新整改弹框', async () => {
  let resolveOld
  const pending = new Promise(resolve => { resolveOld = resolve })
  const h = openHarness(report(), async id => id === 600 ? pending : { credentialType: 'PIN' })
  const old = h.openCorrection(report())
  await vue.nextTick()
  await h.openCorrection({ ...report(), id: 601 })
  assert.equal(h.correctionCredentialType.value, 'PIN')
  resolveOld({ credentialType: 'PASSWORD' })
  await old
  assert.equal(h.correctionCredentialType.value, 'PIN')
  assert.equal(h.opened.length, 1)
  assert.equal(h.opened[0][0].id, 601)
})

test('普通生产详情在签名方式查询不可用时仍独立打开', async () => {
  const detailVisible = vue.ref(false)
  const reads = []
  const openDetail = evaluate(declarations(['openDetail']), {
    requirePositiveNumber: value => value,
    activeLeaderTab: vue.ref('PRODUCTION'), showPqcModuleTabs: vue.ref(false),
    detailVisible, loadSubmissionDetail: async id => { reads.push(id) },
    getProductionReportCorrectionSignatureSettings: async () => { throw new Error('不应查询') }
  }, 'openDetail')
  await openDetail(report())
  assert.equal(detailVisible.value, true)
  assert.deepEqual(reads, [600])
})
