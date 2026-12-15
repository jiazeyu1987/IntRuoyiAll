const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const panel = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
  'utf8'
).replace(/\r\n/g, '\n')

const blockBetween = (startToken, endToken) => {
  const start = panel.indexOf(startToken)
  assert.ok(start >= 0, `missing start token: ${startToken}`)
  const end = panel.indexOf(endToken, start)
  assert.ok(end > start, `missing end token after ${startToken}: ${endToken}`)
  return panel.slice(start, end)
}

const mappedItem = blockBetween(
  'const mapPqcInspectionItem = (item: FrontlinePqcInspectionItemVO): PqcInspectionItem => ({',
  'const normalizePqcTaskOptionItemKey = (option?: PqcTaskOptionSnapshot) =>'
)
assert.doesNotMatch(mappedItem, /defaultValue/, 'Inspection results must not be prefilled as passed.')

const valuesBlock = blockBetween(
  'const ensurePqcPieceValuesForTask = (',
  'const resizePqcPieceValuesForCurrentTask = ('
)
assert.match(valuesBlock, /Array\.from\(\{ length: quantity \}[\s\S]*existingValues\[index\]/)
assert.doesNotMatch(valuesBlock, /values\.push\(|values\[index\]\s*=\s*item\./)

const exactValuesBlock = blockBetween(
  'const getPqcExactPieceValuesForTask = (',
  'const getPqcExactPieceValuesForSubmit = ('
)
assert.match(exactValuesBlock, /const missingIndex = normalizedValues\.findIndex\(value => !value\)/)
assert.match(exactValuesBlock, /isPqcNumericValue\(value, item\.standardPrecision\)/)

assert.match(panel, /data-pqc-bulk-pass[\s\S]*>统一合格<\/el-button>/)
assert.match(panel, /data-pqc-bulk-fail[\s\S]*>统一不合格<\/el-button>/)
assert.match(panel, /const getPqcItemJudgement = \([\s\S]*item: PqcInspectionItem,[\s\S]*taskOption: PqcTaskOptionSnapshot \| undefined = activePqcTaskOption\.value[\s\S]*\) =>/)
assert.match(panel, /values\.length !== quantity \|\| values\.some\(value => !value\)/)

console.log('frontline-pqc-default-sample-values-static: PASS')
