import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { renderCurrentList } from './helpers/registration-certificate-current-list.cjs'

const root = fileURLToPath(new URL('../../', import.meta.url))
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const exists = (relativePath) => existsSync(join(root, relativePath))

const apiPath = 'IntRuoyiFronted/src/api/dcc/registrationCertificate/index.ts'
const listPath = 'IntRuoyiFronted/src/views/dcc/registration-certificate/index/index.vue'
const detailPath = 'IntRuoyiFronted/src/views/dcc/registration-certificate/detail/index.vue'
const renewalDialogPath =
  'IntRuoyiFronted/src/views/dcc/registration-certificate/renewal/RenewalDialog.vue'
const statePath = 'IntRuoyiFronted/src/views/dcc/registration-certificate/shared/state.ts'
const controllerPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/query/DccRegistrationCertificateQueryController.java'
const mapperPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/dal/mysql/DccRegistrationCertificateQueryMapper.java'

for (const file of [
  apiPath,
  listPath,
  detailPath,
  renewalDialogPath,
  statePath,
  controllerPath,
  mapperPath
]) {
  assert.equal(exists(file), true, `${file} must exist`)
}

const api = read(apiPath)
assert.match(
  api,
  /getRegistrationCertificateDetail\s*=\s*async\s*\(\s*id:\s*number\s*\|\s*string,\s*versionId\?:\s*number\s*\|\s*string\s*\)/,
  'detail API must accept an optional versionId for old-certificate detail reads'
)
assert.match(
  api,
  /params:\s*versionId\s*\?\s*\{\s*versionId\s*\}\s*:\s*undefined/,
  'detail API must send versionId only when the old index supplied a concrete version'
)
assert.match(
  api,
  /export\s+type\s+DccRegistrationCertificateLocalDateValue\s*=\s*string\s*\|\s*\[number,\s*number,\s*number\]/,
  'registration certificate API must declare the Java LocalDate array response contract'
)

const list = read(listPath)
assert.match(list, /@row-click="openRow"/)
assert.match(list, /const openDetail = \(certificateId: number \| string, versionId: number \| string\)/)
// The current list opens a version by row. The old list tab has been removed.
const view = await renderCurrentList()
const versionIds = ['9007199254740992', '9007199254740993']
for (const versionId of versionIds) {
  const row = { certificateId: '42', versionId, certificateNo: 'SAME-NUMBER' }
  view.actions.openRow(row, { label: '产品名称' }, { target: { closest: () => null } })
}
assert.deepEqual(view.routes, versionIds.map(versionId => ({
  path: '/mdm/registration-certificate/detail/42', query: { versionId }
})), 'each row must retain its exact version even when the certificate number and id match')

const detail = read(detailPath)
assert.match(detail, /if \(route\.query\.mode === 'old-detail'\) return 'old-detail'/,
  'existing old-detail links must still select historical mode')
