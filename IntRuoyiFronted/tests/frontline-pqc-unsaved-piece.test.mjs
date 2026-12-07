import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
const source = readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', import.meta.url), 'utf8')
const body = source.match(/const confirmPqcPieceContextSwitch = \(\) => \{([\s\S]*?)\n\}/)[1]
function run(changed, answer) {
  const active = { value: 'dimension' }, values = { value: ['1.25'] }
  let prompts = 0
  const result = new Function('hasPqcPieceDraftChanges', 'window', 'activePqcInspectionKey', 'pqcPieceDraftValues', body)(() => changed, { confirm: () => { prompts++; return answer } }, active, values)
  return { result, active: active.value, values: values.value, prompts }
}
test('unchanged default values do not prompt', () => assert.deepEqual(run(false, false), { result: true, active: 'dimension', values: ['1.25'], prompts: 0 }))
test('cancel switching retains numeric piece edits', () => assert.deepEqual(run(true, false), { result: false, active: 'dimension', values: ['1.25'], prompts: 1 }))
test('confirmed switching closes only transient piece editor', () => assert.deepEqual(run(true, true), { result: true, active: undefined, values: [], prompts: 1 }))
test('all piece context selectors invoke the guard', () => {
  for (const name of ['selectPqcInspectionTab', 'selectPqcInspectionRule', 'selectPqcInspectionGroup', 'handleSelectEmployee']) {
    assert.match(source.slice(source.indexOf(`const ${name} =`), source.indexOf(`const ${name} =`) + 280), /confirmPqcPieceContextSwitch/)
  }
})

const progressBody = source.match(/const getPqcProgressText = \(itemKey: PqcInspectionItemKey\) => \{([\s\S]*?)\n\}/)[1]
const progress = new Function('itemKey', 'pqcTaskInspectionItemMap', 'getPqcCompletedCount', 'getPqcItemQuantity', 'getPqcStoredPieceValues', progressBody)
test('choice progress counts explicit failures and identifies default values', () => {
  assert.equal(progress('A', {value:{A:{type:'choice'}}}, () => 2, () => 2, () => ['合格','不合格']), '已有值 2/2 件（含默认值），不合格 1 件；待正式提交')
})
test('numeric progress never claims a failure count or default choice', () => {
  assert.equal(progress('A', {value:{A:{type:'number'}}}, () => 1, () => 2, () => { throw Error('numeric values must not be classified') }), '已有数值 1/2 件；待正式提交')
})
