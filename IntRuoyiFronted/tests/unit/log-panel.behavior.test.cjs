const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vue = require('vue')
const sfc = require('vue/compiler-sfc')
const ts = require('typescript')
const source = fs.readFileSync(require('node:path').resolve(__dirname, '../../src/views/system/operatelog/BusinessLogPanel.vue'), 'utf8')
const { descriptor } = sfc.parse(source)
const code = ts.transpileModule(sfc.compileScript(descriptor, { id: 'panel' }).content, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
function harness(overrides = {}, mode = async () => ({ auditEnabled: true })) {
  const allowed = vue.ref(true)
  const props = vue.reactive({ source: { id: 'test', label: '日志', permissions: ['query'], fields: [{ key: 'objectId', label: '对象', required: true }], read: async () => ({ list: [{ id: 1 }], total: 30 }), ...overrides } })
  const modules = { vue, '@/directives/permission/hasPermi': { hasPermission: () => allowed.value }, '@/components/BusinessData/ReadableData.vue': {}, '@/utils/formatTime': { formatDate: d => d.toISOString() }, '@/views/mes/pro/processpool/components/businessEvidenceDisplay': { businessValueLabel: (_, v) => String(v), businessFieldLabel: k => k }, '@/api/system/gxpAuditMode': { getGxpAuditRuntimeMode: mode } }
  const m = { exports: {} }
  const globals = { ref: vue.ref, reactive: vue.reactive, computed: vue.computed, watch: vue.watch, onBeforeUnmount() {}, useRoute: () => ({ query: {} }) }
  new Function('require', 'module', 'exports', ...Object.keys(globals), code)(id => { if (!(id in modules)) throw Error(id); return modules[id] }, m, m.exports, ...Object.values(globals))
  const scope = vue.effectScope()
  const panel = scope.run(() => m.exports.default.setup(props, { expose() {} }))
  panel.query.objectId = '10'
  return { panel, props, allowed, stop: () => scope.stop() }
}
test('template compiles', () => assert.deepEqual(sfc.compileTemplate({ source: descriptor.template.content, filename: 'panel.vue', id: 'panel' }).errors, []))
test('disabled audit never reads; ordinary sources never check audit mode', async () => {
  let reads = 0, checks = 0
  const mode = async () => { checks++; return { auditEnabled: false } }
  const h = harness({ audit: true, read: async () => { reads++; return { list: [], total: 0 } } }, mode)
  await h.panel.search(); assert.equal(h.panel.auditDisabled.value, true); assert.equal(reads, 0)
  h.props.source.audit = false
  await h.panel.search(); assert.equal(reads, 1); assert.equal(checks, 1); h.stop()
})
test('pagination and detail keep submitted conditions; failed detail closes dialog', async () => {
  const calls = []
  const h = harness({ read: async p => { calls.push({ ...p }); return { list: [{ id: 1 }], total: 30 } }, detail: async (_, p) => { assert.equal(p.objectId, '10'); throw Error('详情失败') } })
  await h.panel.search(); h.panel.query.objectId = '99'
  await h.panel.showDetail(h.panel.rows.value[0]); assert.equal(h.panel.detailVisible.value, false); assert.equal(h.panel.error.value, '详情失败')
  h.panel.query.pageNo = 2; await h.panel.changePage()
  assert.equal(calls[1].objectId, '10'); assert.equal(calls[1].pageNo, 2); h.stop()
})
test('revoked permission and switched sources discard late responses', async () => {
  let resolve
  const h = harness({ read: () => new Promise(r => { resolve = r }) })
  const pending = h.panel.search(); h.allowed.value = false; await vue.nextTick()
  resolve({ list: [{ id: 7 }], total: 1 }); await pending
  assert.deepEqual(h.panel.rows.value, []); assert.equal(h.panel.loading.value, false)
  h.allowed.value = true; await vue.nextTick()
  const second = h.panel.search(); h.props.source = { ...h.props.source, id: 'other' }; await vue.nextTick()
  resolve({ list: [{ id: 8 }], total: 1 }); await second
  assert.deepEqual(h.panel.rows.value, []); h.stop()
})

test('datetime query fields use backend timestamp format while text fields retain inputs', () => {
  assert.match(descriptor.template.content, /el-date-picker v-else-if="field.type === 'datetime'"/)
  assert.match(descriptor.template.content, /value-format="YYYY-MM-DD HH:mm:ss"/)
  assert.match(descriptor.template.content, /el-input v-else v-model="query\[field.key\]"/)
})

test('readable details format declared timestamps without changing identifiers or raw evidence', () => {
  const h = harness()
  h.panel.detail.value = { occurredAt: 1795977441000, createTime: 1795977441000, issuedAt: 1795977441000, expiresAt: 1795977441000, accessEventId: 1795977441000, requestId: '1795977441000' }
  const result = JSON.parse(h.panel.readableDetail.value)
  for (const key of ['occurredAt', 'createTime', 'issuedAt', 'expiresAt']) assert.equal(result[key], new Date(1795977441000).toISOString())
  assert.equal(result.accessEventId, 1795977441000)
  assert.equal(result.requestId, '1795977441000')
  assert.equal(h.panel.detail.value.occurredAt, 1795977441000)
  h.stop()
})
