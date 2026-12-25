import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { runInNewContext } from 'node:vm'

const root = fileURLToPath(new URL('../../', import.meta.url))
const read = (path) => readFileSync(join(root, path), 'utf8')

const paths = {
  detail: 'IntRuoyiFronted/src/views/dcc/registration-certificate/detail/index.vue',
  actionPanel: 'IntRuoyiFronted/src/views/dcc/registration-certificate/workflow/ActionPanel.vue',
  commonPreview: 'IntRuoyiFronted/src/api/common/filePreview.ts',
  api: 'IntRuoyiFronted/src/api/dcc/registrationCertificate/index.ts',
  fileController: 'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/file/DccRegistrationCertificateFilePreviewController.java',
  fileDelivery: 'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/file/DccRegistrationCertificateFileDeliveryServiceImpl.java',
  accessPolicy: 'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/accesspolicy/DccRegistrationCertificateAccessPolicyService.java'
}

for (const path of Object.values(paths)) {
  assert.equal(existsSync(join(root, path)), true, `${path} must exist`)
}

const detail = read(paths.detail)
const actionPanel = read(paths.actionPanel)
const commonPreview = read(paths.commonPreview)
const api = read(paths.api)
const fileController = read(paths.fileController)
const accessPolicy = read(paths.accessPolicy)
const fileDelivery = read(paths.fileDelivery)

assert.match(
  commonPreview,
  /type:\s*'DCC_REGISTRATION_CERTIFICATE'[\s\S]*businessFileId:\s*number\s*\|\s*string/,
  'unified online preview must expose a registration-certificate business-file source'
)
assert.match(
  commonPreview,
  /buildDccRegistrationCertificatePreviewSource/,
  'unified online preview must build a registration-certificate source'
)
assert.match(
  commonPreview,
  /registration-certificates\/files\/\$\{source\.businessFileId\}\/preview-metadata/,
  'registration-certificate preview metadata must use the business-file endpoint'
)
assert.match(
  commonPreview,
  /registration-certificates\/files\/\$\{source\.businessFileId\}\/preview/,
  'registration-certificate preview binary must use the business-file endpoint'
)
assert.match(
  commonPreview,
  /DCC_REQUEST_ID_HEADER[\s\S]*DCC-REG-CERT-PREVIEW-META-/,
  'registration-certificate preview metadata must carry a formal audit request id'
)
assert.match(
  commonPreview,
  /DCC_REQUEST_ID_HEADER[\s\S]*DCC-REG-CERT-PREVIEW-BINARY-/,
  'registration-certificate preview binary must carry a formal audit request id'
)

