const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileTemplate } = require('vue/compiler-sfc')
const { displayDecimal } = require('../helpers/decimalDisplay.cjs')
const signatureTime = {}
Function('exports', ts.transpileModule(fs.readFileSync(path.resolve(__dirname,
  '../../src/components/SignatureCredentialInput/signatureTime.ts'), 'utf8'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText)(signatureTime)
function createSignature() {
  const session = signatureTime.createSignature()
  session.bind(() => signatureTime.signatureTimeFields({ value: '', validity: { valid: true } }, signatureTime.beijingNow()))
  return session
}
const filename = path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineReturnCorrectionPanel.vue')
const descriptor = parse(fs.readFileSync(filename, 'utf8')).descriptor
const feedbackDir = path.dirname(filename)
const leader = parse(fs.readFileSync(path.join(feedbackDir, 'FrontlineRejectedProduction.vue'), 'utf8')).descriptor
const parent = parse(fs.readFileSync(path.join(feedbackDir, 'FrontlineFixedTemplatePanel.vue'), 'utf8')).descriptor
const parentAst = ts.createSourceFile('parent.ts', parent.scriptSetup.content, ts.ScriptTarget.Latest, true)
const quantityCode = parentAst.statements.filter(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d =>
  ['ProductionQuantityInputError', 'assertProductionWholeQuantity', 'resolveProductionProgressQuantity', 'resolveReturnedMaterialProgress'].includes(d.name.getText(parentAst))
)).map(s => s.getText(parentAst)).join('\n')
const resolveProgress = Function('resolveErrorMessage', ts.transpileModule(quantityCode, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText + ';return resolveReturnedMaterialProgress')(error => error.message)
const row = { returnTaskId: '1900000000000000001', eventId: 176, activeOrderId: 413, rejectedReviewId: 91, expectedRevisionId: 0,
  workOrderCode: 'OWN-TEST', formName: '参数录入', rejectionReason: '参数需核对', rejectedAt: '2026-10-05' }
const production = { outputQuantity: 10, materialDetails: [], lossDetails: [],
  deviceParameterReadings: [{ deviceId: 663, parameterCode: 'COUNT', value: 2 }] }
const stateModule = { exports: {} }
const stateCode = ts.transpileModule(fs.readFileSync(path.resolve(__dirname, '../../src/store/modules/approvalCenterInvalidationState.ts'), 'utf8'),
  { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
Function('exports', 'module', stateCode)(stateModule.exports, stateModule)
function harness(mode = 'production', permissions = ['mes:pro-feedback:query']) {
  const ast = ts.createSourceFile('panel.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const body = ast.statements.filter(s => !ts.isImportDeclaration(s)).map(s => s.getText(ast)).join('\n')
  const reads = [], writes = [], emits = [], allowed = new Set(permissions)
  const session = Object.freeze({ key: 'test-session', tenantId: '1', loginUserId: '344' })
  const state = stateModule.exports.createApprovalInvalidationState()
  state.setSession(session.key)
  const approvalInvalidation = { contextKey: session.key, syncSession: () => session,
    isCurrent: key => key === session.key, captureEdhrSuccess: identity => state.capture(session, identity),
    publishEdhrSuccess: event => state.publish(event) }
  let detail = { row, production }
  let save = async request => { writes.push(request); return { eventId: 176, revisionId: 701,
    changes: [{ fieldName: '次数', beforeValue: '2', afterValue: '3' }] } }
  const context = { ...vue, defineProps: () => ({ mode, resolveProgress }), defineEmits: () => (...args) => emits.push(args),
    createSignature, displayDecimal,
    useApprovalCenterInvalidationStore: () => approvalInvalidation,
    useRouter: () => ({ currentRoute: vue.ref({ fullPath: '/test/frontline/' + mode }) }),
    onBeforeUnmount() {}, onDeactivated() {},
    defineExpose() {}, checkPermi: requested => requested.some(p => allowed.has(p)),
    listOwnReturns: async type => { reads.push(['list', type]); return [row] },
    getOwnReturnDetail: async (request, type) => { reads.push(['detail', request, type]); return detail },
    resubmitOwnProduction: request => save(request), resubmitOwnPqc: request => save(request) }
  const code = ts.transpileModule(body, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None } }).outputText
  const panel = Function(...Object.keys(context), `${code};return {open,openTask,choose,openSelected,resubmit,clearSensitive,visible,rows,draft,reason,password,errorText,result,busy,newLossReasonIds,productionLossTotal,resetCorrection};`)(...Object.values(context))
  return { panel, reads, writes, emits, setDetail: value => { detail = value }, setSave: fn => { save = fn } }
}
test('生产页仅对撤回批准自动打开更正，原退回通知仍显示原驳回信息', () => {
  const compiled = compileTemplate({ source: descriptor.template.content, filename, id: 'own-return' })
  assert.deepEqual(compiled.errors, [])
  const walk = node => [node, ...(node.children || []).flatMap(walk)]
  assert.deepEqual(compileTemplate({ source: leader.template.content, filename, id: 'leader-return' }).errors, [])
  assert.doesNotMatch(parent.template.content + leader.template.content, /返回普通填报|选择驳回报工|驳回待整改|驳回待修改|data-frontline-own-return-entry/)
  assert.doesNotMatch(descriptor.template.content, /进入对应工序|本人退回待修改/)
  assert.match(parent.scriptSetup.content, /watch\(\(\) => currentOwnReturn.value\?\.returnTaskId, openCurrentOwnReturn/)
  assert.match(parent.scriptSetup.content, /openSelected\(row\)/)
  for (const view of [descriptor, leader]) {
    assert.doesNotMatch(view.template.content, /查看详情|驳回详情|return-rejection-detail/)
    assert.match(view.template.content, /撤回原因/)
    assert.match(view.template.content, /撤回人/)
    assert.match(view.template.content, /formatDateTimeValue/)
  }
  assert.match(descriptor.template.content, /approvalWithdrawn \? '撤回原因' : '驳回原因'/)
  assert.match(descriptor.template.content, /approvalWithdrawn \? '撤回人' : '驳回人'/)
  assert.doesNotMatch(leader.template.content, /报工已驳回/)
  assert.ok(walk(parent.template.ast).some(n => n.type === 1 && n.props.some(p => p.type === 6 && p.name === 'data-production-fullscreen-toggle')))
})
test('production home action retains readable 18px text after the actual stage scaling', () => {
  const ast = ts.createSourceFile('parent.ts', parent.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const declaration = ast.statements.filter(ts.isVariableStatement).flatMap(s => [...s.declarationList.declarations])
    .find(d => d.name.getText(ast) === 'productionStageStyle')
  assert.ok(declaration)
  const scale = vue.ref(1)
  const actualStyle = Function('computed', 'productionViewportScale', 'PRODUCTION_CANVAS_WIDTH', 'PRODUCTION_CANVAS_HEIGHT', 'productionCanvasHeight',
    `return ${declaration.initializer.getText(ast)}`)(vue.computed, scale, 1920, 1080, vue.ref(1080))
  assert.match(fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/feedback/frontlineFixedTemplate.scss'), 'utf8'), /\.frontline-production-stage \.frontline-return-actions > button\s*\{\s*font-size:\s*var\(--frontline-production-return-action-font-size\)/)
  for (const value of [1, 0.5, 0.7]) {
    scale.value = value
    assert.ok(Math.abs(parseFloat(actualStyle.value['--frontline-production-return-action-font-size']) * value - 18) < 0.001)
  }
})
test('unauthorized handler cannot load return tasks or submit a correction', async () => {
  const h = harness('production', []); await h.panel.open(); await h.panel.resubmit()
  assert.deepEqual(h.reads, []); assert.deepEqual(h.writes, []); assert.equal(h.panel.visible.value, false)
  assert.match(h.panel.errorText.value, /权限/)
})
test('已匹配的本人退回直接带出原值，拒绝工序不一致的详情', async () => {
  const h = harness(); await h.panel.openSelected(row)
  assert.equal(h.panel.visible.value, true)
  assert.equal(h.panel.draft.value.production.outputQuantity, 10)
  assert.deepEqual(h.reads.map(r => r[0]), ['detail'])
  h.setDetail({ row: { ...row, routeProcessId: 42 }, production })
  await h.panel.openSelected(row)
  assert.equal(h.panel.draft.value, undefined)
  assert.match(h.panel.errorText.value, /轮次/)
})
test('own production changes an actual parameter, retaining quantity, original event and exact rejected round', async () => {
  const h = harness(); await h.panel.open(); await h.panel.choose(row)
  h.panel.draft.value.production.deviceParameterReadings[0].value = 3
  h.panel.reason.value = '核对设备记录'; h.panel.password.value = 'test-only-signature'
  await h.panel.resubmit()
  assert.equal(h.writes.length, 1)
  assert.deepEqual(h.writes[0], { activeOrderId: 413, rejectedReviewId: 91, expectedRevisionId: 0,
    correction: { eventId: 176, outputQuantity: 10, materialDetails: [], lossDetails: [],
      deviceParameterReadings: [{ deviceId: 663, parameterCode: 'COUNT', value: 3 }],
      changeReason: '核对设备记录', signaturePassword: 'test-only-signature' } })
  assert.equal(h.panel.password.value, ''); assert.equal(h.panel.visible.value, false)
  assert.equal(h.panel.result.value, undefined); assert.equal(h.panel.draft.value, undefined)
  assert.equal(h.emits[0][1].revisionId, 701)
  assert.equal(h.emits[0][0], 'corrected'); assert.equal(h.writes[0].correction.actorUserId, undefined)
})
test('unchanged form is blocked even with a new reason and password', async () => {
  const h = harness(); await h.panel.open(); await h.panel.choose(row)
  h.panel.reason.value = '只改理由'; h.panel.password.value = 'test-only-signature'; await h.panel.resubmit()
  assert.equal(h.writes.length, 0); assert.match(h.panel.errorText.value, /业务值/)
})
test('stale detail cannot replace the selected cycle and submit another round', async () => {
  const h = harness(); h.setDetail({ row: { ...row, activeOrderId: 412 }, production })
  await h.panel.open(); await h.panel.choose(row); assert.equal(h.panel.draft.value, undefined); assert.match(h.panel.errorText.value, /轮次/)
})
test('PQC sends legal measurement changes with frozen sample quantity and equipment', async () => {
  const h = harness('pqc'); h.setDetail({ row, pqc: { actualInspectionQuantity: 2, scrapQuantity: 0,
    items: [{ itemCode: 'QA-1', itemName: '尺寸', resultType: 'NUMERIC', lowerLimit: 1, upperLimit: 5,
      selectedEquipmentId: 663, selectedEquipmentNumber: 'EQ-1', sampleValues: ['2', '2'] }] } })
  await h.panel.open(); await h.panel.choose(row); h.panel.draft.value.pqc.items[0].sampleValues[0] = '3'
  h.panel.reason.value = '核对量测'; h.panel.password.value = 'test-only-signature'; await h.panel.resubmit()
  assert.equal(h.writes[0].correction.actualInspectionQuantity, 2)
  assert.deepEqual(h.writes[0].correction.itemResults, [{ itemCode: 'QA-1', selectedEquipmentId: 663,
    selectedEquipmentNumber: 'EQ-1', sampleValues: ['3', '2'] }])
  assert.equal(h.writes[0].correction.afterPayload, undefined)
})
test('server rejection preserves the form, shows the failure and clears signature password', async () => {
  const h = harness(); await h.panel.open(); await h.panel.choose(row); h.panel.draft.value.production.deviceParameterReadings[0].value = 3
  h.panel.reason.value = '核对记录'; h.panel.password.value = 'test-only-signature'
  h.setSave(async () => { throw Error('已非当前退回轮次') }); await h.panel.resubmit()
  assert.match(h.panel.errorText.value, /已非当前退回轮次/); assert.equal(h.panel.password.value, '')
  assert.equal(h.panel.result.value, undefined); assert.equal(h.panel.draft.value.production.deviceParameterReadings[0].value, 3)
})
test('pending correction rejects duplicate clicks and keeps the original request immutable', async () => {
  const h = harness(); await h.panel.open(); await h.panel.choose(row); h.panel.draft.value.production.deviceParameterReadings[0].value = 3
  h.panel.reason.value = '核对记录'; h.panel.password.value = 'test-only-signature'
  let resolve; h.setSave(request => { h.writes.push(request); return new Promise(r => { resolve = r }) })
  const pending = h.panel.resubmit(); await h.panel.resubmit(); assert.equal(h.writes.length, 1)
  h.panel.draft.value.production.deviceParameterReadings[0].value = 4
  assert.equal(h.writes[0].correction.deviceParameterReadings[0].value, 3)
  resolve({ eventId: 176, revisionId: 701, changes: [{ fieldName: '次数', beforeValue: '2', afterValue: '3' }] })
  await pending; assert.equal(h.panel.busy.value, false); assert.equal(h.panel.password.value, '')
})
test('all dialog close paths clear the signature password through the actual closed handler', () => {
  const h = harness(); h.panel.password.value = 'test-only-signature'
  const dialog = descriptor.template.ast.children.find(n => n.type === 1 && n.tag === 'el-dialog')
  assert.ok(dialog.props.some(p => p.type === 7 && p.name === 'on' && p.arg.content === 'closed' && p.exp.content === 'clearSensitive'))
  h.panel.clearSensitive(); assert.equal(h.panel.password.value, '')
})
const returnQuery = { returnTaskId: row.returnTaskId, handoffTaskId: row.returnTaskId,
  activeOrderId: '413', eventId: '176', rejectedReviewId: '91', roundId: '91', handoffType: 'PRODUCTION_RETURN' }
test('notification opens only the exact own pending task without rounding a Snowflake ID', async () => {
  const h = harness(); await h.panel.openTask(returnQuery)
  assert.equal(h.panel.draft.value.row.returnTaskId, '1900000000000000001')
  assert.deepEqual(h.reads.map(r => r[0]), ['list', 'detail']); assert.equal(h.writes.length, 0)
})
test('old, foreign or mismatched notification context cannot guess an event detail', async () => {
  for (const query of [
    { ...returnQuery, returnTaskId: '1900000000000000002', handoffTaskId: '1900000000000000002' },
    { ...returnQuery, activeOrderId: '412' },
    { ...returnQuery, rejectedReviewId: '90', roundId: '90' },
    { ...returnQuery, eventId: '177' },
    { ...returnQuery, handoffTaskId: '1900000000000000002' },
    { ...returnQuery, handoffType: 'PQC_RETURN' },
    { ...returnQuery, returnTaskId: ['1900000000000000001', '1900000000000000002'] },
    { ...returnQuery, returnTaskId: Number(row.returnTaskId) }
  ]) {
    const h = harness(); await h.panel.openTask(query)
    assert.equal(h.panel.draft.value, undefined); assert.match(h.panel.errorText.value, /失效|无效/)
    assert.deepEqual(h.reads.map(r => r[0]), ['list']); assert.equal(h.writes.length, 0)
  }
})
test('a replaced pending task cannot overwrite the selected original task during detail read', async () => {
  const h = harness(); h.setDetail({ row: { ...row, returnTaskId: '1900000000000000002' }, production })
  await h.panel.openTask(returnQuery)
  assert.equal(h.panel.draft.value, undefined); assert.match(h.panel.errorText.value, /轮次/)
  assert.equal(h.writes.length, 0)
})

const outputs = [
  { materialId: '71', outputQuantity: 11, lossQuantity: 0, lossDetails: [], deviceParameterReadings: [] },
  { materialId: '72', outputQuantity: 0, lossQuantity: 0, lossDetails: [], deviceParameterReadings: [] }
]
const factors = { 72: 1, 71: 2 }
const names = { 71: { name: '弹簧' }, 72: { name: '杠杆' } }

test('班长与本人退回：原物料含零产出都显示红框，不再出现额外产品行；无物料保留产品报工', async () => {
  const { renderToString } = require('vue/server-renderer')
  for (const own of [false, true]) {
    const template = (own ? descriptor : leader).template.content
    const start = template.indexOf(own ? '<section class="return-data-card return-product-card"' : '<section class="card product"')
    assert.ok(start >= 0)
    const render = vue.compile(template.slice(start, template.indexOf('</section>', start) + '</section>'.length))
    for (const hasMaterials of [true, false]) {
      const materials = hasMaterials ? outputs.map(item => ({ ...item, name: names[item.materialId].name })) : []
      const fields = { outputQuantity: 5, materials, materialDetails: materials }
      const app = vue.createSSRApp({ render, setup: () => ({
        displayDecimal,
        draft: own ? { production: fields, row } : fields, product: '球囊扩张压力泵', quantity: '122',
        contextForDraft: { productName: '球囊扩张压力泵' }, outputQuantityRejected: true,
        materialProgress: hasMaterials ? resolveProgress(materials, factors) : undefined,
        materialLabel: id => names[id].name
      }) })
      app.component('Icon', () => null)
      app.component('MaterialCodeLink', () => null)
      const html = await renderToString(app)
      if (hasMaterials) {
        assert.doesNotMatch(html, /球囊扩张压力泵|产品名称|请核对报工数量/)
        assert.equal(html.split(own ? 'return-product-row is-rejected' : 'product-grid attention').length - 1, 2)
        assert.match(html, /弹簧产出数量" value="11"/)
        assert.match(html, /杠杆产出数量" value="0"/)
        assert.match(html, /请核对产出数量/)
      } else {
        assert.match(html, /球囊扩张压力泵/)
        assert.match(html, /请核对报工数量/)
        assert.doesNotMatch(html, /产出数量/)
      }
    }
  }
})

test('本人退回粗洗：原损耗为零，补录弹簧损耗必须选原因，失败重试只计一次', async () => {
  const h = harness()
  const reasonId = '2121333283992751767'
  const source = { row, production: { ...production, outputQuantity: 17,
    materialDetails: outputs.map(item => ({ ...item, outputQuantity: 17 })) },
    productionDisplayNames: { materials: names }, outputMaterialFactors: { 71: 1, 72: 1 },
    newMaterialLossReasons: [{ reasonId, reasonName: '划伤' }, { reasonId: -1, reasonName: '其他损耗' }] }
  h.setDetail(source)
  await h.panel.openSelected(row)
  const draft = h.panel.draft.value.production
  draft.materialDetails[0].lossQuantity = 1
  assert.equal(h.panel.productionLossTotal.value, 1)
  h.panel.reason.value = '补录弹簧损耗'
  h.panel.password.value = 'test-only-signature'
  await h.panel.resubmit()
  assert.equal(h.writes.length, 0)
  assert.match(h.panel.errorText.value, /弹簧.*选择新增损耗原因/)
  h.panel.newLossReasonIds.value['71'] = reasonId
  const attempts = []
  h.setSave(async request => { attempts.push(request); throw Error('签名未通过') })
  for (let i = 0; i < 2; i++) {
    h.panel.password.value = 'test-only-signature'
    await h.panel.resubmit()
    const saved = attempts[i].correction
    assert.deepEqual(saved.lossDetails, [{ reasonId, quantity: 1 }])
    assert.deepEqual(saved.materialDetails[0].lossDetails, saved.lossDetails)
    assert.deepEqual(saved.materialDetails[1].lossDetails, [])
    assert.equal(saved.outputQuantity, 17)
    assert.equal(saved.newMaterialLossReasons, undefined)
    assert.equal(h.panel.password.value, '')
    assert.deepEqual(draft.lossDetails, [])
  }
  assert.equal(source.production.materialDetails[0].lossQuantity, 0)
  h.panel.resetCorrection()
  assert.deepEqual(h.panel.newLossReasonIds.value, {})
  assert.equal(h.panel.productionLossTotal.value, 0)
})

test('两种物料补录相同原因，报工合计合并，物料分别记录', async () => {
  const h = harness()
  h.setDetail({ row, production: { ...production, materialDetails: outputs }, outputMaterialFactors: factors,
    newMaterialLossReasons: [{ reasonId: -1, reasonName: '其他损耗' }] })
  await h.panel.openSelected(row)
  h.panel.draft.value.production.materialDetails[0].lossQuantity = 1
  h.panel.draft.value.production.materialDetails[1].lossQuantity = 2
  h.panel.newLossReasonIds.value = { 71: -1, 72: -1 }
  h.panel.reason.value = '补录物料损耗'; h.panel.password.value = 'test-only-signature'
  await h.panel.resubmit()
  assert.equal(h.writes.length, 1, h.panel.errorText.value)
  assert.deepEqual(h.writes[0].correction.lossDetails, [{ reasonId: -1, quantity: 3 }])
  assert.deepEqual(h.writes[0].correction.materialDetails.map(row => row.lossDetails[0].quantity), [1, 2])
})

test('本人更正物料时使用原快照系数重算进度，不把系数写回签名字段', async () => {
  const h = harness()
  h.setDetail({ row, production: { ...production, outputQuantity: 5, materialDetails: outputs }, outputMaterialFactors: factors })
  await h.panel.open(); await h.panel.choose(row)
  h.panel.draft.value.production.materialDetails[0].outputQuantity = 14
  h.panel.reason.value = '核对产出'; h.panel.password.value = 'test-only-signature'
  await h.panel.resubmit()
  assert.equal(h.writes.length, 1, h.panel.errorText.value)
  const { correction } = h.writes[0]
  assert.deepEqual(correction.materialDetails.map(item => item.outputQuantity), [14, 0])
  assert.equal(correction.outputQuantity, 7)
  assert.equal(correction.outputMaterialFactors, undefined)
  assert.equal(outputs[0].outputQuantity, 11)
})

test('退回折算按物料编号取系数、向下取整后取最大值，配置缺失或数量错误不能提交', () => {
  assert.equal(resolveProgress(outputs, factors).quantity, 5)
  assert.equal(resolveProgress([outputs[0], { ...outputs[1], outputQuantity: 9 }], factors).quantity, 9)
  for (const invalid of [undefined, { 71: 2 }, { 71: 2, 72: 0 }, { 71: 2, 73: 1 }]) {
    assert.ok(resolveProgress(outputs, invalid).error)
  }
  for (const outputQuantity of ['', -1, 0, 1.5]) {
    assert.ok(resolveProgress([{ ...outputs[0], outputQuantity }, outputs[1]], factors).error)
  }
})

test('班长整改：撤销恢复原物料，签名差异与实际重提使用同一折算进度', async () => {
  const report = {}
  const code = ts.transpileModule(fs.readFileSync(path.join(feedbackDir, 'productionRejectedReport.ts'), 'utf8'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText
  Function('exports', 'require', code)(report, id => {
    if (id === '@/utils/formatTime') return require('./production-return-time.cjs')
    assert.equal(id, '@/utils/exactJavaLong')
    return { requireExactJavaLong: String }
  })
  const ast = ts.createSourceFile('leader.ts', leader.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const body = ast.statements.filter(s => !ts.isImportDeclaration(s)).map(s => s.getText(ast)).join('\n')
  const task = { id: '1', sourceId: 600, roundId: 700, taskType: 'PRODUCTION_REVIEW',
    sourceType: 'PROCESS_POOL_EVENT_REJECTED_REVIEW', status: 'TODO', activeOrderId: 10, workOrderId: 20, routeProcessId: 30 }
  const event = { id: 600, displayedRevisionId: 0, displayedPayloadHash: 'original', outputQuantity: 5,
    materialDetails: outputs.map(item => ({ ...item, materialName: names[item.materialId].name })) }
  const props = { scope: task, record: { task, event, snapshot: {} }, reasons: [], resolveProgress, materialFactors: factors }
  const writes = []
  const emitted = []
  const deps = { ...vue, ...report, defineProps: () => props, defineEmits: () => name => emitted.push(name), onBeforeUnmount() {},
    createSignature, displayDecimal,
    useApprovalCenterInvalidationStore: () => ({ captureHandoffSourceSuccess: () => ({ session: {} }),
      isCurrent: () => true, publishEdhrSuccess() {} }),
    handoffNavigationContext: async () => ({ current: true, processable: true, profileLeaderCorrection: true, task }),
    correctProcessPoolProductionReport: async request => {
      if (!writes.length) { writes.push(request); throw Error('签名未通过') }
      writes.push(request); return 123
    } }
  const setup = ts.transpileModule(body, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const panel = Function(...Object.keys(deps), setup + ';return {draft, differences, undo, dialog, reason, password, submit, error}')(...Object.values(deps))
  panel.draft.value.materials[0].outputQuantity = 16
  panel.undo()
  assert.deepEqual(emitted.splice(0), ['lock'])
  assert.deepEqual(panel.draft.value.materials.map(item => item.outputQuantity), [11, 0])
  panel.draft.value.materials[0].outputQuantity = 14
  assert.deepEqual(panel.differences.value, ['折算工序进度：5 → 7', '弹簧产出数量：11 → 14'])
  panel.dialog.value = 'sign'; panel.reason.value = '核对产出'; panel.password.value = 'test-only-signature'
  await panel.submit()
  assert.equal(panel.error.value, '签名未通过')
  assert.equal(panel.password.value, '')
  assert.equal(panel.draft.value.materials[0].outputQuantity, 14)
  assert.deepEqual(emitted, [])
  panel.password.value = 'test-only-signature'
  await panel.submit()
  assert.deepEqual(emitted, ['corrected'])
  assert.equal(writes.length, 2, panel.error.value)
  assert.equal(writes[1].eventId, 600)
  assert.equal(writes[1].expectedRejectedReviewId, '700')
  assert.equal(writes[0].outputQuantity, 7)
  assert.deepEqual(writes[0].materialDetails.map(item => item.outputQuantity), [14, 0])
})
