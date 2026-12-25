import assert from 'node:assert/strict'
import fs from 'node:fs'

const resolve = path => new URL('../../' + path, import.meta.url)
const apiPath = 'IntRuoyiFronted/src/api/dcc/registrationCertificate/index.ts'
const dialogPath = 'IntRuoyiFronted/src/views/dcc/registration-certificate/change/ChangeDialog.vue'
const backendControllerPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/change/DccRegistrationCertificateChangeController.java'
const backendReqPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/change/vo/DccRegistrationCertificateChangeApplyReqVO.java'

for (const path of [apiPath, dialogPath, backendControllerPath, backendReqPath]) {
  assert.ok(fs.existsSync(resolve(path)), `${path} must exist`)
}

const api = fs.readFileSync(resolve(apiPath), 'utf8')
const dialog = fs.readFileSync(resolve(dialogPath), 'utf8')
const backendController = fs.readFileSync(resolve(backendControllerPath), 'utf8')
const backendReq = fs.readFileSync(resolve(backendReqPath), 'utf8')

const functionBlock = (source, marker) => {
  const start = source.indexOf(marker)
  assert.ok(start >= 0, `${marker} must exist`)
  const next = source.indexOf('\nexport const ', start + marker.length)
  return source.slice(start, next > start ? next : source.length)
}

const changeSubmitApi = functionBlock(api, 'export const submitRegistrationCertificateChange')

assert.match(changeSubmitApi, /data:\s*FormData/, 'change approval API must submit FormData')
assert.match(changeSubmitApi, /request\.upload/, 'change approval API must use multipart upload')
assert.doesNotMatch(
  api,
  /DccRegistrationCertificateChangeApplyReqVO[\s\S]{0,500}businessFileId/,
  'change approval request type must not expose manually typed businessFileId'
)
assert.match(backendController, /@ModelAttribute\s+DccRegistrationCertificateChangeApplyReqVO/, 'backend change submit must bind multipart model')
assert.match(backendReq, /MultipartFile\s+file/, 'backend change request must require uploaded file')

const changeDialogStart = dialog.indexOf('data-testid="registration-certificate-change-form"')
const changeDialogEnd = dialog.indexOf('<template #footer>', changeDialogStart)
assert.ok(changeDialogStart >= 0 && changeDialogEnd > changeDialogStart, 'change dialog form block must be locatable')
const changeDialog = dialog.slice(changeDialogStart, changeDialogEnd)

const root = 'IntRuoyiFronted/src/views/dcc/registration-certificate/'
const modify = fs.readFileSync(resolve(root + 'modify/ModifyDialog.vue'), 'utf8')
const materials = fs.readFileSync(resolve(root + 'modify/ModifyMaterials.vue'), 'utf8')
const payload = fs.readFileSync(resolve(root + 'modify/modifyMaterials.ts'), 'utf8')
const service = fs.readFileSync(resolve(backendControllerPath.replace('controller/admin/change/DccRegistrationCertificateChangeController.java', 'service/change/DccRegistrationCertificateChangeService.java')), 'utf8')

