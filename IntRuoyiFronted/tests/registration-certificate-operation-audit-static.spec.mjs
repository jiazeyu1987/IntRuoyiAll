import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = fileURLToPath(new URL('../../', import.meta.url))
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')

const api = read('IntRuoyiFronted/src/api/dcc/registrationCertificate/index.ts')
const detail = read('IntRuoyiFronted/src/views/dcc/registration-certificate/detail/index.vue')

const detailInterfaceStart = api.indexOf('export interface DccRegistrationCertificateDetailVO')
const detailInterfaceEnd = api.indexOf('\n}', detailInterfaceStart)
assert.ok(detailInterfaceStart >= 0 && detailInterfaceEnd > detailInterfaceStart,
  'detail API interface block must exist')
const detailInterface = api.slice(detailInterfaceStart, detailInterfaceEnd)

for (const field of [
  'uploadOperatorName',
  'uploadedAt',
  'uploadApproverName',
  'uploadApprovedAt'
]) {
  assert.match(detailInterface, new RegExp(`\\b${field}\\??:`), `detail API must expose ${field}`)
}

const historyInterfaceStart = api.indexOf('export interface DccRegistrationCertificateHistoryItemVO')
const historyInterfaceEnd = api.indexOf('\n}', historyInterfaceStart)
assert.ok(historyInterfaceStart >= 0 && historyInterfaceEnd > historyInterfaceStart,
  'history API interface block must exist')
const historyInterface = api.slice(historyInterfaceStart, historyInterfaceEnd)

for (const field of [
  'renewalOperatorName',
  'renewalOperatedAt',
  'renewalApproverName',
  'renewalApprovedAt'
]) {
  assert.match(historyInterface, new RegExp(`\\b${field}\\??:`), `history API must expose ${field}`)
}

const base = 'IntRuoyiFronted/src/views/dcc/registration-certificate/detail/'
const workspace = read(base + 'ArchiveWorkspace.vue')
const fields = read(base + 'fields.ts')
const cards = read(base + 'RegistrationRecords.vue')
assert.match(detail, /<ArchiveWorkspace[^>]+:detail="detail"/)
assert.match(workspace, /buildFields\(props\.detail, archive\.value, snapshot\.value, historical\.value\)/)
assert.match(workspace, /v-for="g in matching"[\s\S]*v-for="field in g\.fields"[\s\S]*\{\{ field\.label \}\}[\s\S]*\{\{ field\.text \}\}/)
assert.match(workspace, /:hidden="tab !== 'approvals'"[\s\S]*<EvidencePanel[\s\S]*建档信息[\s\S]*v-for="item in auditFields"[\s\S]*<ArchiveSnapshots/)
assert.equal((workspace.match(/建档信息/g) || []).length, 1)
assert.doesNotMatch(fields.slice(0, fields.indexOf('export function archiveFields')), /uploadOperatorName|uploadApproverName|上传与建档/)
const filing = fields.slice(fields.indexOf('export function archiveFields'), fields.indexOf('export interface Comparison'))
assert.match(filing, /historical \? archives\.find\(a => a\.version\.versionType === 'INITIAL_CERTIFICATE'\)[\s\S]*initial && versionRequest\(initial\)/)
assert.match(filing, /historical \? request\?\.requestedAt : detail\.uploadedAt/)
assert.match(filing, /historical \? initial\?\.version\.formalizedAt : detail\.uploadApprovedAt/)
assert.match(filing, /label: '上传人', text: clean\(historical \? request\?\.requesterName : detail\.uploadOperatorName\)/)
assert.match(filing, /label: '上传时间（北京时间）'.*dateTime\(uploaded, ''\)/)
assert.match(filing, /label: '上传审批人', text: clean\(historical \? request\?\.reviewerName : detail\.uploadApproverName\)/)
assert.match(filing, /label: '首次正式建档时间（北京时间）'.*dateTime\(formalized, ''\)/)
assert.doesNotMatch(filing, /completedAt|occurredAt|updatedAt/)
for (const source of [fields, cards]) {
  assert.match(source, /import \{ formatRegistrationCertificateDateTime as dateTime \} from '\.\.\/shared\/dateTimeDisplay'/)
}
for (const [target, label, expression] of [
  [cards, '延续操作人', 'displayText(item.renewalOperatorName?.trim())'],
  [cards, '延续操作时间（北京时间）', "dateTime(item.renewalOperatedAt, '—')"],
  [cards, '延续审批人', 'displayText(item.renewalApproverName?.trim())'],
  [cards, '延续正式建档时间（北京时间）', "dateTime(item.renewalApprovedAt, '—')"]
]) {
  const binding = "label: '" + label + "', value: " + expression + " }"
  assert.ok(target.includes(binding), label + ' must display its formal API field')
}
assert.match(workspace, /<RegistrationRecords\s+:records="records" :filing="filing" :fda="data\.type === 'FDA'" :certificate-id="detail\.certificateId" :active="tab === 'changes'"/)
assert.match(cards, /record\.entry\?\.operation === 'renewal'[\s\S]*loadAudit\(record\.archive\.version\.id\)/)
assert.match(cards, /getRegistrationCertificateHistory\(props\.certificateId, versionId\)/)
assert.match(cards, /item\.eventType === 'RENEWAL_UPLOADED' && same\(item\.targetVersionId, versionId\)/)
assert.match(cards, /if \(matches\.length !== 1\) throw new Error/)
assert.match(cards, /v-for="f in audits\.get\(auditKey\(record\.archive\.version\.id\)\)\?\.fields"[\s\S]*?<div class="label">\{\{ f\.label \}\}<\/div><div class="fieldval">\{\{ f\.value \}\}/)
assert.match(cards, /const auditKey = \(versionId: Id\) => \[props\.certificateId, versionId\]\.join\('\/'\)/)
assert.match(api, /getRegistrationCertificateHistory = async[\s\S]*?\/history`, params: \{versionId\}/)
assert.doesNotMatch(
  [detail, fields, cards].join('\n'),
  /renewalOperatorName\s*\|\||renewalApproverName\s*\|\||uploadOperatorName\s*\|\||uploadApproverName\s*\|\|/,
  'operation names must not fall back to ids or guessed labels'
)

console.log('registration certificate operation audit frontend contract: PASS')
