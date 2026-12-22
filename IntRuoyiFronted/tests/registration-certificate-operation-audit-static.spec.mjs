import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd()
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
assert.match(fields, /group\('上传与建档', filing\)/)
const filing = fields.slice(fields.indexOf('const filing = ['), fields.indexOf('const groups = ['))
for (const source of [fields, cards]) {
  assert.match(source, /import \{ formatRegistrationCertificateDateTime as dateTime \} from '\.\.\/shared\/dateTimeDisplay'/)
}
for (const [target, label, expression] of [
  [filing, '上传人', 'detail.uploadOperatorName'],
  [filing, '上传时间（北京时间）', "dateTime(detail.uploadedAt, '—')"],
  [filing, '上传审批人', 'detail.uploadApproverName'],
  [filing, '首次正式建档时间（北京时间）', "dateTime(detail.uploadApprovedAt, '—')"],
  [cards, '延续操作人', 'displayText(item.renewalOperatorName?.trim())'],
  [cards, '延续操作时间（北京时间）', "dateTime(item.renewalOperatedAt, '—')"],
  [cards, '延续审批人', 'displayText(item.renewalApproverName?.trim())'],
  [cards, '延续正式建档时间（北京时间）', "dateTime(item.renewalApprovedAt, '—')"]
]) {
  const binding = target === filing ? ", " + expression + ", '" + label + "')" : "label: '" + label + "', value: " + expression + " }"
  assert.ok(target.includes(binding), label + ' must display its formal API field')
}
assert.doesNotMatch(filing, /requesterName|reviewerName|requestedAt|completedAt|version\.formalizedAt/,
  'an application or a later version must never supply the initial filing audit')
assert.match(workspace, /<RegistrationRecords\s+:records="records" :fda="data\.type === 'FDA'" :certificate-id="detail\.certificateId" :active="tab === 'changes'"/)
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
