const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const read = file => fs.readFileSync(`src/views/form-center/${file}`, 'utf8')
function load(source, imports = {}, globals = {}) {
  const context = { exports: {}, ...globals, require: name => {
    if (name === '@/utils/uuid') return require('../helpers/load-secure-uuid.cjs')({
      getRandomValues: bytes => require('node:crypto').webcrypto.getRandomValues(bytes)
    })
    if (Object.hasOwn(imports, name)) return imports[name]
    throw new Error(`Unexpected import: ${name}`)
  } }
  vm.runInNewContext(ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, context)
  return context.exports
}
const editing = load(read('parser/useParserEditing.ts'), { vue })
const pqc = load(read('parser/simplePqc.ts'), {
  '@/utils/qcSampling': require('../helpers/load-source-module.cjs')('src/utils/qcSampling.ts')
})
const errorMessages = require('../helpers/load-chinese-errors.cjs')()
const commonValidation = load(read('simple-common-parser/draft.ts'), { '../parser/simplePqc': pqc })
const production = load(read('parser/simpleRecognition.ts'), { pizzip: require('pizzip') })
const fixture = () => pqc.makeDraft({ regulationName: '检验规程', regulationCode: 'PQC-1', versionNo: 'A/1',
  processes: [1, 2].map(n => ({ processCode: `P${n}`, processName: `工序${n}`, sort: n,
    items: [{ itemCode: `I${n}`, itemSort: 1, itemName: '外观', standardText: '无异物',
      inspectionMethod: '观察', inspectionTool: '目测', samplingPlanText: '首件1件',
      resultType: 'BOOLEAN', applicableInspectionTypes: ['FIRST'], firstInspectionQuantity: 1 }] }))
}, 42)

function page(kind) {
  const saved = new Map(), confirms = [], errors = [], warnings = []
  const globals = {
    crypto: require('node:crypto').webcrypto,
    window: { addEventListener() {}, removeEventListener() {} },
    useMessage: () => ({ confirm: async text => { confirms.push(text) }, success() {}, error: text => errors.push(text), warning: text => warnings.push(text) }),
    localStorage: { setItem: (key, value) => saved.set(key, value), getItem: key => saved.get(key) },
    document: { querySelector() {} }
  }
  const imports = {
    '@/utils/errorMessage': errorMessages,
    vue, 'vue-router': { useRouter: () => ({ push() {} }), onBeforeRouteLeave() {} },
    'element-plus': { ElMessageBox: { confirm: async text => { confirms.push(text) } } }, vuedraggable: {},
    '../parser/useParserEditing': editing, './useParserEditing': editing,
    '../parser/simplePqc': pqc, './simpleRecognition': production, './draft': commonValidation,
    '@/api/mes/pro/batchrecordreport': {}, '@/api/mes/pro/process': {}, '@/api/mes/pro/craft': {}, '@/api/mes/md/item': {},
    '@/api/mes/pro/batchrecordreport/simpleParser': {
      SimpleParserApi: { devices: async () => [], reuseMatches: async () => [] }
    },
    '@/api/mes/pro/route': { getRouteProjectOptions: async () => [] },
    '@/api/mes/qc/template': { QcTemplateApi: { getCurrentQaRegulation: async () => null, listQaRegulationVersions: async () => [] } },
    '@/api/mes/qc/template/simpleCommonParser': {},
    '@/views/mes/md/workstation/components/MdWorkshopSelect.vue': {},
    '@/api/mes/md/workstation/workshop': { MdWorkshopApi: { getWorkshopSimpleList: async () => [] } },
    '@/views/mes/qc/template/SamplingRuleEditor.vue': {},
    '@/api/mes/dv/machinery': { DvMachineryApi: { getMachineryPage: async () => ({ list: [], total: 0 }) } },
    '@/api/mes/pro/batchrecordreport/simpleParserProjects': {
        getSimpleParserProjects: async () => [],
        getSimpleParserProject: async id => ({ id, projectCode: 'P42', projectName: '项目', status: 'ENABLE' })
      },
      '@/api/dcc/controlledFile/projectCodes': { getProjectCodePage: async () => ({ list: [] }),
      getProjectCode: async id => ({ id, projectCode: 'P42', projectName: '项目', status: 'ENABLE' }) },
    '@/store/modules/user': { useUserStore: () => ({ getUser: { id: 1 } }) },
    '@/utils/auth': { getTenantId: () => 1, getVisitTenantId: () => undefined },
    '../parser/simplePqcWord': {}, './simpleWord': {}, '@/assets/templates/simple-parser-export.docx?url': {}
  }
  for (const prefix of ['../parser/', './']) for (const name of ['SimpleParserHeader', 'SimpleParameterDialog', 'SimpleReuseDialog',
    'SimpleTrialPreview', 'SimplePqcTrialPreview', 'ParserProcessToolbar', 'ParserTrialNavigation', 'ParserIssueList', 'ParserRegulationResult'])
    imports[`${prefix}components/${name}.vue`] = {}
  const filename = kind === 'production' ? 'parser/SimpleParserPage.vue' : `simple-${kind}-parser/index.vue`
  const descriptor = parse(read(filename), { filename }).descriptor
  const script = compileScript(descriptor, { id: kind })
  const component = load(script.content, imports, globals).default
  return { component, descriptor, script, imports, globals, saved, confirms, errors, warnings }
}
function initialize(state, kind) {
  if (kind !== 'common') {
    state.projectId.value = 42
    state.projects.value = [{ id: 42, projectCode: 'P42', projectName: '项目', productMasterId: 8 }]
  }
  if (kind === 'production') {
    state.workshopId.value = 6
    state.recognition.value = { schemaVersion: 3, product: {}, processes: [] }
    state.routeName.value = '工艺流程'
    state.processes.value = [1, 2].map(n => ({ id: `P${n}`, value: { name: `工序${n}`, equipmentGroups: [] } }))
    state.selectedId.value = 'P1'
  } else {
    const draft = fixture()
    if (kind === 'common') {
      draft.ownerModule = 'MES_QA_COMMON'
      delete draft.dccProjectCodeId
    }
    state.draft.value = draft
  }
  state.resetEditing(true, '2026-11-02 10:00:00')
}

