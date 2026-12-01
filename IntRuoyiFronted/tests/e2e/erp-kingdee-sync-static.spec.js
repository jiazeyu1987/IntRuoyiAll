import { readFileSync } from 'node:fs'
import path from 'node:path'
import assert from 'node:assert/strict'

const root = process.cwd()
const page = readFileSync(path.join(root, 'src/views/erp/sync/index.vue'), 'utf8')
const runtime = readFileSync(path.join(root, 'src/views/erp/sync/SyncRuntime.vue'), 'utf8')
const settings = readFileSync(path.join(root, 'src/views/erp/sync/config/components/TableAutoSyncSetting.vue'), 'utf8')
const api = readFileSync(path.join(root, 'src/api/erp/sync/index.ts'), 'utf8')
const service = readFileSync(
  path.resolve(
    root,
    '../IntRuoyiBackend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/service/sync/admin/ErpKingdeeSyncAdminServiceImpl.java'
  ),
  'utf8'
)
const errorCodes = readFileSync(
  path.resolve(
    root,
    '../IntRuoyiBackend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/enums/ErrorCodeConstants.java'
  ),
  'utf8'
)

assert.match(api, /\/erp\/kingdee-sync\/run\/page/)
assert.match(api, /\/erp\/kingdee-sync\/watermark\/list/)
assert.match(api, /\/erp\/kingdee-sync\/incremental-sync/)
assert.match(api, /runIncrementalSync/)
assert.doesNotMatch(api, /JobApi\.(getJobPage|runJob)|runIncrementalSyncJob/)
assert.match(page, /import SyncRuntime from '\.\/SyncRuntime\.vue'/)
assert.match(page, /<SyncRuntime\s/)
assert.match(runtime, /kingdeeProductItemSyncJob/)
assert.match(runtime, /kingdeeProductionOrderSyncJob/)
assert.match(runtime, /kingdeeProductionMaterialListSyncJob/)
assert.match(runtime, /PRODUCTION_MATERIAL_LIST/)
assert.match(runtime, /生产用料清单/)
assert.doesNotMatch(page + runtime + settings, /runProductionMaterialListBackfill/)
assert.match(runtime, /kingdeeBomSyncJob/)
assert.match(settings, /ErpKingdeeSyncApi\.runIncrementalSync/)
assert.match(service, /KINGDEE_TABLE_AUTO_SYNC_TYPE_UNSUPPORTED/)
assert.match(errorCodes, /ERP 表格自动同步不支持同步类型/)
assert.match(runtime, /v-hasPermi="\['erp:kingdee-sync:query'\]"/)
assert.match(page, /defineOptions\(\{ name: 'ErpKingdeeSync' \}\)/)

console.log('erp kingdee sync static contract passed')
