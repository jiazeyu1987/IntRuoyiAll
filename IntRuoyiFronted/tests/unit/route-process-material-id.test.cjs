const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { test } = require('node:test')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/route/RouteFlowGraphDesigner.vue'), 'utf8')
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('designer.ts', script, ts.ScriptTarget.Latest, true)
const names = ['numericValue', 'positiveNumber', 'resolveOutputMaterialFactors', 'handleOutputMaterialFactorChange', 'normalizeRouteProcessMaterialId', 'normalizeRouteProcessMaterialIds', 'mergeRouteProcessMaterialOptions', 'getSelectedRouteProcessMaterialIds', 'handleRouteProcessMaterialSuggestionSelect', 'handleRouteProcessMaterialIdsChange', 'getSelectedRouteProcessMaterialOptions', 'removeRouteProcessMaterial', 'handleOutputCompletionModeChange', 'buildSelectedProcessRecordBindingConfigSaveRow']
const declarations = ast.statements.filter(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
assert.equal(declarations.length, names.length)
const code = ts.transpileModule(declarations.map(s => s.getText(ast)).join('\n') + `\nexports.actions = { ${names.join(',')} };`, {compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText
function page() {
  const draft = {inputMaterialIds:[],outputMaterialIds:[]}
  const ctx = {exports:{}, selectedProcessAttributes:draft, selectedProcessAttributeDrafts:{p:draft}, routeProcessMaterialOptions:{value:[]}, selectedRouteProcessMaterialOptions:{value:[]}, recordBindingEditorDisabled:{value:false}, routeProcessMaterialSearchKeywords:{input:'',output:''}, ensureSelectedProcessAttributeDraft:()=>({routeProcessId:'p',draft}),markGraphDraftChanged() {}}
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
