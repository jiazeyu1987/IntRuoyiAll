const assert = require('node:assert')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const readUtf8 = (relativePath) => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')

const panel = readUtf8('src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const feedbackApi = readUtf8('src/api/mes/pro/feedback/index.ts')

assert.match(
  feedbackApi,
  /export interface FrontlineRuntimeMaterialVO[\s\S]*materialId:\s*number[\s\S]*bomQuantity\?:\s*number\s*\|\s*null[\s\S]*batchCodes:\s*string\[\]/,
  'runtime API must expose frozen process materials and locally synchronized batch codes.'
)
assert.match(
  feedbackApi,
  /FrontlineRuntimeConfigVO[\s\S]*materials:\s*FrontlineRuntimeMaterialVO\[\]/,
  'runtime config must carry the frozen material collection.'
)

const start = panel.indexOf('class="frontline-production-material-list"')
const rows = panel.slice(start, panel.indexOf('</section>', start))
assert.match(rows, /v-for="material in configuredProductionMaterials"[\s\S]*:key="material.key"/)
assert.doesNotMatch(panel, /data-frontline-production-material-tab|aria-label="物料切换"/)
assert.doesNotMatch(rows, /role="tab"|@click="switchProductionMaterial|material\.batchCodes/)
assert.match(rows, /formatProductionMaterialName\(material\)/)
assert.match(rows, /productionOutputSubmittedQuantity\(material\)/)
assert.match(rows, /frontline-production-material-heading[\s\S]*累计 \/ 目标[\s\S]*上次[\s\S]*本次报工（支）/)
assert.match(rows, /v-if="directProductionProgress"[\s\S]*data-submitted-production-quantity/)
assert.match(panel, /const resolveProductionProgressQuantity[\s\S]*const factor = material\.quantityFactor/)
assert.match(rows, /type="number"[\s\S]*data-production-output-quantity/)
assert.match(rows, /productionMaterialDrafts\[material.key\]\.outputQuantity \?\? ''/,
  'Keep the input clearable and show an explicitly entered zero.')
assert.match(rows, /@input="updateProductionOutputQuantity\(material.key, \$event\)"/)
assert.match(rows, /@click="adjustProductionOutputQuantity\(material.key, -1\)"/)
assert.match(rows, /@click="adjustProductionOutputQuantity\(material.key, 1\)"/)
assert.doesNotMatch(rows, /@focusin=/,
  'Editing an output quantity must not silently change loss attribution.')
assert.match(panel, /aria-label="损耗及设备所属物料"[\s\S]*@change="switchProductionMaterial/)
assert.match(panel, /<option disabled value="">请选择所属物料<\/option>/)
assert.match(panel, /const switchProductionMaterial[\s\S]*persistActiveProductionMaterialDraft\(\)[\s\S]*restoreProductionMaterialDraft\(materialKey\)/)
assert.match(panel, /const resolveProductionProgressQuantity[\s\S]*if \(materials\.length === 0\) return submittedProductionQuantity\.value/)
assert.match(panel, /const buildProductionFormalSubmitConfirmation[\s\S]*outputQuantity: resolveProductionProgressQuantity\(materialDetails\)/)
assert.match(panel, /const buildFrontlineFormalSubmitPayload[\s\S]*const \{ materialDetails, quantities \} = pending[\s\S]*feedbackPayload: \{[\s\S]*\.\.\.quantities,/)
console.log('PASS: each output material has its own directly editable quantity')
