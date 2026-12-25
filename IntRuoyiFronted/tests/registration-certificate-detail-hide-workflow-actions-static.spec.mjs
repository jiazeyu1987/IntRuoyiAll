import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = fileURLToPath(new URL('../', import.meta.url))
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const exists = (relativePath) => existsSync(join(root, relativePath))

const detailPath = 'src/views/dcc/registration-certificate/detail/index.vue'
const actionPanelPath = 'src/views/dcc/registration-certificate/workflow/ActionPanel.vue'

for (const file of [detailPath, actionPanelPath]) {
  assert.equal(exists(file), true, `${file} must exist`)
}

const detail = read(detailPath)

assert.match(
  detail,
  /data-testid="registration-certificate-detail-page"/,
  'detail page must keep its stable detail-page anchor'
)
for (const token of ['getRegistrationCertificateDetail', 'getRegistrationCertificateHistory']) {
  assert.ok(detail.includes('await ' + token + '('), 'detail page must keep calling ' + token)
}
const base = 'src/views/dcc/registration-certificate/'
const workspace = read(base + 'detail/ArchiveWorkspace.vue')
const fields = read(base + 'detail/fields.ts')
const labels = read(base + 'shared/facts.ts')
const records = read(base + 'detail/RegistrationRecords.vue')
assert.match(detail, /<ArchiveWorkspace\b[^>]+:detail="detail"/)
assert.match(workspace, /buildFields\(props\.detail, archive\.value, snapshot\.value, historical\.value\)/)
assert.match(workspace, /<section v-for="g in matching"[\s\S]*\{\{ g\.title \}\}[\s\S]*v-for="field in g\.fields"[\s\S]*\{\{ field\.label \}\}[\s\S]*\{\{ field\.text \}\}/)
assert.match(fields, /supplement\.push\(fact\('changeDescription'\), fact\('otherContentDescription'\), fact\('remark'\)\)[\s\S]*title: '补充说明', fields: supplement\.filter\(visible\)/,
  'supplementary information keeps the recorded notes and descriptions')
assert.match(labels, /remark:\s*'备注'/)
assert.match(fields, /function snapshotEnterpriseNames\(snapshot: ArchiveSnapshot\)[\s\S]*?snapshot\.enterpriseNames[\s\S]*?snapshot\.entrustedEnterprisesJson[\s\S]*?return item\.enterpriseName/,
  'enterprise names must come from the saved names or enterprise entries on the same snapshot')
assert.match(fields, /if \(yesNo\(s\.entrustedProduction\) === '是'\) \{\s*const enterprises = snapshotEnterpriseNames\(s\)\s*first\.push\(field\(facts, 'entrustedProduction', '是'\), field\(facts, 'entrustedEnterpriseName', enterprises, '受托企业名称'\)/,
  'only expressly entrusted production shows the selected snapshot companies in the first line')
assert.match(workspace, /aria-label="查看历史快照" @change="switchSnapshot\(\(\$event\.target as HTMLSelectElement\)\.value\)"/)
assert.match(workspace, /<button role="tab" data-tab="changes"[^>]*>\{\{ filing \|\| data\.type === 'FDA' \? '变更记录' : '变更与延续记录' \}\}<\/button>[\s\S]*?<div class="left" :hidden="tab !== 'changes'">\s*<div class="scroll">\s*<RegistrationRecords\s+:records="records"/,
  'the visible history must keep the applicable change and renewal records')
assert.match(records, /v-for="record in records" :key="record\.key"[\s\S]*查看当时详情/)

assert.match(
  detail,
  /const\s+viewMode\s*=\s*computed\(\(\)\s*=>\s*\{[\s\S]*route\.query\.mode === 'access-request'[\s\S]*return 'access-request'[\s\S]*return 'current'[\s\S]*\}\)/,
  'detail page must model explicit access-request mode separately from normal detail mode'
)
assert.match(detail, /initial-action="access"/, 'access-request mode must open access action')
assert.match(detail, /read-only/, 'access-request mode must keep maintenance actions locked')
assert.match(
  detail,
  /:downloadable-files="downloadableFiles"/,
  'access-request mode must keep formal downloadable file options'
)
for (const token of [
  `:initial-action="viewMode === 'current' ? 'draft' : 'access'"`,
  `:read-only="viewMode !== 'current'"`,
  ':certificate-status="detail.status"',
  ':row-version="detail.rowVersion"',
  ':snapshot-revision="detail.snapshotRevision"'
]) {
  assert.doesNotMatch(
    detail,
    new RegExp(token.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')),
    `normal detail page must not keep current-certificate workflow token ${token}`
  )
}

const snapshots = read(base + 'detail/ArchiveSnapshots.vue')
assert.doesNotMatch([detail, workspace, snapshots].join('\n'),
  /ProductBindings|showProducts|追加产品|关联产品|:row-version=|data\.products|DCC产品编码/,
  'no product editing, display or search entry on either current or historical detail')
assert.doesNotMatch([workspace, records].join('\n'), /:initial-action=|:read-only=|:certificate-status=|:snapshot-revision=/)
const tabs = [detail, workspace, records, read(base + 'detail/MaterialPanel.vue')]
  .flatMap(source => source.match(/<el-tab-pane\b[^>]*>|<button\b[^>]*\brole="tab"[^>]*>[^<]*<\/button>/g) ?? [])
assert.match(workspace, /<button v-if="showFileTab" role="tab" data-tab="files"/)
assert.equal(tabs.length, 4, 'only the four approved read-only detail tabs should be visible')
assert.deepEqual(tabs.map(tab => tab.match(/\b(?:name|data-tab)="([^"]+)"/)?.[1]), ['basic', 'files', 'changes', 'approvals'])
for (const label of ['延续', '变更/作废', '支持文件', '访问申请', '审批结果']) {
  assert.ok(tabs.every(tab => !tab.includes('>' + label + '<')))
  assert.doesNotMatch(
    detail + '\n' + tabs.join('\n'),
    new RegExp(`label=["']${label.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}["']`),
    `detail page must not declare visible workflow tab ${label}`
  )
}

// Only the access action may be initialized. Keep the original explicit-mode contract separate
// from the maintenance and tab assertions so a conflict cannot hide their results.
assert.equal((detail.match(/<RegistrationCertificateActionPanel\b/g) ?? []).length, 1)
assert.doesNotMatch([workspace, records].join('\n'), /<RegistrationCertificateActionPanel\b/)
assert.match(detail, /<RegistrationCertificateActionPanel\s+v-if="[^"]+"\s+initial-action="access" read-only[^>]*:downloadable-files="downloadableFiles"/)
assert.match(detail, /const canRequestFileDownload = computed\(\(\) =>\s*checkPermi\(\['dcc:registration-certificate:access-request:create'\]\) &&\s*!userStore\.getRoles\.includes\('dcc_registration_certificate_approver'\)/)
assert.match(
  detail,
  /<RegistrationCertificateActionPanel\s+v-if="viewMode === 'access-request'"/,
  'normal detail mode must not mount the workflow action panel'
)
