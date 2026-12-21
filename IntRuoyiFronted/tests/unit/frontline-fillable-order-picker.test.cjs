const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { computed, reactive, ref } = require('vue')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
const block = source.slice(source.indexOf('const normalizeActiveOrderKeyword ='),
  source.indexOf('// Completion and loss'))
const code = ts.transpileModule(block, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText

for (const mode of ['production', 'pqc']) {
  test(`${mode}: blocked orders stay hidden during search and status refresh`, () => {
    const blocked = { workOrderCode: 'FROZEN', batchCode: 'B1', readBlocked: true }
    const healthy = { workOrderCode: 'OPEN', batchCode: 'B2', readBlocked: false }
    const state = reactive({ activeOrderOptions: [blocked, healthy] })
    const keyword = ref('')
    const result = Function('computed', 'deviceState', 'activeOrderKeyword', 'isPqcMode',
      'FRONTLINE_PQC_NO_PENDING_ORDER_TEXT', `${code}; return { filteredActiveOrderOptions, activeOrderPickerEmptyText }`)(
      computed, state, keyword, ref(mode === 'pqc'), '暂无待检工单')
    assert.deepEqual(result.filteredActiveOrderOptions.value.map(o => o.workOrderCode), ['OPEN'])
    keyword.value = 'frozen'
    assert.equal(result.filteredActiveOrderOptions.value.length, 0)
    keyword.value = ' b2 '
    assert.equal(result.filteredActiveOrderOptions.value.length, 1)
    state.activeOrderOptions[1].readBlocked = true
    keyword.value = ''
    assert.equal(result.filteredActiveOrderOptions.value.length, 0)
    assert.equal(result.activeOrderPickerEmptyText.value,
      mode === 'pqc' ? '暂无待检工单' : '当前活跃订单暂不可填写')
    state.activeOrderOptions[0].readBlocked = false
    assert.deepEqual(result.filteredActiveOrderOptions.value.map(o => o.workOrderCode), ['FROZEN'])
    keyword.value = 'FROZEN'
    state.activeOrderOptions = []
    assert.deepEqual(result.filteredActiveOrderOptions.value, [])
    assert.equal(result.activeOrderPickerEmptyText.value,
      mode === 'pqc' ? '暂无待检工单' : '没有活跃订单')
  })
}