assert.match(
  detail,
  /const\s+detailVersionId\s*=\s*computed\(\(\)\s*=>\s*parsePositiveRouteQueryId\(route\.query\.versionId\)\)/,
  'detail page must parse versionId from route query with the formal long-id parser'
)
assert.match(
  detail,
  /const\s+versionId\s*=\s*detailVersionId\.value[\s\S]*const\s+resolvedCertificateId\s*=\s*await\s+resolveCertificateIdForDetail\(\)[\s\S]*getRegistrationCertificateDetail\(resolvedCertificateId,\s*versionId\)/,
  'detail page must pass the optional versionId into the detail API after resolving the formal certificate id'
)
assert.match(
  detail,
  /v-if="detail\.status === 'OLD'"\s+title="已被替换的旧版本，已停止使用。"\s+:description="isFiling\(certificateFacts\) \? undefined : '原有效期至仅为证载日期，以下证载状态为历史记录。'"/,
  'old detail must distinguish replacement from the original certificate expiry date'
)
const workspace = read(join(dirname(detailPath), 'ArchiveWorkspace.vue'))
const fields = read(join(dirname(detailPath), 'fields.ts'))
assert.match(detail, /<ArchiveWorkspace[\s\S]*?:historical-record="detail\.status === 'OLD'"/)
assert.match(workspace, /const historical = computed\(\(\) => archive\.value\?\.version\.status === 'OLD'[\s\S]*props\.historicalRecord/)
assert.match(workspace, /buildFields\(props\.detail, archive\.value, snapshot\.value, historical\.value\)/)
assert.match(fields, /const facts = parseFacts\(active \? detail\.factsJson : s\.factsJson\)/,
  'the selected historical snapshot must supply its own recorded dates')
assert.match(fields, /formatRegistrationCertificateDate as date[\s\S]*from '\.\.\/shared\/state'/)
assert.match(fields, /if \(key\.endsWith\('Date'\)\) return date\(value as Parameters<typeof date>\[0\]\)/,
  'detail date fields must not render Java LocalDate arrays with comma-separated displayText')
assert.match(fields, /if \(!filing && !fda\) first\.push\(fact\('firstObtainedDate'\), fact\('effectiveDate'\), fact\('expiryDate'\)\)/)
assert.match(read(join(dirname(detailPath), '../shared/facts.ts')), /expiryDate:\s*'有效期至'/)
assert.match(workspace, /v-for="\(row, index\) in data\.summaryRows"[\s\S]*v-for="item in row"[\s\S]*\{\{ item\.label \}\}[\s\S]*\{\{ item\.text \}\}/,
  'the rendered summary must use the selected snapshot labels and formatted dates')

const renewalDialog = read(renewalDialogPath)
assert.match(
  renewalDialog,
  /formatRegistrationCertificateDate\(certificate\.effectiveDate\)/,
  'renewal dialog must format current effective LocalDate arrays'
)
assert.match(
  renewalDialog,
  /formatRegistrationCertificateDate\(certificate\.expiryDate\)/,
  'renewal dialog must format current expiry LocalDate arrays'
)

const state = read(statePath)
assert.match(
  state,
  /export\s+const\s+formatRegistrationCertificateDate\s*=/,
  'shared state must export a dedicated registration certificate date formatter'
)
const dateFormatterStart = state.indexOf('export const formatRegistrationCertificateDate')
const dateFormatterEnd = state.indexOf('\n}', dateFormatterStart)
assert.ok(dateFormatterStart >= 0 && dateFormatterEnd > dateFormatterStart,
  'registration certificate date formatter block must exist')
const dateFormatter = state.slice(dateFormatterStart, dateFormatterEnd)
assert.match(
  dateFormatter,
  /Array\.isArray\(value\)[\s\S]*padStart\(2,\s*'0'\)/,
  'date formatter must normalize Java LocalDate arrays to zero-padded YYYY-MM-DD text'
)

const controller = read(controllerPath)
assert.match(
  controller,
  /@RequestParam\(value\s*=\s*"versionId",\s*required\s*=\s*false\)\s*@Positive\s*Long\s+versionId/,
  'detail controller must accept an optional positive versionId query parameter'
)
assert.match(
  controller,
  /queryService\.getDetail\([\s\S]{0,160}id,\s*versionId,\s*DccRequestAuditContext\.from/,
  'detail controller must pass the requested versionId into the query service'
)

const mapper = read(mapperPath)
assert.match(
  mapper,
  /@Param\("versionId"\)\s*Long\s+versionId/,
  'query mapper must expose versionId as a formal SQL parameter'
)
assert.match(
  mapper.replaceAll('\\"', '"'),
  /<when test="versionId != null">[\s\S]{0,80}AND v\.id = #\{versionId\}/,
  'detail mapper must constrain the selected row by versionId when provided'
)

// Render the actual date cells, including single-digit dates and absent values.
for (const [certificateType, key] of [['FDA', 'approvalDate'], ['DOMESTIC', 'effectiveDate'], ['CE', 'effectiveDate']]) {
  for (const [input, expected] of [[[2025, 1, 2], '2025-01-02'], ['2025-12-03', '2025-12-03'], [null, '—']]) {
    const row = { [key]: '1998-08-03', factsJson: JSON.stringify({ certificateType, [key]: input }) }
    const result = await renderCurrentList({ types: [certificateType], row, cell: key })
    assert.equal(result.html, '<div><span>' + expected + '</span></div>',
      certificateType + ' ' + key + ' must show the recorded date or the empty cell marker')
  }
}

console.log('registration certificate old detail version static contract passed')
