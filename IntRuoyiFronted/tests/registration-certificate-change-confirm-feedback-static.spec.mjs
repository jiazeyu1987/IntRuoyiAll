import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const read = path => readFileSync(join(fileURLToPath(new URL('../', import.meta.url)), 'src/views/dcc/registration-certificate', path), 'utf8')
const retry = read('change/ChangeDialog.vue')
const modify = read('modify/ModifyDialog.vue')

assert.match(read('index/index.vue'), /@click\.stop="openModify\(row\)"[\s\S]*@click="enterAction\(item.key\)"/)
assert.match(read('handling/HandlingPage.vue'), /<ChangeDialog[^>]*v-model="changeOpen" embedded[^>]*@saved="saved\('change'\)"/)
assert.match(read('upload/MyApplications.vue'), /operation\s*===\s*'CHANGE_CERTIFICATE'\)\s*changing\.value\s*=\s*true/)
assert.match(retry, /<el-alert v-if="error" data-testid="registration-certificate-change-action-error"/)
assert.match(read('modify/modifyMaterials.ts'), /if\s*\(!approval\)\s*throw new Error\('请填写本次批件批准日期'\)/)

for (const [dialog, key] of [[retry, 'CHANGE'], [modify, 'MODIFY']]) {
  const submit = dialog.match(/const submit\s*=\s*async\s*\(\)\s*=>\s*\{([\s\S]*?)<\/script>/)?.[1]
  assert.ok(submit, key + ' must have a submit handler')
  assert.match(dialog, /@click="submit"/)
  assert.match(dialog, /<el-alert v-if="error"[^>]*:title="error" type="error"/, 'show local and server errors inline')
  assert.ok(dialog.includes("createSubmissionKey('DCC-REG-CERT-" + key + "')"))
  assert.match(submit, /saving\.value[^\n]*return[\s\S]*error\.value\s*=\s*''[\s\S]*try\s*\{/)
  if (key === 'CHANGE') {
    assert.match(submit, /await submitRegistrationCertificateChange\([^,]+,\s*data,\s*submissionKey\.get\(\)\)[\s\S]*submissionKey\.clear\(\)[\s\S]*visible\.value\s*=\s*false[\s\S]*emit\('saved'\)/)
  } else {
    assert.match(submit, /await request.post[^\n]+attribute-modifications\/\$\{current.certificateId\}\/save[\s\S]*'Idempotency-Key': submissionKey.get\(\)[\s\S]*submissionKey.clear\(\)[\s\S]*visible.value = false\s*emit\('saved'\)/)
  }
  const failure = submit.slice(submit.lastIndexOf('catch (e)'))
  assert.match(failure, /error\.value\s*=\s*e instanceof Error \? e\.message : String\(e\)[\s\S]*finally\s*\{\s*saving\.value\s*=\s*false/)
  assert.doesNotMatch(failure, /visible\.value\s*=\s*false|emit\('saved'\)|submissionKey\.clear\(\)/, 'allow correction and retry after failure')
  assert.doesNotMatch(dialog, /作废证书<\/el-button>|voidRegistrationCertificate|const voidCertificate\s*=/)
}
assert.match(retry, /if\s*\(!approvalDate\.value\)\s*throw new Error\('请填写变更批件批准日期'\)[\s\S]*saving\.value\s*=\s*true/)
assert.match(retry, /localValidationError\.value\s*=\s*!saving\.value\s*\?\s*error\.value\s*:\s*''/)
assert.match(retry, /data.append\('approvalDate',approvalDate.value\)[\s\S]*await submitRegistrationCertificateChange\(/)
assert.doesNotMatch(modify, /submitRegistrationCertificateChange/)

console.log('PASS: registration certificate change confirm feedback static contract')