for (const kind of ['pqc', 'common']) {
  test(`${kind}: equipment can be disabled without losing inspection content, saved and undone`, async t => {
    const ctx = page(kind), state = mountState(ctx, t)
    initialize(state, kind)
    const item = state.item.value
    item.inspectionTool = '15N砝码'
    item.equipmentOptions = [{ equipmentId: 7, equipmentNumber: 'DV-7', equipmentName: '砝码' }]
    item.equipmentUnboundReason = '待确认'
    await vue.nextTick()
    state.resetEditing(true)
    state.toggleEquipment(false)
    await vue.nextTick()
    assert.equal(state.item.value.equipmentRequired, false)
    assert.equal(state.item.value.inspectionTool, '15N砝码')
    assert.equal(state.item.value.standardText, '无异物')
    assert.equal(state.item.value.equipmentOptions.length, 0)
    assert.equal(state.item.value.equipmentUnboundReason, undefined)
    assert.equal(state.issues.value.some(i => i.field === 'equipment'), false)
    state.undo()
    await vue.nextTick()
    assert.equal(state.item.value.equipmentOptions.length, 1)
    state.toggleEquipment(false)
    await vue.nextTick()
    state.saveLocal()
    await state.restoreLocal()
    assert.equal(state.item.value.equipmentRequired, false)
    state.toggleEquipment(true)
    await vue.nextTick()
    assert.equal(state.item.value.equipmentRequired, true)
    if (kind === 'pqc') assert.equal(state.issues.value.some(i => i.field === 'equipment'), true)
  })
}