// The list opens unified modification. A rejected change reopens its original change dialog.
assert.match(modify, /<ModifyMaterials[\s\S]*?v-model="materialChanges"/)
const handling = fs.readFileSync(resolve(root + 'handling/HandlingPage.vue'), 'utf8')
assert.match(handling, /<ChangeDialog[^>]*v-if="mayChange && visited.has\('change'\)"[^>]*:certificate="certificate"/)
assert.match(dialog, /const data\s*=\s*new FormData\(\)[\s\S]*Object.entries\(changes\)[\s\S]*await submitRegistrationCertificateChange\(detail.value.certificateId,data,submissionKey.get\(\)\)/)
assert.match(modify, /if \(!canChange\) throw new Error\('没有修改权限'\)[\s\S]*attribute-modifications\/\$\{current.certificateId\}\/save/)
assert.match(materials, /const primary = computed\(\(\) => slots\.value\.find\(slot => slot\.key === 'file'\)\)/)
assert.match(materials, /v-if="primary"[^>]*:model-value="modelValue\.file \|\| \[\]" @update:model-value="update\('file', \$event\)"/)
assert.match(materials, /const attachments = computed\(\(\) => slots\.value\.filter\(slot => slot\.key !== 'file'\)\)/)
assert.match(materials, /v-for="slot in attachments"[^>]*:model-value="modelValue\[slot\.key\] \|\| \[\]" @update:model-value="update\(slot\.key, \$event\)"/)
assert.doesNotMatch(materials, /renewalFile/)
assert.match(handling, /<RenewalDialog[^>]*v-if="mayRenew && visited.has\('renewal'\)"[^>]*:certificate="certificate"/)
assert.match(materials, /const items = materialSlots\(props.facts\)/)
assert.match(payload, /'DOMESTIC'\) return \[\{key:'file',label:'变更批件'/)
assert.match(payload, /!is510k\(after\) && !isFdaExempt\(after\) && !uploads\.file\?\.length\)[\s\S]*?throw new Error\([^\n]*缺少本次批准原件/)
assert.match(payload, /if\(!file\.raw\) throw new Error\([^\n]*文件内容丢失/)
assert.match(payload, /data\.append\(slot\.key==='file'&&index>0\?'additionalPrimaryFiles':slot\.key,file\.raw\)/)
assert.match(payload, /if \(production \|\| changes\.PRODUCTION_ADDRESS\)[\s\S]*?throw new Error\('请填写生产方式'\)/)

assert.match(changeDialog, /data-testid="registration-certificate-change-approval-file"[^>]*v-model="files"[^>]*变更批件[^>]*primaryMaterialError/)
assert.match(dialog, /const selectedRetained = computed\(\(\) => reusableFiles\.value\.filter\(file => file\.retained\)\)/)
assert.match(dialog, /const hasApprovalMaterial = computed\(\(\) => !!files\.value\[0\]\?\.raw \|\| selectedRetained\.value\.some[\s\S]*?'CHANGE_APPROVAL'[\s\S]*?'CE' && file\.fileKind === 'REGISTRATION_CERTIFICATE'/)
assert.match(dialog, /const primaryMaterialError = computed[\s\S]*?hasApprovalMaterial\.value\) return ''[\s\S]*?请上传变更批件文件/)
assert.match(dialog, /const hasSupportingFiles = [\s\S]*?!!props\.requestId && !filing\.value && !is510k\(facts\.value\) && hasApprovalMaterial\.value/, 'a rejected approval-only change can retain or replace the approval file')
assert.match(dialog, /if\(primaryMaterialError\.value\)throw new Error\(primaryMaterialError\.value\)/)
assert.match(dialog, /data\.append\('file',files\.value\[0\]\.raw\)[\s\S]*?文件内容丢失[\s\S]*?data\.append\('additionalPrimaryFiles',file\.raw\)/)
assert.match(dialog, /selectedRetained\.value\.forEach\([\s\S]*?data\.append\('retainedFileIds',String\(f\.id\)\)/)
assert.match(dialog, /changes\.PRODUCTION_ADDRESS&&!changes\.PRODUCTION_RELATION[\s\S]*?data\.append\('entrustedEnterprisesJson'/)
assert.match(dialog, /otherChanged&&other\.value\.trim\(\)[\s\S]*?data\.append\('changeTypes','OTHER_CONTENT'\)/)
assert.match(changeDialog, /是否委托生产/)
assert.match(changeDialog, /是否自行生产/)

for (const source of [dialog, payload]) {
  for (const field of ['PRODUCT_NAME', 'REGISTRANT_NAME', 'PRODUCTION_ADDRESS']) assert.ok(source.includes("'" + field + "'"))
  assert.match(source, /Object\.entries\(changes\)[\s\S]*?data\.append\('changeTypes',\s*key\)[\s\S]*?data\.append\(.structuredValues\[/, 'send each changed field and its value')
}
assert.doesNotMatch(changeDialog + modify + materials, /变更批件业务文件 ID|v-model="[^"]*businessFileId/i)
assert.match(backendController, /changeService\.submitChangeForApproval\([\s\S]*?reqVO\.getFile\(\)[\s\S]*?reqVO\.getAdditionalPrimaryFiles\(\)/)
assert.match(service, /!instructionsOnly && !targetFacts\.isFiling\(\) && !targetFacts\.isFdaExempt\(\) && !targetFacts\.is510k\(\) && uploadFile == null\) throw new ServiceException\(REGISTRATION_CERTIFICATE_FILE_REQUIRED\)/)

console.log('registration certificate change approval upload static contract passed')
