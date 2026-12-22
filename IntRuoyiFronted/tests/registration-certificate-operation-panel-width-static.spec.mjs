import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { mountColumns, renderCurrentList } from './helpers/registration-certificate-current-list.cjs'

const root = process.cwd()
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8').replace(/\r\n/g, '\n')

const listPath = 'src/views/dcc/registration-certificate/index/index.vue'
const list = read(listPath)
const detail = read('src/views/dcc/registration-certificate/detail/index.vue')
const api = read('src/api/dcc/registrationCertificate/index.ts')

const currentKey = 'dcc.registrationCertificate.current.listV3.CE'
const legacyKey = 'dcc.registrationCertificate.current.attributeModificationV2'
assert.match(
  list,
  /columns:\s*currentColumns,\s*tableKey:\s*CURRENT_TABLE_KEY[^}]*}\s*=\s*useCurrentListColumns\(appliedExportQuery\)/,
  'current table identity must follow the applied type filter and its real column preferences'
)
assert.match(
  list,
  /const OLD_TABLE_KEY = 'dcc\.registrationCertificate\.old\.unifiedViewActionV1'/,
  'old registration-certificate table must use a new versioned key so old widened widths do not override the unified action column'
)
assert.match(
  list,
  /:table-key="CURRENT_TABLE_KEY"/,
  'current registration-certificate list must bind the widened table key as a reactive prop'
)
assert.match(
  list,
  /:data-user-table-key="CURRENT_TABLE_KEY"/,
  'current registration-certificate table DOM anchor must use the widened table key'
)
assert.match(
  list,
  /:table-key="OLD_TABLE_KEY"/,
  'old registration-certificate list must bind the widened table key into the template'
)
assert.match(
  list,
  /:data-user-table-key="OLD_TABLE_KEY"/,
  'old registration-certificate table DOM anchor must use the widened table key'
)

// The five-action layout in the committed list uses 270px. Migrated compact
// widths must not shrink it and a user's wider setting must survive a save.
const oldColumns = /const oldColumnDefinitions: UserTableColumnDefinition\[\] = \[([\s\S]*?)\n\]/.exec(list)
assert.ok(oldColumns, 'old column definitions must exist and close')
assert.match(list, /useUserTableColumns\(OLD_TABLE_KEY, oldColumnDefinitions\)/)
function checkWidth(view, width) {
  assert.equal(view.key, currentKey)
  const { key, label, visible, hideable, business, sortable } = view.config.at(-1)
  assert.deepEqual({ key, label, visible, hideable, business, sortable }, {
    key: 'actions', label: '操作', visible: true, hideable: false, business: false, sortable: false
  })
  assert.equal(view.config.at(-1).width, width)
  assert.equal(view.columns.at(-1).label, '操作')
  assert.equal(view.columns.at(-1).fixed, 'right')
  assert.equal(view.columns.at(-1).width, String(width))
}
checkWidth(await renderCurrentList({ types: ['CE'] }), 270)
for (const [origin, width, expected] of [
  ['dcc.registrationCertificate.current.actionsDoubleWidthV1', 420, 270],
  [legacyKey, 145, 270], [currentKey, 140, 270], [currentKey, 280, 280], [currentKey, 322, 322]
]) {
  const saved = { columns: [{ key: 'actions', width, visible: false }] }
  const preferences = new Map([[origin, structuredClone(saved)]])
  const config = await mountColumns(['CE'], preferences)
  try {
    assert.deepEqual(config.reads, origin === currentKey ? [currentKey] : [currentKey, legacyKey])
    checkWidth(await renderCurrentList({ config }), expected)
    await config.save()
    assert.deepEqual(preferences.get(currentKey).columns.at(-1), { key: 'actions', visible: true, width: expected })
    await config.reset()
    checkWidth(await renderCurrentList({ config }), 270)
    if (origin !== currentKey) assert.deepEqual(preferences.get(origin), saved)
  } finally {
    config.unmount()
  }
}
assert.match(
  oldColumns[1],
  /\{ key: 'actions', label: '操作', width: 140, hideable: false, business: false, sortable: false \}/,
  'old registration-certificate action column must default to one third of the previous 420px width'
)

