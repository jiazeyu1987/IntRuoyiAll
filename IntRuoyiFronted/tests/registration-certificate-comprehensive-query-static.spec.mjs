import fs from 'node:fs'
import assert from 'node:assert/strict'
import ts from 'typescript'
import { verifyProjectCodes } from './helpers/registration-certificate-current-list.cjs'

const api = fs.readFileSync(new URL('../src/api/dcc/registrationCertificate/index.ts', import.meta.url), 'utf8')
const page = fs.readFileSync(new URL('../src/views/dcc/registration-certificate/index/index.vue', import.meta.url), 'utf8')
const detail = fs.readFileSync(new URL('../src/views/dcc/registration-certificate/detail/index.vue', import.meta.url), 'utf8')

for (const field of [
  'ownerCompanyName',
  'productName',
  'classification',
  'registrantName',
  'modelSpecification',
  'productionAddress',
  'entrustedEnterpriseName',
  'projectCode'
]) {
  assert.ok(api.includes(field + '?:'), 'API must expose ' + field)
  assert.ok(page.includes("queryParamKey: '" + field + "'"), 'query page must bind ' + field)
}

assert.match(page, /:prop="column\.key"/, 'the current table must bind the dynamic column key')
await verifyProjectCodes()
const view = new URL('../src/views/dcc/registration-certificate/detail/', import.meta.url)
assert.match(detail, /<ArchiveWorkspace[^>]*:detail="detail"/)
assert.match(fs.readFileSync(new URL('ArchiveWorkspace.vue', view), 'utf8'),
  /buildFields\(props\.detail, archive\.value, snapshot\.value, historical\.value\)/)

// Read the same field collection consumed by the archive. A database ID must never replace a missing code.
const modules = new Map()
function load(url) {
  if (modules.has(url.href)) return modules.get(url.href)
  const result = {}
  const code = ts.transpileModule(fs.readFileSync(url, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  new Function('exports', 'require', code)(result, id => {
    if (id === '@/utils/businessTime') return load(new URL('../src/utils/businessTime.ts', import.meta.url))
    assert.ok(id.startsWith('.'), id)
    return load(new URL(id + '.ts', url))
  })
  modules.set(url.href, result)
  return result
}
const { buildFields } = load(new URL('fields.ts', view))
for (const certificateType of ['DOMESTIC', 'CE', 'FDA']) {
  const factsJson = JSON.stringify({ certificateType, ownProduct: true, projectCodeIds: [97314],
    projectCode: 'HISTORY-01', classification: certificateType === 'CE' ? 'IIa' : 'II', certificateStatus: 'SUSPENDED' })
  const snapshot = { id: 2, versionId: 1, revisionNo: 1, factsJson, productName: '测试产品' }
  const archive = { version: { id: 1, versionType: 'INITIAL_CERTIFICATE', status: 'CURRENT' },
    snapshots: [snapshot], applications: [], modifications: [], changes: [] }
  for (const [historical, projectCode, expected] of [
    [false, 'BUSINESS-01', 'BUSINESS-01'], [false, undefined, undefined], [true, 'BUSINESS-01', 'HISTORY-01']
  ]) {
    const current = { versionId: 1, snapshotId: 2, projectCodeId: 97314, projectCode, factsJson }
    const data = buildFields(current, archive, snapshot, historical)
    const fields = [...data.summaryRows.flat(), ...data.groups.flatMap(group => group.fields)]
    const classifications = fields.filter(field => field.key === 'classification')
    assert.deepEqual(classifications.map(field => field.text), [{ DOMESTIC: '第二类', CE: 'Class IIa', FDA: 'Class II' }[certificateType]])
    const project = fields.filter(field => field.key === 'projectCode')
    assert.deepEqual(project, data.summaryRows[1].filter(field => field.key === 'projectCode'))
    assert.deepEqual(project.map(field => field.text), expected === undefined ? [] : [expected],
      certificateType + ' must use the business value for this version or hide the missing field')
    assert.ok(!fields.some(field => field.text === '97314' || field.key === 'projectCodeId'))
  }
}

console.log('registration certificate comprehensive query contract: PASS')
