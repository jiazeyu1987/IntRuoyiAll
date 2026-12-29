const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const path = 'src/views/dcc/registration-certificate/index/'
const read = name => fs.readFileSync(name, 'utf8')
const component = parse(read(path + 'RegistrationCertificateStatistics.vue')).descriptor
const script = compileScript(component, { id: 'statistics-test' })

function setup(t, authorized = true) {
  const pending = []
  const allowed = vue.ref(authorized)
  const source = ts.transpileModule(script.content, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const exports = {}
  const dependencies = {
    vue,
    '@/config/axios': { default: { get(options) {
      return new Promise((resolve, reject) => pending.push({ options, resolve, reject }))
    } } },
    '@/utils/permission': { checkPermi(keys) {
      assert.deepEqual(keys, ['dcc:registration-certificate:query-current'])
      return allowed.value
    } }
  }
  new Function('exports', 'require', 'ref', 'computed', 'watch', source)(
    exports, id => dependencies[id], vue.ref, vue.computed, vue.watch
  )
  const scope = vue.effectScope()
  t.after(() => scope.stop())
  const state = scope.run(() => exports.default.setup({}, { expose() {} }))
  return { pending, allowed, state }
}

function report() {
  const keys = ['total', 'second', 'third', 'ceTotal', 'ceSecond', 'ceThird', 'fda', 'fdaK', 'fdaP']
  return Object.fromEntries(keys.map(key => [key, { effective: 0, invalid: 0, total: 0 }]))
}

test('the list owns one statistics strip in the results above the search bar', () => {
  const list = read(path + 'index.vue')
  const at = list.indexOf('<RegistrationCertificateStatistics')
  assert.ok(at > list.indexOf('class="catalog-results"') && at < list.indexOf('</ListFilters>'))
  const filters = read(path + 'ListFilters.vue')
  assert.ok(filters.indexOf('<slot name="statistics"') >= 0)
  assert.ok(filters.indexOf('<slot name="statistics"') < filters.indexOf('class="search-bar"'))
  assert.match(list, /条明细.*张证件/)
  for (const file of ['Home/Index.vue', 'Profile/components/ProfileWorkbench.vue']) {
    assert.doesNotMatch(read('src/views/' + file), /RegistrationCertificateStatistics/)
  }
  assert.deepEqual(compileTemplate({
    id: 'statistics-test', source: component.template.content, compilerOptions: { bindingMetadata: script.bindings }
  }).errors, [])
})

test('global counts are independent of filters, pagination and stale responses', async t => {
  const { state, pending } = setup(t)
  const old = state.load()
  const current = state.load()
  assert.deepEqual(pending[1].options, { url: '/dcc/registration-certificates/statistics' })
  const counts = report()
  counts.fdaK = { effective: 5, invalid: 1, total: 6 }
  counts.fdaP = { effective: 2, invalid: 1, total: 3 }
  counts.fda = { effective: 7, invalid: 2, total: 9 }
  pending[1].resolve(counts)
  await current
  pending[0].reject(new Error('previous request'))
  await old
  assert.deepEqual(state.data.value, counts)
  assert.equal(state.error.value, '')
  assert.equal(state.loading.value, false)
})

test('a domestic-only response and mismatched totals are errors, real zeroes can be retried', async t => {
  const { state, pending } = setup(t)
  const missing = report()
  delete missing.ceTotal
  const mismatch = report()
  mismatch.fda.total = 1
  const missingP = report()
  delete missingP.fdaP
  for (const data of [missing, mismatch, missingP]) {
    const load = state.load()
    pending.at(-1).resolve(data)
    await load
    assert.match(state.error.value, /统计数据不完整/)
    assert.equal(state.data.value, undefined)
  }
  const retry = state.load()
  pending.at(-1).resolve(report())
  await retry
  assert.equal(state.error.value, '')
  assert.deepEqual(state.data.value, report())
})

test('without query permission no request is made and revocation invalidates an in-flight report', async t => {
  const { state, pending, allowed } = setup(t, false)
  await state.load()
  assert.equal(pending.length, 0)
  allowed.value = true
  await vue.nextTick()
  assert.equal(pending.length, 1)
  allowed.value = false
  await vue.nextTick()
  pending[0].resolve(report())
  await vue.nextTick()
  assert.equal(state.data.value, undefined)
  assert.equal(state.loading.value, false)
})