test('pqc: quick equipment switch updates only the issue item and supports undo and persistence', async t => {
  const state = mountState(page('pqc'), t)
  initialize(state, 'pqc')
  const target = state.draft.value.processes[1].items[0]
  target.inspectionTool = '气密性检测设备'
  state.confirmedUnbound.value = [target.itemCode]
  await vue.nextTick()
  state.resetEditing(true)
  const issue = { field: 'equipment', processIndex: 1, itemIndex: 0 }
  state.toggleIssueEquipment(issue, false)
  await vue.nextTick()
  assert.equal(target.equipmentRequired, false)
  assert.equal(state.item.value.equipmentRequired, undefined)
  assert.equal(state.processIndex.value, 0)
  assert.equal(target.inspectionTool, '气密性检测设备')
  assert.equal(state.confirmedUnbound.value.includes(target.itemCode), false)
  assert.equal(state.dirty.value, true)
  state.undo()
  await vue.nextTick()
  assert.equal(state.draft.value.processes[1].items[0].equipmentRequired, undefined)
  assert.equal(state.confirmedUnbound.value.includes(target.itemCode), true)
  state.toggleIssueEquipment(issue, false)
  await vue.nextTick()
  state.saveLocal()
  await state.restoreLocal()
  assert.equal(state.draft.value.processes[1].items[0].equipmentRequired, false)
  state.busy.value = true
  state.toggleIssueEquipment(issue, true)
  assert.equal(state.draft.value.processes[1].items[0].equipmentRequired, false)
  state.busy.value = false
  state.published.value = true
  state.toggleIssueEquipment(issue, true)
  assert.equal(state.draft.value.processes[1].items[0].equipmentRequired, false)
  state.published.value = false
  state.toggleIssueEquipment(issue, true)
  await vue.nextTick()
  assert.ok(state.issues.value.some(i => i.field === 'equipment' && i.processIndex === 1))
})

test('production: disabling a detected group preserves its content and excludes its validation', async t => {
  const ctx = page('production'), state = mountState(ctx, t)
  initialize(state, 'production')
  state.current.value.value.equipmentGroups = [{ selectionMode: 'SINGLE',
    equipmentOptions: [{ name: '误识别器具', code: '' }],
    parameters: [{ name: '参数', ui: { control: 'number', min: 5, max: 2 } }] }]
  await vue.nextTick()
  state.resetEditing(true)
  assert.ok(state.issues.value.length > 0)
  state.toggleGroupEquipment(0, false)
  await vue.nextTick()
  assert.equal(state.issues.value.length, 0)
  assert.equal(state.current.value.value.equipmentGroups[0].parameters.length, 1)
  assert.equal(state.buildRequest().recognitionJson.processes[0].equipmentGroups[0].equipmentRequired, false)
  state.saveDraft()
  await state.restoreDraft()
  assert.equal(state.current.value.value.equipmentGroups[0].equipmentRequired, false)
  state.toggleGroupEquipment(0, true)
  await vue.nextTick()
  assert.ok(state.issues.value.length > 0)
})

for (const kind of ['production', 'pqc', 'common']) {
  test(`${kind}: navigation stays clean; edits, reorder and deletion can be undone through an empty list`, async t => {
    const ctx = page(kind)
    const state = mountState(ctx, t)
    initialize(state, kind)
    await vue.nextTick()
    const list = () => kind === 'production' ? state.processes.value : state.draft.value.processes
    const select = n => state.selectProcess(kind === 'production' ? `P${n + 1}` : n)
    select(1)
    await vue.nextTick()
    assert.equal(state.dirty.value, false)
    assert.equal(state.history.value.length, 0)
    state.moveProcess(-1)
    await vue.nextTick()
    assert.equal(kind === 'production' ? list()[0].id : list()[0].processCode, 'P2')
    assert.equal(state.dirty.value, true)
    state.undo()
    await vue.nextTick()
    assert.equal(kind === 'production' ? list()[1].id : list()[1].processCode, 'P2')
    assert.equal(state.dirty.value, false)
    state.reorderProcesses([...list()].reverse())
    await vue.nextTick()
    assert.equal(state.history.value.length, 1)
    state.undo()
    await vue.nextTick()
    assert.equal(state.dirty.value, false)
    if (kind === 'production') state.routeName.value = '修改流程'
    else state.item.value.standardText = '修改标准'
    await vue.nextTick()
    state.undo()
    await vue.nextTick()
    assert.equal(state.dirty.value, false)
    await state.removeProcess()
    await vue.nextTick()
    await state.removeProcess()
    await vue.nextTick()
    assert.equal(list().length, 0)
    state.undo()
    await vue.nextTick()
    assert.equal(list().length, 1)
    state.undo()
    await vue.nextTick()
    assert.equal(list().length, 2)
    assert.equal(state.dirty.value, false)
    assert.equal(state.savedAt.value, '2026-11-02 10:00:00')
  })
  test(`${kind}: restoring a saved draft asks only when edits would be lost`, async t => {
    const ctx = page(kind), state = mountState(ctx, t)
    initialize(state, kind)
    await vue.nextTick()
    const save = kind === 'production' ? state.saveDraft : state.saveLocal
    const restore = kind === 'production' ? state.restoreDraft : state.restoreLocal
    save()
    assert.equal(ctx.errors.length, 0)
    await restore()
    await vue.nextTick()
    assert.equal(ctx.confirms.length, 0)
    if (kind === 'production') state.routeName.value += '修改'
    else state.draft.value.regulationName += '修改'
    await vue.nextTick()
    await restore()
    await vue.nextTick()
    assert.equal(ctx.confirms.length, 1)
    assert.equal(ctx.errors.length, 0)
    assert.equal(state.error.value, '')
    assert.equal(state.dirty.value, false)
    assert.equal(state.history.value.length, 0)
  })
}

