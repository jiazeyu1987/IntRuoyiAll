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
const compare = (entries, roster = companies) =>
  model.companyBreakdown({ year: 2026, companies: roster, entries })
const counts = (cells) => cells.map((list) => list.length)

test('only subjects observed in certificates appear, independent of the enabled roster', () => {
  const fresh = { ...ce, identity: 'new', holder: ' 新持证人 ', companyId: '99', company: '新公司' }
  assert.deepEqual(compare([]).companies, [])
  const names = (entries) =>
    compare(entries)
      .companies.map((row) => row.name)
      .sort()
  assert.deepEqual(names([ce]), ['甲', '乙'].sort())
  assert.deepEqual(names([ce, fresh]), ['甲', '乙', '新持证人', '新公司'].sort())
  assert.deepEqual(names([fresh]), ['新持证人', '新公司'].sort())
})

test('holder and product totals align by full name while their counts stay independent', () => {
  const result = compare([ce, older, revoked])
  const row = (name) => result.companies.find((r) => r.name === name)
  assert.deepEqual(counts(row('甲').company), [2, 0, 2, 0, 1])
  assert.deepEqual(counts(row('甲').holder), [0, 0, 0, 0, 0])
  assert.deepEqual(counts(row('乙').company), [1, 0, 1, 0, 0])
  assert.deepEqual(counts(row('乙').holder), [2, 0, 2, 0, 1])
  assert.deepEqual(counts(result.totals), [2, 0, 2, 0, 1])
  for (const summary of result.summary) assert.deepEqual(counts(summary.cells), [2, 0, 2, 0, 1])
})

test('external customers keep their own names, missing and inapplicable holders stay separate', () => {
  const result = compare([
    { ...ce, identity: 'external1', holder: '客户甲', customerHeld: true },
    { ...ce, identity: 'external2', holder: '客户乙', customerHeld: true },
    { ...ce, identity: 'missing', holder: '  ' },
    { ...ce, identity: 'fda', kind: 'FDA', holderRequired: false, holder: '乙' },
    { ...ce, identity: 'required', kind: 'FDA', holderRequired: true, holder: '' }
  ])
  assert.deepEqual(result.companies.map((r) => r.name).sort(), ['客户甲', '客户乙', '甲'].sort())
  assert.deepEqual(
    result.summary[0].exceptions.map((r) => [r.name, r.items.length]),
    [
      ['持证人未填写', 2],
      ['FDA 持证人不适用', 1]
    ]
  )
  assert.equal(result.summary[1].cells[0].length, 5)
})

test('product name can stand alone, only an exact product id resolves an absent name', () => {
  const result = compare([
    { ...ce, identity: 'other', ownProduct: false },
    { ...ce, identity: 'missing', companyId: '', company: '' },
    { ...ce, identity: 'name', companyId: '', company: '新公司' },
    { ...ce, identity: 'unknown', companyId: '99', company: '' },
    { ...ce, identity: 'id', company: '' }
  ])
  assert.deepEqual(
    result.summary[1].exceptions.map((r) => [r.name, r.items.length]),
    [
      ['其他', 1],
      ['产品归属未明确', 2]
    ]
  )
  assert.deepEqual(result.companies.map((r) => r.name).sort(), ['甲', '乙', '新公司'].sort())
  assert.equal(result.summary[1].cells[0].length, 2)
})

test('counts retain historical and undated records and prefer valid versions', () => {
  const entries = [
    older,
    ce,
    { ...ce, identity: 'undated', issued: null },
    { ...ce, identity: 'domestic', kind: 'DOMESTIC', issued: '2019-01-01' }
  ]
  assert.deepEqual(counts(compare(entries).summary[0].cells), [3, 1, 2, 0, 3])
  assert.equal(model.timeline(entries).missingIssue.length, 1)
})

test('same certificate in both columns contributes once to ranking and overall totals', () => {
  const result = compare([ce, older, { ...ce, identity: 'second', holder: '甲', company: '甲' }])
  assert.deepEqual(
    result.companies.map((row) => [row.name, row.count]),
    [
      ['甲', 2],
      ['乙', 1]
    ]
  )
  assert.equal(result.totals[0].length, 2)
})

test('missing fields never borrow from the other dimension or the data owner', () => {
  const result = compare([
    { ...ce, holder: ' ' },
    { ...revoked, company: undefined, companyId: undefined }
  ])
  assert.equal(result.summary[0].cells[0][0].identity, 'ce2')
  assert.equal(result.summary[1].cells[0][0].identity, 'ce1')
  assert.equal(
    result.companies.some((row) => row.name === '丙'),
    false
  )
})

test('sliding the left edge keeps the clicked year and includes every intervening year', () => {
  const years = model.annualWindow(2020, 2025)
  assert.deepEqual(years, [2020, 2021, 2022, 2023, 2024, 2025])
  assert.deepEqual(model.annualWindow(2023, 2025), [2023, 2024, 2025])
  assert.deepEqual(model.annualWindow(2025, 2025), [2025])
  const history = model.timeline([
    ce,
    revoked,
    { ...ce, identity: 'anchor', issued: '2025-04-01' },
    { ...ce, identity: 'after', issued: '2026-01-02' }
  ])
  const rows = years.map(history.year)
  assert.deepEqual(rows.map(row => row.cells[0].length), [1, 0, 0, 0, 1, 1])
  assert.equal(rows.flatMap(row => row.cells[1]).length, 0)
})

