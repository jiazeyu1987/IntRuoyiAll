import assert from 'node:assert/strict'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const testRoot = path.dirname(fileURLToPath(import.meta.url))
const lifecyclePath = path.join(testRoot, 'e2e', 'registration-certificate-renewal-lifecycle-real.spec.js')
const lifecycle = fs.readFileSync(lifecyclePath, 'utf8')

assert.match(
  lifecycle,
  /const APPROVER_ROLE_CODE = 'dcc_registration_certificate_approver'/,
  '生命周期 E2E 必须显式锁定注册部经理角色码。'
)
// The existing lifecycle script uses an explicitly configured reviewer. Do not
// require a shared plaintext password, user enumeration or account resets.
assert.match(lifecycle, /const APPROVER_PASSWORD = process\.env\.REG_CERT_E2E_APPROVER_PASSWORD \|\| ''/)
assert.match(lifecycle, /approverUsername:\s*process\.env\.REG_CERT_E2E_APPROVER_USERNAME/)
const candidates = lifecycle.slice(lifecycle.indexOf('async function getApproverCandidates('),
  lifecycle.indexOf('async function uploadSignatureImage('))
assert.match(candidates, /expect\(APPROVER_PASSWORD,[^\n]*\.toBeTruthy\(\)[\s\S]*username: config\.approverUsername/)
assert.doesNotMatch(candidates, /\/system\/user\/(?:page|update-password|reset-password)/)
assert.match(lifecycle, /const approverCandidates = await getApproverCandidates\([\s\S]*const approvalUsers = buildApprovalUsers\(approverCandidates\)/)
assert.match(lifecycle, /async function ensureActiveSignatureImage\(page, headers, username\)/)
assert.match(lifecycle, /\/admin-api\/dcc\/electronic-signature-authorizations\/my-image\/upload/)
assert.match(lifecycle, /\/admin-api\/dcc\/electronic-signature-authorizations\/my-image\/[^']*\/enable/)
const review = lifecycle.slice(lifecycle.indexOf('async function approveRequestInApprovalCenter('),
  lifecycle.indexOf('approval task must be visible to one approver candidate'))
assert.match(review, /for \(const reviewer of candidates\)[\s\S]*await login\(reviewerPage, \{\s*username: reviewer\.username,\s*password: reviewer\.password/)
assert.match(review, /approval-center\/todo\?keyword=[\s\S]*tasks\.findIndex\([\s\S]*request\.bpmProcessInstanceId[\s\S]*request\.requestId[\s\S]*if \(!approvalTask\)[\s\S]*continue/)
assert.match(review, /await ensureActiveSignatureImage\(reviewerPage, reviewerHeaders, reviewer\.username\)[\s\S]*approvalTask\.availableActions[^\n]*\.toContain\('APPROVE'\)[\s\S]*reviewDialog/)
assert.match(lifecycle, /await submitAndApproveOldViewAccess\([^)]*approvalUsers,\s*evidence\s*\)/)

console.log('registration certificate lifecycle reviewer routing static checks passed')
