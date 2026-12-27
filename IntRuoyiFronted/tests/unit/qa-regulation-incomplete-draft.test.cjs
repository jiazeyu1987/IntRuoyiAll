const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const { computed, ref, reactive } = require('vue')
const load = require('../helpers/load-source-module.cjs')
const base = 'src/views/mes/pro/processpool/'
const inspection = load(base + 'qaRegulationItemInspection.ts')
const missing = load(base + 'qaRegulationMissingFields.ts', { '@/utils/qcSampling': load('src/utils/qcSampling.ts') })
const page = fs.readFileSync(base + 'QaRegulationPage.vue', 'utf8')
const script = parse(page).descriptor.scriptSetup.content
const ast = ts.createSourceFile('qa.ts', script, ts.ScriptTarget.Latest, true)
const names = ['addQaRegulationItem', 'flattenQaRegulationProcesses', 'resolveRequiredText',
  'buildQaRegulationSaveItem', 'groupQaRegulationItems', 'buildQaRegulationProcesses',
  'buildQaRegulationSavePayload', 'qaMissingFields', 'locateQaMissingField',
  'qaRegulationPublishChecks', 'qaPublishBlockers', 'runQaPublishPrecheck']
const statements = ast.statements.filter(s => ts.isVariableStatement(s) &&
  s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
assert.equal(statements.length, names.length)
const code = ts.transpileModule(statements.map(s => s.getText(ast)).join('\n'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText

function editor() {
  const warnings = []
  const context = {
    ...inspection, ...missing, computed, qaRevealRequiredColumns: ref(false), qaRegulationItems: ref([]), qaItemsQuery: { pageSize: 1, pageNo: 1 },
    qaRegulationDraft: reactive({ dccProjectCodeId: '9007199254740993', regulationCode: 'QA', regulationName: '检验',
      lifecycleStatus: 'DRAFT', versionNo: 'A/1', finalInspectionNotApplicableReason: '' }),
    resolveDccProjectId: String, resolveQaRegulationDraftVersionNoForSave: () => 'A/1',
    qaActiveTab: ref('overview'), qaEquipmentAutoSaving: ref(false), qaEquipmentDirtyRows: new Set(),
    qaRegulationPublishing: ref(false), qaInspectionTypeRules: reactive([
      { key: 'FIRST', inspectionType: 'FIRST', required: true },
      { key: 'PATROL', inspectionType: 'PATROL', required: true },
      { key: 'FINAL', inspectionType: 'FINAL', required: false }
    ]),
    commonRegulationBindingRows: ref([]), commonRegulationBindingLoading: ref(false),
    commonRegulationBindingLoadError: ref(''), commonRegulationVersionOptionsLoading: ref(false),
    commonRegulationVersionOptionsLoadError: ref(''), qaCurrentConfigurationLoading: ref(false),
    qaCurrentConfigurationLoadError: ref(''), ElMessage: { warning: text => warnings.push(text) }
  }
  const actions = new Function(...Object.keys(context), code + `\nreturn {${names.join(',')}}`)(...Object.values(context))
  return { ...actions, ...context, warnings }
}

test('new project saves real identity only; no invented type, decision, stage, sampling or final evidence', async () => {
  const h = editor()
  h.addQaRegulationItem()
  assert.throws(() => h.buildQaRegulationSavePayload(true), /工序编码/)
  Object.assign(h.qaRegulationItems.value[0], { processCode: 'A', processName: '装配', itemCode: 'A-1', itemName: '外观' })
  const payload = JSON.parse(JSON.stringify(h.buildQaRegulationSavePayload(true)))
  assert.equal(payload.expectedDraftRevision, 0)
  assert.equal(payload.dccProjectCodeId, '9007199254740993')
  assert.equal(payload.finalInspectionNotApplicableReason, undefined)
  assert.deepEqual(payload.processes[0].items[0], { itemSort: 1, itemCode: 'A-1', itemName: '外观', applicableInspectionTypes: [] })
  h.qaRegulationItems.value = h.flattenQaRegulationProcesses(payload.processes)
  assert.deepEqual(h.qaMissingFields.value.map(f => f.field), ['finalInspectionNotApplicableReason', 'standardText',
    'samplingPlanText', 'inspectionMethod', 'inspectionTool', 'resultType', 'critical', 'applicableInspectionTypes',
    'inspectionTypeCoverage.FIRST', 'inspectionTypeCoverage.PATROL'])
  assert.equal(h.qaRegulationItems.value[0].critical, undefined)
  await h.runQaPublishPrecheck()
  assert.match(h.warnings[0], /10 项待补/)
  assert.match(page, /qaRegulationSaving \|\| qaPublishBlockers.length > 0/)
  assert.match(page, /buildQaRegulationSavePayload\(true\)/)
})

function completeRow(itemCode, types, processCode = 'WASH', processName = '清洗') {
  return { processCode, processName, sort: 1, items: [{ itemSort: 1, itemCode, itemName: '外观',
    standardText: '表面清洁', samplingPlanText: '按规程抽样', inspectionMethod: '目视检查', inspectionTool: '目测',
    resultType: 'BOOLEAN', critical: false, applicableInspectionTypes: types,
    firstInspectionQuantity: 3, inspectionLevel: 'I', aql: 0.4 }] }
}

test('a first-only draft can be saved while precheck names the missing patrol type and current process', async () => {
  const h = editor()
  h.qaRegulationDraft.finalInspectionNotApplicableReason = '本产品不适用末检'
  h.qaRegulationItems.value = h.flattenQaRegulationProcesses([completeRow('WASH-01', ['FIRST'])])
  assert.deepEqual(h.buildQaRegulationSavePayload(true).processes[0].items[0].applicableInspectionTypes, ['FIRST'])
  assert.deepEqual(h.qaMissingFields.value.map(issue => issue.field), ['inspectionTypeCoverage.PATROL'])
  assert.match(h.qaMissingFields.value[0].detail, /巡检（PATROL）[\s\S]*清洗（WASH）/)
  await h.runQaPublishPrecheck()
  assert.match(h.warnings[0], /巡检（PATROL）[\s\S]*清洗（WASH）/)
  assert.equal(h.qaRegulationPublishing.value, false)
  assert.equal(h.qaPublishBlockers.value.length, 1)
  Object.assign(h.qaRegulationItems.value[0], { patrolInspectionEnabled: true })
  assert.deepEqual(h.qaMissingFields.value, [])
  assert.deepEqual(h.qaPublishBlockers.value, [])
})

test('type coverage applies to the complete regulation and preserves process-specific inspection stages', () => {
  const h = editor()
  h.qaRegulationDraft.finalInspectionNotApplicableReason = '本产品不适用末检'
  h.qaRegulationItems.value = h.flattenQaRegulationProcesses([
    completeRow('WASH-01', ['FIRST']), completeRow('PACK-01', ['PATROL'], 'PACK', '包装')
  ])
  assert.deepEqual(h.qaMissingFields.value, [])
  assert.deepEqual(h.qaPublishBlockers.value, [])
  h.qaInspectionTypeRules[1].required = false
  assert.match(h.qaMissingFields.value[0].detail, /包装（PACK）[\s\S]*巡检（PATROL）[\s\S]*未启用/)
})

test('conditional fields are independent, including zero lower limit, false critical and missing quantities', () => {
  const h = editor()
  h.qaRegulationItems.value = h.flattenQaRegulationProcesses([{ processCode: 'P', processName: '工序', sort: 1,
    items: ['A', 'B'].map((itemCode, i) => ({ itemSort: i + 1, itemName: '压力', itemCode, critical: false,
      standardText: '标准', samplingPlanText: '原文', inspectionMethod: '测量', inspectionTool: '仪器',
      resultType: 'NUMERIC', standardLowerLimit: 0, standardUpperLimit: i ? undefined : 10,
      applicableInspectionTypes: i ? ['FIRST', 'PATROL', 'FINAL'] : ['FINAL'], finalInspectionQuantity: i ? undefined : 2 })) }])
  assert.deepEqual(h.qaMissingFields.value.map(f => f.field),
    ['standardUpperLimit', 'firstInspectionQuantity', 'inspectionLevel', 'aql', 'finalInspectionQuantity'])
  assert.ok(h.qaMissingFields.value.every(f => f.detail.includes('第 2 行') && f.itemCode === 'B'))
  h.locateQaMissingField(h.qaMissingFields.value[0].rowIndex)
  assert.equal(h.qaActiveTab.value, 'items')
  assert.equal(h.qaRevealRequiredColumns.value, true)
  assert.equal(h.qaItemsQuery.pageNo, 2)
  Object.assign(h.qaRegulationDraft, { loadedVersionNo: 'A/1', draftRevision: 5 })
  const draft = h.buildQaRegulationSavePayload(true)
  assert.equal(draft.expectedDraftRevision, 5)
  assert.deepEqual(draft.processes[0].items[1].applicableInspectionTypes, ['FIRST', 'PATROL', 'FINAL'])
  assert.equal(draft.processes[0].items[1].firstInspectionQuantity, undefined)
  assert.throws(() => h.buildQaRegulationSavePayload(), /首检数量/)
  Object.assign(h.qaRegulationItems.value[1], { upperLimit: 10, firstInspectionQuantity: 1,
    inspectionLevel: 'I', aql: 0.4, finalInspectionQuantity: 2 })
  assert.deepEqual(h.qaPublishBlockers.value, [])
  const item = h.buildQaRegulationSavePayload().processes[0].items[1]
  assert.equal(item.standardLowerLimit, 0)
  assert.equal(item.critical, false)
  assert.equal(item.aql, 0.4)
})
