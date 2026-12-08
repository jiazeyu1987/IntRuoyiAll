const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = process.cwd()
const pagePath = path.resolve(frontendRoot, 'src/views/mes/pro/route/RouteFlowGraphDesigner.vue')
const routeApiPath = path.resolve(frontendRoot, 'src/api/mes/pro/route/index.ts')
const packageJsonPath = path.resolve(frontendRoot, 'package.json')

const pageSource = fs.readFileSync(pagePath, 'utf8')
const routeApiSource = fs.readFileSync(routeApiPath, 'utf8')
const packageJson = JSON.parse(fs.readFileSync(packageJsonPath, 'utf8'))

assert.equal(
  packageJson.scripts?.['e2e:mes:schedule-route-shared-config:static'],
  'node tests/e2e/mes-schedule-route-shared-config-static.spec.js',
  'package.json must expose the MES schedule route shared config static contract'
)

assert.doesNotMatch(
  routeApiSource,
  /interface ProRouteScheduleConfigVO[\s\S]*item(Id|Code|Name|Specification)\?:/,
  'schedule config API type must not expose product dimension fields'
)
assert.doesNotMatch(
  pageSource,
  /selectedProductId/,
  '工艺流程排产配置页面不得继续按产品选择排产配置。'
)
assert.doesNotMatch(
  pageSource,
  /\.filter\(\(config\) => Number\(config\.itemId\)/,
  '工艺流程排产配置加载不得按 itemId 过滤配置。'
)
assert.doesNotMatch(
  pageSource,
  /itemId:\s*selectedProductId/,
  '工艺流程排产配置保存 payload 不得提交产品维度 itemId。'
)
assert.match(pageSource, /ProRouteApi\.getScheduleConfigListByRouteVersion\(readableRouteVersionId\)/,
  'schedule configuration must load from the explicit route version shared by its products')
assert.match(pageSource, /const findRouteProcessConfig[\s\S]*sameRouteProcessId\(item\.routeProcessId, routeProcessId\)/,
  'route configuration must match the exact route process identity')
const save = pageSource.slice(pageSource.indexOf('const capacityMode = normalizeScheduleCapacityMode(draft.capacityMode)'),
  pageSource.indexOf('const buildCapacityOverrideCandidateRouteQuery'))
assert.match(save, /routeVersionId: editingRouteVersionId/)
assert.match(save, /routeProcessId: draft\.routeProcessId/)
assert.match(save, /await ProRouteApi\.saveScheduleConfig\(payload, options\)/)
assert.doesNotMatch(save, /itemId:/, 'shared route configuration must not save a product dimension')
console.log('PASS: MES schedule route shared config static contract')