test('production: undo deletion restores content while keeping the currently selected surviving process', async t => {
  const ctx = page('production'), state = mountState(ctx, t)
  initialize(state, 'production')
  await vue.nextTick()
  const before = JSON.stringify(state.processes.value)
  state.selectProcess('P2')
  await state.removeProcess()
  await vue.nextTick()
  assert.equal(state.processes.value.length, 1)
  assert.equal(state.selectedId.value, 'P1')
  state.undo()
  await vue.nextTick()
  assert.equal(JSON.stringify(state.processes.value), before)
  assert.equal(state.selectedId.value, 'P1')
  assert.equal(state.current.value.id, 'P1')
  assert.equal(state.dirty.value, false)
})

test('inspection issues point to exact missing metadata, item field and empty process actions', () => {
  for (const validate of [pqc.validateDraft, commonValidation.validateCommonDraft]) {
    const draft = fixture()
    draft.regulationCode = ''
    draft.processes[1].items[0].inspectionMethod = ''
    const issues = validate(draft)
    assert.equal(issues.find(x => x.target === 'regulationCode').field, 'metadata')
    const item = issues.find(x => x.target === 'inspectionMethod')
    assert.equal(item.processIndex, 1)
    assert.equal(item.itemIndex, 0)
    draft.processes[1].items = []
    assert.ok(validate(draft).some(x => x.target === 'addItem' && x.processIndex === 1))
    draft.processes = []
    assert.ok(validate(draft).some(x => x.target === 'addProcess'))
  }
})

test('production allows materials without both code and name to reach publication warnings', () => {
  const issues = production.reviewIssues([{ value: { name: '工序',
    inputs: [{}, { code: ' ', name: ' ' }], outputs: [{ name: '按名称匹配' }], equipmentGroups: [] } }])
  assert.equal(issues.length, 0)
})

test('production issues retain material, equipment and parameter field coordinates', () => {
  const issues = production.reviewIssues([{ value: { name: '工序', inputs: [{ name: '', code: 'MAT' }], equipmentGroups: [{
    selectionMode: 'SINGLE', equipmentOptions: [{ code: '', name: '' }],
    parameters: [{ name: '压力', referenceValue: '1-3', ui: { control: 'number', min: 1, max: 3, step: 1, defaultValue: 5 } }]
  }] } }])
  assert.ok(issues.some(x => x.target === 'inputs-0'))
  assert.ok(issues.some(x => x.target === 'equipment-0-0'))
  const parameter = issues.find(x => x.target === 'defaultValue')
  assert.equal(parameter.process, 0)
  assert.equal(parameter.group, 0)
  assert.equal(parameter.parameter, 0)
})

function renderer() {
  const remove = node => { const i = node.parent?.children.indexOf(node); if (i >= 0) node.parent.children.splice(i, 1) }
  return vue.createRenderer({
    createElement: type => ({ type, children: [], style: {} }), createText: text => ({ text }), createComment: () => ({}),
    patchProp() {}, setText() {}, setElementText() {}, parentNode: node => node.parent,
    nextSibling: node => node.parent?.children[node.parent.children.indexOf(node) + 1], remove,
    insert: (node, parent, anchor) => { remove(node); node.parent = parent; const i = parent.children.indexOf(anchor); if (i < 0) parent.children.push(node); else parent.children.splice(i, 0, node) }
  })
}

