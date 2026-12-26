const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const read = file => fs.readFileSync(path.resolve(process.cwd(), 'src', file), 'utf8')
const common = read('components/SignatureCredentialInput/signatureTime.ts')
assert.match(common, /type SignatureFields = \{ signatureBusinessOccurredAt\?: string \}/)
assert.match(common, /if \(!value\) return \{\}/)
for (const [file, sessions] of [
  ['ExecutionPage', ['changeFields', 'submitFields', 'reviewFields', 'archiveFields']],
  ['ApprovalDetailPage', ['actionFields', 'archiveFields']]
]) {
  const source = read('views/mes/pro/edhr/' + file + '.vue')
  for (const name of sessions) {
    assert.ok(source.includes(':signature="' + name + '"'), file + ' ' + name)
    assert.ok(source.includes('...' + name + '.capture()'), file + ' ' + name)
  }
  assert.doesNotMatch(source, /selectedSignedAt|buildSignatureTimePayload/)
}
for (const file of ['fieldAudit', 'approval', 'archive', 'batchExecution']) {
  const source = read('api/mes/pro/edhr/' + file + '.ts')
  assert.match(source, /extends SignatureFields\b/, file)
  assert.doesNotMatch(source, /EdhrSignatureTimeReqVO/, file)
}
