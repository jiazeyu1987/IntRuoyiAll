// Isolated component and grouping tests with explicit fixtures, not real business E2E.
const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { createRequire } = require('node:module')
const ts = require('typescript')
const dir = path.resolve('src/views/mes/pro/feedback')
function load(name) {
  const code = ts.transpileModule(fs.readFileSync(path.join(dir, `${name}.ts`), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 }
  }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', 'require', code)(module, module.exports, dep => load(dep.replace('./', '')))
  return module.exports
}
const { getPqcInspectionGroups: groups, getPqcGroupProcesses: scoped, getPqcGroupFillState: fillState } = load('frontlinePqcGroups')
const { getPqcProcessProgress: progress } = load('frontlinePqcProgress')
const task = (group, type, status = 'PENDING') => ({
  inspectionGroupNo: group, inspectionRuleKey: type, inspectionType: type, taskStatus: status, roundNo: 1
})
const fixture = () => [{
  pqcTaskOptions: [task(1, 'FIRST', 'SUBMITTED'), task(1, 'PATROL'), task(2, 'FIRST'), task(2, 'PATROL')],
  inspectionTypeRules: [{ key: 'PATROL', required: true }],
  inspectionItems: [{ applicableInspectionTypes: ['FIRST', 'PATROL'] }]
}]

test('group label tracks untouched, draft, partial submission and complete first/patrol inspections', () => {
  const processes = fixture()
  const untouched = scoped(processes, 2)
  untouched[0].pqcTaskOptions[0].pqcTaskId = 21
  assert.equal(fillState(untouched, new Set()), 'empty')
  assert.equal(fillState(untouched, new Set([21])), 'partial')
  assert.equal(fillState(untouched, new Set([99])), 'empty')
  assert.equal(fillState(scoped(processes, 1), new Set()), 'partial')
  untouched[0].pqcTaskOptions[0].taskStatus = 'SUBMITTED'
  assert.equal(fillState(untouched, new Set()), 'partial')
  untouched[0].pqcTaskOptions[1].taskStatus = 'CONFIRMED'
  untouched[0].pqcTaskOptions.push(task(2, 'FINAL'))
  assert.equal(fillState(untouched, new Set()), 'complete')
  const nextRound = { ...task(2, 'PATROL'), roundNo: 2 }
  untouched[0].pqcTaskOptions.push(nextRound)
  assert.equal(fillState(untouched, new Set()), 'partial')
  nextRound.taskStatus = 'CANCELLED'
  assert.equal(fillState(untouched, new Set()), 'complete')
  untouched[0].pqcTaskOptions[0].taskStatus = 'RETURNED'
  assert.equal(fillState(untouched, new Set()), 'partial')
  assert.equal(fillState([], new Set()), 'empty')
})
test('group progress and submitted evidence stay separate, including returns and cancelled historical submissions', () => {
  const processes = fixture()
  assert.deepEqual(groups(processes), [{ groupNo: 1, hasSubmission: true }, { groupNo: 2, hasSubmission: false }])
  assert.equal(progress(scoped(processes, 1), 'FIRST').submittedCount, 1)
  assert.equal(progress(scoped(processes, 2), 'FIRST').submittedCount, 0)
  assert.equal(scoped(processes, 2)[0].pqcTaskOptions.some(row => row.inspectionType === 'FINAL'), false)
  for (const evidence of [{ taskStatus: 'RETURNED' }, { submittedEventId: 13 }, { submittedContentHash: 'saved' }]) {
    const values = fixture()
    Object.assign(values[0].pqcTaskOptions[2], evidence)
    assert.equal(groups(values)[1].hasSubmission, true)
  }
  assert.deepEqual(scoped(processes, undefined)[0].pqcTaskOptions, [])
  assert.throws(() => groups([{ pqcTaskOptions: [{ inspectionGroupNo: undefined }] }]), /分组编号/)
})

