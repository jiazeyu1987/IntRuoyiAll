const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/erp/product/product/index.vue'), 'utf8')
const body = source.match(/const handleDeleted = async \(\) => \{([\s\S]*?)\n\}/)[1]
const AsyncFunction = Object.getPrototypeOf(async function () {}).constructor
const handler = new AsyncFunction('getList', 'queryParams', 'list', 'total', body)

test('deleting final row of last page reloads preceding page and preserves conditions', async () => {
  const query = { pageNo: 3, pageSize: 10, barCode: 'ONLY-TASK', listFilters: 'saved-filter' }
  const list = { value: [] }
  const total = { value: 20 }
  const pages = []
  await handler(async () => { pages.push(query.pageNo) }, query, list, total)
  assert.deepEqual(pages, [3, 2])
  assert.equal(query.barCode, 'ONLY-TASK')
  assert.equal(query.listFilters, 'saved-filter')
})

test('first page with zero results remains page one', async () => {
  const query = { pageNo: 1, pageSize: 10 }
  let reloads = 0
  await handler(async () => { reloads++ }, query, { value: [] }, { value: 0 })
  assert.equal(query.pageNo, 1)
  assert.equal(reloads, 1)
})

test('nonempty current page remains unchanged after deletion', async () => {
  const query = { pageNo: 2, pageSize: 10 }
  let reloads = 0
  await handler(async () => { reloads++ }, query, { value: [{ id: 99 }] }, { value: 11 })
  assert.equal(query.pageNo, 2)
  assert.equal(reloads, 1)
})

test('delete action passes selected row id and existing delete permission to shared confirmation', () => {
  assert.match(source, /label="操作" fixed="right" width="230"/)
  assert.match(source, /<DataSyncDelete[\s\S]*?permission="erp:product:delete"[\s\S]*?:remove="\(\) => ProductApi.deleteProduct\(row.id\)"[\s\S]*?@success="handleDeleted"/)
  assert.match(source, /:label="`物料 \$\{row.barCode\} \$\{row.name\}`"/)
})