for (const kind of ['production', 'pqc', 'common']) test(`${kind}: actual trial template preserves entries across process/mode switches without editing the draft`, async () => {
  const ctx = page(kind), trialStates = []
  const trialFile = `parser/components/${kind === 'production' ? 'SimpleTrialPreview' : 'SimplePqcTrialPreview'}.vue`
  const trialDescriptor = parse(read(trialFile), { filename: trialFile }).descriptor
  const trial = load(compileScript(trialDescriptor, { id: `${kind}-trial` }).content, {
    vue, '../simpleRecognition': production, '../simplePqc': pqc,
    '@/api/mes/qc/sampling': { getSamplingTable: async () => [] },
    '@/store/modules/user': { useUserStore: () => ({ getUser: {} }) }
  }).default
  const setupTrial = trial.setup
  trial.setup = (props, context) => { const state = setupTrial(props, context); trialStates.push(state); return state }
  trial.render = () => vue.h('span')
  ctx.imports[kind === 'production' ? './components/SimpleTrialPreview.vue' : '../parser/components/SimplePqcTrialPreview.vue'] = { default: trial }
  const component = load(ctx.script.content, ctx.imports, ctx.globals).default
  const trialSource = kind === 'production'
    ? ctx.descriptor.template.content.match(/<div v-show="mode === 'trial'">[\s\S]*?<\/div>/)[0]
    : ctx.descriptor.template.content.match(/<SimplePqcTrialPreview\b[\s\S]*?\/>/)[0]
  const compiled = compileTemplate({ source: trialSource, filename: kind, id: kind, compilerOptions: { bindingMetadata: ctx.script.bindings } })
  assert.deepEqual(compiled.errors, [])
  component.render = load(compiled.code, { vue }).render
  let state
  const setupPage = component.setup
  component.setup = (props, context) => { state = setupPage(props, context); initialize(state, kind); return state }
  const app = renderer().createApp(component)
  app.directive('loading', {})
  app.mount({ children: [] })
  try {
    await vue.nextTick()
    const before = JSON.stringify(kind === 'production' ? state.processes.value : state.draft.value)
    if (kind === 'production') { state.mode.value = 'trial'; trialStates[0].quantity.value = 7 }
    else { state.viewMode.value = 'trial'; trialStates[0].bulk('合格') }
    state.selectProcess(kind === 'production' ? 'P2' : 1)
    await vue.nextTick()
    if (kind === 'production') trialStates[1].quantity.value = 9
    else trialStates[0].bulk('不合格')
    state.selectProcess(kind === 'production' ? 'P1' : 0)
    await vue.nextTick()
    const mode = kind === 'production' ? state.mode : state.viewMode
    mode.value = 'edit'; await vue.nextTick(); mode.value = 'trial'; await vue.nextTick()
    if (kind === 'production') {
      assert.equal(trialStates.length, 2)
      assert.equal(trialStates[0].quantity.value, 7)
      assert.equal(trialStates[1].quantity.value, 9)
    } else {
      assert.equal(trialStates.length, 1)
      assert.match(trialStates[0].resultSummary.value, /合格 1 支/)
    }
    assert.equal(JSON.stringify(kind === 'production' ? state.processes.value : state.draft.value), before)
    assert.equal(state.dirty.value, false)
  } finally { app.unmount() }
})

function mountState(ctx, t) {
  let state
  const original = ctx.component.setup
  ctx.component.setup = (props, context) => { state = original(props, context); return state }
  ctx.component.render = () => vue.h('div')
  const app = renderer().createApp(ctx.component)
  app.mount({ children: [] })
  t.after(() => app.unmount())
  return state
}

for (const scenario of ['enabled', 'missing', 'unavailable', 'directory failure']) {
  test(`production: Word workshop restore handles ${scenario} without inheriting stale selection`, async t => {
    const ctx = page('production'), warnings = ctx.warnings
    let snapshot
    ctx.imports['./simpleWord'].readSimpleWord = async () => snapshot
    ctx.imports['@/api/mes/md/workstation/workshop'].MdWorkshopApi.getWorkshopSimpleList = async () => {
      if (scenario === 'directory failure') throw '车间目录请求失败'
      return scenario === 'enabled' ? [{ id: 17, code: 'CJ-001', name: '真实车间' }] : []
    }
    const state = mountState(ctx, t)
    initialize(state, 'production')
    const before = JSON.stringify(state.processes.value)
    snapshot = {
      filename: '真实导出.docx', routeName: '恢复名称',
      recognition: production.clone(state.recognition.value),
      processes: production.clone(state.processes.value),
      ...(scenario === 'missing' ? {} : { workshopId: 17 })
    }
    await state.importWord({ raw: { name: '真实导出.docx', arrayBuffer: async () => new ArrayBuffer(0) } })
    if (scenario === 'directory failure') {
      assert.match(state.error.value, /车间目录请求失败/)
      assert.equal(state.workshopId.value, 6)
      assert.equal(state.routeName.value, '工艺流程')
    } else {
      assert.equal(state.workshopId.value, scenario === 'enabled' ? 17 : undefined)
      assert.equal(state.routeName.value, '恢复名称')
      assert.equal(warnings.length, scenario === 'enabled' ? 0 : 1)
      assert.equal(state.issues.value.some(issue => issue.target === 'workshop'), scenario !== 'enabled')
    }
    assert.equal(JSON.stringify(state.processes.value), before)
  })
}

