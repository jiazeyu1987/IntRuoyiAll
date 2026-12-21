const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const ts = require('typescript')
const { ref, reactive, computed, watch, nextTick } = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const load = require('../helpers/load-source-module.cjs')
const inspection = load('src/views/mes/pro/processpool/qaRegulationItemInspection.ts')
const filename = path.resolve(__dirname, '../../src/views/mes/pro/processpool/QaRegulationPage.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'), { filename })
const source = ts.createSourceFile('qa.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = [
  'qaContentSnapshot', 'resolveRequiredText', 'flattenQaRegulationProcesses',
  'buildQaRegulationSaveItem', 'groupQaRegulationItems', 'buildQaRegulationProcesses',
  'qaOrderVisible', 'qaOrderGroups', 'canEditLoadedQaDraft', 'canAdjustQaOrder', 'openQaOrderDialog',
  'moveQaOrderEntry', 'applyQaOrder', 'buildQaRegulationSavePayload'
]
const statements = source.statements.filter(s =>
  (ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(source)))) ||
  s.getText(source).startsWith('watch([qaRegulationItems, canAdjustQaOrder]')
)
assert.equal(statements.length, names.length + 1)
const code = ts.transpileModule(statements.map(s => s.getText(source)).join('\n'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText

function editor() {
  const allowed = ref(true)
  const warnings = []
  const context = {
    ...inspection, computed, ref, watch,
    selectedDccProjectCode: ref({ id: 10 }), selectedQaRegulationVersionId: ref(22),
    loadedQaVersionId: ref(22), selectedQaRegulationVersionStatus: ref('DRAFT'),
    qaRegulationDraft: reactive({ lifecycleStatus: 'DRAFT', dccProjectCodeId: 10, regulationCode: 'REG',
      regulationName: '检验规程', loadedVersionNo: 'B/2', versionNo: 'B/2', draftRevision: 8,
      finalInspectionNotApplicableReason: '仅首检、巡检' }),
    qaRegulationItems: ref([]), qaItemsQuery: { pageNo: 2, pageSize: 2 }, qaInspectionTypeRules: [],
    resolveDccProjectId: String, resolveQaRegulationDraftVersionNoForSave: () => 'B/2',
    commonRegulationBindingRows: ref([]), commonRegulationBindingLoading: ref(false),
    commonRegulationBindingLoadError: ref(''), commonRegulationVersionOptionsLoading: ref(false),
    commonRegulationVersionOptionsLoadError: ref(''), qaCurrentConfigurationLoading: ref(false),
    qaCurrentConfigurationLoadError: ref(''), qaRegulationVersionOptionsLoading: ref(false),
    qaRegulationVersionOptionsLoadError: ref(''), qaRegulationSaving: ref(false),
    qaRegulationPublishing: ref(false), qaRegulationResetting: ref(false), qaEquipmentAutoSaving: ref(false),
    hasPermission: keys => allowed.value && keys.includes('mes:qc-template:update'),
    resolveDccProjectCodeErrorMessage: error => error.message,
    ElMessage: { info() {}, warning: text => warnings.push(text) }
  }
  const actions = new Function(...Object.keys(context), code + `\nreturn {${names.join(',')}}`)(...Object.values(context))
  return { ...actions, ...context, allowed, warnings }
}

function item(itemSort, itemCode, itemName) {
  return { itemSort, itemCode, itemName, resultType: 'BOOLEAN', standardText: '标准-' + itemCode,
    applicableInspectionTypes: ['FIRST', 'PATROL'], firstInspectionQuantity: 5,
    inspectionLevel: 'II', aql: 0.65, inspectionTool: '器具', inspectionMethod: '方法',
    samplingPlanText: '抽检', sourceOriginalPage: 3, sourceOriginalItem: itemCode, failureRule: '隔离',
    equipmentOptions: [{ equipmentId: 7, equipmentNumber: itemCode }] }
}
function draft() {
  const h = editor()
  h.qaRegulationItems.value = h.flattenQaRegulationProcesses([
    { sort: 40, processCode: 'S', processName: '硅化Ⅰ', items: [item(1, 'S1', '外观')] },
    { sort: 10, processCode: 'A', processName: '组装Ⅱ', items: [item(4, 'A2', '外观'), item(2, 'A1', '无跳压')] },
    { sort: 20, processCode: 'B', processName: '光固', items: [item(1, 'B1', '外观')] }
  ])
  return h
}

test('调整顺序入口和弹窗通过 Vue 编译', () => {
  const id = 'qa-regulation-order'
  const script = compileScript(descriptor, { id })
  const result = compileTemplate({ source: descriptor.template.content, id, filename,
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(result.errors, [])
  for (const action of ['openQaOrderDialog', 'moveQaOrderEntry', 'applyQaOrder']) {
    assert.ok(result.code.includes(action))
  }
})

test('整组跨页移动、组内移动后保存并重新载入，只改变顺序，不替换设备编辑行', async () => {
  const h = draft()
  await nextTick()
  const original = [...h.qaRegulationItems.value]
  const snapshot = h.qaContentSnapshot()
  const before = h.buildQaRegulationSavePayload()
  h.openQaOrderDialog()
  const groups = h.qaOrderGroups.value
  h.moveQaOrderEntry(groups, 2, -1)
  h.moveQaOrderEntry(groups, 1, -1)
  h.moveQaOrderEntry(groups[1].items, 0, 1)
  assert.equal(h.qaContentSnapshot(), snapshot)
  h.applyQaOrder()
  assert.equal(h.qaOrderVisible.value, false)
  assert.equal(h.qaItemsQuery.pageNo, 1)
  assert.notEqual(h.qaContentSnapshot(), snapshot)
  const rows = h.qaRegulationItems.value
  assert.deepEqual(rows.map(r => [r.itemCode, r.processSort, r.itemSort]),
    [['S1', 1, 1], ['A2', 2, 1], ['A1', 2, 2], ['B1', 3, 1]])
  for (const row of rows) {
    assert.equal(row, original.find(r => r.itemCode === row.itemCode))
    assert.equal(row.equipmentOptions[0].equipmentNumber, row.itemCode)
  }
  const after = h.buildQaRegulationSavePayload()
  assert.equal(after.expectedDraftRevision, 8)
  assert.deepEqual(after.processes.map(p => [p.processCode, p.sort]), [['S', 1], ['A', 2], ['B', 3]])
  const content = payload => payload.processes.flatMap(p => p.items.map(({ itemSort, ...rest }) =>
    ({ processCode: p.processCode, ...rest }))).sort((a, b) => a.itemCode.localeCompare(b.itemCode))
  assert.deepEqual(content(after), content(before))
  const reloaded = h.flattenQaRegulationProcesses(after.processes.reverse().map(p => ({ ...p, items: p.items.reverse() })))
  assert.deepEqual(reloaded.map(row => row.itemCode), ['S1', 'A2', 'A1', 'B1'])
})

test('不能越界或跨工序移动项目；取消后重新打开仍为原顺序', () => {
  const h = draft()
  h.openQaOrderDialog()
  const groups = h.qaOrderGroups.value
  h.moveQaOrderEntry(groups, 0, -1)
  h.moveQaOrderEntry(groups[0].items, 1, 1)
  assert.deepEqual(groups[0].items.map(r => r.itemCode), ['A1', 'A2'])
  h.moveQaOrderEntry(groups, 0, 1)
  h.moveQaOrderEntry(groups[1].items, 1, -1)
  h.qaOrderVisible.value = false
  h.applyQaOrder()
  h.openQaOrderDialog()
  assert.deepEqual(h.qaOrderGroups.value.flatMap(g => g.items.map(r => r.itemCode)), ['A1', 'A2', 'B1', 'S1'])
})

test('无编辑权限、非草稿、加载失败、保存中或切换版本时不能应用排序', async () => {
  for (const [key, value] of [['allowed', false], ['selectedQaRegulationVersionStatus', 'PUBLISHED'],
    ['selectedQaRegulationVersionStatus', 'RETIRED'], ['qaCurrentConfigurationLoadError', '读取失败'],
    ['qaRegulationSaving', true], ['qaRegulationPublishing', true], ['qaEquipmentAutoSaving', true],
    ['selectedQaRegulationVersionId', 23]]) {
    const h = draft()
    await nextTick()
    const before = h.qaContentSnapshot()
    h.openQaOrderDialog()
    h.moveQaOrderEntry(h.qaOrderGroups.value, 0, 1)
    h[key].value = value
    assert.equal(h.canEditLoadedQaDraft.value, false, key)
    h.applyQaOrder()
    await nextTick()
    assert.equal(h.qaOrderVisible.value, false, key)
    h.openQaOrderDialog()
    assert.equal(h.qaOrderVisible.value, false, key)
    assert.equal(h.qaContentSnapshot(), before, key)
  }
})

test('工序编码缺失或同码异名时排序和保存使用相同校验', () => {
  const h = draft()
  for (const code of ['', 'B']) {
    h.qaRegulationItems.value[0].processCode = code
    h.openQaOrderDialog()
    assert.equal(h.qaOrderVisible.value, false)
    assert.throws(() => h.buildQaRegulationSavePayload(), { message: h.warnings.at(-1) })
  }
})

test('原文依据仅在可编辑草稿开放，单项也能校正，保存和重载不改变实际检验要求', () => {
  const h = draft()
  h.qaRegulationItems.value = h.qaRegulationItems.value.slice(0, 1)
  assert.equal(h.canEditLoadedQaDraft.value, true)
  assert.equal(h.canAdjustQaOrder.value, false)
  const template = descriptor.template.content.split('data-qa-regulation-original-excerpt>')[1]
  const edit = template.split('<template v-else>')[0]
  assert.match(edit, /<template v-if="canEditLoadedQaDraft">/)
  const evidence = {
    sourceOriginalItem: '组装Ⅱ / 无跳压', sourceOriginalExcerpt: '规程原文第一行。\n第二行。',
    sourceOriginalMethod: '规程方法原文。'
  }
  const before = h.buildQaRegulationSavePayload(true)
  const snapshot = h.qaContentSnapshot()
  for (const key of Object.keys(evidence)) assert.ok(edit.includes(`v-model="row.${key}"`))
  Object.assign(h.qaRegulationItems.value[0], evidence)
  assert.notEqual(h.qaContentSnapshot(), snapshot)
  Object.assign(before.processes[0].items[0], evidence)
  const saved = h.buildQaRegulationSavePayload(true)
  assert.deepEqual(saved, before)
  h.qaRegulationItems.value = h.flattenQaRegulationProcesses(saved.processes)
  assert.deepEqual(h.buildQaRegulationSavePayload().processes, saved.processes)
  h.qaRegulationDraft.lifecycleStatus = 'PUBLISHED'
  assert.equal(h.canEditLoadedQaDraft.value, false)
})
