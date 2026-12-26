import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = fileURLToPath(new URL('../../', import.meta.url))
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const exists = (relativePath) => existsSync(join(root, relativePath))

const apiPath = 'IntRuoyiFronted/src/api/dcc/registrationCertificate/index.ts'
const detailPath = 'IntRuoyiFronted/src/views/dcc/registration-certificate/detail/index.vue'

for (const file of [apiPath, detailPath]) {
  assert.equal(exists(file), true, `${file} must exist`)
}

const api = read(apiPath)
const detail = read(detailPath)
const detailDir = 'IntRuoyiFronted/src/views/dcc/registration-certificate/detail/'
const workspace = read(detailDir + 'ArchiveWorkspace.vue')
const cards = read(detailDir + 'RegistrationRecords.vue')
const records = read(detailDir + 'records.ts')
const materials = read(detailDir + 'materials.ts')
const rows = read(detailDir + 'MaterialRows.vue')
const historyInterfaceStart = api.indexOf('export interface DccRegistrationCertificateHistoryItemVO')
const historyInterfaceEnd = api.indexOf('\n}', historyInterfaceStart)
assert.ok(historyInterfaceStart >= 0 && historyInterfaceEnd > historyInterfaceStart,
  'history API interface block must exist')
const historyInterface = api.slice(historyInterfaceStart, historyInterfaceEnd)

for (const field of [
  'targetVersionId',
  'versionNo',
  'approvalDate',
  'effectiveDate',
  'expiryDate',
  'categoryChanged',
  'certificateNo',
  'classification',
  'originalFileName',
  'fileStatus',
  'occurredAt'
]) {
  assert.match(
    historyInterface,
    new RegExp(`\\b${field}\\??:`),
    `history API type must expose ${field}`
  )
}
assert.match(
  historyInterface,
  /occurredAt\?:\s*string\s*\|\s*number/,
  'history event time must match the runtime string-or-epoch response contract'
)

assert.match(detail, /<ArchiveWorkspace\b/, 'the detail page must mount the archive workspace')
assert.match(workspace, /<RegistrationRecords\s+:records="records"[\s\S]*buildRecords\(view\.value, archives\.value\)/,
  'the visible renewal history must be built from the authorized archives')
assert.match(
  cards,
  /:data-testid="record\.entry\?\.operation === 'renewal'\s*\? 'registration-certificate-renewal-history'/,
  'detail page must expose a stable renewal-history section'
)
assert.match(
  detail,
  /const\s+renewalHistory\s*=\s*computed\([\s\S]*eventType\s*===\s*'RENEWAL_UPLOADED'/,
  'detail page must derive renewal records from formal renewal lifecycle events'
)
assert.match(materials, /a\.version\.versionType === 'RENEWAL_CERTIFICATE'/,
  'the archive must distinguish renewal versions from new registrations')
assert.match(materials, /if \(a\.renewal\) return snapshotFor\(a, a\.renewal\.targetSnapshotId\)/,
  'renewal history must use the target snapshot of the formal renewal event')
assert.match(materials, /operation: isRenewal\(a\) \? 'renewal' : 'initial'/,
  'the renewal event must reach the correct record card')
assert.match(workspace, /变更与延续记录/, 'renewal history must display 延续记录 in the combined records tab')
assert.match(cards, /v-for="f in record\.fields"[^>]*><div class="label">\{\{ f\.label \}\}<\/div><div class="fieldval">\{\{ f\.value \}\}/,
  'the renewal record must render all field labels and values')
for (const label of [
  '批准日期',
  '生效日期',
  '有效期至',
  '产品分类是否变更',
  '变更后注册证号',
  '变更后类别'
]) {
  assert.match(records, new RegExp(label), `renewal history must display ${label}`)
}
assert.match(materials, /operation === 'renewal' \? '延续注册证文件'/, 'CE renewal history must display 延续注册证文件')
assert.match(materials, /operation === 'renewal' \? '延续注册证主件'/, 'domestic renewal history must display 延续注册证主件')
assert.match(
  records,
  /if \(v\.categoryChanged === true\) \{\s*fields\.push\(value\('变更后注册证号', facts\.certificateNo\), value\('变更后类别', facts\.classification\)\)\s*\}/,
  'changed certificate number and classification must render only for category-changed renewals'
)
assert.match(records, /import \{ formatRegistrationCertificateDate as date \} from '\.\.\/shared\/state'/,
  'renewal dates must use the shared LocalDate formatter')
assert.match(
  records,
  /value\('批准日期', date\(v\.approvalDate\)\)/,
  'renewal approval date must use the shared LocalDate formatter'
)
assert.match(
  records,
  /value\('生效日期', date\(v\.effectiveDate\)\)/,
  'renewal effective date must use the shared LocalDate formatter'
)
assert.match(
  records,
  /value\('有效期至', date\(v\.expiryDate\)\)/,
  'renewal expiry date must use the shared LocalDate formatter'
)
assert.match(cards, /<MaterialRows\s+:rows="record\.materials"/, 'renewal history must render the matching material rows')
assert.match(
  rows,
  /<div class="fn">[\s\S]*?<button class="link" @click="emit\('preview', row\)">\{\{ row\.originalName \}\}/,
  'renewal history must show the original uploaded filename'
)
assert.match(rows, /v-if="authorized\.has\(String\(row\.id\)\)"[\s\S]*emit\('download', row\.id\)/,
  'the history download action must require authorization for that business file id')
assert.match(workspace, /tab\.value === 'changes'[\s\S]*sourceSnapshotId: source\.snapshot\.id/,
  'the history download must pin the material source snapshot')
assert.match(detail, /if \(!canDirectDownload\(businessFileId\)\)[\s\S]*await downloadRegistrationSource\(businessFileId, source\)/,
  'the source download must use the same authorization guard')
assert.match(
  detail,
  /downloadRegistrationCertificateFile/,
  'history download must reuse the existing authorized file-download flow'
)
assert.match(
  detail,
  /item\.fileKind\s*===\s*'REGISTRATION_CERTIFICATE'[\s\S]*item\.fileStatus\s*===\s*'BOUND'/,
  'renewal history files must enter download-request candidates only from formal bound facts'
)
assert.match(materials, /const base = a\.files\.filter\(f => f\.fileStatus === 'BOUND'\)[\s\S]*files: base\.filter\(f => f\.ownerType === 'VERSION' && same\(f\.ownerId, a\.version\.id\) &&\s*\(f\.sourceSnapshotId == null \|\| !modifiedSnapshots\.has\(String\(f\.sourceSnapshotId\)\)\)\)/,
  'archive renewal files must require BOUND and the exact certificate version')
assert.match(materials, /const isRegistration = kind === 'REGISTRATION_CERTIFICATE'/,
  'the renewal primary file must retain the registration certificate file kind')

console.log('registration certificate renewal history detail static contract passed')
