const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const source = fs.readFileSync(
  require.resolve('../../src/views/dcc/registration-certificate/dashboard/report.ts'),
  'utf8'
)
const model = {}
new Function(
  'exports',
  ts.transpile(source, { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 })
)(model)
const ce = {
  kind: 'CE',
  identity: 'ce1',
  state: '有效',
  companyId: '1',
  company: '甲',
  holder: '乙',
  ownerId: '5',
  owner: '丙',
  issued: '2024-10-01'
}
const older = { ...ce, companyId: '2', company: '乙', state: '失效', issued: '2020-10-01' }
const revoked = {
  ...ce,
  identity: 'ce2',
  state: '撤销',
  wholeVoid: true,
  issued: '2020-11-01',
  revoked: '2026-01-01'
}

test('duplicate across companies counts once in group, once in each company', () => {
  const entries = [older, ce, revoked]
  assert.deepEqual(
    model.split(entries).map((a) => a.length),
    [2, 1, 0, 0, 1]
  )
  assert.equal(model.byCompany(entries, 'holder').length, 1)
  assert.equal(model.byCompany(entries, 'owner')[0].name, '丙')
  assert.equal(model.byCompany(entries, 'company').length, 2)
})
test('first year retained after revocation, missing dates and letter-only revocations stay separate', () => {
  const series = model.timeline([
    ce,
    older,
    revoked,
    { ...revoked, identity: 'another', revoked: null, issued: null },
    { ...revoked, identity: 'letter', wholeVoid: false }
  ])
  assert.equal(series.year(2020).cells[0].length, 3)
  assert.equal(series.year(2024).cells[0].length, 0)
  assert.deepEqual(series.year(2026).cells[1], [revoked])
  assert.equal(series.missingVoid.length, 1)
  assert.equal(series.missingIssue.length, 1)
})