assert.match(
  list,
  /:width="getCurrentColumnWidthString\('actions', 270\)"/,
  'current registration-certificate action column must render with the five-action 270px default'
)
assert.match(
  list,
  /:width="getOldColumnWidthString\('actions', 140\)"/,
  'old registration-certificate action column must render with the unified 140px fallback'
)

const extractActionPanel = (source, visibilityToken) => {
  const markerIndex = source.indexOf(visibilityToken)
  assert.notEqual(markerIndex, -1, `${visibilityToken} must exist`)
  const startIndex = source.lastIndexOf('<el-table-column', markerIndex)
  assert.notEqual(startIndex, -1, `${visibilityToken} action column must have an el-table-column start`)
  const endIndex = source.indexOf('</el-table-column>', markerIndex)
  assert.notEqual(endIndex, -1, `${visibilityToken} action column must have an el-table-column end`)
  return source.slice(startIndex, endIndex + '</el-table-column>'.length)
}

const currentActionPanel = extractActionPanel(list, `v-if="isCurrentColumnVisible('actions')"`)
const oldActionPanel = extractActionPanel(list, `v-if="isOldColumnVisible('actions')"`)

assert.match(
  currentActionPanel,
  /<div class="registration-certificate-row-actions registration-certificate-row-actions--compact">/,
  'current registration-certificate action panel must use the compact row-actions container'
)
assert.equal((currentActionPanel.match(/<el-button\b/g) ?? []).length, 5)
assert.match(
  currentActionPanel,
  /<el-button link type="primary" @click="openDetail\(row\.certificateId,\s*row\.versionId\)">\s*详情\s*<\/el-button>/,
  '详情 must retain the selected version'
)
assert.match(
  currentActionPanel,
  /v-if="row\.status === 'CURRENT' && row\.hasPendingChange === false && canChangeRegistrationCertificate"[\s\S]*@click="openChange\(row\)"[\s\S]*>\s*变更\s*</,
  'current registration-certificate action panel must show the change action as 变更 and keep the manager-aware permission and handler'
)
assert.match(
  list,
  /const openChange = \(row: DccRegistrationCertificatePageItemVO\) => \{[\s\S]*selectedChangeCertificate\.value = row[\s\S]*showChangeDialog\.value = true/,
  'current registration-certificate change button must open the row-level change dialog'
)
assert.match(
  currentActionPanel,
  /v-if="row\.status === 'CURRENT' && parseFacts\(row\.factsJson\)\.certificateType !== 'FDA' && canRenewRegistrationCertificate"[\s\S]*@click="openRenewalDialog\(row\)"[\s\S]*>\s*延续\s*</,
  'current registration-certificate action panel must keep the manager-aware renewal permission and handler'
)
assert.match(
  currentActionPanel,
  />\s*详情\s*<[\s\S]*>\s*延续\s*<[\s\S]*>\s*变更\s*</,
  'current registration-certificate action panel must order buttons as 详情、延续、变更'
)
assert.doesNotMatch(
  currentActionPanel,
  />\s*(产品|项目代码|申请查看)\s*</,
  'current registration-certificate action panel must not expose product, project or old-access actions'
)
const row = {
  certificateId: '9223372036854775701', versionId: '9223372036854775702',
  status: 'CURRENT', factsJson: JSON.stringify({ certificateType: 'CE' }),
  hasPendingChange: false, hasPendingRenewal: false
}
const approver = ['dcc_registration_certificate_approver']
const deletion = ['dcc:registration-certificate:delete']
const panel = (roles, permissions, changes = {}) => renderCurrentList({
  types: [JSON.parse(changes.factsJson ?? row.factsJson).certificateType],
  cell: 'actions', row: { ...row, ...changes }, roles, permissions
})
const labels = view => view.buttons.map(button => button.label)
const adminApprover = [...approver, 'tenant_admin']
const full = await panel(adminApprover, [])
assert.deepEqual(labels(full), ['修改', '详情', '延续', '变更', '删除'])
assert.deepEqual(labels(full).slice(1, 4), ['详情', '延续', '变更'])
assert.ok(full.buttons.every(button => !button.disabled))
full.buttons.forEach(button => button.click())
assert.equal(full.actions.selectedModifyId.value, row.certificateId)
assert.equal(full.actions.showModifyDialog.value, true)
assert.deepEqual(full.routes, [{
  path: '/mdm/registration-certificate/detail/' + row.certificateId, query: { versionId: row.versionId }
}])
assert.deepEqual(full.actions.selectedRenewalCertificate.value, row)
assert.equal(full.actions.showRenewalDialog.value, true)
assert.deepEqual(full.actions.selectedChangeCertificate.value, row)
assert.equal(full.actions.showChangeDialog.value, true)
assert.deepEqual(full.deletes, [row])
assert.deepEqual(labels(await panel(approver, deletion)), ['修改', '详情', '延续', '变更'])
assert.deepEqual(labels(await panel(['tenant_admin'], [])), ['详情', '删除'])
assert.deepEqual(labels(await panel([], deletion)), ['详情'])
assert.deepEqual(labels(await panel([], ['dcc:registration-certificate:renewal:upload'])), ['详情', '延续'])
assert.deepEqual(labels(await panel([], ['dcc:registration-certificate:change:submit'])), ['修改', '详情', '变更'])
assert.deepEqual(labels(await panel(approver, [], { status: 'PENDING_EFFECTIVE' })), ['详情'])
assert.deepEqual(labels(await panel(approver, [], { factsJson: '{"certificateType":"FDA"}' })), ['修改', '详情', '变更'])
const changing = await panel(adminApprover, [], { hasPendingChange: true })
assert.deepEqual(labels(changing), ['修改', '详情', '延续', '删除'])
assert.deepEqual(changing.buttons.filter(button => button.disabled).map(b => b.label), ['修改', '删除'])
const renewing = await panel(adminApprover, [], { hasPendingRenewal: true })
assert.deepEqual(renewing.buttons.filter(button => button.disabled).map(b => b.label), ['修改', '删除'])
renewing.buttons.find(button => button.label === '延续').click()
assert.equal(renewing.actions.showRenewalDialog.value, false)
assert.equal(renewing.warnings.length, 1)
assert.match(renewing.warnings[0], /请勿重复提交/)

assert.match(
  oldActionPanel,
  /<div class="registration-certificate-row-actions registration-certificate-row-actions--compact registration-certificate-row-actions--old-manager-view">/,
  'old registration-certificate action panel must use the old unified row-actions container'
)
assert.match(oldActionPanel, /fixed="right"/)
const oldButtons = oldActionPanel.match(/<el-button\b[\s\S]*?<\/el-button>/g)
assert.equal(oldButtons.length, 2)
const publicActions = oldButtons.filter(button => !button.includes('v-hasPermi'))
assert.equal(publicActions.length, 1, 'old versions must have exactly one unconditional action')
assert.match(
  publicActions[0],
  /<el-button link type="primary" @click="openOldDetail\(row\.certificateId,\s*row\.versionId\)">\s*查看\s*<\/el-button>/,
  'old registration-certificate action panel must keep one unified view action and carry the row versionId'
)
assert.match(
  oldButtons[1],
  /v-hasPermi="\['dcc:registration-certificate:access-request:create'\]"[^>]*:disabled="!!requestingOldAccessId"[^>]*@click="requestOldAccess\(row\.certificateId\)">申请查看<\/el-button>/,
  'only the explicit old-certificate request permission grants the additional action'
)
assert.match(list, /const openOldDetail = [^}]*path: '\/mdm\/registration-certificate\/detail\/' \+ String\(certificateId\),\s*query: \{ mode: 'old-detail', versionId: String\(versionId\) \}/)
assert.match(list, /submitRegistrationCertificateAccessRequest\(\{ certificateId, requestType: 'VIEW_OLD_CERTIFICATE', purpose \}, key\)/)
assert.doesNotMatch(oldActionPanel, />\s*(详情|产品|项目代码|修改|变更|延续|删除)\s*</)
assert.doesNotMatch(
  publicActions[0],
  />\s*(详情|申请查看|产品|项目代码)\s*</,
  'old registration-certificate action panel must keep request-view out of the unconditional actions'
)