test('submission and reset discard only the relevant group drafts, piece values and equipment selections', () => {
  const source = require('vue/compiler-sfc').parse(fs.readFileSync(path.join(dir, 'FrontlineFixedTemplatePanel.vue'), 'utf8')).descriptor.scriptSetup.content
  const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
  const names = ['clearPqcTaskDraftsByTaskIds', 'clearPqcLocalTaskData', 'resetPqcSubmissionDrafts']
  const statements = ast.statements.filter(node => ts.isVariableStatement(node) &&
    node.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(ast))))
  assert.equal(statements.length, names.length)
  const code = ts.transpileModule(statements.map(node => node.getText(ast)).join('\n') +
    '\nreturn { resetPqcSubmissionDrafts }', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const drafts = { '1:11:version': { inspectionQuantity: 3 }, '1:21:version': { inspectionQuantity: 5 } }
  const pieces = { '1:11:version:item': ['合格'], '1:21:version:item': ['不合格'] }
  const equipment = { '11:item': { selectedEquipmentId: 31 }, '21:item': { selectedEquipmentId: 41 } }
  const touched = new Set([11, 21])
  const deps = {
    pqcTaskDrafts: drafts, pqcPieceValues: pieces, pqcItemSelections: equipment, pqcTouchedTaskIds: touched,
    selectedPqcGroupProcesses: { value: [{ pqcTaskOptions: [{ pqcTaskId: 21 }] }] },
    pqcDraft: {}, payloadPreview: {}, pqcSignatureDialogVisible: {}, pqcSignaturePassword: {},
    markPqcTaskSubmittedAndSelectNext() {}, markPqcTasksSubmittedAndSelectNext() {}
  }
  const { resetPqcSubmissionDrafts: reset } = new Function(...Object.keys(deps), code)(...Object.values(deps))
  reset([11])
  assert.deepEqual(Object.keys(drafts), ['1:21:version'])
  assert.deepEqual(pieces, { '1:21:version:item': ['不合格'] })
  assert.deepEqual(equipment, { '21:item': { selectedEquipmentId: 41 } })
  assert.deepEqual([...touched], [21])
  reset()
  assert.deepEqual(drafts, {})
  assert.deepEqual(pieces, {})
  assert.deepEqual(equipment, {})
})

