const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { test } = require('node:test')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const { ref, computed } = require('vue')

const source = readFileSync('src/views/mes/pro/feedback/PqcProductionProgress.vue', 'utf8')
const script = parse(source).descriptor.scriptSetup.content
const { outputText } = ts.transpileModule(script.slice(script.indexOf('const props =')), {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
})

function setup(getPqcProductionProgress, width = ref(1366), height = ref(768)) {
  const context = {
    displayDecimal: require("../helpers/load-source-module.cjs")("src/utils/decimalDisplay.ts").displayDecimal,
    ref, computed, onBeforeUnmount() {},
    useWindowSize: () => ({ width, height }), useResizeObserver() {},
    defineProps: () => ({ order: { activeOrderId: 37, productionProgressPercent: 22.5 } }),
    ProFeedbackApi: { getPqcProductionProgress }
  }
  return new Function(...Object.keys(context),
    outputText + '\nreturn { load, cancel, rows, error, loading, percent, ratio, formatQuantity, columns }')(...Object.values(context))
}

test('the picker shows the reported percentage and loads only the opened order on demand', async () => {
  const requests = []
  const rows = [{ processName: '小包装', submittedQuantity: 123, targetQuantity: 200 }]
  const state = setup(async id => { requests.push(id); return rows })
  assert.equal(state.percent.value, 22.5)
  assert.deepEqual(requests, [])
  assert.match(source, /@before-show="load"/)
  assert.match(source, /@before-hide="cancel"/)
  await state.load()
  assert.deepEqual(requests, [37])
  assert.deepEqual(state.rows.value, rows)
  assert.equal(state.ratio(rows[0]), 61.5)
  assert.equal(state.ratio({ submittedQuantity: 99999, targetQuantity: 100000 }), 99.9)
  assert.equal(state.ratio({ submittedQuantity: 205, targetQuantity: 200 }), 100)
})

test('product counts use 支 and round only for display, preserving the quantity used for progress', async () => {
  const row = { submittedQuantity: 48.2367, totalLossQuantity: 0, targetQuantity: 100 }
  const state = setup(async () => [row])
  await state.load()
  for (const key of Object.keys(row)) assert.ok(source.includes('{{ formatQuantity(row.' + key + ') }}'))
  assert.deepEqual(Object.values(row).map(state.formatQuantity), ['48.24 支', '0 支', '100 支'])
  assert.equal(state.formatQuantity(undefined), '数量无效')
  assert.equal(state.rows.value[0].submittedQuantity, 48.2367)
  assert.equal(state.ratio(state.rows.value[0]), 48.2)
})

test('all processes remain in route order when the viewport needs multiple columns', async () => {
  const width = ref(1366)
  const height = ref(768)
  const rows = Array.from({ length: 15 }, (_, i) => ({ routeProcessId: i + 1 }))
  const state = setup(async () => rows, width, height)
  await state.load()
  assert.deepEqual(state.columns.value, [rows])
  height.value = 450
  assert.deepEqual(state.columns.value.map(column => column.length), [8, 7])
  assert.deepEqual(state.columns.value.flat(), rows)
  width.value = 400
  assert.deepEqual(state.columns.value, [rows])
})

test('reopening the popover discards late results and surfaces load errors', async () => {
  let finish
  const deferred = new Promise(resolve => { finish = resolve })
  let calls = 0
  const state = setup(async () => {
    if (++calls === 1) return deferred
    if (calls === 2) throw new Error('订单已不在检验填报范围')
    return [{ processName: '成型' }]
  })
  const pending = state.load()
  assert.equal(state.loading.value, true)
  state.cancel()
  await state.load()
  assert.equal(state.error.value, '订单已不在检验填报范围')
  assert.equal(state.loading.value, false)
  await state.load()
  finish([{ processName: '旧数据' }])
  await pending
  assert.equal(state.error.value, '')
  assert.deepEqual(state.rows.value, [{ processName: '成型' }])
})
