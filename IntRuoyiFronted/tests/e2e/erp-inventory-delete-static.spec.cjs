const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const vm = require('node:vm')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../..')
const file = path.join(root, 'src/views/erp/production/inventory-list/index.vue')
const source = fs.readFileSync(file, 'utf8')
const api = fs.readFileSync(path.join(root, 'src/api/erp/production/inventory-list/index.ts'), 'utf8')
const { descriptor, errors } = parse(source)
assert.deepEqual(errors, [])
const script = compileScript(descriptor, { id: 'inventory-delete' })
const template = compileTemplate({ source: descriptor.template.content, filename: file, id: 'inventory-delete', compilerOptions: { bindingMetadata: script.bindings } })
assert.deepEqual(template.errors, [])
assert.match(source, /label="操作" fixed="right" width="170"/)
assert.match(source, /<DataSyncEditHistory[^>]+>[\s\S]*?<DataSyncDelete/)
assert.match(source, /permission="erp:data-inventory:operate"/)
assert.match(source, /:remove="\(\) => ErpInventoryListApi.delete\(row.id\)"/)
assert.match(source, /@success="handleDeleted"/)
assert.match(api, /request.delete\(\{ url: `\/erp\/inventory-list\/delete`, params: \{ id \} \}\)/)
const handler = source.match(/const handleDeleted = async \(\) => \{([\s\S]*?)\n\}/)
assert(handler)
;(async () => {
  for (const [pageNo, rowCount, expected] of [[1, 1, 1], [3, 1, 2], [3, 2, 3]]) {
    let calls = 0
    const queryParams = { pageNo, pageSize: 10, materialNumber: 'OWN', listFilters: '["kept"]' }
    const before = { ...queryParams }
    const ctx = { queryParams, list: { value: Array(rowCount).fill({ id: 17 }) }, getList: async () => { calls++ } }
    await vm.runInNewContext('(async () => {' + handler[1] + '})()', ctx)
    assert.equal(queryParams.pageNo, expected)
    assert.equal(calls, 1)
    for (const field of ['pageSize', 'materialNumber', 'listFilters']) assert.equal(queryParams[field], before[field])
  }
  console.log('PASS inventory delete Vue compile, row-id wiring, existing permission, page retreat and filter retention')
})().catch(error => { console.error(error); process.exitCode = 1 })
