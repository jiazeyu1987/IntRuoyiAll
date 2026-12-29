import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = fileURLToPath(new URL('../', import.meta.url))
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8').replace(/\r\n/g, '\n')

const list = read('src/views/dcc/registration-certificate/index/index.vue')
const dialog = read('src/views/dcc/registration-certificate/modify/ModifyDialog.vue')
const payload = read('src/views/dcc/registration-certificate/modify/modifyMaterials.ts')
const workflowPanel = read('src/views/dcc/registration-certificate/workflow/ActionPanel.vue')

const handling = read('src/views/dcc/registration-certificate/handling/HandlingPage.vue')
const options = read('src/views/dcc/registration-certificate/handling/options.ts')
const change = read('src/views/dcc/registration-certificate/change/ChangeDialog.vue')
assert.match(handling, /<ModifyDialog[^>]*:certificate-id="certificate.certificateId"[^>]*:version-id="certificate.versionId"[^>]*@saved="saved\('modify'\)"/)
assert.match(handling, /<ChangeDialog[^>]*:certificate="certificate"[^>]*@saved="saved\('change'\)"/)
assert.match(handling, /const saved=[\s\S]*returnToList\(\)/)
assert.match(list, /onDeactivated\(\(\) => \{ active = false \}\)/)
const activation = /onActivated\(\(\) => \{([^}]*)\}\)/.exec(list)?.[1] ?? ''
assert.match(activation, /^\s*if \(active \|\| !isRegistrationCertificateRoute\(\)\) return\s+active = true\s+syncRegistrationCertificateQueryFromRoute\(\)\s+void loadPage\(\)\s*$/)
assert.match(list, /@click\.stop="openModify\(row\)">修改<\/el-button>/)
assert.doesNotMatch(list, /openChange\(row\)|openRenewalDialog\(row\)|RegistrationCertificateChangeDialog/)
const openModify = /const openModify = \(row:[\s\S]+?\n\}/.exec(list)?.[0] ?? ''
assert.match(openModify, /selectedRow\.value = row\s*showActions\.value = true/)
assert.match(list, /const enterAction[\s\S]*row\.certificateId\}.[\s\S]*versionId: String\(row\.versionId\)/)
assert.doesNotMatch(openModify, /router\.push|mode:\s*'change'/)
assert.match(dialog, /getRegistrationCertificateDetail\(id, props\.versionId\)/)
assert.match(dialog, /!canChange \|\| !\['CURRENT', 'PENDING_EFFECTIVE'\].includes\(current.status\)/)
assert.match(options, /currentOnly[\s\S]*row\.hasPendingRenewal[\s\S]*row\.hasPendingChange/)
assert.match(dialog, /String\(current\.versionId\) !== String\(props\.versionId\)/)
assert.match(dialog, /:disabled="saving \|\| loading \|\| resolving \|\| !detail" @click="submit"/)
assert.match(dialog, /snapshotChanges\.value = \{ \.\.\.current, \.\.\.frozen\?\.input\?\.snapshotChanges \}/)
assert.match(dialog, /getApprovedMaterials\(id, current\.versionId, current\.snapshotId\)/)
assert.match(dialog, /facts\.certificateType === 'FDA'\s+\? approvedFdaFiles/)
assert.match(dialog, /approvedFdaFiles\(await getRegistrationArchive\(id, current\.versionId\)/)
assert.doesNotMatch(dialog, /voidRegistrationCertificate|选择办理类型|v-model="form\.changeTypes"/)
for (const [key, field] of Object.entries({
  PRODUCT_NAME: 'productName', MODEL_SPECIFICATION: 'modelSpecification',
  STRUCTURE_COMPOSITION: 'structureComposition', INTENDED_USE: 'intendedUse',
  TECHNICAL_REQUIREMENTS: 'technicalRequirements', REGISTRANT_NAME: 'registrantName',
  RESIDENCE_ADDRESS: 'residenceAddress', PRODUCTION_ADDRESS: 'productionAddress'
})) {
  assert.ok(dialog.includes("key: '" + field + "'"))
  assert.ok(payload.includes(field + ": '" + key + "'"))
}
assert.match(dialog, /委托生产为是时必须填写受托企业/)
assert.match(payload, /PRODUCTION_RELATION/)
assert.match(payload, /data\.append\('expectedRowVersion', String\(current\.rowVersion\)\)/)
assert.match(change, /data\.append\('expectedRowVersion',String\(detail.value.rowVersion\)\)/)
assert.match(change, /const certificateId = detail\.value\.certificateId/)
assert.match(change, /const recovery = useInterruptedSubmission\(submissionKey,/)
const changeSubmissions = change.match(/await recovery\.send\(\(id, attempt\) => submitRegistrationCertificateChange\(certificateId, data, id, attempt\)\)/g)
assert.equal(changeSubmissions?.length, 2, '单独更新说明书和常规变更都应传递业务标识和本次提交标识')
assert.match(dialog, /if \(!reason.value.trim\(\)\) throw new Error\('请填写修改原因'\)/)
assert.match(dialog, /payload.append\('versionId', String\(current.versionId\)\)[\s\S]*expectedRowVersion: current\.rowVersion[\s\S]*attribute-modifications\/\$\{current.certificateId\}\/save/)
assert.doesNotMatch(dialog, /submitRegistrationCertificateChange|submitRegistrationCertificateRenewal/)
assert.match(dialog, /visible\.value = false\s+emit\('saved'\)/)
assert.match(dialog, /catch \(e\) \{\s+error\.value = e instanceof Error \? e\.message : String\(e\)/)

assert.doesNotMatch(workflowPanel, /label="变更\/作废"/, 'detail workflow must no longer expose a duplicate change entry')
assert.doesNotMatch(workflowPanel, /handleSubmitChange/, 'detail workflow must not retain the moved change submit handler')

console.log('PASS: registration certificate change dialog static contract')
