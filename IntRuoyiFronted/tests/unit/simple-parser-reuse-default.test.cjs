const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = 'src/views/form-center/parser/components/SimpleReuseDialog.vue'
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'), { filename })
const script = compileScript(descriptor, { id: 'reuse-default' })
function dialog(emit = () => {}) {
  const context = { exports: {}, require: name => {
    assert.equal(name, 'vue')
    return vue
  } }
  vm.runInNewContext(ts.transpileModule(script.content, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, context)
  return context.exports.default.setup({}, { expose() {}, emit })
}
const candidate = (processId, currentWorkshop = false, crafts = []) => ({
  processId, currentWorkshop, name: '清洗', code: `P${processId}`, workshops: [],
  groups: [{ groupIndex: 0, parameters: [], crafts }]
})
const row = (candidates, processIndex = 0) => ({ processIndex, name: '清洗', candidates })
const selection = (processId, processIndex = 0) => ({ processIndex, processId, craftSelections: [] })

test('defaults to current-workshop process and its unique matching craft without mutating input', () => {
  const state = dialog(), input = [selection()]
  state.open([row([candidate(1), candidate(2, true, [{ id: 20 }])])], input)
  assert.equal(state.selections.value[0].processId, 2)
  assert.equal(state.selections.value[0].craftSelections[0].craftId, 20)
  assert.equal(input[0].processId, undefined)
  assert.equal(input[0].craftSelections.length, 0)
})
test('reuses a process even when parameters require a new craft', () => {
  const state = dialog()
  state.open([row([candidate(1)])], [selection()])
  assert.equal(state.selections.value[0].processId, 1)
  assert.equal(state.selections.value[0].craftSelections.length, 0)
})
test('keeps explicit new choice when reopening and preserves existing selections', () => {
  const state = dialog(), matches = [row([candidate(1), candidate(2, true)])]
  state.open(matches, [selection()], [0])
  assert.equal(state.selections.value[0].processId, undefined)
  state.open(matches, [selection(1)])
  assert.equal(state.selections.value[0].processId, 1)
})
test('does not silently replace a stale selection', () => {
  const state = dialog()
  state.open([row([candidate(2)])], [selection(1)])
  assert.equal(state.selections.value[0].processId, 1)
  assert.equal(state.invalidSelection.value, true)
})
test('does not recommend the same process twice in one route', () => {
  const state = dialog(), candidates = [candidate(1, true), candidate(2)]
  state.open([row(candidates), row(candidates, 1)], [selection(), selection(1, 1)])
  assert.equal(state.selections.value[0].processId, 2)
  assert.equal(state.selections.value[1].processId, 1)
})
test('leaves unmatched processes new and compiles the dialog template', () => {
  const state = dialog()
  state.open([row([])], [selection()])
  assert.equal(state.selections.value[0].processId, undefined)
  const compiled = compileTemplate({ source: descriptor.template.content, filename, id: 'reuse-default',
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(compiled.errors, [])
})
function pageFunction(name) {
  const file = 'src/views/form-center/parser/SimpleParserPage.vue'
  const source = parse(fs.readFileSync(file, 'utf8'), { filename: file }).descriptor.scriptSetup.content
  const ast = ts.createSourceFile(file + '.ts', source, ts.ScriptTarget.Latest, true)
  const node = ast.statements.find(node => ts.isFunctionDeclaration(node) && node.name.text === name)
  assert.ok(node, name)
  return ts.transpileModule(node.getText(ast), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
}
test('actual reuse confirmation and page request preserve exact Long IDs', async () => {
  const processId = '2121453182031057041', craftId = '2121453182031057043'
  let confirmed
  const state = dialog((event, selections) => { assert.equal(event, 'confirm'); confirmed = selections })
  const matches = [row([candidate(processId, true, [{ id: craftId }])])]
  state.open(matches, [selection()], [0])
  state.selectProcess(matches[0], processId)
  state.selectCraft(matches[0], 0, craftId)
  state.confirm()
  const ref = value => ({ value })
  const context = {
    reuseRequestId: 'request', requestId: ref('request'), error: ref(''),
    processes: ref([{ processId, value: { equipmentGroups: [{}, { equipmentRequired: false }] }, craftSelections: { 1: 'hidden' } }]), reuseMatches: ref(matches), mutate: fn => fn(),
    nextTick: async () => {}, issues: ref([]), generatePublishPreview: async () => {},
    selectedProject: ref({ projectName: 'product' }), projectId: ref(1), workshopId: ref(2),
    routeName: ref('route'), recognition: ref({ product: {} }), output: () => ({})
  }
  vm.createContext(context)
  vm.runInContext(pageFunction('confirmReuse') + pageFunction('buildRequest'), context)
  await context.confirmReuse(confirmed)
  context.processes.value = JSON.parse(JSON.stringify(context.processes.value))
  const request = JSON.parse(JSON.stringify(context.buildRequest()))
  assert.equal(context.processes.value[0].craftSelections[1], 'hidden')
  assert.equal(request.processSelections[0].craftSelections.length, 1)
  state.open(matches, request.processSelections)
  assert.equal(state.invalidSelection.value, false)
  context.processes.value[0].value.equipmentGroups[1].equipmentRequired = true
  const reopened = context.buildRequest().processSelections
  assert.equal(reopened[0].craftSelections[1].craftId, 'hidden')
  matches[0].candidates[0].groups.push({ groupIndex: 1, crafts: [], parameters: [] })
  state.open(matches, reopened)
  assert.equal(state.invalidSelection.value, true)
  assert.equal(request.processSelections[0].processId, processId)
  assert.equal(request.processSelections[0].craftSelections[0].craftId, craftId)
})
