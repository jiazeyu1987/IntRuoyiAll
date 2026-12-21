const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const read = (relativePath) =>
  fs.readFileSync(path.join(root, relativePath), 'utf8').replace(/\r\n/g, '\n')

const blockBetween = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.ok(start >= 0, `missing start token: ${startToken}`)
  const end = source.indexOf(endToken, start)
  assert.ok(end > start, `missing end token after ${startToken}: ${endToken}`)
  return source.slice(start, end)
}

const { declaration, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const apiSource = read('src/api/mes/pro/feedback/index.ts')
const backendSource = read(
  '../IntRuoyiBackend/yudao-module-mes/src/main/java/' +
    'cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcContextServiceImpl.java'
)

const listMapper = blockBetween(
  backendSource,
  'private static MesFrontlinePqcProcessRespVO.PqcInspectionItem buildPublishedInspectionItemResponse(',
  'return item;'
)
assert.match(
  listMapper,
  /item.setInspectionTool\(source.getInspectionTool\(\)\)[\s\S]*item.setSamplingPlanText\(source.getSamplingPlanText\(\)\)/
)
assert.doesNotMatch(
  listMapper,
  /inspectionItem\.(inspectionTool|samplingPlanText)|isBlank\(source.get(InspectionTool|SamplingPlanText)/
)
assert.match(
  backendSource,
  /toOverlayInspectionItems\(inspectionItems, task\)[\s\S]*item.getStandardText\(\), item.getInspectionTool\(\), item.getSamplingPlanText\(\)/
)
const strictMapperBlock = blockBetween(
  backendSource,
  'private static MesFrontlinePqcInspectionItem toInspectionItem(',
  'private static MesFrontlinePqcInspectionItem buildInspectionItem('
)
assert.match(
  strictMapperBlock,
  /StrUtil.isBlank\(item.getInspectionTool\(\)\) && CollUtil.isNotEmpty\(equipmentOptions\)[\s\S]*inspectionItem\.inspectionTool/
)
assert.match(
  strictMapperBlock,
  /StrUtil.isBlank\(item.getSamplingPlanText\(\)\)[\s\S]*inspectionItem\.samplingPlanText/
)
assert.match(apiSource, /inspectionTool:\s*string\s*\|\s*null/)
assert.match(apiSource, /samplingPlanText:\s*string\s*\|\s*null/)

const activePqcFacts = {}
const errors = []
const api = loadPanelFunctions(
  [
    'requirePqcInspectionDisplayFields',
    'openPqcInspectionRowFacts',
    'assertPqcInspectionDisplayFieldsReady',
    'assertPqcCurrentProcessInspectionDisplayFieldsReady'
  ],
  {
    activePqcFacts,
    showFrontlineError: (error) => errors.push(error.message),
    mapPqcInspectionItem: (item) => item
  }
)
const item = { itemCode: 'A', label: '外观', inspectionTool: '目测', samplingPlanText: '每批两件' }
const row = {
  item: { key: 'A' },
  taskOption: { inspectionItems: [item] },
  process: { regulationCode: 'QA-01' }
}
for (const [field, reason] of [
  ['inspectionTool', /检验器具及设备/],
  ['samplingPlanText', /抽样方案/]
]) {
  const saved = item[field]
  item[field] = '  '
  api.openPqcInspectionRowFacts(row)
  assert.match(errors.pop(), reason)
  assert.equal(activePqcFacts.value, undefined)
  assert.throws(
    () => api.assertPqcCurrentProcessInspectionDisplayFieldsReady(row.taskOption),
    reason
  )
  item[field] = saved
}
api.openPqcInspectionRowFacts(row)
assert.equal(activePqcFacts.value.item, item)
assert.equal(activePqcFacts.value.regulationCode, 'QA-01')
assert.match(
  declaration('handleValidate'),
  /assertPqcCurrentProcessInspectionDisplayFieldsReady\(targetTask\)/
)
for (const action of ['handlePqcBatchSignatureAction', 'handleConfirmPqcSubmit'])
  assert.match(
    declaration(action),
    /assertPqcCurrentProcessInspectionDisplayFieldsReady\(taskOption\)/
  )
assert.match(
  declaration('buildPqcInspectionSubmitPayloadForTask'),
  /assertPqcInspectionDisplayFieldsReady\(taskOption\)/
)