const display = {}
const displaySource = fs.readFileSync(
  require.resolve('../../src/views/dcc/registration-certificate/dashboard/display/model.ts'),
  'utf8'
)
new Function(
  'exports',
  'require',
  ts.transpile(displaySource, { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 })
)(display, (path) => {
  assert.equal(path, '../report')
  return model
})

test('market share stays relative to the group after filtering', () => {
  const report = {
    year: 2026,
    companies,
    entries: [ce, older, { ...ce, identity: 'us', kind: 'FDA' }]
  }
  const result = display.summarize(report, { page: 'overview', market: 'CE' })
  assert.equal(result.all.length, 1)
  assert.equal(display.percent(result.areas[0].items.length, result.groupTotal), '50%')
  assert.equal(result.metrics[2].value, '100%')
})

test('search only filters visible subjects and market segments are deduplicated across both roles', () => {
  const report = { year: 2026, companies, entries: [ce, older, revoked] }
  const result = display.summarize(report, { page: 'companies', search: ' 乙 ' })
  assert.equal(result.subjects.length, 1)
  assert.deepEqual(counts(result.subjects[0].involved), [2, 0, 2, 0, 1])
  assert.equal(result.breakdown.companies.length, 2)
  assert.equal(result.breakdown.totals[0].length, 2)
})

test('balanced pages cover every subject once and wrap to the first page', () => {
  for (const size of [0, 1, 4, 10, 11, 21, 27, 33]) {
    const page = (i) => display.companyPage(size, i, display.companyPageSize)
    const { pages } = page(0)
    let end = 0
    for (let i = 0; i < pages; i++) {
      const range = page(i)
      assert.equal(range.start, end)
      assert.ok(range.end - range.start <= display.companyPageSize)
      end = range.end
    }
    assert.equal(end, size)
    assert.deepEqual(page(pages), page(0))
  }
})

test('historical range includes the anchor and keeps a fixed scale while expanding', () => {
  const report = {
    year: 2026,
    companies,
    entries: [older, ce, revoked, { ...ce, identity: 'new', issued: '2025-02-01' }]
  }
  const window = (from) => display.summarize(report, { page: 'annual', from, until: 2025 })
  assert.equal(window(2020).issued.length, 3)
  assert.equal(window(2020).voids.length, 0)
  assert.equal(window(2020).metrics[4].value, '-1')
  assert.equal(window(2021).metrics[4].value, '+1')
  assert.equal(window(2021).peak, window(2020).peak)
  assert.equal(window(2021).peakVoid, 0)
})

test('only verified internal pairs count as cross-company, with no duplicate or empty roster rows', () => {
  const report = {
    year: 2026,
    companies,
    entries: [
      ce,
      { ...ce, company: '' },
      { ...ce, identity: 'same', holder: '甲' },
      { ...ce, identity: 'client', holder: '客户', kind: 'FDA', customerHeld: true },
      { ...ce, identity: 'unlinked', holder: '未关联' },
      { ...ce, identity: 'other', ownProduct: false }
    ]
  }
  const result = display.summarize(report, { page: 'companies' })
  assert.deepEqual(result.breakdown.crossHeld.map((e) => e.identity), ['ce1'])
  assert.deepEqual(result.breakdown.byAffiliation.map((g) => g.rows.length), [2, 1, 1])
  assert.deepEqual(result.subjects.map((r) => r.name), ['甲', '乙', '客户', '未关联'])
  assert.equal(display.blocks('companies').some((b) => b.key === 'metrics'), false)
})

test('conflicting identities or duplicate official names are left for confirmation', () => {
  const conflict = compare([ce, { ...ce, identity: 'mismatch', companyId: '2' }])
  assert.equal(conflict.crossHeld.length, 0)
  assert.deepEqual(conflict.byAffiliation[2].rows.map((r) => r.name), ['甲'])
  const ambiguous = model.companyBreakdown({
    entries: [ce],
    companies: [...companies, { id: 'another', name: ' 乙 ' }]
  })
  assert.equal(ambiguous.crossHeld.length, 0)
  assert.equal(ambiguous.byAffiliation[2].rows[0].name, '乙')
  const contradiction = compare([{ ...ce, kind: 'FDA', customerHeld: true }])
  assert.equal(contradiction.crossHeld.length, 0)
  assert.equal(contradiction.byAffiliation[2].rows[0].name, '乙')
})

test('unknown codes keep the original entry available for inspection', () => {
  const report = { year: 2026, companies, entries: [{ ...ce, category: '3112' }] }
  const { areas } = display.summarize(report, { page: 'overview', market: 'CE' })
  assert.equal(areas[0].categories.find((c) => c.name === '分类待核实').items[0].category, '3112')
})
