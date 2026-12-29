import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd()
const appRoot = existsSync(join(root, 'src')) ? '' : 'IntRuoyiFronted'
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')

const apiPath = `${appRoot ? `${appRoot}/` : ''}src/api/dcc/registrationCertificate/index.ts`
const uploadDialogPath = `${appRoot ? `${appRoot}/` : ''}src/views/dcc/registration-certificate/upload/UploadDialog.vue`

for (const file of [apiPath, uploadDialogPath]) {
  assert.equal(existsSync(join(root, file)), true, `${file} must exist`)
}

const api = read(apiPath)
assert.match(
  api,
  /productName:\s*string/,
  'upload API contract must submit product name as a formal required field'
)
const uploadRequest = api.match(/export interface DccRegistrationCertificateUploadSubmitReqVO \{[^}]*\}/)?.[0]
assert.match(uploadRequest, /projectCodeId\?:\s*number\s*\|\s*string/)
assert.match(api, /export const getUploadProjectCodes[\s\S]*?\/uploads\/project-codes/)
assert.match(
  api,
  /export\s+const\s+getUploadOwnerCompanies\b/,
  'upload API must expose current-user owner company candidates'
)
assert.match(
  api,
  /url:\s*['"]\/dcc\/registration-certificates\/uploads\/owner-companies['"]/,
  'owner company candidates must come from the upload-owned company endpoint'
)

const uploadDialog = read(uploadDialogPath).replace(/\r\n/g, '\n')
assert.equal(
  (uploadDialog.match(/<el-form-item label="项目代码"/g) || []).length,
  0,
  'upload dialog must not render a second project-code form item'
)

const companyNameItem = uploadDialog.match(/<el-select id="creation-company"[\s\S]*?<\/el-select>/)?.[0]
assert.match(companyNameItem, /data-testid="registration-certificate-upload-owner-company"/)
assert.match(companyNameItem, /v-model="companyId"/)
assert.match(companyNameItem, /:value="item.id"/)
assert.match(companyNameItem, /remote :remote-method="searchOwnerCompanies"/)
assert.match(uploadDialog, /getUploadOwnerCompanies\(\{ keyword \}\)/)
assert.match(uploadDialog, /getUploadEntrustedEnterprises\(\{ keyword, certificateType \}\)/)
assert.match(uploadDialog, /<input id="creation-product-name" :aria-required="facts.certificateType === 'DOMESTIC'" v-model="productName"/)
assert.doesNotMatch(uploadDialog, /getProduct|getUploadProjectProduct|requireDccProductCode|autoFilledProductName|applyProjectCode|CatalogProductPicker/)
assert.equal((uploadDialog.match(/<label for="creation-project"/g) || []).length, 1)
assert.match(uploadDialog, /<label for="creation-project"><span v-if="taskProjectId != null" class="required-mark">\*<\/span>系统项目代码/)
assert.match(uploadDialog, /v-model="projectCodeIds"[^>]*:remote-method="searchProjectCodes"/)
const projectSearch = uploadDialog.slice(uploadDialog.indexOf('const searchProjectCodes='),uploadDialog.indexOf('const searchEnterprises'))
assert.doesNotMatch(projectSearch, /productName\.value\s*=|facts\.value\.(productNameEn|tradeName|productCode)\s*=/)
const submitBlock = uploadDialog.slice(uploadDialog.indexOf('const submit=async'), uploadDialog.indexOf('watch(filing'))
assert.doesNotMatch(submitBlock, /请选择系统项目代码/)
assert.match(uploadDialog, /if \(taskProjectId.value != null\)[\s\S]*?if \(index < 0\) throw new Error\('必须保留任务所属项目'\)/)
assert.match(submitBlock, /if\(!companyId.value\)throw new Error\('请选择数据所属公司'\)[\s\S]*if\(facts.value.certificateType === 'DOMESTIC' && !productName.value.trim\(\)\)/)
assert.match(submitBlock, /payload\.append\('companyId',\s*String\(companyId\.value\)\)/)
assert.doesNotMatch(submitBlock, /payload\.append\('companyName'/)
assert.match(submitBlock, /payload\.append\('productName',\s*productName\.value\.trim\(\)\)/)
assert.match(submitBlock, /if \(selectedProjects.length\) payload\.append\('projectCodeId',\s*String\(selectedProjects\[0\]\)\)/)
assert.match(submitBlock, /const selectedProjects = selectedProjectIds\(\)[\s\S]*const submittedFacts = submittedValues\(selectedProjects\)[\s\S]*JSON\.stringify\(submittedFacts\)/)
const serialized = uploadDialog.slice(uploadDialog.indexOf('const submittedValues ='),uploadDialog.indexOf('const enterpriseNames ='))
assert.match(serialized, /projectCodeIds: selected }/)
for (const key of ['catalogDetailIds', 'projectProduct', 'projectProducts', 'projectCode']) {
  assert.ok(serialized.includes('delete values.' + key + '\n'))
}
assert.match(uploadDialog, /const recovery\s*=\s*useInterruptedSubmission\(submissionKey,/)
assert.match(submitBlock, /await recovery\.send\(\(id,\s*attempt\)\s*=>\s*submitRegistrationCertificateUpload\(payload,\s*id,\s*attempt\)\);\s*submissionKey\.clear\(\)/)
console.log('PASS: project is optional except for task uploads; product associations are excluded')