assert.match(
  list,
  /\.registration-certificate-row-actions\s*\{[^}]*display:\s*grid;[^}]*width:\s*100%;[^}]*grid-template-columns:\s*repeat\(4,\s*minmax\(0,\s*1fr\)\);[^}]*gap:\s*4px\s+8px;/,
  'existing registration-certificate row actions must keep the four-column grid for non-compact panels'
)
assert.match(
  list,
  /\.registration-certificate-row-actions--compact\s*\{[^}]*grid-template-columns:\s*none;[^}]*grid-auto-flow:\s*column;[^}]*grid-auto-columns:\s*minmax\(0,\s*1fr\);[^}]*gap:\s*4px;/,
  'each permitted button, including 详情、延续、变更, must get a single non-wrapping grid track'
)
assert.match(
  list,
  /\.registration-certificate-row-actions--old-manager-view\s*\{[^}]*grid-template-columns:\s*minmax\(0,\s*1fr\);[^}]*gap:\s*4px;/,
  'old registration-certificate unified row action must use a single-column grid inside the compact operation column'
)
assert.match(
  list,
  /\.registration-certificate-row-actions :deep\(\.el-button\)\s*\{[^}]*margin-left:\s*0;[^}]*white-space:\s*nowrap;/,
  'registration-certificate row action buttons must keep Element Plus spacing from expanding the layout'
)