test('production: preview uses the selected project product name even when Word omits or misidentifies it', async t => {
  const ctx = page('production'), state = mountState(ctx, t)
  initialize(state, 'production')
  let calls = 0, request
  ctx.imports['@/api/mes/pro/batchrecordreport/simpleParser'].SimpleParserApi.preview = async data => {
    calls++; request = data
    return { previewToken: 'T1', blockers: [] }
  }
  state.projects.value[0].projectName = '美联定制按压式压力泵'
  await vue.nextTick()
  await state.loadDevices()
  for (const name of [undefined, '', '识别错误的名称', '产'.repeat(129)]) {
    state.recognition.value.product = { name, code: 'IDML' }
    await state.openPublish()
    assert.equal(state.issues.value.length, 0)
    assert.equal(state.error.value, '')
    assert.ok(request, `busy=${state.busy.value}, deviceError=${state.deviceError.value}`)
    assert.equal(request.recognitionJson.product.name, '美联定制按压式压力泵')
    assert.equal(request.recognitionJson.product.code, 'IDML')
    assert.equal(state.recognition.value.product.name, name)
  }
  assert.equal(calls, 4)
})

for (const kind of ['pqc', 'common']) test(`${kind}: reimporting a published Word creates an unused version without losing inspection content`, async t => {
  const ctx = page(kind)
  const snapshot = fixture()
  if (kind === 'common') { snapshot.ownerModule = 'MES_QA_COMMON'; delete snapshot.dccProjectCodeId }
  snapshot.expectedDraftRevision = 7
  const content = JSON.stringify(snapshot.processes)
  ctx.imports['../parser/simplePqcWord'].readPqcWord = () => ({ draft: snapshot, confirmedUnbound: [] })
  const api = ctx.imports['@/api/mes/qc/template'].QcTemplateApi
  api.listQaRegulationVersions = async () => [{ versionNo: 'A/1' }, { versionNo: 'A/2' }]
  api.listCommonRegulationReleasedVersions = async () => [
    { commonRegulationCode: snapshot.regulationCode, versionNo: 'A/1' },
    { commonRegulationCode: snapshot.regulationCode, versionNo: 'A/2' },
    { commonRegulationCode: 'OTHER-CODE', versionNo: 'A/3' }
  ]
  const state = mountState(ctx, t)
  if (kind !== 'common') state.projectId.value = 42
  await state.importWord({ raw: { name: '导出规程.docx', arrayBuffer: async () => new ArrayBuffer(0) } })
  assert.equal(ctx.errors.length, 0)
  assert.equal(state.draft.value.versionNo, 'A/3')
  assert.equal(state.draft.value.expectedDraftRevision, 0)
  assert.equal(state.draft.value.dccProjectCodeId, kind === 'common' ? undefined : 42)
  assert.equal(JSON.stringify(state.draft.value.processes), content)
  assert.equal(state.published.value, false)
  assert.equal(state.dirty.value, true)
})

