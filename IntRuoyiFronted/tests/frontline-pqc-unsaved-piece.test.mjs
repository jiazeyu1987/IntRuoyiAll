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
