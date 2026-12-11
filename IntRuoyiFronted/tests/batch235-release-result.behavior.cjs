const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const path = require('node:path')
const files = [
  'mes/pro/processpool/components/ActiveOrderSubmissionDetailPanel.vue',
  'mes/pro/processpool/TeamLeaderWorkbenchPage.vue',
  'mes/pro/feedback/FrontlineFixedTemplatePanel.vue',
  'mes/pro/edhr-batch/BatchExecutionListPage.vue',
  'mes/pro/edhr-batch/components/MarketReleaseReceipt.vue',
  'signature-governance/components/SignatureGovernanceMySignaturePane.vue'
]
for (const file of files) {
  const filename = path.resolve(__dirname, '../src/views', file)
  const source = fs.readFileSync(filename, 'utf8')
  const { descriptor, errors } = parse(source, { filename })
  assert.deepEqual(errors, [], file)
  compileScript(descriptor, { id: file })
  const template = compileTemplate({ source: descriptor.template.content, filename, id: file })
  assert.deepEqual(template.errors, [], file)
}
const source = fs.readFileSync(path.resolve(__dirname, '../src/views', files[0]), 'utf8')
const helper = source.slice(source.indexOf('const isApprovedReleaseFact ='), source.indexOf('const resolveNonconformanceDispositionLabel'))
const context = {}
vm.runInNewContext(ts.transpile(helper + '\nglobalThis.check = isApprovedReleaseFact'), context)
for (const operationType of ['PQC_PRODUCTION_RELEASE_APPROVED', 'BATCH_RECORD_RELEASE_APPROVED']) {
  assert.equal(context.check({ operationType, resultStatus: 'SUCCESS' }), true)
  for (const resultStatus of ['FAILED', 'REJECTED', undefined]) {
    assert.equal(context.check({ operationType, resultStatus }), false)
  }
}
for (const operationType of ['PQC_PRODUCTION_RELEASE_REJECTED', 'NONCONFORMANCE_REVIEW_DISPOSE', 'VIEW']) {
  assert.equal(context.check({ operationType, resultStatus: 'SUCCESS', signatureId: 1 }), false)
}
console.log('PASS: six Vue components compile; only successful formal approval events display approved release')