assert.doesNotMatch(
  detail,
  /route\.query\.mode === 'change'/,
  'registration-certificate detail page must not keep the list-level change mode'
)
const workspace = read('src/views/dcc/registration-certificate/detail/ArchiveWorkspace.vue')
const records = read('src/views/dcc/registration-certificate/detail/RegistrationRecords.vue')
assert.match(detail, /<ArchiveWorkspace\b[^>]*:detail="detail"/)
assert.match(workspace, /<button role="tab" data-tab="changes"[^>]*@click="tab = 'changes'">\{\{ data\.type === 'FDA' \? '变更记录' : '变更与延续记录' \}\}<\/button>/)
assert.match(workspace, /:hidden="tab !== 'changes'">\s*<div class="scroll">\s*<RegistrationRecords\s+:records="records" :fda="data\.type === 'FDA'" :certificate-id="detail\.certificateId" :active="tab === 'changes'"/)
assert.match(workspace, /return buildRecords\(view\.value, archives\.value\)/)
assert.match(records, /record\.changeStatus\s*\? 'registration-certificate-change-history'/)
assert.match(records, /v-if="record\.changeStatus"[^>]*>\{\{ record\.changeStatus \}\}/)
assert.match(records, /<th>原内容<\/th><th>本次内容<\/th>[\s\S]*?v-for="row in record\.changes"[\s\S]*?\{\{ row\.before \}\}<\/div><\/td><td><div class="long-text">\{\{ row\.after \}\}/)
assert.match(records, /<div class="label">提交人<\/div><div class="fieldval">\{\{ record\.request\.requesterName[\s\S]*?<div class="label">审批人<\/div><div class="fieldval">\{\{ record\.request\.reviewerName/)
assert.match(records, /<MaterialRows\s+:rows="record\.materials" :authorized="authorized" :busy="busy"\s+@preview="emit\('preview', \$event, record\.materials\)" @download="emit\('download', \$event\)"/)
const historyItem = api.match(/export interface DccRegistrationCertificateHistoryItemVO \{[^}]*}/)
assert.ok(historyItem, 'audit fields must belong to history items')
assert.match(
  historyItem[0],
  /changeId\?: number \| string[\s\S]*changeStatus\?: string[\s\S]*submittedByName\?: string[\s\S]*reviewedByName\?: string/,
  'registration-certificate history API type must expose change audit fields used by detail history'
)

console.log('PASS: registration-certificate operation widths, authorized actions, version routes and change history')
