import assert from 'node:assert/strict'
import fs from 'node:fs'
import { renderCurrentList } from './helpers/registration-certificate-current-list.cjs'

const read = (path) => fs.readFileSync(new URL(`../${path}`, import.meta.url), 'utf8')
const api = read('src/api/dcc/registrationCertificate/index.ts')
const detail = read('src/views/dcc/registration-certificate/detail/index.vue')
const workspace = read('src/views/dcc/registration-certificate/detail/ArchiveWorkspace.vue')
const records = read('src/views/dcc/registration-certificate/detail/records.ts')
const cards = read('src/views/dcc/registration-certificate/detail/RegistrationRecords.vue')
const materials = read('src/views/dcc/registration-certificate/detail/materials.ts')

assert.match(api, /export interface DccRegistrationCertificatePageItemVO[\s\S]*hasPendingChange:\s*boolean/,
  'current list item must expose the backend pending-change state')
// A change-only user enters through 修改. A pending request must block the button and its handler.
const row = {
  certificateId: '82', versionId: '93', status: 'CURRENT', factsJson: '{"certificateType":"DOMESTIC"}',
  hasPendingChange: false, hasPendingRenewal: false
}
const permissions = ['dcc:registration-certificate:change:submit']
for (const hasPendingChange of [true, false]) {
  const view = await renderCurrentList({ cell: 'actions', row: { ...row, hasPendingChange }, permissions })
  assert.deepEqual(view.buttons.map(button => button.label), ['修改'])
  assert.equal(view.buttons[0].disabled, hasPendingChange)
  view.buttons[0].click()
  assert.equal(view.actions.showActions.value, !hasPendingChange)
  if (!hasPendingChange) {
    assert.equal(view.actions.selectedRow.value.certificateId, row.certificateId)
    assert.equal(view.actions.selectedRow.value.versionId, row.versionId)
  }
}
const denied = await renderCurrentList({ cell: 'actions', row })
assert.deepEqual(denied.buttons, [], 'an account without change or renewal access cannot modify the certificate')
denied.actions.openModify(row)
assert.equal(denied.actions.showActions.value, false)
assert.match(detail, /<ArchiveWorkspace\b/, 'detail must mount the archive workspace')
assert.match(workspace, /<RegistrationRecords\s+:records="records"[\s\S]*buildRecords\(view\.value, archives\.value\)/,
  'the visible history must use the archive record builder')
assert.match(records, /if \(status === 'APPLIED'\) return '已变更'/,
  'applied change history must display 已变更')
assert.match(records, /if \(status === 'PENDING_APPROVAL'\) return '待审批'/,
  'pending change history must display 待审批')
assert.match(records, /if \(status === 'REJECTED'\) return '已驳回'/,
  'rejected change history must display 已驳回')
assert.match(cards, /v-for="record in records" :key="record\.key"[\s\S]*\{\{ record\.changeStatus \}\}/,
  'each visible change row must render its actual status')
assert.match(detail, /const key = String\(item\.changeId\)/,
  'change history must group by the formal change id')
assert.match(materials, /for \(const change of a\.changes\)[\s\S]*key: 'change-' \+ change\.id/,
  'formal archive records must be keyed by change id')
assert.match(records, /for \(const change of \[\.\.\.a.changes.filter\(change => change.resultingSnapshotId == null\), \.\.\.a\.unapprovedChanges\]\)[\s\S]*key: 'change-' \+ change\.id[\s\S]*formatChangeStatus\(change\.status\)/,
  'pending and rejected proposals must also have one row per change id')
assert.match(records, /archive\.changeItems\.filter\(i => same\(i\.changeId, changeId\)\)/,
  'each change must aggregate its own field items only')
assert.match(api, /submittedByName\?: string[\s\S]*reviewedByName\?: string/,
  'history API type must expose resolved submitter and reviewer names')

console.log('PASS: registration certificate single-row and pending-change static contract')
