const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const root = process.cwd()

const read = (file) => fs.readFileSync(path.join(root, file), 'utf8')

const syncApi = read('src/api/erp/sync/index.ts')

assert(
  syncApi.includes('runIncrementalSync'),
  'ERP sync API must expose runIncrementalSync for all manual table sync buttons.'
)
assert(
  syncApi.includes("'/erp/kingdee-sync/incremental-sync'"),
  'Manual incremental sync must use the tenant-scoped ERP API.'
)
assert(
  !syncApi.includes('JobApi.getJobPage') && !syncApi.includes('JobApi.runJob'),
  'Manual incremental sync must not bypass tenant scope through the generic job API.'
)

const pages = [
  ['erp/product/product', 'erp:product:create', 'ProductForm'],
  ['erp/stock/stock', 'erp:data-stock:operate', 'StockCreateForm'],
  ['erp/production/bom-list', 'erp:data-bom:operate', 'BomListForm'],
  ['erp/production/material-list', 'erp:data-material:operate', 'MaterialListCreateForm'],
  ['erp/production/pick-list', 'erp:data-pick:operate', 'ProductionMaterialDocumentForm'],
  ['erp/production/replenishment-list', 'erp:data-replenishment:operate', 'ProductionMaterialDocumentForm'],
  ['erp/production/inventory-list', 'erp:data-inventory:operate', 'InventoryListForm'],
  ['mes/pro/workorder', 'mes:pro-work-order:create', 'WorkOrderForm']
]

for (const [page, permission, component] of pages) {
  const source = read(`src/views/${page}/index.vue`)
  const toolbar = source.slice(source.indexOf('<template #actions>'), source.indexOf('<template #table'))
  assert.doesNotMatch(toolbar, /SyncByCodeButton|RecentFullSyncButton|按编号同步|按天全量同步|增量同步|高级|显示全部/, page)
  assert.doesNotMatch(source, /runIncrementalSync|useErpCodeSyncFilter|handleCodeSynced|clearCodeSyncFilter/, page)
  const buttons = [...toolbar.matchAll(/<el-button\b[^>]*>[\s\S]*?<\/el-button>/g)]
    .map(match => match[0]).filter(button => button.includes('新建'))
  assert.equal(buttons.length, 1, page)
  assert.match(buttons[0], /@click="[^"]+"/, page)
  assert.doesNotMatch(buttons[0], /v-show="false"|v-if="false"/, page)
  assert.ok(buttons[0].includes(permission), page)
  assert.ok(source.includes(`<${component}`), page)
  assert.match(source, /@success="handle(?:FormSuccess|Created)"/, page)
  assert.match(source, /:filter-definitions=/, page)
  assert.match(source, /@column-change=/, page)
}

// 其它模块的独立入口及配置页仍走原有租户范围内的同步接口。
for (const [page, type] of [
  ['erp/purchase/order', 'PURCHASE_ORDER'],
  ['erp/sale/order', 'SALE_ORDER'],
  ['erp/stock/kingdeeStockMove', 'STOCK_MOVE']
]) {
  assert.ok(read(`src/views/${page}/index.vue`).includes(`<RecentFullSyncButton sync-type="${type}"`), page)
}
assert.ok(read('src/views/mes/md/item/index.vue').includes("ErpKingdeeSyncApi.runIncrementalSync('PRODUCT')"))
const settings = read('src/views/erp/sync/config/components/TableAutoSyncSetting.vue')
assert.ok(settings.includes('ErpKingdeeSyncApi.runIncrementalSync(row.syncType)'))
assert.doesNotMatch(settings, /runProductionMaterialListBackfill|syncProductionMaterialList\(\)/)
console.log('PASS: ERP local creation toolbars and independent sync configuration')