test('production: material warning confirmation precedes writes and prevents repeated submissions', async t => {
  const ctx = page('production')
  let confirm, calls = 0
  ctx.imports['element-plus'].ElMessageBox.confirm = text => {
    ctx.confirms.push(text)
    return new Promise(resolve => { confirm = resolve })
  }
  ctx.imports['@/api/mes/pro/batchrecordreport/simpleParser'].SimpleParserApi.publish = async () => {
    calls++
    return { routeId: 9, blockers: [] }
  }
  const state = mountState(ctx, t)
  initialize(state, 'production')
  await vue.nextTick()
  state.publishVisible.value = true
  const notices = ['重复原料：目录匹配不唯一，本次不绑定', '停用产物：目录物料未启用，本次不绑定', '编码和名称均未提供，本次不绑定']
  state.publishPreview.value = { blockers: [], materialNotices: notices }
  state.pendingRequest.value = { requestId: 'R1', previewToken: 'T1' }
  const publishing = state.publish()
  await state.publish()
  assert.equal(ctx.confirms.length, 1)
  notices.forEach(notice => assert.ok(ctx.confirms[0].includes(notice)))
  assert.match(ctx.confirms[0], /确认后继续创建/)
  assert.equal(state.busy.value, true)
  assert.equal(calls, 0)
  assert.equal(ctx.saved.size, 0)
  confirm()
  await publishing
  assert.equal(calls, 1)
  assert.equal(state.published.value.routeId, 9)
  assert.equal(state.publishVisible.value, false)
  assert.equal(state.busy.value, false)
})

for (const reason of ['cancel', 'close']) test(`production: ${reason} material warning leaves publication unsubmitted`, async t => {
  const ctx = page('production')
  ctx.imports['element-plus'].ElMessageBox.confirm = async () => { throw reason }
  let calls = 0
  ctx.imports['@/api/mes/pro/batchrecordreport/simpleParser'].SimpleParserApi.publish = async () => { calls++ }
  const state = mountState(ctx, t)
  initialize(state, 'production')
  await vue.nextTick()
  state.publishVisible.value = true
  state.publishPreview.value = { blockers: [], materialNotices: ['编码和名称均未提供，本次不绑定'] }
  state.pendingRequest.value = { requestId: 'R1', previewToken: 'T1' }
  await state.publish()
  assert.equal(calls, 0)
  assert.equal(ctx.saved.size, 0)
  assert.equal(state.published.value, undefined)
  assert.equal(state.publishError.value, '')
  assert.equal(state.publishVisible.value, true)
  assert.equal(state.busy.value, false)
})

for (const kind of ['production', 'pqc', 'common']) test(`${kind}: publication locks repeated submissions and closes only on success`, async t => {
  const ctx = page(kind)
  let calls = 0, complete
  const response = new Promise(resolve => { complete = resolve })
  const publish = () => { calls++; return response }
  if (kind === 'production') ctx.imports['@/api/mes/pro/batchrecordreport/simpleParser'].SimpleParserApi.publish = publish
  else if (kind === 'pqc') ctx.imports['@/api/mes/qc/template'].QcTemplateApi.publishSimplePqc = publish
  else ctx.imports['@/api/mes/qc/template/simpleCommonParser'].SimpleCommonParserApi = { publish }
  const state = mountState(ctx, t)
  initialize(state, kind)
  if (kind !== 'production') {
    state.draft.value.finalInspectionNotApplicableReason = '本规程无需末检'
    state.draft.value.processes.forEach(p => p.items.forEach(i => { i.equipmentUnboundReason = '目测无需设备' }))
  }
  await vue.nextTick()
  const visible = kind === 'production' ? state.publishVisible : state.previewVisible
  visible.value = true
  if (kind === 'production') {
    state.publishPreview.value = { blockers: [] }
    state.pendingRequest.value = { requestId: 'R1', previewToken: 'T1' }
  }
  const first = state.publish()
  assert.equal(state.busy.value, true)
  assert.match(state.busyText.value, /正在发布/)
  await state.publish()
  assert.equal(calls, 1)
  assert.equal(visible.value, true)
  const result = { versionNo: 'A/1', routeId: 9, publishedVersionId: 99,
    regulationCode: 'SERVER-RESULT', dccProjectCodeId: 42, processes: [] }
  complete(result)
  await first
  assert.equal(state.busy.value, false)
  assert.equal(visible.value, false)
  assert.ok(state.published.value)
  assert.equal(ctx.errors.length, 0)
  assert.equal(state.error.value, '')
  if (kind === 'common') {
    assert.equal(state.publishedResult.value.publishedVersionId, 99)
    assert.equal(state.publishedResult.value.regulationCode, 'SERVER-RESULT')
    state.viewResult()
    assert.equal(state.resultVisible.value, true)
    const saved = JSON.parse([...ctx.saved.values()][0])
    assert.equal(saved.publishedResult.publishedVersionId, 99)
    assert.equal(saved.publishedResult.regulationCode, 'SERVER-RESULT')
  }
})
