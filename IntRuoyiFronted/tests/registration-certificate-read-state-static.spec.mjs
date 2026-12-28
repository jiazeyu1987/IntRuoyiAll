import assert from 'node:assert/strict'
import { readFileSync, existsSync } from 'node:fs'
import { join } from 'node:path'
import { createRequire } from 'node:module'
import load from './helpers/load-source-module.cjs'
import { renderCurrentList } from './helpers/registration-certificate-current-list.cjs'

const require = createRequire(import.meta.url)
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')
const { ElButton, ElCard, ElEmpty, ElTag, ID_INJECTION_KEY } = require('element-plus')
const ts = require('typescript')

const root = process.cwd()
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const exists = (relativePath) => existsSync(join(root, relativePath))

const apiPath = 'src/api/dcc/registrationCertificate/index.ts'
const statePath = 'src/views/dcc/registration-certificate/shared/state.ts'
const indexPath = 'src/views/dcc/registration-certificate/index/index.vue'
const detailPath = 'src/views/dcc/registration-certificate/detail/index.vue'
const historyPath = 'src/views/dcc/registration-certificate/history/index.vue'

const base = 'src/views/dcc/registration-certificate/'
const workspacePath = base + 'detail/ArchiveWorkspace.vue'
const rowsPath = base + 'detail/MaterialRows.vue'
const historyTablePath = base + 'history/CertificateHistoryTable.vue'
for (const file of [apiPath, statePath, indexPath, detailPath, historyPath, workspacePath, rowsPath, historyTablePath]) {
  assert.equal(exists(file), true, `${file} must exist`)
}

