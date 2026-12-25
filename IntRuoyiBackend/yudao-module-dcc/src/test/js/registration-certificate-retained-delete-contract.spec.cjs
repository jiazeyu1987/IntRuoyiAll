const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '../../../../sql/mysql')
const read = file => readFileSync(path.join(root, file), 'utf8')

test('retained deletion contract pins the final master update trigger in release order', () => {
  const { migrations } = JSON.parse(read('release-sources.json'))
  const definitions = migrations.flatMap(file => Array.from(
    read(file).matchAll(/CREATE\s+TRIGGER\s+`?trg_dcc_reg_cert_master_immutable_bu`?\s+BEFORE\s+UPDATE\s+ON\s+`?dcc_registration_certificate`?\s+FOR EACH ROW\s+(BEGIN[\s\S]*?END)\$\$/gi),
    match => ({ file, body: match[1] })
  ))
  const latest = definitions.at(-1)
  assert.equal(latest.file, '20261224_dcc_registration_certificate_direct_correction.sql')
  assert.match(latest.body, /Deleted registration certificate master is retained evidence/)
  assert.match(latest.body, /Formal certificate deletion requires matching audit and unchanged evidence/)
  assert.match(latest.body, /First obtained date correction requires matching snapshot and audit/)
  const contract = read('database-contracts/dcc-certificate-retained-delete.sql')
  const matches = [...contract.matchAll(/TRIGGER_NAME='trg_dcc_reg_cert_master_immutable_bu' AND BINARY REGEXP_REPLACE\(ACTION_STATEMENT,'\[\[:space:\]`\]\+',''\)=X'([\da-f]+)'/gi)]
  assert.equal(matches.length, 1)
  // mysql removes full-line comments before sending the trigger definition.
  const normalized = latest.body.replace(/^[ \t]*--.*$/gm, '').replace(/[\s`]/g, '')
  assert.ok(Buffer.from(matches[0][1], 'hex').equals(Buffer.from(normalized)), latest.file)
})
