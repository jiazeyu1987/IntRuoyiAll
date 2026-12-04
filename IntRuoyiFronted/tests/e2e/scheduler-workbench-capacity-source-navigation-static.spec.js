const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../..')
const read = (relativePath) => fs.readFileSync(path.join(root, relativePath), 'utf8')

const workbench = read('src/views/mes/pro/scheduler-workbench/index.vue')
const scheduleOrderApi = read('src/api/mes/pro/scheduleorder/index.ts')
const routeFlowGraphDesigner = read('src/views/mes/pro/route/RouteFlowGraphDesigner.vue')

assert.match(
  scheduleOrderApi,
  /interface\s+MesProScheduleOrderProcessWipVO[\s\S]*capacityMode\?:/,
  'process WIP API contract must expose capacityMode for source navigation'
)

assert.match(
  scheduleOrderApi,
  /interface\s+MesProScheduleOrderProcessWipVO[\s\S]*capacitySource\?:/,
  'process WIP API contract must expose capacitySource for source navigation'
)

assert.match(
  scheduleOrderApi,
  /interface\s+MesProScheduleOrderProcessWipVO[\s\S]*routeVersionNo\?:[\s\S]*routeVersionStatus\?:/,
  'process WIP API contract must expose route version context for exact navigation'
)

assert.doesNotMatch(
  workbench,
  /scheduler-workbench__capacity-source-link|openProcessWipCapacitySource/,
  '工序列表不再显示来源入口，也不保留对应的无用跳转代码。'
)

assert.match(
  routeFlowGraphDesigner,
  /capacitySourceFocus/,
  'route flow graph must consume capacitySourceFocus from the URL'
)

assert.match(
  routeFlowGraphDesigner,
  /focusProcessDetailFieldsForCapacitySource/,
  'route flow graph must ensure capacity source detail fields are visible'
)

assert.match(
  routeFlowGraphDesigner,
  /highlightedProcessDetailFieldKey/,
  'route flow graph must highlight the destination field after navigation'
)

console.log('scheduler-workbench-capacity-source-navigation-static PASS')