const api = read(apiPath)
assert.match(
  api,
  /type\s+DccRegistrationCertificateStatus\s*=/,
  'API exposes explicit server status union'
)
for (const status of ['DRAFT', 'PENDING_EFFECTIVE', 'CURRENT', 'OLD', 'VOIDED']) {
  assert.match(api, new RegExp(`['"]${status}['"]`), `API keeps server status ${status}`)
}
for (const endpoint of [
  '/dcc/registration-certificates/page',
  '/dcc/registration-certificates/old-index/page',
  '/dcc/registration-certificates/${id}',
  '/dcc/registration-certificates/${id}/history'
]) {
  assert.match(
    api,
    new RegExp(endpoint.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')),
    `API endpoint ${endpoint} is frozen`
  )
}
for (const exported of [
  'getRegistrationCertificatePage',
  'getRegistrationCertificateOldIndexPage',
  'getRegistrationCertificateDetail',
  'getRegistrationCertificateHistory'
]) {
  assert.match(api, new RegExp(`export\\s+const\\s+${exported}\\b`), `${exported} must be exported`)
}
assert.match(
  api,
  /interface\s+DccRegistrationCertificateDetailVO\s*\{[^}]*registrationFileName\?:\s*string/,
  'detail API contract must expose the uploaded registration attachment original name'
)
assert.doesNotMatch(
  api,
  /localStorage|sessionStorage|new\s+Date|Date\.now/,
  'API wrapper must not persist or calculate state locally'
)

const state = read(statePath)
assert.match(
  state,
  /REGISTRATION_CERTIFICATE_STATUS_META/,
  'shared state metadata must be centralized'
)
const shared = load(statePath)
const statuses = [
  ['DRAFT', '草稿', 'info'],
  ['PENDING_EFFECTIVE', '待生效', 'warning'],
  ['CURRENT', '当前版本', 'success'],
  ['OLD', '旧证', 'info'],
  ['VOIDED', '已作废', 'danger']
]
const apiAst = ts.createSourceFile(apiPath, api, ts.ScriptTarget.Latest, true)
const statusAlias = apiAst.statements.find(node =>
  ts.isTypeAliasDeclaration(node) && node.name.text === 'DccRegistrationCertificateStatus')
assert.ok(statusAlias && ts.isUnionTypeNode(statusAlias.type))
assert.deepEqual(statusAlias.type.types.map(t => t.literal.text).sort(), statuses.map(([status]) => status).sort())
for (const [status, label, tagType] of statuses) {
  assert.match(
    state,
    new RegExp(`${status}[\\s\\S]{0,120}${label}`),
    `${status} label must be explicit`
  )
  assert.deepEqual(shared.REGISTRATION_CERTIFICATE_STATUS_META[status], { label, tagType })
  assert.equal(shared.formatRegistrationCertificateStatus(status), label)
  assert.equal(shared.getRegistrationCertificateStatusTagType(status), tagType)
  const row = { status, factsJson: '{"certificateType":"CE","certificateStatus":"VALID"}', visualState: 'NONE', expired: false, expiryDate: '2000-01-01' }
  const badge = await renderCurrentList({ cell: 'status', row })
  assert.equal(badge.html, '<div><span class="' + tagType + '">' + label + '</span></div>')
  assert.equal(badge.rowClass, '')
  assert.equal(row.status, status)
}
const expiredRow = { factsJson: '{"certificateType":"CE","certificateStatus":"EXPIRED"}', status: 'CURRENT', expired: true, visualState: 'EXPIRED', expiryDate: '2999-01-01' }
const badge = await renderCurrentList({ cell: 'status', row: expiredRow })
assert.equal(badge.html, '<div><span class="danger">已过期</span></div>')
assert.equal(badge.rowClass, 'certificate-expired')
assert.equal(expiredRow.status, 'CURRENT')
assert.equal(shared.formatRegistrationCertificateStatus('CURRENT', 'CLEARED', undefined, 'EXPIRED'), '当前版本')
assert.equal(shared.formatRegistrationCertificateStatus('CURRENT', 'EXPIRED', undefined, 'SUSPENDED'), '暂停')
assert.equal(shared.formatRegistrationCertificateStatus('CURRENT', 'CLEARED', undefined, 'REVOKED'), '撤销')
assert.equal(shared.getRegistrationCertificateStatusTagType('CURRENT', 'CLEARED', undefined, 'SUSPENDED'), 'danger')
assert.equal(shared.formatRegistrationCertificateStatus('VOIDED', 'EXPIRED', undefined, 'SUSPENDED'), '已作废')
assert.equal(shared.formatRegistrationCertificateStatus(null), '未返回状态')
assert.equal(shared.formatRegistrationCertificateStatus('UNKNOWN'), '未识别状态')
assert.match(state, /formatMissingMarker/, 'missing-marker formatter must be explicit')
for (const [provided, text, color] of [[true, '已提供', 'success'], [false, '缺失', 'danger'], [null, '缺失', 'danger']]) {
  assert.equal(shared.formatMissingMarker(provided), text)
  assert.equal(shared.getMissingMarkerTagType(provided), color)
}
// The shared calendar helper also serves the detail page. Keep it separate from
// status metadata and verify its Beijing midnight boundary with an explicit clock.
const stateAst = ts.createSourceFile(statePath, state, ts.ScriptTarget.Latest, true)
const calendar = stateAst.statements.find(node => ts.isVariableStatement(node) &&
  node.declarationList.declarations.some(d => d.name.getText(stateAst) === 'isRegistrationCertificateExpired'))
assert.ok(calendar, 'calendar expiry must be a standalone helper')
assert.doesNotMatch(
  state.slice(0, calendar.getStart(stateAst)) + state.slice(calendar.end),
  /new\s+Date|Date\.now|effectiveDate\s*[<>]=?|expiryDate\s*[<>]=?/,
  'state metadata must not calculate status from dates'
)
assert.equal(shared.isRegistrationCertificateExpired('2025-01-01', new Date('2025-01-01T15:59:59Z')), false)
assert.equal(shared.isRegistrationCertificateExpired('2025-01-01', new Date('2025-01-01T16:00:00Z')), true)

const index = read(indexPath)
assert.match(
  index,
  /import\s+UnifiedListTemplate\s+from\s+['\"]@\/components\/UnifiedListTemplate\/index\.vue['\"]/,
  'registration-certificate lists must use the project UnifiedListTemplate'
)
assert.equal((index.match(/<UnifiedListTemplate\b/g) || []).length, 1)
assert.doesNotMatch(index, /registration-certificate-old-index|OLD_TABLE_KEY|label="老证"/)
assert.match(index, /currentRequest\.run\(\(\) => requestPage\(query\)/)
assert.match(index, /if \(canReadDirectory\.value\) return getRegistrationCatalogPage\(query\)\s+return getRegistrationCertificatePage\(query\)/)
const currentTable = index.match(/:data-user-table-key="CURRENT_TABLE_KEY"[\s\S]*?<\/el-table>/)
assert.ok(currentTable)
assert.match(currentTable[0], /formatRegistrationCertificateStatus\(row\.status, row\.visualState, undefined, parseFacts\(row\.factsJson\)\.certificateStatus\)/)
assert.match(currentTable[0], /getRegistrationCertificateStatusTagType\(row\.status, row\.visualState, undefined, parseFacts\(row\.factsJson\)\.certificateStatus\)/)
assert.doesNotMatch(currentTable[0], /formatMissingMarker|hasProjectCode|hasRegistrationFile|isRegistrationCertificateExpired/)
assert.match(api, /interface DccRegistrationCertificatePageItemVO \{[^}]*\bhasProjectCode: boolean/)
assert.match(api, /interface DccRegistrationCertificatePageItemVO \{[^}]*\bhasRegistrationFile: boolean/)
const identities = new Set()
for (const mode of ['DOMESTIC', 'CE', 'FDA', 'DOMESTIC-CE', 'DOMESTIC-FDA', 'CE-FDA', 'DOMESTIC-CE-FDA']) {
  const { key, config, columns } = await renderCurrentList({ types: mode.split('-') })
  assert.equal(key, 'dcc.registrationCertificate.current.listV3.' + mode)
  identities.add(key)
  for (const marker of ['hasProjectCode', 'hasRegistrationFile']) {
    assert.equal(config.some(c => c.key === marker), false)
    assert.equal(columns.some(c => c.prop === marker), false)
  }
}
assert.equal(identities.size, 7)
assert.equal((await renderCurrentList()).key, 'dcc.registrationCertificate.current.listV3.DOMESTIC-CE-FDA')
assert.match(index, /tableKey:\s*CURRENT_TABLE_KEY[^}]*}\s*=\s*useCurrentListColumns\(appliedExportQuery, canReadDirectory\.value\)/)
assert.match(index, /:table-key="CURRENT_TABLE_KEY"/, 'current list must bind the standard list identity')
for (const token of [
  'getRegistrationCertificatePage',
  'getRegistrationCatalogPage',
  'formatRegistrationCertificateStatus',
  'data-testid="registration-certificate-read-page"',
  'data-testid="registration-certificate-tabs"',
  'el-tab-pane',
  'activeTab',
  '注册证'
]) {
  assert.match(
    index,
    new RegExp(token.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')),
    `index page must contain ${token}`
  )
}
assert.doesNotMatch(
  index,
  /router\.replace|router\.push\(\{\s*query|localStorage|sessionStorage|new\s+Date|Date\.now/,
  'index page must not persist filters or compute server state'
)

const detail = read(detailPath)
const workspace = read(workspacePath)
const materialRows = read(rowsPath)
const fieldsSource = read(base + 'detail/fields.ts')
const materialSource = read(base + 'detail/materials.ts')
const detailSources = [detail, workspace, fieldsSource, materialSource, materialRows].join('\n')
assert.match(detail, /data-testid="registration-certificate-detail-page"/)
assert.match(detail, /await getRegistrationCertificateDetail\(resolvedCertificateId, versionId\)/)
assert.match(detail, /await getRegistrationCertificateHistory\(resolvedCertificateId, loadedDetail\.versionId\)/)
assert.match(detail, /<ArchiveWorkspace\b[^>]*:detail="detail"[^>]*:historical-record="detail\.status === 'OLD'"/)
assert.match(detail, /:authorized="downloadAuthorizedFileIds"[^>]*@preview="openMaterial"[^>]*@download="downloadAttachment"/)
assert.match(fieldsSource, /formatRegistrationCertificateStatus\(a\.version\.status,/)
assert.match(fieldsSource, /snapshotEnterpriseNames\(s\)/)
assert.match(fieldsSource, /clean\(snapshot\.entrustedEnterprisesJson\)/)
assert.match(workspace, /<MaterialRows\s+v-else :rows="view\.current" compact v-bind="rowProps"\s+@preview="emit\('preview', \$event, view\.current\)" @download="download"/)
assert.match(materialRows, /:data-testid="anchor\(row\)" :data-business-file-id="row\.id"/)
assert.match(materialRows, /'registration-certificate-detail-attachment'/)
assert.match(materialRows, /@click="emit\('preview', row\)">\{\{ row\.originalName \}\}<\/button>/)
assert.match(materialRows, /v-if="authorized\.has\(String\(row\.id\)\)"[^>]*@click="emit\('download', row\.id\)"/)
assert.match(workspace, /<div v-if="!view\.current\.length" class="empty">未返回适用材料<\/div>/)
assert.doesNotMatch(
  detailSources,
  /formatMissingMarker\(detail\.hasRegistrationFile\)/,
  'detail page must not replace the uploaded attachment with an availability marker'
)
assert.doesNotMatch(
  detailSources,
  /<pre\s+class="detail-json">[\s\S]*entrustedEnterprisesJson[\s\S]*<\/pre>/,
  'detail page must not render raw entrustedEnterprisesJson JSON'
)
const panels = detail.match(/<RegistrationCertificateActionPanel\b[\s\S]*?\/>/g)
assert.equal(panels?.length, 1)
const accessPanel = panels[0]
assert.match(
  accessPanel,
  /<RegistrationCertificateActionPanel\s+v-if="viewMode === 'access-request'"/,
  'normal detail mode must not mount the workflow action panel'
)
assert.match(
  accessPanel,
  /initial-action="access"/,
  'explicit access-request mode must open the access request action'
)
assert.match(
  accessPanel,
  /read-only/,
  'explicit access-request mode must keep maintenance actions locked'
)
assert.match(
  accessPanel,
  /:downloadable-files="downloadableFiles"/,
  'explicit access-request mode must keep formal downloadable file options'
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
assert.doesNotMatch(
  detailSources,
  /<el-descriptions-item\s+label="备注"/,
  'remark must move out of the registration certificate descriptions table'
)
assert.doesNotMatch(
  detailSources,
  /new\s+Date|Date\.now|localStorage|sessionStorage/,
  'detail page must not compute or persist state'
)

// Run the real field, material and template code with local, versioned input.
const deps = {
  '../shared/state': shared,
  '../shared/facts': load(base + 'shared/facts.ts'),
  '../shared/dateTimeDisplay': load(base + 'shared/dateTimeDisplay.ts', {
    '@/utils/businessTime': load('src/utils/businessTime.ts')
  })
}
const materials = load(base + 'detail/materials.ts', deps)
const fields = load(base + 'detail/fields.ts', { ...deps, './materials': materials })
const links = load(base + 'detail/fieldMaterials.ts', { './materials': materials })

// Select only setup declarations used by the rendered fragments. No page
// lifecycle, router or network callbacks run during this offline check.
function selectBindings(source, names, dependencies) {
  const { descriptor, errors } = parse(source)
  assert.deepEqual(errors, [])
  const ast = ts.createSourceFile('setup.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const selected = ast.statements.filter(node => ts.isVariableStatement(node) &&
    node.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
  const script = ts.transpileModule(selected.map(s => s.getText(ast)).join('\n'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  return new Function(...dependencies, script + '\nreturn {' + names.join(',') + '}')
}
const setupWorkspace = selectBindings(workspace, [
  'versionId', 'snapshotId', 'archive', 'snapshot', 'historical', 'data', 'view',
  'keyword', 'query', 'matches', 'hit', 'topMatches', 'highlighted', 'matching', 'groupElements', 'setGroup',
  'rowProps', 'tab', 'focus', 'downloadTarget', 'download',
  'wideField', 'canCopy', 'linkedFiles', 'fieldFiles', 'relatedKey', 'pending', 'activeField',
  'preview', 'previewField', 'showRelated', 'materialScroll', 'showMaterials', 'copy'
], ['props', 'archives', 'computed', 'ref', 'same', 'snapshotFor', 'buildFields', 'materialView', 'emit', 'message',
  'beforeActivation', 'fieldMaterials'])
const setupRows = selectBindings(materialRows, ['anchor', 'sections'], ['props', 'computed'])
const summaryTemplate = workspace.match(/<template v-for="\(row, index\) in data\.summaryRows"[\s\S]*?<\/template>(?=\s*<\/div>\s*<div id="tabs")/)
assert.ok(summaryTemplate, 'the visible rows must render in the header')
const groupTemplate = workspace.match(/<section v-for="g in matching"[\s\S]*?<\/section>/)
const filesTemplate = workspace.match(/<MaterialRows\s+v-if="relatedKey"[\s\S]*?<div v-if="!view\.current\.length" class="empty">未返回适用材料<\/div>/)
assert.ok(groupTemplate, 'detail field groups must render through the archive workspace')
assert.ok(filesTemplate, 'the material card must include an explicit empty state')
const renderDetail = vue.compile('<div>' + summaryTemplate[0] + groupTemplate[0] + filesTemplate[0] + '</div>')
const renderRows = vue.compile(parse(materialRows).descriptor.template.content)
const formalFile = {
  id: '9223372036854775704', ownerType: 'VERSION', ownerId: 21, fileStatus: 'BOUND',
  fileKind: 'REGISTRATION_CERTIFICATE', originalName: '正式注册证原件.pdf'
}
const unrelated = [
  { ...formalFile, id: 701, ownerId: 22, originalName: '其他版本.pdf' },
  { ...formalFile, id: 702, fileStatus: 'TEMP', originalName: '尚未绑定.pdf' },
  { ...formalFile, id: 703, ownerType: 'CHANGE', originalName: '其他业务.pdf' }
]
async function renderArchive({ old = false, bound = true, authorized = false, remark } = {}) {
  const status = old ? 'OLD' : 'CURRENT'
  const factsJson = JSON.stringify({ certificateType: 'DOMESTIC', remark, classification: 'II' })
  const snapshot = {
    id: 31, versionId: 21, revisionNo: 1, productName: '测试器械', modelSpecification: 'M-17',
    structureComposition: '导管与接头', intendedUse: '输送用', technicalRequirements: '技术编号 T-3',
    residenceAddress: '注册地甲', productionAddress: '生产地乙', entrustedProduction: true,
    enterpriseNames: old ? ['历史受托方'] : [],
    entrustedEnterprisesJson: JSON.stringify([{ enterpriseName: '受托甲' }, { enterpriseName: '受托乙' }]),
    factsJson: old ? JSON.stringify({ certificateType: 'DOMESTIC', remark: '原证备注' }) : factsJson
  }
  const archive = {
    version: { id: 21, status, versionType: 'INITIAL_CERTIFICATE' }, snapshotId: 31,
    snapshots: [snapshot], files: bound ? [formalFile, ...unrelated] : unrelated,
    applications: [], changes: [], modifications: [], fdaSelections: [], domesticDecisions: []
  }
  const props = {
    activeTab: 'basic',
    detail: { certificateId: 11, versionId: 21, snapshotId: 31, status, factsJson, remark, registrationFileName: '未绑定名称.pdf' },
    historicalRecord: old, busy: '', authorized: new Set(authorized ? [formalFile.id] : ['701'])
  }
  const events = []
  const bindings = setupWorkspace(props, vue.ref([archive]), vue.computed, vue.ref,
    materials.same, materials.snapshotFor, fields.buildFields, materials.materialView,
    (...args) => events.push(args), { error: message => assert.fail(message) }, materials.beforeActivation, links.fieldMaterials)
  assert.equal(bindings.historical.value, old)
  assert.deepEqual(bindings.view.value.current.map(file => file.id), bound ? [formalFile.id] : [])
  const app = vue.createSSRApp({ setup: () => ({ ...bindings, ...props, previewing: false, emit: (...args) => events.push(args) }), render: renderDetail })
  app.provide(ID_INJECTION_KEY, { prefix: 17, current: 0 })
  for (const component of [ElCard, ElEmpty, ElButton, ElTag]) app.component(component.name, component)
  app.component('MaterialRows', {
    props: { rows: Array, compact: Boolean, batch: Boolean, historical: Boolean, busy: String, authorized: Set, requestPicker: Object },
    emits: ['preview', 'download'],
    setup: (props, { emit }) => ({ ...setupRows(props, vue.computed), emit, operationLabel: materials.operationLabel }),
    render: renderRows
  })
  assert.doesNotMatch(workspace, /ProductBindings|追加产品|关联产品/)
  app.component('RegistrationFileIcon', props => vue.h('span', { title: props.fileName }))
  const html = (await renderToString(app)).replace(/<!--.*?-->/g, '')
  assert.doesNotMatch(html, /其他版本|尚未绑定|其他业务|未绑定名称|enterpriseName|entrustedEnterprisesJson/)
  assert.deepEqual(events, [], 'simply reading details must not start a file action')
  if (authorized && bound) {
    bindings.download(formalFile.id)
    assert.deepEqual(events, [old
      ? ['download', formalFile.id, { certificateId: 11, versionId: 21, sourceSnapshotId: 31 }]
      : ['download', formalFile.id, undefined]])
  }
  return html
}

const displayedFields = html => Object.fromEntries(
  [...html.matchAll(/<div class="label">([^<]+)<\/div><div class="fieldval">([^<]+)<\/div>/g)]
    .map(([, label, value]) => [label, value.trim()])
)
const current = await renderArchive({ remark: '正式备注' })
const currentFields = displayedFields(current)
for (const [label, value] of [
  ['型号规格', 'M-17'], ['结构组成', '导管与接头'], ['适用范围', '输送用'],
  ['产品技术要求', '技术编号 T-3'], ['住所', '注册地甲'], ['生产地址', '生产地乙'],
  ['备注', '正式备注']
]) {
  assert.equal(currentFields[label], value, label + ' must show its own value')
}
assert.match(current, /class="facts line0"[\s\S]*是否委托生产<\/span><strong>是<\/strong>[\s\S]*受托企业名称<\/span><strong>受托甲、受托乙<\/strong>[\s\S]*<strong>补充说明<\/strong>[\s\S]*正式备注/)
assert.equal((current.match(/受托甲、受托乙/g) || []).length, 1)
assert.doesNotMatch(current, /主体与生产信息|class="facts line1"|<strong>证件信息<\/strong>|建档信息/)
assert.equal((current.match(/<div class="label">备注<\/div>/g) || []).length, 1)
assert.match(current, /data-testid="registration-certificate-detail-attachment" data-business-file-id="9223372036854775704"/)
assert.match(current, /<div class="filename"><button class="link">正式注册证原件\.pdf<\/button><\/div>/)
assert.match(current, /registration-certificate-detail-attachment-preview/)
assert.match(current, /未获下载授权/)
assert.doesNotMatch(current, /单独下载|registration-certificate-detail-attachment-download|未返回适用材料/)
const granted = await renderArchive({ authorized: true })
assert.match(granted, /registration-certificate-detail-attachment-download[^>]*>[\s\S]*单独下载/)
assert.doesNotMatch(granted, /未获下载授权/)
assert.doesNotMatch(granted, /<div class="label">备注<\/div>|emptyval/)
const missing = await renderArchive({ bound: false, authorized: true })
assert.match(missing, /未返回适用材料/)
assert.doesNotMatch(missing, /registration-certificate-detail-attachment|正式注册证原件|单独下载|已提供/)
const old = await renderArchive({ old: true, authorized: true, remark: '当前证备注' })
assert.match(old, /<span class="label">受托企业名称<\/span><strong>历史受托方<\/strong>/)
assert.equal(displayedFields(old)['备注'], '原证备注')
assert.doesNotMatch(old, /当前证备注|受托甲|受托乙/)

const history = read(historyPath)
const historyTable = read(historyTablePath)
assert.match(history, /data-testid="registration-certificate-history-page"/)
assert.match(history, /history\.value = await getRegistrationCertificateHistory\(certificateId\.value\)/)
assert.match(history, /<CertificateHistoryTable\b[^>]*:rows="history"/)
assert.match(historyTable, /<el-table :data="rows"/)
assert.match(historyTable, /<el-table-column label="变更前"[^>]*>\s*<template #default="\{ row \}"\s*><ReadableData title="变更前" :source="row\.beforeValueJson"/)
assert.match(historyTable, /<el-table-column label="变更后"[^>]*>\s*<template #default="\{ row \}"\s*><ReadableData title="变更后" :source="row\.afterValueJson"/)
assert.doesNotMatch(
  history + historyTable,
  /mock|placeholder|defaultSuccess|localStorage|sessionStorage/,
  'history page must not mock or persist evidence'
)
console.log('PASS: read API, status, list identities, archive fields, formal files, access and history')
