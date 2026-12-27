const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { computed, reactive, ref, watch, effectScope } = require('vue')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
const block = source.slice(source.indexOf('const normalizeActiveOrderKeyword ='),
  source.indexOf('// Completion and loss'))
const code = ts.transpileModule(block, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText

test('PQC picker reloads after release and never selects a stale search result', async () => {
  const search = source.slice(source.indexOf('let pqcOrderSearchTimer:'), source.indexOf('const handleSelectActiveOrder ='))
  const searchCode = ts.transpileModule(search, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const activePicker = ref('order'), activeOrderKeyword = ref(''), chosen = [], timers = new Set()
  const deviceState = reactive({ activeOrderOptions: [], lastError: '当前订单已不可用' })
  const order = { workOrderCode: 'MO25', batchCode: 'B25', readBlocked: false }
  let finish
  const deps = {
    computed, watch, activePicker, activeOrderKeyword, deviceState, isPqcMode: ref(true),
    initialHandoffEpoch: 1, route: { path: '/pqc' }, frontlinePagePath: '/pqc',
    onDeactivated() {}, onBeforeUnmount() {}, showFrontlineError: assert.fail,
    window: { setTimeout(fn) { timers.add(fn); return fn }, clearTimeout(fn) { timers.delete(fn) } },
    handleSelectActiveOrder: item => chosen.push(item.workOrderCode),
    loadFrontlinePqcActiveOrders: (state, current) => new Promise(resolve => {
      finish = () => {
        if (current()) { state.activeOrderOptions = [order]; state.lastError = undefined }
        resolve()
      }
    })
  }
  const scope = effectScope()
  try {
    const picker = scope.run(() => Function(...Object.keys(deps), code + searchCode +
      ';return { filteredActiveOrderOptions, handleActiveOrderSearchEnter }')(...Object.values(deps)))
    activeOrderKeyword.value = 'MO'
    activeOrderKeyword.value = 'MO25'
    assert.equal(timers.size, 1)
    Array.from(timers)[0]()
    finish()
    await Promise.resolve()
    assert.equal(picker.filteredActiveOrderOptions.value[0].workOrderCode, 'MO25')
    assert.deepEqual(chosen, [])
    const pending = picker.handleActiveOrderSearchEnter()
    activePicker.value = undefined
    finish()
    await pending
    assert.deepEqual(chosen, [])
    activePicker.value = 'order'
    const fresh = picker.handleActiveOrderSearchEnter()
    assert.equal(timers.size, 0)
    finish()
    await fresh
    assert.deepEqual(chosen, ['MO25'])
  } finally {
    scope.stop()
  }
})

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
