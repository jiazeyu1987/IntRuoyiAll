import fs from 'node:fs'
import assert from 'node:assert/strict'

const api = fs.readFileSync(new URL('../src/api/dcc/registrationCertificate/index.ts', import.meta.url), 'utf8')
const listPage = fs.readFileSync(new URL('../src/views/dcc/registration-certificate/index/index.vue', import.meta.url), 'utf8')
const detailPage = fs.readFileSync(new URL('../src/views/dcc/registration-certificate/detail/index.vue', import.meta.url), 'utf8')
const actionPanel = fs.readFileSync(new URL('../src/views/dcc/registration-certificate/workflow/ActionPanel.vue', import.meta.url), 'utf8')

assert.match(api, /businessFileId\?:\s*number \| string/, 'history API type must expose change approval business file id')
assert.match(api, /fileKind\?:\s*string/, 'history API type must expose the business file kind')

assert.match(detailPage, /const downloadableFiles = computed/, 'detail page must build formal downloadable file options')
assert.match(detailPage, /if \(archiveReady\.value\)[\s\S]*?evidenceAttachments\.value\.map\(file => \(\{\s*businessFileId: file\.id, fileKind: file\.fileKind/,
  'archive options must identify the actual business file, not its certificate or version')
assert.match(detailPage, /history\.value[\s\S]{0,500}businessFileId/, 'detail page must include change history business files')
assert.match(detailPage, /item\.fileKind === 'CHANGE_APPROVAL' && item\.fileStatus === 'BOUND' && item\.changeStatus === 'APPLIED'[\s\S]*?businessFileId: item\.businessFileId/,
  'only bound files from applied changes can be offered as change approvals')
assert.match(detailPage, /:downloadable-files="downloadableFiles"/, 'detail page must pass downloadable files into the action panel')

assert.match(actionPanel, /downloadableFiles\?:\s*DownloadableFileOption\[\]/, 'action panel must receive downloadable file options')
assert.match(actionPanel, /selectedDownloadBusinessFileId/, 'action panel must keep the user selected download file')
const submit = fs.readFileSync(new URL('../src/views/dcc/registration-certificate/download/submit.ts', import.meta.url), 'utf8')
assert.match(actionPanel, /:initial-ids="selectedDownloadBusinessFileIds"/)
assert.match(submit, /new Map\(selection\.businessFileIds\.map\(id => \[String\(id\), id\]\)\)/)
assert.match(submit, /projectCodeId: projectCodeId \|\| undefined/)
assert.match(submit, /businessFileIds, fileRevisions, purpose/)
assert.equal((submit.match(/submitRegistrationCertificateAccessRequest\(/g) || []).length, 1)
assert.doesNotMatch(actionPanel, /页面提交的注册证文件下载申请|requireSelectedDownloadBusinessFileId|options\[0\]/)

// The list exposes only the current tab. Old-version access and the shared page query still exist.
assert.doesNotMatch(listPage, /registration-certificate-old-index|OLD_TABLE_KEY|getRegistrationCertificateOldIndexPage|oldQuickFilterDefinitions|label="老证"/)
assert.match(listPage, /<ListFilters\b[^>]*v-model:query="queryParams"[^>]*@search="submitCurrentFilters"/)
assert.match(detailPage, /route\.query\.mode === 'old-detail'/)
assert.match(actionPanel, /requestType: 'VIEW_OLD_CERTIFICATE'/)
assert.match(api, /getRegistrationCertificateOldIndexPage = async \(\s*params: DccRegistrationCertificatePageReqVO\s*\)[\s\S]*?url: '\/dcc\/registration-certificates\/old-index\/page',\s*params,/)
const queryFields = api.match(/interface DccRegistrationCertificatePageReqVO extends PageParam \{([^}]+)\}/)?.[1]
const currentFilters = listPage.match(/const currentQuickFilterDefinitions = computed[^\n]*\[\s*([\s\S]*?)\n\]\)/)?.[1]
assert.ok(queryFields && currentFilters, 'shared search parameters and current filter definitions must exist')
assert.match(listPage, /:filter-definitions="currentQuickFilterDefinitions"/)
for (const field of [
  'certificateNo',
  'ownerCompanyName',
  'productName',
  'classification',
  'registrantName',
  'modelSpecification',
  'productionAddress',
  'entrustedEnterpriseName',
  'projectCode',
  'firstObtainedStart',
  'firstObtainedEnd',
  'effectiveStart',
  'effectiveEnd',
  'expiryStart',
  'expiryEnd'
]) {
  assert.match(queryFields, new RegExp('^\\s*' + field + '\\?:\\s*string\\b', 'm'), 'missing query parameter ' + field)
  assert.ok(currentFilters.includes("queryParamKey: '" + field + "'"), 'missing current filter for ' + field)
}

console.log('registration certificate download/search contract: PASS')
