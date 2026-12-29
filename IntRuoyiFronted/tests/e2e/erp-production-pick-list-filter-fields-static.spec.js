const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const root = path.resolve(__dirname, '../..')
const pagePath = path.join(root, 'src/views/erp/production/pick-list/index.vue')
assert(fs.existsSync(pagePath), 'production pick list page must exist: ' + pagePath)

const page = fs.readFileSync(pagePath, 'utf8')
const definitions = page.slice(page.indexOf('const pickListQuickFilterDefinitions'), page.indexOf('const route = useRoute()'))
const query = page.slice(page.indexOf('const queryParams = reactive({')).split('})')[0]

for (const [key, label, param] of [
  ['productionOrderNos', '生产订单编号', 'productionOrderNo'],
  ['stockOrgName', '库存组织', 'stockOrgName'],
  ['productionOrgName', '生产组织', 'productionOrgName']
]) {
  const field = definitions.split('}').find(block => block.includes(`key: '${key}'`))
  assert(field, `filter definition must include ${key}`)
  assert(field.includes(`queryParamKey: '${param}'`), `filter definition must map ${param}`)
  assert(field.includes(`label: '${label}'`), `filter definition must label ${label}`)
  assert(query.includes(`${param}: undefined`), `query model must include ${param}`)
}

for (const forbidden of ['formBindings', 'quickFilter: undefined']) {
  assert(!page.includes(forbidden), 'production pick list filters must not use ' + forbidden)
}

console.log('PASS: ERP production pick list filter fields static contract')
