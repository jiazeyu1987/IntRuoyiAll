const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const transpile = source => ts.transpileModule(source, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
const idModule = { exports: {} }
vm.runInNewContext(transpile(fs.readFileSync('src/utils/routeQueryId.ts', 'utf8')), idModule)
const source = parse(fs.readFileSync('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue', 'utf8')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('workbench.ts', source, ts.ScriptTarget.Latest, true)
const names = ['findActiveOrderCandidateById', 'findActiveOrderCandidateByCode', 'handleActiveOrderCandidateClear', 'handleActiveOrderCandidateChange', 'requireSelectedActiveOrderCandidateWorkOrderId']
const body = names.map(name => {
  const statement = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === name))
  assert.ok(statement, name)
  return statement.getText(ast)
}).join('\n')
function setup() {
  const candidates = ['2118683660918222848', '2118683660918222849'].map((workOrderId, i) => ({ workOrderId, workOrderCode: 'WO-' + i, eligible: true }))
  const h = { parsePositiveRouteQueryId: idModule.exports.parsePositiveRouteQueryId,
    activeOrderCandidateOptions: { value: candidates }, activeOrderForm: {},
    activeOrderSelectedCandidate: {}, activeOrderCandidateKeyword: { value: '' }, activeOrderCandidateError: { value: '' },
    resolveActiveOrderCandidateByKeyword: async () => candidates.find(c => c.workOrderCode === h.activeOrderCandidateKeyword.value) }
  vm.runInNewContext(transpile(body) + '\nglobalThis.select = handleActiveOrderCandidateChange; globalThis.requireId = requireSelectedActiveOrderCandidateWorkOrderId;', h)
  return h
}
test('adjacent long candidate IDs remain distinct and are transmitted exactly', async () => {
  const h = setup()
  for (const candidate of h.activeOrderCandidateOptions.value) {
    h.select(candidate.workOrderId)
    assert.equal(h.activeOrderSelectedCandidate.value, candidate)
    const id = await h.requireId()
    assert.equal(id, candidate.workOrderId)
    assert.equal(JSON.stringify({ workOrderId: id }), `{"workOrderId":"${candidate.workOrderId}"}`)
  }
})
test('small numeric candidates still select through the same path', async () => {
  const h = setup()
  h.activeOrderCandidateOptions.value = [{ workOrderId: 12, workOrderCode: 'WO-12', eligible: true }]
  h.select(12)
  assert.equal(await h.requireId(), '12')
})
test('unknown or invalid selection clears the previous candidate', async () => {
  const h = setup()
  for (const invalid of ['0', '-1', 'abc', '2e18', '2118683660918222800']) {
    h.select('2118683660918222848')
    h.select(invalid)
    assert.equal(h.activeOrderSelectedCandidate.value, undefined)
    assert.equal(h.activeOrderForm.workOrderId, undefined)
  }
})
test('an ineligible candidate cannot be submitted', async () => {
  const h = setup()
  h.activeOrderCandidateOptions.value[0].eligible = false
  h.activeOrderCandidateOptions.value[0].ineligibleReason = '订单已关闭'
  h.select('2118683660918222848')
  await assert.rejects(h.requireId(), /订单已关闭/)
})

function submission() {
  const h = setup()
  const { shallowRef, watch } = require('vue')
  const requests = [], errors = []
  Object.assign(h, {
    activeOrderSelectedCandidate: shallowRef(), activeOrderMaterialSelections: shallowRef({}), watch,
    activeOrderErpSyncing: { value: false }, activeOrderTestResetSubmitting: { value: false },
    maintenanceSubmitting: { value: false }, activeOrderAddDialogVisible: { value: true }, activeOrderQuery: {},
    requireWritableHandoff: () => true, approvalInvalidation: { captureHandoffSourceSuccess() {}, publishEdhrSuccess() {} },
    addTeamLeaderActiveOrder: async (req) => {
      requests.push(JSON.parse(JSON.stringify(req)))
      return { action: 'ADD', activeOrderId: 112 }
    },
    ElMessage: { success() {}, error: text => errors.push(text) }, resolveErrorMessage: error => error.message,
    resetActiveOrderForm() {}, loadActiveOrders() {}, requirePositiveNumber: n => assert.ok(n > 0)
  })
  const submit = ast.statements.filter(s => /^(watch\(activeOrderSelectedCandidate,|const (submitAddActiveOrder|activeOrderCommitSuccessMessage) =)/.test(s.getText(ast)))
  assert.equal(submit.length, 3)
  vm.runInNewContext(transpile(submit.map(s => s.getText(ast)).join('\n')) + '\nglobalThis.submit = submitAddActiveOrder;', h)
  const input = '101:202:inputMaterialGroups:1', output = '101:202:outputMaterialGroups:0'
  const left = '2118683660918222848', right = '2118683660918222849'
  for (const row of h.activeOrderCandidateOptions.value) row.materialChoices = [
    { key: input, label: '切割 · 输入物料第2组', options: { [left]: 'A', [right]: 'B' } },
    { key: output, label: '切割 · 输出物料第1组', options: { '101': 'C', '102': 'D' } }
  ]
  h.select(h.activeOrderCandidateOptions.value[0].workOrderId)
  return { h, requests, errors, input, output, right }
}

test('组长加入订单时输入输出必须逐组选，漏选或跨组选择时不发请求，长编号原样提交', async () => {
  const { h, requests, errors, input, output, right } = submission()
  h.activeOrderMaterialSelections.value[input] = right
  await h.submit()
  assert.match(errors[0], /输出物料第1组请选择/)
  h.activeOrderMaterialSelections.value[output] = right
  await h.submit()
  assert.match(errors[1], /输出物料第1组请选择/)
  assert.equal(requests.length, 0)
  h.activeOrderMaterialSelections.value[output] = '102'
  await h.submit()
  assert.deepEqual(requests, [{ workOrderId: '2118683660918222848', materialSelections: { [input]: right, [output]: '102' } }])
  assert.equal(errors.length, 2)
  assert.equal(h.maintenanceSubmitting.value, false)
})

test('切换同路线工单时清空上一单选择；无分组的老订单不要求手选', async () => {
  const { h, requests, errors, input, output, right } = submission()
  h.activeOrderMaterialSelections.value = { [input]: right, [output]: '101' }
  const next = h.activeOrderCandidateOptions.value[1]
  h.select(next.workOrderId)
  await h.submit()
  assert.match(errors[0], /输入物料第2组请选择/)
  assert.equal(requests.length, 0)
  delete next.materialChoices
  await h.submit()
  assert.deepEqual(requests, [{ workOrderId: next.workOrderId, materialSelections: {} }])
  assert.equal(errors.length, 1)
})
