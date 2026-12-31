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

const companies = [
  { id: '1', name: '甲' },
  { id: '2', name: '乙' },
  { id: '5', name: '丙' },
  { id: '0', name: '零证公司' }
]
test('company roster includes zero certificates and distinct company dimensions', () => {
  const report = { year: 2026, companies, entries: [ce, older, revoked] }
  const product = model.companyBreakdown(report, 'company')
  assert.deepEqual(
    product.companies.map((row) => row.name),
    companies.map((row) => row.name)
  )
  assert.deepEqual(
    product.companies.map((row) => row.cells.map((cell) => cell.length)),
    [
      [2, 0, 2, 0, 1],
      [1, 0, 1, 0, 0],
      [0, 0, 0, 0, 0],
      [0, 0, 0, 0, 0]
    ]
  )
  for (const [dim, name] of [
    ['holder', '乙'],
    ['owner', '丙']
  ]) {
    const [first] = model.companyBreakdown(report, dim).companies
    assert.equal(first.name, name)
    assert.equal(first.cells[0].length, 2)
  }
  assert.equal(model.unique(product.companies.flatMap((row) => row.cells[0])).length, 2)
})

test('holder exceptions keep explicit external customers, unmatched and FDA inapplicable separate', () => {
  const entries = [
    { ...ce, identity: 'external1', holder: '客户甲', customerHeld: true },
    { ...ce, identity: 'external2', holder: '客户乙', customerHeld: true },
    { ...ce, identity: 'unknown', holder: '名册外名称' },
    { ...ce, identity: 'missing', holder: '  ' },
    { ...ce, identity: 'fda', kind: 'FDA', holderRequired: false, holder: '乙' },
    { ...ce, identity: 'fda-required', kind: 'FDA', holderRequired: true, holder: '' }
  ]
  const result = model.companyBreakdown({ year: 2026, companies, entries }, 'holder')
  assert.equal(
    result.companies.every((row) => row.cells[0].length === 0),
    true
  )
  const byName = Object.fromEntries(result.exceptions.map((row) => [row.name, row.cells]))
  assert.equal(byName['外部客户持证人'][0].length, 2)
  assert.equal(byName['持证人名册未匹配'][0].length, 1)
  assert.equal(byName['持证人未明确'][0].length, 2)
  assert.equal(byName['FDA 持证人不适用'][3].length, 1)
})

test('product and storage do not infer roster ids from names; explicit other remains separate', () => {
  const entries = [
    { ...ce, identity: 'other', ownProduct: false },
    { ...ce, identity: 'missing', companyId: '', company: '', ownerId: '', owner: '' },
    { ...ce, identity: 'unmatched', companyId: '999', company: '甲', ownerId: '999', owner: '丙' }
  ]
  const report = { year: 2026, companies, entries }
  assert.deepEqual(
    model.companyBreakdown(report, 'company').exceptions.map((row) => row.name),
    ['其他', '产品归属未明确', '产品归属名册未匹配']
  )
  assert.deepEqual(
    model.companyBreakdown(report, 'owner').exceptions.map((row) => row.name),
    ['数据所属公司未明确', '数据所属公司名册未匹配']
  )
})

test('company cumulative totals retain historical and missing issue dates; valid version wins', () => {
  const entries = [
    older,
    ce,
    { ...ce, identity: 'undated', issued: null },
    { ...ce, identity: 'domestic', kind: 'DOMESTIC', issued: '2019-01-01' }
  ]
  const row = model.companyBreakdown({ year: 2026, companies, entries }, 'holder').companies[0]
  assert.deepEqual(
    row.cells.map((cell) => cell.length),
    [3, 1, 2, 0, 3]
  )
  assert.equal(model.timeline(entries).missingIssue.length, 1)
})

test('company subtotal counts a shared identity only once and excludes unmatched entries', () => {
  const external = {
    ...ce,
    identity: 'outside',
    companyId: '999',
    holder: '外部',
    customerHeld: true
  }
  const report = { year: 2026, companies, entries: [older, ce, revoked, external] }
  for (const dimension of ['holder', 'company']) {
    const result = model.companyBreakdown(report, dimension)
    assert.deepEqual(
      result.matched.map((list) => list.length),
      [2, 0, 2, 0, 1]
    )
    assert.deepEqual(result.separate, [external])
  }
})
test('switching dimensions moves certificates between company totals and separate records', () => {
  const report = { year: 2026, companies, entries: [ce, { ...revoked, holder: '' }] }
  assert.equal(model.companyBreakdown(report, 'holder').matched[0].length, 1)
  assert.equal(model.companyBreakdown(report, 'company').matched[0].length, 2)
})

test('rank by certificate count, preserving roster order for ties and zero rows', () => {
  const entries = [ce, { ...ce, identity: 'second', holder: '丙' }]
  const rows = model.companyBreakdown({ year: 2026, companies, entries }, 'holder').companies
  assert.deepEqual(
    rows.map((row) => row.name),
    ['乙', '丙', '甲', '零证公司']
  )
  assert.deepEqual(
    rows.map((row) => row.cells[0].length),
    [1, 1, 0, 0]
  )
})