test('deleting a group discards its unsubmitted drafts and refuses a group with submitted records', async () => {
  const source = require('vue/compiler-sfc').parse(fs.readFileSync(path.join(dir, 'FrontlineFixedTemplatePanel.vue'), 'utf8')).descriptor.scriptSetup.content
  const ast = ts.createSourceFile('panel.ts', source, ts.ScriptTarget.Latest, true)
  const statement = ast.statements.find(node => ts.isVariableStatement(node) &&
    node.declarationList.declarations.some(declaration => declaration.name.getText(ast) === 'deletePqcInspectionGroup'))
  const code = ts.transpileModule(statement.getText(ast) + '\nreturn deletePqcInspectionGroup',
    { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const calls = [], errors = [], drafts = new Map([[11, 'submitted'], [21, '已填写但未提交']])
  const deps = {
    deviceState: { selectedActiveOrder: { activeOrderId: 7 } }, isPqcProcessNavigationBlocked: { value: false },
    pqcInspectionGroups: { value: [{ groupNo: 1, hasSubmission: true }, { groupNo: 2, hasSubmission: false }] },
    allSwitchablePqcProcessOptions: { value: [{ pqcTaskOptions: [
      { pqcTaskId: 11, inspectionGroupNo: 1 }, { pqcTaskId: 21, inspectionGroupNo: 2 }
    ] }] },
    selectedPqcGroupNo: { value: 2 }, selectedPqcInspectionRuleKey: { value: 'FIRST' },
    selectedPqcPatrolRound: { value: undefined }, pqcPatrolRoundCreating: { value: false },
    persistCurrentPqcTaskDraft() {}, clearPqcExecutionSelection(preserve) { assert.equal(preserve, true) },
    clearPqcLocalTaskData(ids) { ids.forEach(id => drafts.delete(id)) },
    refreshPqcRoundProcesses: async (...args) => calls.push(['refresh', ...args]),
    ProFeedbackApi: { deleteFrontlinePqcInspectionGroup: async payload => calls.push(['delete', payload]) },
    showFrontlineError: error => errors.push(error), resolveErrorMessage: error => error.message
  }
  const remove = new Function(...Object.keys(deps), code)(...Object.values(deps))
  await remove(2)
  assert.deepEqual([...drafts.keys()], [11])
  assert.equal(deps.selectedPqcGroupNo.value, 1)
  assert.deepEqual(calls, [['delete', { activeOrderId: 7, inspectionGroupNo: 2 }], ['refresh', undefined, 'FIRST']])
  await remove(1)
  assert.equal(calls.length, 2)
  assert.match(errors[0], /已有提交记录/)
  assert.equal(deps.pqcPatrolRoundCreating.value, false)
})

test('group tabs add, switch, delete pending tabs and disable deletion after submission', async () => {
  const compiler = createRequire(require.resolve('vue/package.json'))('@vue/compiler-sfc')
  const esbuild = createRequire(require.resolve('vite'))('esbuild')
  const css = []
  const bundle = await esbuild.build({
    stdin: { contents: `import {createApp,h,reactive} from 'vue';import Tabs from './FrontlinePqcGroupTabs.vue';
      const state=reactive({groups:[{groupNo:1,hasSubmission:true,fillState:'complete'},{groupNo:2,hasSubmission:false,fillState:'empty'}],selectedGroupNo:1,disabled:false});
      window.groupState=state;window.groupEvents=[];
      createApp({setup:()=>()=>h(Tabs,{...state,
        onSelect:n=>{state.selectedGroupNo=n;window.groupEvents.push(['select',n])},
        onCreate:()=>{state.groups.push({groupNo:3,hasSubmission:false,fillState:'empty'});window.groupEvents.push(['create'])},
        onDelete:n=>{state.groups=state.groups.filter(g=>g.groupNo!==n);window.groupEvents.push(['delete',n])}
      })}).mount('#app');`, resolveDir: dir, loader: 'ts' },
    bundle: true, write: false, format: 'iife',
    define: { 'process.env.NODE_ENV': '"test"', __VUE_OPTIONS_API__: 'true', __VUE_PROD_DEVTOOLS__: 'false', __VUE_PROD_HYDRATION_MISMATCH_DETAILS__: 'false' },
    plugins: [{ name: 'vue', setup(build) { build.onLoad({ filter: /\.vue$/ }, ({ path: filename }) => {
      const parsed = compiler.parse(fs.readFileSync(filename, 'utf8'), { filename })
      assert.deepEqual(parsed.errors, [])
      const script = compiler.compileScript(parsed.descriptor, { id: 'groups-test', inlineTemplate: true })
      parsed.descriptor.styles.forEach(style => css.push(require('sass').compileString(style.content).css))
      return { contents: script.content, loader: 'ts', resolveDir: dir }
    }) } }]
  })
  const browser = await require('playwright').chromium.launch({ headless: true })
  try {
    const page = await browser.newPage({ viewport: { width: 780, height: 260 } })
    const errors = []; page.on('pageerror', error => errors.push(error.message))
    await page.setContent(`<style>:root{--frontline-line:#cbd6ce;--frontline-ink:#111a15;--frontline-dark:#24322b}*{box-sizing:border-box}body{margin:0}${css.join('\n')}</style><div id="app"></div>`)
    await page.addScriptTag({ content: bundle.outputFiles[0].text })
    const color = name => page.getByRole('tab', { name, exact: true }).evaluate(el => getComputedStyle(el).color)
    assert.equal(await color('第 1 组'), 'rgb(112, 219, 168)')
    assert.equal(await color('第 2 组'), 'rgb(255, 255, 255)')
    await page.evaluate(() => { window.groupState.groups[1].fillState = 'partial' })
    await page.waitForFunction(() => document.querySelector('[data-pqc-inspection-group="2"]').dataset.fillState === 'partial')
    assert.equal(await color('第 2 组'), 'rgb(255, 214, 102)')
    assert.equal(await page.getByRole('button', { name: '删除第 1 组', exact: true }).isDisabled(), true)
    await page.getByRole('tab', { name: '第 2 组' }).click()
    assert.equal(await page.getByRole('tab', { name: '第 2 组' }).getAttribute('aria-selected'), 'true')
    assert.equal(await color('第 2 组'), 'rgb(255, 214, 102)')
    assert.equal(await color('第 1 组'), 'rgb(112, 219, 168)')
    await page.getByRole('button', { name: '新增检验组' }).click()
    await page.getByRole('tab', { name: '第 3 组' }).waitFor()
    await page.getByRole('button', { name: '删除第 2 组', exact: true }).click()
    assert.equal(await page.getByRole('tab', { name: '第 2 组' }).count(), 0)
    await page.evaluate(() => { window.groupState.groups[1].hasSubmission = true })
    await page.waitForFunction(() => document.querySelector('[aria-label="删除第 3 组"]').disabled)
    await page.setViewportSize({ width: 390, height: 260 })
    await page.evaluate(() => { window.groupState.groups = Array.from({ length: 30 }, (_, i) => ({ groupNo: i + 1, hasSubmission: i === 0, fillState: 'empty' })) })
    await page.getByRole('tab', { name: '第 30 组' }).waitFor()
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true)
    assert.equal(await page.getByRole('button', { name: '新增检验组' }).isVisible(), true)
    assert.deepEqual(errors, [])
  } finally { await browser.close() }
})
