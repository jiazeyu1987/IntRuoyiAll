import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd()
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8').replace(/\r\n/g, '\n')

const list = read('src/views/dcc/registration-certificate/index/index.vue')
const dialog = read('src/views/dcc/registration-certificate/modify/ModifyDialog.vue')
const payload = read('src/views/dcc/registration-certificate/modify/modifyMaterials.ts')
const workflowPanel = read('src/views/dcc/registration-certificate/workflow/ActionPanel.vue')

assert.match(list, /<ModifyDialog[^>]*:certificate-id="selectedModifyId"[^>]*:version-id="selectedModifyVersion"[^>]*@saved="loadPage"/)
assert.match(list, /@click\.stop="openModify\(row\)">修改<\/el-button>/)
assert.doesNotMatch(list, /openChange\(row\)|openRenewalDialog\(row\)|RegistrationCertificateChangeDialog/)
const openModify = /const openModify = \(row:[\s\S]+?\n\}/.exec(list)?.[0] ?? ''
assert.match(openModify, /selectedModifyId\.value = row\.certificateId/)
assert.match(openModify, /selectedModifyVersion\.value = row\.versionId/)
assert.match(openModify, /showModifyDialog\.value = true/)
assert.doesNotMatch(openModify, /router\.push|mode:\s*'change'/)
assert.match(dialog, /getRegistrationCertificateDetail\(id, props\.versionId\)/)
assert.match(dialog, /current\.status !== 'CURRENT' \|\| current\.hasPendingChange \|\| current\.hasPendingRenewal/)
assert.match(dialog, /String\(current\.versionId\) !== String\(props\.versionId\)/)
assert.match(dialog, /:disabled="saving \|\| loading \|\| resolving \|\| !detail" @click="submit"/)
assert.match(dialog, /snapshotChanges\.value = \{ \.\.\.current, \.\.\.frozen\?\.input\?\.snapshotChanges \}/)
assert.match(dialog, /getRegistrationCertificateEvidence\(id, current\.versionId\)/)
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
assert.match(dialog, /versionChange\.value && \(assignmentChanged \|\| props\.requestId\)/)
assert.match(dialog, /submitRegistrationCertificateChange\(current\.certificateId, data, submissionKey\.get\(\)\)/)
assert.match(dialog, /submitCertificateAttributes\([\s\S]*expectedRowVersion: current\.rowVersion/)
assert.match(dialog, /visible\.value = false\s+emit\('saved'\)/)
assert.match(dialog, /catch \(e\) \{\s+error\.value = e instanceof Error \? e\.message : String\(e\)/)

assert.doesNotMatch(workflowPanel, /label="变更\/作废"/, 'detail workflow must no longer expose a duplicate change entry')
assert.doesNotMatch(workflowPanel, /handleSubmitChange/, 'detail workflow must not retain the moved change submit handler')

console.log('PASS: registration certificate change dialog static contract')
