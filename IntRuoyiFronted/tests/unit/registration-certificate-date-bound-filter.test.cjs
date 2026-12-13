const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const cache = {}
function load(name) {
  if (cache[name]) return cache[name]
  const result = {}; cache[name] = result
  const source = ts.transpileModule(fs.readFileSync(`src/hooks/web/${name}.ts`, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  new Function('exports', 'require', source)(result, id => {
    if (id === 'vue') return vue
    if (id === 'element-plus') return { ElMessage: { error: message => { throw Error(message) }, warning: message => { throw Error(message) } } }
    if (id.startsWith('@/hooks/web/')) return load(id.split('/').pop())
    throw Error(id)
  })
  return result
}
for (const [suffix, operator] of [['Start', 'gte'], ['End', 'lte']]) {
  test(`date ${suffix} keeps the inclusive bound through quick and column serialization`, async () => {
    const definition = { key: `approval${suffix}`, queryParamKey: `approval${suffix}`, label: suffix, type: 'date', operators: [operator] }
    const params = {}
    const filter = load('useTableQuickFilter').useTableQuickFilter('date-bound', [definition], params, async () => {})
    assert.equal(filter.state.operator, operator)
    filter.updateState({ value: '2026-12-02' })
    await filter.applyQuickFilter()
    assert.equal(params[definition.key], '2026-12-02')
    const wire = load('useListColumnFilter').serializeListFilters([{ key: definition.key, operator, value: '2026-12-02' }], [definition])
    assert.deepEqual(JSON.parse(wire), [{ key: definition.key, operator, value: '2026-12-02' }])
  })
}
test('switching from text to either date bound resets to its declared operator', async () => {
  const definitions = [
    { key: 'productName', label: 'Product', type: 'text', queryParamKey: 'productName' },
    { key: 'approvalStart', label: 'Start', type: 'date', queryParamKey: 'approvalStart', operators: ['gte'] },
    { key: 'approvalEnd', label: 'End', type: 'date', queryParamKey: 'approvalEnd', operators: ['lte'] }
  ]
  const filter = load('useTableQuickFilter').useTableQuickFilter('switch-bound', definitions, {}, async () => {})
  assert.equal(filter.state.operator, 'contains')
  filter.updateState({ fieldKey: 'approvalStart' })
  await vue.nextTick()
  assert.equal(filter.state.operator, 'gte')
  filter.updateState({ fieldKey: 'approvalEnd' })
  await vue.nextTick()
  assert.equal(filter.state.operator, 'lte')
  filter.updateState({ fieldKey: 'productName' })
  await vue.nextTick()
  assert.equal(filter.state.operator, 'contains')
})
