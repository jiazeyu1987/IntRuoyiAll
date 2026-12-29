const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')

function load(file, imports = {}) {
  const source = fs.readFileSync(__dirname + '/' + file + '.ts', 'utf8')
  const context = { exports: {}, require: key => imports[key] }
  vm.runInNewContext(ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText, context)
  return context.exports
}
const state = load('../shared/state')
const model = load('listModel', { '../shared/facts': load('../shared/facts'), '../shared/state': state })
const display = facts => model.cellValue({ status: 'CURRENT', factsJson: JSON.stringify(facts) }, 'certificateStatus')

test('list uses the certificate field in place of the saved version column', () => {
  assert.equal(model.mergedKey('status'), 'certificateStatus')
  const keys = model.defaultKeys(model.certificateTypes)
  assert.equal(keys[1], 'certificateStatus')
  assert.ok(!keys.includes('status'))
  for (const [certificateStatus, label] of Object.entries({
    VALID: '有效', EXPIRED: '失效', SUSPENDED: '暂停', REVOKED: '撤销'
  })) assert.equal(display({ certificateType: 'CE', certificateStatus }), label)
  assert.equal(display({ certificateType: 'DOMESTIC', certificateStatus: 'VALID' }), '有效')
  assert.equal(display({ certificateType: 'DOMESTIC', classification: '第一类' }), '')
  assert.equal(display({ certificateType: 'FDA', submissionType: 'PMA', approvalLetterStatus: 'VALID' }), '批准信函有效')
  assert.equal(display({ certificateType: 'FDA', submissionType: 'EXEMPT' }), '')
})

test('detail omits the current version label and keeps expiry and pending notices', () => {
  assert.equal(state.formatRegistrationCertificateStatus('CURRENT'), '')
  assert.equal(state.formatRegistrationCertificateStatus('CURRENT', 'EXPIRED'), '已过期')
  assert.equal(state.formatRegistrationCertificateStatus('PENDING_EFFECTIVE'), '待生效')
})
