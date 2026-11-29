const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../../../..')
const viewSource = fs.readFileSync(path.join(__dirname, 'FrontlineFixedTemplatePanel.vue'), 'utf8')
const templateSource = viewSource.slice(0, viewSource.indexOf('<script'))
const helperSource = fs.readFileSync(path.join(__dirname, 'frontlineTemplate.ts'), 'utf8')
const feedbackApiSource = fs.readFileSync(path.join(root, 'api/mes/pro/feedback/index.ts'), 'utf8')
const apiSource = fs.readFileSync(
  path.join(root, 'api/mes/pro/feedbackFrontlineTemplate.ts'),
  'utf8'
)

const productionContractFields = [
  'DEVICE',
  'DEVICE_PARAMETERS',
  'OUTPUT_QUANTITY',
  'SCRAP_QUANTITY'
]
assert.match(apiSource, /PRODUCTION_SIMPLIFIED/, 'API contract must expose production simplified template code.')
assert.match(apiSource, /PQC_SIMPLIFIED/, 'API contract must expose PQC simplified template code.')
for (const field of productionContractFields) {
  assert.match(helperSource, new RegExp(`['"]${field}['"]`), `production template must include ${field}.`)
}
assert.doesNotMatch(apiSource, /PREVIOUS_PROCESS_INPUT_QUANTITY/, 'API field codes must not expose previous-process input quantity.')
assert.doesNotMatch(feedbackApiSource, /previousProcessInputQuantity/, 'recordbook submit API must not require previous-process input quantity.')
assert.doesNotMatch(helperSource, /PREVIOUS_PROCESS_INPUT_QUANTITY/, 'production template allowed fields must not include previous-process input quantity.')
assert.doesNotMatch(viewSource, /PREVIOUS_PROCESS_INPUT_QUANTITY|previousProcessInputQuantity|previousInputQuantity/, 'production UI payload must not submit previous-process input quantity.')
assert.doesNotMatch(viewSource, /el-date-picker/, 'fixed frontline template must not render editable date picker.')
assert.doesNotMatch(viewSource, /feedbackTime|submitTime|submittedAt/, 'fixed template UI must not expose editable submit time.')
assert.match(viewSource, /data-frontline-production-operator/, 'production UI must expose the simplified production operator surface.')
assert.match(viewSource, /data-frontline-pqc-operator/, 'PQC UI must expose the simplified PQC operator surface.')
assert.match(viewSource, /完成数量/, 'production UI must use the operator-facing completion quantity label.')
assert.match(templateSource, /aria-label="损耗原因明细"/, 'production UI must show inline loss reason details.')
assert.match(viewSource, /productionScrapQuantity/, 'production scrap quantity must be derived from defect quantities.')
assert.match(viewSource, /configuredDefectReasons\s*=\s*computed[\s\S]*runtimeConfig\?\.defectReasons/, 'production defect reasons must come from team leader runtime configuration.')
assert.match(templateSource, /v-for="reason in configuredDefectReasons"/, 'loss picker must list configured process reasons.')
assert.match(templateSource, /v-for="defect in visibleProductionLossReasons"/, 'production UI must render selected or previously entered loss reasons inline.')
assert.match(templateSource, /v-else\s+class="frontline-production-device-empty device-empty"\s+data-frontline-production-no-device-empty/, 'a process without devices must show the explicit no-device state.')
assert.match(templateSource, /v-if="visibleDeviceCards\.length > 0"/, 'device tabs must render only when the process has devices.')
assert.match(viewSource, /selectedProductionDeviceKey/, 'device process UI must allow switching among the visible devices.')
assert.doesNotMatch(viewSource, /frontline-no-device/, 'production UI must not show the old no-device equipment placeholder panel.')
assert.doesNotMatch(viewSource, /上工序输入数量/, 'production operator UI must not ask the worker for previous-process input quantity.')
assert.doesNotMatch(viewSource, />输出数量</, 'production operator UI must not expose the old output quantity wording.')
assert.doesNotMatch(viewSource, /el-dialog|defect-dialog/, 'production defect entry must stay inline without a popup dialog.')
assert.match(templateSource, /data-frontline-pqc-inspection-content/, 'PQC UI must expose the formal inspection content panel.')
assert.match(templateSource, /v-for="item in pqcInspectionItems"/, 'PQC UI must render formal configured items rather than a hard-coded length/seal list.')
assert.match(templateSource, /data-pqc-active-inspection-panel/, 'PQC UI must provide the active inspection item entry.')
assert.match(viewSource, /首检/, 'PQC UI must include first inspection selector.')
assert.match(viewSource, /巡检/, 'PQC UI must include patrol inspection selector.')
assert.match(viewSource, /末检/, 'PQC UI must include final inspection selector.')
assert.doesNotMatch(templateSource, /DETECTION_SUCCESS|DETECTION_FAILED/, 'PQC operator UI must not show production-style success/failure buttons.')
assert.match(templateSource, /data-pqc-method-detail-text/, 'PQC operator must be able to inspect the formal inspection method details.')
assert.doesNotMatch(templateSource, /v-model="[^\"]*workOrder(?:Id|Code)/, 'operator UI must not expose editable work order identity fields.')
assert.match(viewSource, /buildFrontlineTemplatePayload/, 'fixed template UI must build the formal payload contract.')
