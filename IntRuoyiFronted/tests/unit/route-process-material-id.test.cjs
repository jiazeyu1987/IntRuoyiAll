const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { test } = require('node:test')
const groupModule = { exports: {} }
vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/route/routeMaterialGroups.ts'), 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText, groupModule)
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/route/RouteFlowGraphDesigner.vue'), 'utf8')
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('designer.ts', script, ts.ScriptTarget.Latest, true)
const names = ['inputClasses', 'copyReplacements', 'changeInputReplacements', 'formatRouteProcessMaterialSummaryLine', 'buildRouteProcessMaterialSummaryValue', 'changeMaterialGroups', 'numericValue', 'positiveNumber', 'resolveOutputMaterialFactors', 'handleOutputMaterialFactorChange', 'normalizeRouteProcessMaterialId', 'normalizeRouteProcessMaterialIds', 'mergeRouteProcessMaterialOptions', 'getSelectedRouteProcessMaterialIds', 'handleRouteProcessMaterialSuggestionSelect', 'handleRouteProcessMaterialIdsChange', 'getSelectedRouteProcessMaterialOptions', 'removeRouteProcessMaterial', 'handleOutputCompletionModeChange', 'buildSelectedProcessRecordBindingConfigSaveRow']
const declarations = ast.statements.filter(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
assert.equal(declarations.length, names.length)
const code = ts.transpileModule(declarations.map(s => s.getText(ast)).join('\n') + `\nexports.actions = { ${names.join(',')} };`, {compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText
function page() {
  const draft = {inputMaterialIds:[],outputMaterialIds:[]}
  const ctx = {exports:{}, ...groupModule.exports, selectedProcessAttributes:draft, selectedProcessAttributeDrafts:{p:draft}, routeProcessMaterialOptions:{value:[]}, selectedRouteProcessMaterialOptions:{value:[]}, recordBindingEditorDisabled:{value:false}, routeProcessMaterialSearchKeywords:{input:'',output:''}, ensureSelectedProcessAttributeDraft:()=>({routeProcessId:'p',draft}),markGraphDraftChanged() {}}
  vm.runInNewContext(code,ctx)
  return {ctx, ...ctx.exports.actions}
}
test('route material selection preserves neighboring long IDs through display, JSON save and removal',()=>{
  const p=page()
  const ids=['2118187830180417536','2118187830180417537']
  const items=ids.map((id,i)=>({id,code:`M${i}`,name:`material${i}`}))
  p.mergeRouteProcessMaterialOptions(items)
  items.forEach(item=>p.handleRouteProcessMaterialSuggestionSelect('input',item))
  assert.deepEqual(JSON.parse(JSON.stringify(p.ctx.selectedProcessAttributes.inputMaterialIds)),ids)
  assert.deepEqual(JSON.parse(JSON.stringify(p.getSelectedRouteProcessMaterialOptions('input'))).map(x=>x.id),ids)
  p.removeRouteProcessMaterial('input',ids[0])
  assert.deepEqual(JSON.parse(JSON.stringify(p.ctx.selectedProcessAttributes.inputMaterialIds)),[ids[1]])
  p.handleRouteProcessMaterialSuggestionSelect('output',items[0])
  assert.deepEqual(JSON.parse(JSON.stringify(p.ctx.selectedProcessAttributes.outputMaterialIds)),[ids[0]])
})
test('already rounded numeric IDs fail instead of being saved as another material',()=>{
  const p=page()
  assert.throws(()=>p.normalizeRouteProcessMaterialIds([Number('2118187830180417537')]),/安全整数/)
  assert.deepEqual(JSON.parse(JSON.stringify(p.normalizeRouteProcessMaterialIds([123,'123','456']))),['123','456'])
})


test('产出判定默认全部完成，按清单任一完成必须保留两种候选规格和输出系数', () => {
  const p = page()
  Object.assign(p.ctx, {
    buildLegacyBatchRecordSaveRows: () => [],
    buildFormBindingSaveRows: () => []
  })
  const draft = p.ctx.selectedProcessAttributes
  draft.routeProcessId = '1001'
  const save = () => p.buildSelectedProcessRecordBindingConfigSaveRow(draft)
  assert.equal(save().outputCompletionMode, 'ALL')
  p.handleOutputCompletionModeChange('ANY')
  const ids = ['2121108964584488960', '2121108964894867456']
  draft.outputMaterialIds = [ids[0]]
  assert.throws(save, /至少需要配置两种/)
  draft.outputMaterialIds = ids
  draft.outputMaterialQuantityFactors = { [ids[0]]: 1, [ids[1]]: 2 }
  const config = JSON.parse(JSON.stringify(save()))
  assert.equal(config.outputCompletionMode, 'ANY')
  assert.deepEqual(config.outputMaterialIds, ids)
  assert.deepEqual(config.outputMaterialQuantityFactors, draft.outputMaterialQuantityFactors)
  p.ctx.recordBindingEditorDisabled.value = true
  p.handleOutputCompletionModeChange('ALL')
  assert.equal(save().outputCompletionMode, 'ANY')
})

test('报工任选一种保留所有候选，至少需要两项且不能与输出分组并用', () => {
  const p = page()
  Object.assign(p.ctx, { buildLegacyBatchRecordSaveRows: () => [], buildFormBindingSaveRows: () => [] })
  const draft = p.ctx.selectedProcessAttributes
  draft.routeProcessId = '1001'
  p.handleOutputCompletionModeChange('REPORT_ANY')
  const save = () => p.buildSelectedProcessRecordBindingConfigSaveRow(draft)
  draft.outputMaterialIds = ['501']
  assert.throws(save, /至少需要配置两种/)
  draft.outputMaterialIds = ['501', '502']
  draft.outputMaterialQuantityFactors = { 501: 1, 502: 2 }
  const config = JSON.parse(JSON.stringify(save()))
  assert.equal(config.outputCompletionMode, 'REPORT_ANY')
  assert.deepEqual(config.outputMaterialIds, ['501', '502'])
  assert.deepEqual(config.outputMaterialQuantityFactors, draft.outputMaterialQuantityFactors)
  draft.outputMaterialGroups = [{ mode: 'ALL', materialIds: draft.outputMaterialIds }]
  assert.throws(save, /分组输出不能同时/)
})

test('输出物料默认各为 1，修改、增删、保存时保留其他物料的独立系数', () => {
  const p = page()
  const [screw, button] = ['2120064532963730869', '2120064532963729506']
  const draft = p.ctx.selectedProcessAttributes
  draft.routeProcessId = '1001'
  Object.assign(p.ctx, { buildLegacyBatchRecordSaveRows: () => [], buildFormBindingSaveRows: () => [] })
  const factors = () => ({ ...p.buildSelectedProcessRecordBindingConfigSaveRow(draft).outputMaterialQuantityFactors })
  p.handleRouteProcessMaterialIdsChange('output', [screw, button])
  assert.deepEqual({ ...draft.outputMaterialQuantityFactors }, { [screw]: 1, [button]: 1 })
  assert.deepEqual(factors(), { [screw]: 1, [button]: 1 })
  p.handleOutputMaterialFactorChange(screw, 0.5)
  p.removeRouteProcessMaterial('output', button)
  assert.deepEqual(factors(), { [screw]: 0.5 })
  p.handleRouteProcessMaterialIdsChange('output', [button, screw])
  assert.deepEqual(factors(), { [screw]: 0.5, [button]: 1 })
  assert.throws(() => p.handleOutputMaterialFactorChange(screw, 0), /必须大于 0/)
})

test('旧路线仅补缺失项，显式无效值和多余物料不能按 1 放行', () => {
  const p = page()
  const ids = ['8', '9']
  const original = { 8: 2 }
  assert.deepEqual({ ...p.resolveOutputMaterialFactors(ids, original) }, { 8: 2, 9: 1 })
  assert.deepEqual(original, { 8: 2 })
  for (const value of [0, -1, 'bad', null]) {
    assert.throws(() => p.resolveOutputMaterialFactors(ids, { 9: value }), /必须大于 0/)
  }
  assert.throws(() => p.resolveOutputMaterialFactors(ids, { 10: 1 }), /不匹配/)
})

test('分组在保存、重开和删料时保留长编号、型号与各自的系数，不修改服务端原对象', () => {
  const p = page()
  Object.assign(p.ctx, { buildLegacyBatchRecordSaveRows: () => [], buildFormBindingSaveRows: () => [] })
  const draft = p.ctx.selectedProcessAttributes
  draft.routeProcessId = '1001'
  const ids = ['2118187830180417536', '2118187830180417537']
  p.handleRouteProcessMaterialIdsChange('input', ['1', '2', '3'])
  p.handleRouteProcessMaterialIdsChange('output', ids)
  p.handleOutputMaterialFactorChange(ids[1], 2)
  p.changeMaterialGroups('input', [{ mode: 'ALL', materialIds: [1] }, { mode: 'ANY', materialIds: [2, 3] }])
  p.handleOutputCompletionModeChange('ANY')
  const models = { [ids[0]]: 'A', [ids[1]]: 'B' }
  p.changeMaterialGroups('output', [{ mode: 'MODEL', materialIds: ids, modelByMaterialId: models }])
  const save = () => JSON.parse(JSON.stringify(p.buildSelectedProcessRecordBindingConfigSaveRow(draft)))
  const payload = save()
  assert.deepEqual(payload.outputMaterialGroups[0].modelByMaterialId, models)
  assert.equal(payload.outputCompletionMode, 'ALL')
  assert.equal(payload.outputMaterialQuantityFactors[ids[1]], 2)
  assert.deepEqual(payload.inputMaterialGroups[1].materialIds, ['2', '3'])
  p.changeMaterialGroups('output', payload.outputMaterialGroups)
  p.removeRouteProcessMaterial('output', ids[0])
  assert.throws(save, /至少需要两种/)
  assert.equal(draft.outputMaterialGroups[0].modelByMaterialId[ids[0]], undefined)
  assert.deepEqual(payload.outputMaterialGroups[0].modelByMaterialId, models)
})

test('两侧分组都拒绝遗漏、重复、歧义型号及非法长编号', () => {
  const { validateMaterialGroups, copyMaterialGroups } = groupModule.exports
  for (const label of ['输入', '输出']) {
    const validate = groups => validateMaterialGroups(label, ['1', '2'], groups)
    assert.throws(() => validate([{ mode: 'ALL', materialIds: [1] }]), /未分组/)
    assert.throws(() => validate([{ mode: 'ANY', materialIds: [1, 1] }]), /重复/)
    assert.throws(() => validate([{ mode: 'MODEL', materialIds: [1, 2], modelByMaterialId: { 1: 'X', 2: ' X ' } }]), /型号/)
    assert.doesNotThrow(() => validate([{ mode: 'ORDER_LIST', materialIds: ['1', '2'] }]))
  }
  assert.throws(() => copyMaterialGroups([{ mode: 'ALL', materialIds: [Number('2118187830180417537')] }]), /安全整数/)
})

test('单一产出可以明确要求正式用料清单校验，保存和重开保留规则及输出系数', () => {
  const p = page()
  Object.assign(p.ctx, { buildLegacyBatchRecordSaveRows: () => [], buildFormBindingSaveRows: () => [] })
  const draft = p.ctx.selectedProcessAttributes
  draft.routeProcessId = '1001'
  const materialId = '2118187830180417537'
  p.handleRouteProcessMaterialIdsChange('output', [materialId])
  p.handleOutputMaterialFactorChange(materialId, 2)
  p.changeMaterialGroups('output', [{ mode: 'ORDER_LIST', materialIds: [materialId] }])
  const save = () => JSON.parse(JSON.stringify(p.buildSelectedProcessRecordBindingConfigSaveRow(draft)))
  const payload = save()
  assert.equal(payload.outputCompletionMode, 'ALL')
  assert.deepEqual(payload.outputMaterialGroups, [{ mode: 'ORDER_LIST', materialIds: [materialId] }])
  assert.deepEqual(payload.outputMaterialQuantityFactors, { [materialId]: 2 })
  p.changeMaterialGroups('output', payload.outputMaterialGroups)
  assert.deepEqual(save(), payload)
  for (const mode of ['ANY', 'MODEL']) {
    p.changeMaterialGroups('output', [{ mode, materialIds: [materialId] }])
    assert.throws(save, /至少需要两种/)
  }
})

test('查看输出物料逐项展示所选工序的实际系数，不拿草稿初始值或其他工序的系数补齐', () => {
  const p = page()
  const ids = ['2118187830180417536', '2118187830180417537']
  p.mergeRouteProcessMaterialOptions(ids.map((id, i) => ({ id, code: `M${i}`, name: i ? '杠杆' : '弹簧' })))
  p.handleRouteProcessMaterialIdsChange('output', ids)
  const factors = { [ids[0]]: 2, [ids[1]]: 1 }
  Object.assign(p.ctx, {
    isProcessDetailFieldEditable: () => false,
    selectedRouteProcessId: { value: 'wash' },
    selectedProcessRouteConfigCache: { value: { batchConfigs: [
      { routeProcessId: 'other', outputMaterialQuantityFactors: { [ids[0]]: 20000 } },
      { routeProcessId: 'wash', outputMaterialQuantityFactors: factors }
    ] } },
    findRouteProcessConfig: (rows, id) => rows.find(row => row.routeProcessId === id)
  })
  const summary = () => p.buildRouteProcessMaterialSummaryValue('output')
  assert.equal(summary(), 'M0 弹簧 · 输出系数：2\nM1 杠杆 · 输出系数：1')
  p.changeMaterialGroups('output', [{ mode: 'ALL', materialIds: ids }])
  delete factors[ids[0]]
  assert.match(summary(), /第1组 · 全部必需：M0 弹簧 · 输出系数：待核实/)
  p.ctx.selectedRouteProcessId.value = 'other'
  assert.match(summary(), /弹簧 · 输出系数：20000/)
  p.ctx.isProcessDetailFieldEditable = () => true
  assert.doesNotMatch(summary(), /输出系数/)
})

test('只读物料摘要区分必需、任选、按清单和明确型号；取消分组后仍按旧格式显示', () => {
  const p = page()
  const ids = ['1', '2', '3', '4', '5', '2118187830180417536', '2118187830180417537']
  p.mergeRouteProcessMaterialOptions(ids.map((id, i) => ({ id, code: `M${i}`, name: `物料${i}` })))
  p.handleRouteProcessMaterialIdsChange('input', ids)
  p.changeMaterialGroups('input', [
    { mode: 'ALL', materialIds: ids.slice(0, 1) },
    { mode: 'ANY', materialIds: ids.slice(1, 3) },
    { mode: 'ORDER_LIST', materialIds: ids.slice(3, 5) },
    { mode: 'MODEL', materialIds: ids.slice(5), modelByMaterialId: { [ids[5]]: 'A', [ids[6]]: 'B' } }
  ])
  const summary = p.buildRouteProcessMaterialSummaryValue('input')
  assert.match(summary, /第1组 · 全部必需：M0/)
  assert.match(summary, /第2组 · 组长任选一种：M1/)
  assert.match(summary, /第3组 · 按订单用料清单：M4/)
  assert.match(summary, /第4组 · 按工单型号（A）：M5/)
  assert.match(summary, /第4组 · 按工单型号（B）：M6/)
  assert.equal(p.buildRouteProcessMaterialSummaryValue('output'), '未配置')
  p.changeMaterialGroups('input', undefined)
  assert.equal(p.buildRouteProcessMaterialSummaryValue('input'), ids.map((_, i) => `M${i} 物料${i}`).join('\n'))
})

test('工序替换只保存用户指定的输入，保留长编号，删除后不影响其他关系', () => {
  const pageState = page()
  const { ctx } = pageState
  ctx.inputReplacementEnabled = { value: true }
  Object.assign(ctx, { buildLegacyBatchRecordSaveRows: () => [], buildFormBindingSaveRows: () => [] })
  const draft = ctx.selectedProcessAttributes
  draft.routeProcessId = '1001'
  const ids = ['2118187830180417536', '2118187830180417537']
  pageState.handleRouteProcessMaterialIdsChange('input', ids)
  const rules = [
    { productCode: 'P', inputIds: ids, materialCode: 'X', quantity: 1, unit: '件', plan: '组合' },
    { productCode: 'Q', inputIds: [ids[0]], materialCode: 'Y' }
  ]
  const save = () => JSON.parse(JSON.stringify(pageState.buildSelectedProcessRecordBindingConfigSaveRow(draft)))
  pageState.changeInputReplacements(rules)
  assert.deepEqual(save().inputReplacements, rules)
  pageState.mergeRouteProcessMaterialOptions(ids.map((id, i) => ({ id, code: 'M' + i, name: '原料' + i })))
  const summary = pageState.buildRouteProcessMaterialSummaryValue('input').split('\n')
  assert.equal(summary[0], 'M0 原料0 · 产品 P（组合） 用 X（共用） 替换，每套 1 件 · 产品 Q 用 Y 替换')
  assert.equal(summary[1], 'M1 原料1 · 产品 P（组合） 用 X（共用） 替换，每套 1 件')
  ctx.inputReplacementEnabled.value = false
  assert.match(pageState.buildRouteProcessMaterialSummaryValue('input'), /工艺映射已关闭/)
  ctx.inputReplacementEnabled.value = true
  pageState.changeInputReplacements([{ ...rules[0], enabled: false }, rules[1]])
  assert.match(pageState.buildRouteProcessMaterialSummaryValue('input'), /本组已停用/)
  assert.equal(save().inputReplacements[0].enabled, false)
  pageState.changeInputReplacements([{ ...rules[0], registrationRequirements: { [ids[0]]: '按钮 ABS' } }, rules[1]])
  assert.deepEqual(save().inputReplacements[0].registrationRequirements, { [ids[0]]: '按钮 ABS' })
  assert.match(pageState.buildRouteProcessMaterialSummaryValue('input'), /注册要求 按钮 ABS · 实际物料 X/)
  pageState.removeRouteProcessMaterial('input', ids[0])
  assert.deepEqual(save().inputReplacements, [{ ...rules[0], inputIds: [ids[1]] }])
  assert.equal(rules[0].inputIds.length, 2)
  pageState.changeInputReplacements([])
  assert.equal(save().inputReplacements, undefined)
})

test('同方案中共用输入的配套关系一起启停，不影响其他输入、产品、备选方案', () => {
  const context = { exports: {} }
  vm.runInNewContext(ts.transpileModule(fs.readFileSync(path.resolve(__dirname,
    '../../src/views/mes/pro/route/components/replacementGroups.ts'), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, context)
  const { replacementGroups, updateReplacement } = context.exports
  const rows = [['1'], ['2'], ['3'], ['1','2'], ['2'], ['2']].map((inputIds, index) => ({
    productCode: index === 4 ? 'Q' : 'P', inputIds, materialCode: 'X' + index, plan: index === 5 ? '备用' : ''
  }))
  assert.deepEqual(Array.from(replacementGroups(rows), group => group.number), [1,1,2,1,3,4])
  const disabled = updateReplacement(rows, 3, { enabled: false })
  assert.deepEqual(disabled.map(row => row.enabled !== false), [false,false,true,false,true,true])
  assert.ok(updateReplacement(disabled, 0, { enabled: true }).every(row => row.enabled !== false))
  assert.ok(rows.every(row => row.enabled === undefined))
  const joined = updateReplacement(disabled, 2, { inputIds: ['1','3'] })
  assert.equal(joined[2].enabled, false)
})
