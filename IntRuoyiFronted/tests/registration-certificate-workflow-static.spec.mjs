import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd()
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const exists = (relativePath) => existsSync(join(root, relativePath))
const appRoot = exists('src') ? '' : 'IntRuoyiFronted'
const backendRoot = exists('IntRuoyiBackend') ? 'IntRuoyiBackend' : '../IntRuoyiBackend'

const apiPath = `${appRoot ? `${appRoot}/` : ''}src/api/dcc/registrationCertificate/index.ts`
const listPath = `${appRoot ? `${appRoot}/` : ''}src/views/dcc/registration-certificate/index/index.vue`
const uploadDialogPath = `${appRoot ? `${appRoot}/` : ''}src/views/dcc/registration-certificate/upload/UploadDialog.vue`
const uploadControllerPath = `${backendRoot}/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/upload/DccRegistrationCertificateUploadController.java`
const menuSqlPath = `${backendRoot}/sql/mysql/20260816_dcc_registration_certificate_menu.sql`

for (const file of [apiPath, listPath, uploadDialogPath, uploadControllerPath, menuSqlPath]) {
  assert.equal(exists(file), true, `${file} must exist`)
}

const api = read(apiPath)
assert.match(api, /export\s+const\s+submitRegistrationCertificateUpload\b/, 'upload API must be exported')
assert.match(
  api,
  /url:\s*['"]\/dcc\/registration-certificates\/uploads['"]/,
  'upload API must target the upload submission endpoint'
)
assert.match(api, /request\.upload\(/, 'upload API must use multipart request upload')
assert.match(api, /['"]Idempotency-Key['"]/, 'upload API must send the explicit Idempotency-Key header')
assert.match(api, /REGISTRATION_CERTIFICATE_UPLOAD_REQUEST_ID_HEADER\s*=\s*['"]X-DCC-Request-Id['"]/,
  'upload API must define the formal DCC audit request id header')
assert.match(api, /\[REGISTRATION_CERTIFICATE_UPLOAD_REQUEST_ID_HEADER\]:\s*idempotencyKey/,
  'upload API must send the same bounded upload id as the DCC audit request id')
assert.match(api, /export\s+const\s+getUploadEntrustedEnterprises\b/,
  'upload API must expose entrusted enterprise candidates')
assert.match(api, /url:\s*['"]\/dcc\/registration-certificates\/uploads\/entrusted-enterprises['"]/,
  'upload entrusted enterprise API must use the upload-owned candidate endpoint')
assert.match(api, /export\s+const\s+getUploadOwnerCompanies\b/,
  'upload API must expose current-user owner company candidates')
assert.match(api, /url:\s*['"]\/dcc\/registration-certificates\/uploads\/owner-companies['"]/,
  'upload owner company API must use the upload-owned company candidate endpoint')
for (const field of [
  'companyId',
  'productName',
  'projectCodeId',
  'certificateNo',
  'firstObtainedDate',
  'effectiveDate',
  'expiryDate',
  'classification',
  'entrustedProduction',
  'selfProduction',
  'entrustedEnterpriseIds',
  'remark'
]) {
  assert.match(api, new RegExp(field.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')),
    `upload API must carry ${field}`)
}

const list = read(listPath)
assert.match(list, /上传注册证/, 'list page must expose the upload action')
assert.match(list, /openUploadDialog/, 'list page must open the upload dialog')
assert.match(list, /registration-certificate-upload-dialog/, 'list page must mount the upload dialog')
assert.match(list, /approval-center\/todo\?viewType=TODO/, 'upload save must route to the approval center todo page')
assert.doesNotMatch(list, /approval-center\?moduleCode=DCC&viewType=TODO/,
  'upload save must not force the DCC controlled-file filter for native BPM registration-certificate approval tasks')
for (const legacyToken of ['RegistrationCertificateActionPanel', 'openCreateDraft', 'showCreateDraft', '新增注册证']) {
  assert.doesNotMatch(list, new RegExp(legacyToken.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')),
    `list page must not keep ${legacyToken}`)
}

const uploadDialog = read(uploadDialogPath).replace(/\r\n/g, '\n')
assert.match(uploadDialog, /data-testid="registration-certificate-upload-dialog"/,
  'upload dialog must expose a stable anchor')
const creation = read(uploadDialogPath.replace('UploadDialog.vue', 'CreationFactsFields.vue'))
const facts = read(uploadDialogPath.replace('upload/UploadDialog.vue', 'shared/facts.ts'))
for (const label of [
  '数据所属公司', '系统项目代码', '产品中文名称', '产品名称备注', '是否委托生产',
  '是否自行生产', '受托企业名称', '上传材料'
]) assert.ok(uploadDialog.includes(label), 'upload dialog must contain ' + label)
assert.match(uploadDialog, /<CreationFactsFields v-model="facts" section="certificate"/)
assert.match(creation, /id="creation-classification" v-model="model.classification"/)
assert.match(creation, /factLabels\[field\]/)
for (const label of ['产品英文名称', '注册证号', '首次获证日期', '生效日期', '有效期至', '备注', '批准日期']) {
  assert.ok(facts.includes(label), 'creation facts must define ' + label)
}
assert.match(uploadDialog, /if \(!projectSelection\.value\.length\)[\s\S]*throw new Error\('请选择系统项目代码或“无”'\)[\s\S]*validateCreationFacts\(facts\.value\)/)
assert.match(uploadDialog, /id="creation-project"[^>]*v-model="projectSelection"[^>]*aria-required="true" multiple/)
assert.match(uploadDialog, /await getUploadProjectCodes\(\{keyword,sourceRequestId:props\.requestId\}\)/)
assert.match(uploadDialog, /payload\.append\('projectCodeId',\s*String\(selectedProjects\[0\]\)\)/)
assert.match(uploadDialog, /projectCodeIds: selected \}[\s\S]*const selectedProjects = selectedProjectIds\(\)[\s\S]*const submittedFacts = submittedValues\(selectedProjects\)[\s\S]*payload\.append\('factsJson',\s*JSON\.stringify\(submittedFacts\)\)/)
for (const field of ['catalogDetailIds', 'projectProduct', 'projectProducts', 'projectCode']) {
  assert.ok(uploadDialog.includes('delete values.' + field + '\n'), 'exclude stale ' + field)
}
assert.doesNotMatch(uploadDialog, /requireDccProductCode:\s*true|getProduct|getUploadProjectProduct|CatalogProductPicker|选择产品目录明细|受托企业 ID|访问申请|正式化|变更\/作废/)
assert.match(uploadDialog, /getUploadOwnerCompanies/)
assert.match(uploadDialog, /id="creation-company"[^>]*v-model="companyId"/)
assert.match(uploadDialog, /payload\.append\('companyId',\s*String\(companyId\.value\)\)/)
assert.doesNotMatch(uploadDialog, /payload\.append\('companyName'/)
assert.match(uploadDialog, /getUploadEntrustedEnterprises/)
// Explicit false is a valid answer. Missing answers and missing trustees are different cases.
assert.match(uploadDialog, /entrustedProduction\.value===undefined\|\|selfProduction\.value===undefined[\s\S]*请选择是否委托生产和是否自行生产/)
assert.match(uploadDialog, /if\(entrustedProduction\.value&&!entrustedEnterpriseIds\.value\.length\)throw new Error\('委托生产为是时必须填写受托企业'\)/)
for (const field of ['entrustedProduction', 'selfProduction']) {
  assert.ok(uploadDialog.includes("payload.append('" + field + "',String(" + field + ".value ?? false))"))
}
assert.match(uploadDialog, /const enterpriseNames = \(\) => !entrustedProduction\.value \? \[\] :\s*entrustedEnterpriseIds.value.map\(name => String\(name\).trim\(\)\)/)
assert.match(uploadDialog, /enterpriseNames\(\).forEach\(name => payload.append\('entrustedEnterpriseNames',name\)\)/)
assert.match(uploadDialog, /appendMaterials\(payload, submittedFacts, materialSlots, false\)/)
const materials = read(uploadDialogPath.replace('UploadDialog.vue', 'draftMaterials.ts'))
assert.match(materials, /if \(isFiling\(facts\)\) return \[\]/)
assert.match(materials, /for \(const slot of activeSlots\(facts\)\)[\s\S]*slot === 'file' && !savingDraft && !primary \? 'additionalPrimaryFiles' : slot\s*payload.append\(field, file.raw\)/)
assert.match(uploadDialog, /submitRegistrationCertificateUpload/, 'upload dialog must submit through the upload API')
assert.match(uploadDialog, /FormData/, 'upload dialog must post multipart form data')

const controller = read(uploadControllerPath)
assert.match(controller, /@RequestMapping\("\/dcc\/registration-certificates\/uploads"\)/,
  'upload controller must expose the upload route root')
assert.match(controller, /dcc:registration-certificate:upload:create/,
  'upload controller must require the upload create permission')
assert.match(controller, /Idempotency-Key/, 'upload controller must require the idempotency header')
assert.match(controller, /DccRequestAuditContext/,
  'upload controller must use the DCC request audit context for request trace id')
assert.match(
  controller,
  /DccRequestAuditContext\.from\(\s*request\s*,\s*TracerUtils\.getTraceId\(\)\s*\)\.requestId\(\)/,
  'upload controller must generate a DCC request trace id when SkyWalking trace id is absent'
)
assert.doesNotMatch(
  controller,
  /submitUploadForApproval\(\s*tenantId\s*,\s*actorId\s*,\s*idempotencyKey\s*,\s*TracerUtils\.getTraceId\(\)/,
  'upload controller must not pass a blank SkyWalking trace id directly to the upload service'
)

const menuSql = read(menuSqlPath)
for (const permission of [
  'dcc:registration-certificate:upload:create',
  'dcc:registration-certificate:upload:approve'
]) {
  assert.match(menuSql, new RegExp(permission.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')),
    `menu SQL must grant ${permission}`)
}
