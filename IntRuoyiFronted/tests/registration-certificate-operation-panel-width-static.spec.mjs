import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { mountColumns, renderCurrentList } from './helpers/registration-certificate-current-list.cjs'

const root = fileURLToPath(new URL('../', import.meta.url))
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8').replace(/\r\n/g, '\n')

const listPath = 'src/views/dcc/registration-certificate/index/index.vue'
const list = read(listPath)
const detail = read('src/views/dcc/registration-certificate/detail/index.vue')
const api = read('src/api/dcc/registrationCertificate/index.ts')

const currentKey = 'dcc.registrationCertificate.current.listV3.CE'
const legacyKey = 'dcc.registrationCertificate.current.attributeModificationV2'
assert.match(list, /useCurrentListColumns\(appliedExportQuery, canReadDirectory\.value\)/)
assert.match(list, /:table-key="CURRENT_TABLE_KEY"/)
assert.match(list, /:data-user-table-key="CURRENT_TABLE_KEY"/)
assert.doesNotMatch(list, /OLD_TABLE_KEY|registration-certificate-old-index|label="老证"/)

// Old multi-button widths must not consume the result area after switching to one edit action.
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
checkWidth(await renderCurrentList({ types: ['CE'] }), 88)
for (const [origin, width] of [
  ['dcc.registrationCertificate.current.actionsDoubleWidthV1', 420],
  [legacyKey, 145], [currentKey, 140], [currentKey, 280], [currentKey, 322]
]) {
  const expected = 88
  const saved = { columns: [{ key: 'actions', width, visible: false }] }
  const preferences = new Map([[origin, structuredClone(saved)]])
  const config = await mountColumns(['CE'], preferences)
  try {
    assert.deepEqual(config.reads, origin === currentKey ? [currentKey] : [currentKey, legacyKey])
    checkWidth(await renderCurrentList({ config }), expected)
    await config.save()
    assert.deepEqual(preferences.get(currentKey).columns.at(-1), { key: 'actions', visible: true, width: expected })
    await config.reset()
    checkWidth(await renderCurrentList({ config }), 88)
    if (origin !== currentKey) assert.deepEqual(preferences.get(origin), saved)
  } finally {
    config.unmount()
  }
}
assert.match(list, /:width="getCurrentColumnWidthString\('actions', 88\)"/)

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
assert.match(currentActionPanel, /fixed="right"/)
assert.match(currentActionPanel, /:resizable="false"/)
assert.equal((currentActionPanel.match(/<el-button\b/g) ?? []).length, 1)
assert.match(currentActionPanel, /@click\.stop="openModify\(row\)">修改<\/el-button>/)
assert.doesNotMatch(currentActionPanel, />\s*(详情|变更|延续|删除)\s*</)
assert.match(list, /@row-click="openRow"/)
assert.match(list, /openDetail\(row\.certificateId, row\.versionId\)/)
assert.match(list, /selectedRow\.value = row\s*showActions\.value = true/)
assert.match(list, /path: .\/mdm\/registration-certificate\/handling\/\$\{row\.certificateId\}.[\s\S]*query: \{ versionId: String\(row\.versionId\)/)
assert.match(list, /@change="toggleCertificate\(row, \$event\)"/)
assert.match(list, /@click\.stop="copyNumber\(row\)"/)

assert.doesNotMatch(
  detail,
  /route\.query\.mode === 'change'/,
  'registration-certificate detail page must not keep the list-level change mode'
)
const workspace = read('src/views/dcc/registration-certificate/detail/ArchiveWorkspace.vue')
const records = read('src/views/dcc/registration-certificate/detail/RegistrationRecords.vue')
assert.match(detail, /<ArchiveWorkspace\b[^>]*:detail="detail"/)
assert.match(workspace, /<button role="tab" data-tab="changes"[^>]*@click="tab = 'changes'">\{\{ filing \|\| data\.type === 'FDA' \? '变更记录' : '变更与延续记录' \}\}<\/button>/)
assert.match(workspace, /:hidden="tab !== 'changes'">\s*<div class="scroll">\s*<RegistrationRecords\s+:records="records" :filing="filing" :fda="data\.type === 'FDA'" :certificate-id="detail\.certificateId" :active="tab === 'changes'"/)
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