const component = name => read(join(dirname(paths.detail), name + '.vue'))
const workspace = component('ArchiveWorkspace')
const panel = component('MaterialPanel')
const cards = component('RegistrationRecords')
const rows = component('MaterialRows')
const viewer = component('MaterialPreview')
const attachmentUI = [detail, workspace, panel, cards, rows, viewer].join('\n')
assert.match(detail, /<ArchiveWorkspace[^>]+:authorized="downloadAuthorizedFileIds"[^>]+@preview="openMaterial"[^>]+@download="downloadAttachment"/)
assert.match(workspace, /const rowProps = computed\(\(\) => \(\{ authorized: props\.authorized,/)
assert.match(panel, /const rowProps = computed\(\(\) => \(\{ busy: props\.busy, authorized: props\.authorized/)
assert.match(workspace, /<MaterialRows\s+v-else :rows="view\.current" compact v-bind="rowProps"[\s\S]*?@preview="emit\('preview', \$event, view\.current\)" @download="download"/)
for (const child of ['MaterialPanel', 'RegistrationRecords']) {
  const binding = workspace.match(new RegExp('<' + child + '\\b[^>]+>'))?.[0]
  assert.ok(binding?.includes('v-bind="rowProps"') && binding.includes('@preview="preview"') && binding.includes('@download="download"'))
}
assert.match(cards, /<MaterialRows\s+:rows="record\.materials" :authorized="authorized"[\s\S]*?@preview="emit\('preview', \$event, record\.materials\)" @download="emit\('download', \$event\)"/)
const panelRows = panel.match(/<MaterialRows\b[^>]+>/g)
assert.equal(panelRows.length, 3, 'current, event and original file groups must render the shared rows')
for (const binding of panelRows) {
  assert.match(binding, /v-bind="rowProps"/)
  assert.match(binding, /@preview="preview\(\$event, (?:currentRows|group\.rows)\)" @download="emit\('download', \$event\)"/)
}

// Evaluate the actual template expressions for all four former attachment areas.
const anchor = rows.match(/const anchor = \(row: Material\) => ([\s\S]+?)\r?\nconst sections/)[1]
const actions = [...rows.matchAll(/<button\s+([^>]*:data-testid="anchor\(row\) [^>]+)>([^<]+)<\/button>/g)]
assert.deepEqual(actions.map(m => m[2].trim()), ['预览', "{{ busy === String(row.id) ? '下载中…' : '单独下载' }}"])
assert.match(viewer, /<ProtectedPdfViewer[^>]+title="附件在线查看"/)
assert.match(rows, /v-for="row in group\.rows" :key="row\.id"[\s\S]*:data-business-file-id="row\.id"/)
assert.equal((rows.match(/v-if="authorized\.has\(String\(row\.id\)\)"/g) ?? []).length, 1)
const cases = [
  ['initial', '主件', 'registration-certificate-detail-attachment'],
  ['initial', '附件', 'registration-certificate-detail-attachment'],
  ['renewal', '主件', 'registration-certificate-renewal-attachment'],
  ['change', '批件', 'registration-certificate-change-attachment']
]
let guardedAreas = 0
for (const [index, [operation, section, prefix]] of cases.entries()) {
  const row = { id: '900719925474099' + index, source: { operation }, section }
  const emitted = []
  const context = { row, authorized: new Set(['another-id']), emit: (...args) => emitted.push(args) }
  context.anchor = runInNewContext('(row) => (' + anchor + ')', context)
  const [[, preview], [, download]] = actions
  assert.doesNotMatch(preview, /v-if|v-show|disabled/)
  const condition = download.match(/v-if="([^"]+)"/)[1]
  assert.equal(runInNewContext(condition, context), false)
  context.authorized.add(row.id)
  assert.equal(runInNewContext(condition, context), true)
  for (const [button, suffix] of [[preview, 'preview'], [download, 'download']]) {
    const testId = runInNewContext(button.match(/:data-testid="([^"]+)"/)[1], context)
    assert.equal(testId, prefix + '-' + suffix)
    runInNewContext(button.match(/@click="([^"]+)"/)[1], context)
  }
  assert.deepEqual(emitted, [['preview', row], ['download', row.id]])
  context.authorized.delete(row.id)
  assert.equal(runInNewContext(condition, context), false)
  guardedAreas++
}
assert.equal(guardedAreas, 4, 'registration, other attachments, renewal and change each require one authorized download branch')
assert.match(attachmentUI, /requestPicker\.states\.get\(String\(row\.id\)\) === ''[\s\S]*?requestPicker\.open\(row\.id\)">申请下载/, 'only eligible rows can open the shared picker')
assert.match(detail, /openAttachmentPreview\(row\.id, row\.originalName\)/)
assert.match(viewer, /ProtectedPdfViewer/, 'detail must reuse the protected controlled-file viewer')
assert.match(
  detail,
  /buildDccRegistrationCertificatePreviewSource\(businessFileId\)/,
  'detail must preview by formal registration-certificate business file id'
)
assert.match(
  detail,
  /downloadRegistrationCertificateFile\([\s\S]*downloadByData/,
  'detail download must use the authorized registration-certificate download API and server filename'
)
assert.match(
  detail,
  /const result = source \? await downloadRegistrationSource\(businessFileId, source\)\s*: await downloadRegistrationCertificateFile\(businessFileId\)[\s\S]*const savedFileName = result\.fileName[\s\S]*downloadByData\(result\.blob, savedFileName, result\.blob\.type \|\| 'application\/octet-stream'\)/,
  'detail must save the authorized download using the server filename, without adding any business markers'
)
assert.match(
  api,
  /const disposition = response\.headers\?\.\['content-disposition'\][\s\S]*if \(!disposition\)\s*\{\s*throw new Error\('下载响应缺少服务端文件名，已拒绝保存文件。'\)/,
  'download must reject a response without a server filename header'
)
assert.match(
  api,
  /const fileName = encodedName \? decodeURIComponent\(encodedName\) : plainName[\s\S]*if \(!fileName \|\| !fileName\.trim\(\)\)\s*\{\s*throw new Error\('下载响应文件名无效，已拒绝保存文件。'\)[\s\S]*return \{ blob: response\.data, fileName \}/,
  'download must validate the decoded server filename and return it with the response blob'
)
assert.match(
  detail,
  /getRegistrationCertificateFileDownloadGrantStatuses/,
  'detail must load current-user download authorization status from the backend'
)
assert.match(
  detail,
  /const canDirectDownload = \(businessFileId: number \| string\) =>[\s\S]*downloadAuthorizedFileIds\.value\.has\(String\(businessFileId\)\)/,
  'detail must show direct download only for file ids authorized by the backend'
)
assert.match(detail, /if \(!canDirectDownload\(businessFileId\)\)\s*\{[^}]*return\s*\}[\s\S]*?await downloadRegistrationSource\(businessFileId, source\)/)
assert.match(workspace, /const downloadTarget = [\s\S]*?source: \{ certificateId: props\.detail\.certificateId, versionId: source\.archive\.version\.id,\s*sourceSnapshotId: source\.snapshot\.id/)
assert.match(workspace, /const file = view\.value\?\.all\.find\(f => same\(f\.id, id\)\)[\s\S]*?if \(!file\)[^\n]*return[\s\S]*?const target = downloadTarget\(file\)\s*emit\('download', target\.id, target\.source\)/)
assert.match(workspace, /const selectedFiles = [\s\S]*?if \(!file\) throw new Error[\s\S]*?return downloadTarget\(file\)/)
assert.doesNotMatch(attachmentUI, /requestDownload|openDownloadRequest|submitRegistrationCertificateAccessRequest|emit\('request'/, 'rows may open the picker but cannot submit requests directly')
assert.match(detail, /当前账号没有注册证文件下载权限/, 'unauthorized downloads must explain the manager requirement')
assert.doesNotMatch(detail, /<el-dialog\b/, 'material preview must not obstruct the fields')
assert.match(detail, /<MaterialPreview\s+v-if="selectedPreviewSource" :source="selectedPreviewSource"[\s\S]*?:allow-download="canDirectDownload\(previewId\)"[\s\S]*?@close="closePreview"[\s\S]*?@download="download"/)
assert.match(viewer, /<ProtectedPdfViewer[^>]*:preview-source="source"/)
const css = read(join(dirname(paths.detail), 'registration-prototype.css'))
assert.match(workspace, /<style src="\.\/registration-prototype\.css"><\/style>/)
assert.match(workspace, /<aside v-if="showSidePanel \|\| previewing" class="right" :hidden="tab !== 'basic' && !previewing">[\s\S]*?<slot v-if="previewing" name="preview" :download="download"/)
assert.match(viewer, /<section class="previewpane material-preview"/)
assert.match(workspace, /v-for="\(row, index\) in data\.summaryRows"[\s\S]*v-if="row\.length" class="facts"[\s\S]*v-for="item in row"/)
assert.match(css, /@container registration-detail \(min-width: 951px\)[\s\S]*\.line0 \{ flex-wrap: nowrap;/)
assert.match(css, /@container registration-detail \(max-width: 580px\)[\s\S]*\.line0 \.fact \{ flex-basis: 46%;/)
assert.match(css, /\.work\.preview \{ grid-template-columns:minmax\(0,1fr\) minmax\(0,1fr\)/)
assert.match(css, /\.work\.enlarge \{ grid-template-columns:minmax\(0,\.65fr\) minmax\(0,1\.35fr\)/)
assert.match(css, /@container registration-detail \(max-width: 650px\)[\s\S]*?\.mobile-toggle \{ display: inline-block;/)
assert.match(css, /@container registration-detail \(max-width: 525px\)[\s\S]*?\.work:is\(\.preview,\.enlarge\) \{ grid-template-columns: 1fr; \}[\s\S]*?> \.left \{ display:none; \}/)
assert.doesNotMatch(attachmentUI, /window\.open\(|infraFileId|\/infra\/file\//,
  'detail must not bypass the business-file preview and download guards')

assert.match(api, /downloadRegistrationCertificateFile/, 'authorized download API must remain available')
assert.match(
  api,
  /getRegistrationCertificateFileDownloadGrantStatuses[\s\S]*\/dcc\/registration-certificates\/files\/download-grants[\s\S]*businessFileIds\.map\(\(id\) => String\(id\)\)\.join\(','\)/,
  'frontend must call the current-user download grant status endpoint with explicit business-file ids'
)
assert.match(api, /pendingRequestId\?: number \| string/, 'download grant status type must expose pendingRequestId')
assert.match(
  fileController,
  /@GetMapping\("\/download-grants"\)[\s\S]*listDownloadGrants[\s\S]*accessPolicyService\.canDownloadFile/,
  'backend must expose a read-only current-user download authorization status endpoint'
)
assert.match(accessPolicy, /public boolean canUseManagerDownload[\s\S]*permissionApi\.hasAnyRoles\(actorId, APPROVER_ROLE_CODE\)[\s\S]*permissionApi\.hasAnyPermissions\(actorId, "dcc:registration-certificate:access-request:approve"\)/, 'download policy requires the actual manager role and permission')
assert.match(
  actionPanel,
  /initial-access-request-type|initialAccessRequestType/,
  'access panel must support opening directly in download-request mode'
)
assert.match(
  actionPanel,
  /initial-download-business-file-id|initialDownloadBusinessFileId/,
  'access panel must preselect the requested business file'
)
assert.match(
  actionPanel,
  /selected\.has\(String\(option\.businessFileId\)\)[\s\S]*map\(option => option\.businessFileId\)/,
  'download request preselection must normalize route string ids to the formal option id type'
)



assert.match(
  detail,
  /const statuses = await getRegistrationCertificateFileDownloadGrantStatuses\(businessFileIds\)[\s\S]*downloadAuthorizedFileIds\.value = new Set\([\s\S]*\.filter\(\(status\) => status\.canDownload\)[\s\S]*\.map\(\(status\) => String\(status\.businessFileId\)\)/,
  'frontend must populate authorized file ids only from backend canDownload results'
)
assert.match(
  fileDelivery,
  /public DccRegistrationCertificateFileDownloadResult download\([\s\S]*accessPolicyService\.assertDownloadAllowed\(tenantId, userId, businessFileId, now\)[\s\S]*requireOriginalDownloadName\(businessFile\.getOriginalName\(\)\)[\s\S]*fileService\.getFileContent\(/,
  'actual file delivery must enforce manager download authorization before returning file content'
)
console.log('registration certificate attachment preview/download static contract passed')
