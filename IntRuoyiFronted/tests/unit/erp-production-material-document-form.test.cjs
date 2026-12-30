const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const compiler = require('vue/compiler-sfc')
const ts = require('typescript')

const filename = path.resolve(__dirname, '../../src/views/erp/production/components/ProductionMaterialDocumentForm.vue')
const descriptor = compiler.parse(fs.readFileSync(filename, 'utf8')).descriptor
const compiled = compiler.compileScript(descriptor, { id: 'material-document-form-test' }).content
const javascript = ts.transpileModule(compiled, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 } }).outputText
function form(props) {
  const module = { exports: {} }
  const events = []
  const requireDependency = (name) => {
    if (name === 'vue') return { defineComponent: (component) => component }
    if (name === '@/utils/formatTime') return { formatDate: (date) => {
      assert.ok(date instanceof Date)
      return require('dayjs')(date).format('YYYY-MM-DD HH:mm:ss')
    } }
    throw new Error(`Unexpected dependency ${name}`)
  }
  new Function('require', 'exports', 'ref', 'nextTick', 'useMessage', javascript)(requireDependency, module.exports,
    (value) => ({ value }), (callback) => Promise.resolve().then(callback), () => ({ success() {} }))
  const state = module.exports.default.setup(props, { expose() {}, emit: (...event) => events.push(event) })
  state.formRef.value = { clearValidate() {}, async validate() {} }
  return { state, events }
}
const detail = () => ({
  id: 10, sourceBillNo: 'ERP-1', billDate: null, departmentName: null, description: 'old',
  sourceFormId: 'PRD_PickMtrl', sourceFid: 'source-1', documentStatus: 'C',
  items: [{ id: 20, materialNumber: 'M-1', materialName: 'material', unitName: null,
    productionOrderNo: null, requestedQuantity: '0.000000', actualQuantity: '1.000000', sourceEntryId: 'entry-1' }]
})
test('单据日期按后端毫秒值回填，读取其他单据时拒绝编辑', async () => {
  const { state } = form({ title: '新建生产领料单',
    get: async () => ({ ...detail(), billDate: new Date(2026, 11, 29, 10).getTime() }) })
  await state.open(10)
  assert.equal(state.form.value.billDate, '2026-12-29 10:00:00')
  await assert.rejects(state.open(11), /不一致/)
  assert.equal(state.visible.value, false)
})
test('editing reads actual detail, keeps identity and submits only business fields with nullable values', async () => {
  let submitted
  const { state, events } = form({ title: '新建生产领料单', get: async () => detail(), create: async () => { throw new Error('create must not run') },
    update: async (request) => { submitted = request; return true } })
  await state.open(10)
  assert.equal(state.editingId.value, 10)
  assert.equal(state.form.value.sourceBillNo, 'ERP-1')
  assert.equal(state.form.value.items[0].id, 20)
  state.form.value.description = null
  await state.submit()
  assert.equal(submitted.id, 10)
  assert.equal(submitted.billDate, null)
  assert.equal(submitted.description, null)
  assert.equal(submitted.items[0].productionOrderNo, null)
  assert.equal(submitted.items[0].unitName, null)
  assert.equal(submitted.items[0].requestedQuantity, 0)
  for (const field of ['sourceBillNo', 'sourceFormId', 'sourceFid', 'documentStatus']) assert.equal(field in submitted, false)
  assert.equal('sourceEntryId' in submitted.items[0], false)
  assert.deepEqual(events, [['success', true]])
})
test('saving blocks repeated submission until the current request completes', async () => {
  let complete
  let calls = 0
  const pending = new Promise((resolve) => { complete = resolve })
  const { state, events } = form({ title: '新建生产领料单', create: async () => { calls++; await pending; return 1 } })
  await state.open()
  const first = state.submit()
  await Promise.resolve()
  await state.submit()
  assert.equal(calls, 1)
  complete()
  await first
  assert.deepEqual(events, [['success', false]])
  assert.equal(state.saving.value, false)
})
test('detail failure closes the empty form and propagates the error', async () => {
  const failure = new Error('detail unavailable')
  const { state } = form({ title: '新建生产领料单', get: async () => { throw failure }, create: async () => 1 })
  await assert.rejects(state.open(10), failure)
  assert.equal(state.visible.value, false)
  assert.equal(state.loading.value, false)
})
