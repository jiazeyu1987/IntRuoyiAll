const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const page = fs.readFileSync(path.resolve(__dirname, '../../src/views/erp/production/material-list/index.vue'), 'utf8')
const api = fs.readFileSync(path.resolve(__dirname, '../../src/api/erp/production/material-list/index.ts'), 'utf8')
const backend = path.resolve(__dirname, '../../../IntRuoyiBackend/yudao-module-mes/src/main')
const mapper = fs.readFileSync(path.join(backend, 'resources/mapper/pro/workorder/MesKingdeeProductionMaterialListMapper.xml'), 'utf8')
const handler = page.match(/const handleDeleted = async \(\) => \{([\s\S]*?)\n\}/)[1]
test('删除入口按整单调用、复用写权限且位于历史按钮后', () => {
  assert.match(page, /label="操作" fixed="right" width="170"/)
  assert.match(page, /<DataSyncDelete permission="erp:data-material:operate"/)
  assert.match(page, /:remove="\(\) => ErpProductionMaterialListApi.delete\(row.sourceBillNo\)" @success="handleDeleted"/)
  assert.ok(page.indexOf('<DataSyncDelete') > page.indexOf('<DataSyncEditHistory'))
  assert.match(api, /request.delete\(\{ url: '\/erp\/production-material-list\/delete', params: \{ sourceBillNo \}/)
})
for (const [name, count, initial, expected] of [['末页最后一行',1,3,2],['首页最后一行',1,1,1],['多行',2,3,3]]) {
  test(name+'删除后保持筛选并刷新正确页', async () => {
    const queryParams={pageNo:initial,listFilters:'original'}; let calls=0
    await new Function('list','queryParams','getList', 'return (async()=>{'+handler+'})()')(
      {value:Array(count).fill({})},queryParams,async()=>{calls++})
    assert.equal(queryParams.pageNo,expected); assert.equal(queryParams.listFilters,'original'); assert.equal(calls,1)
  })
}
test('真实依赖查询限定租户，检查领料补料及领料登记历史', () => {
  const sql=mapper.match(/<select id="hasDeleteDependencies"[\s\S]*?<\/select>/)[0]
  for(const table of ['erp_kingdee_production_pick_list_item','erp_kingdee_production_replenishment_list_item','mes_pro_process_pool_active_order','mes_pro_active_order_pick_revision']) assert.ok(sql.includes(table))
  assert.ok(sql.includes("$.rows[*].materialListId")); assert.ok(sql.includes('tenant_id=#{tenantId}'))
  assert.equal(sql.includes('DELETE'),false)
})
