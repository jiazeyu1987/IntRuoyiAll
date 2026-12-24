const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const root = __dirname + '/../'
test('historical facts label distinguishes recorded state without changing the recorded value', () => {
 const source = fs.readFileSync(root + 'shared/FactsFields.vue', 'utf8')
 const expression = source.match(/<el-form-item :required="[^"]+" :label="([^"]+)"/)[1]
 const facts = { certificateType: 'CE', certificateStatus: 'VALID' }
 for (const historicalRecord of [true, false]) {
  const context = { historicalRecord, readonly: true, field: 'certificateStatus', model: facts, factLabels: { certificateStatus: '证件状态' }, certificateFactLabel: (_model,field) => field === 'expiryDate' ? '有效期至' : '证件状态', isFiling: () => false }
  assert.equal(vm.runInNewContext(expression, context), historicalRecord ? '证载状态（历史记录）' : '证载状态（原记录）')
  assert.equal(facts.certificateStatus, 'VALID')
  assert.equal(vm.runInNewContext(expression, { ...context, field: 'expiryDate', factLabels: { expiryDate: '有效期至' } }), historicalRecord ? '原有效期至' : '有效期至')
 }
})
test('old detail shows replacement notice and historical facts; evidence snapshots are marked historical', () => {
 const detail = fs.readFileSync(root + 'detail/index.vue', 'utf8')
 const notice = detail.match(/<el-alert\s+v-if="([^"]+)"\s+title="([^"]+)"/)
 assert.ok(notice && notice[2].includes('已被替换'))
 const condition = notice[1]
 assert.equal(vm.runInNewContext(condition, { detail: { status: 'OLD' } }), true)
 assert.equal(vm.runInNewContext(condition, { detail: { status: 'CURRENT' } }), false)
 assert.ok(detail.includes(':historical-record="detail.status === \'OLD\'"'))
 const evidence = fs.readFileSync(root + 'history/EvidencePanel.vue', 'utf8')
 const section = evidence.match(/<(?:template|section) v-if="evidence\.snapshots\.length"[\s\S]*?<\/el-collapse>/)?.[0]
 assert.ok(section, 'the evidence panel must render a separate historical snapshot list')
 const card = section.match(/<el-collapse-item v-for="snapshot in evidence\.snapshots" :key="snapshot\.id"[\s\S]*?<\/el-collapse-item>/)?.[0]
 assert.ok(card, 'each card must display the snapshot with its own business id')
 assert.doesNotMatch(card, /v-model|<(?:el-)?(?:input|select|textarea)|contenteditable/i)
 if (card.includes('<FactsFields')) {
  assert.ok(card.includes(':model-value="parseFacts(snapshot.factsJson)" historical-record hide-empty readonly'))
 } else {
  // The approval panel can render the same read-only facts as a labelled archive list.
  assert.match(section, /<h3>字段留档<\/h3>[\s\S]*记录当时的证件内容[\s\S]*导入记录不代表经过本系统审批/)
  assert.match(card, /<dl class="snapshot-fields">\s*<div v-for="field in snapshotFields\(snapshot\)" :key="field\.key">\s*<dt>\s*{{\s*field\.label\s*}}\s*<\/dt>\s*<dd>\s*{{\s*field\.value\s*}}\s*<\/dd>/)
  const fields = evidence.match(/const snapshotFields = \(snapshot: any\) => \{[\s\S]*?return result\s*}/)?.[0]
  assert.ok(fields, 'snapshotFields must render the facts of the selected historical record')
  assert.match(fields, /const facts = parseFacts\(snapshot\.factsJson\)/)
  assert.match(fields, /keys\.filter\(key\s*=>\s*hasFactValue\(facts\[key\]\)\)[\s\S]*render\(facts\[key\]\)[\s\S]*\.filter\(field\s*=>\s*hasFactValue\(field\.value\)\)/)
  assert.match(fields, /hasFactValue\(snapshot\[field\.key\]\)[\s\S]*render\(snapshot\[field\.key\]\)/)
  assert.doesNotMatch(fields, /(?:current|detail)\.factsJson|(?:snapshot|facts)\.\w+\s*=(?!=)/)
 }
})
