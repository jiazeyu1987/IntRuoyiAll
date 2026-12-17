const fs = require('fs')
const path = require('path')
const assert = require('assert')

const repoRoot = path.resolve(__dirname, '..', '..')
const routeEditorPath = path.join(
  repoRoot,
  'src',
  'views',
  'mes',
  'pro',
  'route',
  'RouteFlowGraphDesigner.vue'
)
const flowConfigApiPath = path.join(repoRoot, 'src', 'api', 'mes', 'pro', 'route', 'flowconfig.ts')

const routeEditor = fs.readFileSync(routeEditorPath, 'utf8')
const flowConfigApi = fs.readFileSync(flowConfigApiPath, 'utf8')

for (const field of ['inputMaterialIds', 'outputMaterialIds']) {
  assert.match(
    flowConfigApi,
    new RegExp(`${field}\\?:\\s*Array<number \\| string>`),
    `${field} 必须原样传递数字和长整型文本 ID。`
  )
  const editable = routeEditor.match(/const PROCESS_DETAIL_EDITABLE_FIELD_KEYS = [^\n]+\[([\s\S]*?)\]/)[1]
  const hidden = routeEditor.match(/const PROCESS_DETAIL_HIDDEN_FIELD_KEYS = [^\n]+\[([\s\S]*?)\]/)[1]
  const required = routeEditor.match(/const REQUIRED_PROCESS_DETAIL_FIELD_KEYS:[^\n]+ = \[([\s\S]*?)\]/)[1]
  assert.ok(editable.includes(`'${field}'`) && required.includes(`'${field}'`) && !hidden.includes(`'${field}'`),
    `${field} 必须是草稿中可直接编辑的工序字段。`)
}
assert.doesNotMatch(flowConfigApi, /frontlineReportMaterialIds\?:/, '旧批记录物料字段不得作为正式 API 字段。')
assert.match(
  routeEditor,
  /v-else-if="selectedProcessDetailField.key === 'batchRecordFormNames' \|\| isRouteProcessMaterialDetailField\(selectedProcessDetailField.key\)"[\s\S]*?data-flow-panel="route-process-material-editor"/,
  '不能因为批记录表单入口隐藏而无法进入物料编辑器。'
)

assert.match(routeEditor, />\s*输入物料\s*</, '工艺路线工序属性面板必须显示输入物料。')
assert.match(routeEditor, />\s*输出物料\s*</, '工艺路线工序属性面板必须显示输出物料。')
assert.match(
  routeEditor,
  /data-route-process-setting-field="input-material"[\s\S]*placeholder="输入物料编号、名称或规格"/,
  '输入物料必须使用独立选择器。'
)
assert.match(
  routeEditor,
  /data-route-process-setting-field="output-material"[\s\S]*placeholder="输出物料编号、名称或规格"/,
  '输出物料必须使用独立选择器。'
)
assert.match(
  routeEditor,
  /inputMaterialIds:\s*normalizeRouteProcessMaterialIds\(draft\.inputMaterialIds\)/,
  '保存载荷必须写入输入物料字段。'
)
assert.match(
  routeEditor,
  /outputMaterialIds:\s*normalizeRouteProcessMaterialIds\(draft\.outputMaterialIds\)/,
  '保存载荷必须写入输出物料字段。'
)
assert.match(
  routeEditor,
  /buildRouteProcessMaterialSummaryValue\('input'\)/,
  '已发布只读视图的工序详情摘要必须渲染输入物料。'
)
assert.match(
  routeEditor,
  /buildRouteProcessMaterialSummaryValue\('output'\)/,
  '已发布只读视图的工序详情摘要必须渲染输出物料。'
)
assert.match(
  routeEditor,
  /formatRouteProcessMaterialSummaryLine\(item\)[\s\S]*\.join\('\\n'\)/,
  '输入物料和输出物料的字段值必须按“编码 名称”逐项换行显示。'
)
assert.match(
  routeEditor,
  /route-flow-graph-designer__selected-field-value-text--multiline[\s\S]*white-space:\s*pre-line/,
  '输入物料和输出物料字段值必须保留换行渲染。'
)
assert.doesNotMatch(
  routeEditor,
  /materialOptions\.map\(formatRouteProcessMaterialSelectedLabel\)\.join\('、'\)/,
  '字段明细中的多个物料不得用顿号压成同一行。'
)
assert.match(
  routeEditor,
  /label:\s*getRouteProcessSettingColumnLabel\('inputMaterialIds',\s*'输入物料'\)/,
  '工序详情字段必须提供独立输入物料摘要。'
)
assert.match(
  routeEditor,
  /label:\s*getRouteProcessSettingColumnLabel\('outputMaterialIds',\s*'输出物料'\)/,
  '工序详情字段必须提供独立输出物料摘要。'
)
assert.doesNotMatch(routeEditor, /frontlineReportMaterialIds/, '前端路线编辑器不得继续读写旧批记录物料字段。')

console.log('PASS: route process input/output materials are explicit and independent')
