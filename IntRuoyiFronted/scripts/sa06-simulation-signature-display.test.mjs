import assert from 'node:assert/strict'
import fs from 'node:fs'
import vm from 'node:vm'
import { stripTypeScriptTypes } from 'node:module'
const source = fs.readFileSync(new URL('../src/views/mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue', import.meta.url), 'utf8')
const start = source.indexOf('const formatActiveOrderSignatureCellText =')
const end = source.indexOf('const toOperationFactSignature =', start)
assert.ok(start >= 0 && end > start)
const js = stripTypeScriptTypes(source.slice(start, end) + '\nthis.format = formatActiveOrderSignatureCellText; this.open = openActiveOrderSignatureRecord;')
const opened = []
const context = { formatDateTime: value => value || '-', signatureEvidenceViewer: { open: id => opened.push(id) } }
vm.runInNewContext(js, context)
const simulated = { role: 'SIMULATION_SESSION', signerName: 'B（模拟）', signedAt: '2026-10-04 09:00:00' }
assert.equal(context.format(simulated), '模拟记录：B（模拟）（2026-10-04 09:00:00）')
assert.equal(context.format({ role: 'PRODUCTION_SUBMIT', signerName: 'B' }), '未签名')
assert.equal(context.format(undefined), '未签名')
assert.equal(context.format({ signatureId: 17, signerName: '冻结B', signedAt: '2026-10-04' }), '冻结B（2026-10-04）')
context.open(simulated)
context.open({ role: 'PRODUCTION_SUBMIT' })
assert.deepEqual(opened, [])
context.open({ signatureId: 17 })
assert.deepEqual(opened, [17])
const buttons = source.match(/<button\b[^>]*>/g)
for (const position of ['original-submitter', 'original-reviewer', 'inspection-record-inspector', 'inspection-record-reviewer']) {
  const attribute = 'data-active-order-pqc-' + position + '-signature'
  const matches = buttons.filter(button => button.includes(attribute))
  assert.ok(matches.length > 0, attribute)
  for (const button of matches) {
    assert.match(button, /:disabled="!signature\.signatureId"/, attribute)
    assert.match(button, /@click="openActiveOrderSignatureRecord\(signature\)"/, attribute)
  }
}
console.log('PASS: simulated display and navigation, formal evidence links, all PQC submission and review buttons')
