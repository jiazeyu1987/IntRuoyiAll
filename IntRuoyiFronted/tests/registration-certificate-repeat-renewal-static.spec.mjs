import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = fileURLToPath(new URL('../../', import.meta.url))
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')

const renewalServicePath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/renewal/DccRegistrationCertificateRenewalService.java'
const listPath =
  'IntRuoyiFronted/src/views/dcc/registration-certificate/index/index.vue'

const renewalService = read(renewalServicePath)
const list = read(listPath)

assert.match(
  renewalService,
  /private final DccRegistrationCertificateActivationService activationService;/,
  'renewal formalization must reuse the formal activation service'
)
assert.match(
  renewalService,
  /if \(ceRenewal \|\| !command\.effectiveDate\(\)\.isAfter\(businessClock\.businessDate\(\)\)\) \{[\s\S]*activationService\.activateDueCandidate\(/,
  'a renewal due on or before the business date must activate in the formalization transaction'
)
assert.match(
  renewalService,
  /new DccRegistrationCertificateActivationCommand\([\s\S]*command\.certificateId\(\)[\s\S]*Math\.addExact\(command\.expectedRowVersion\(\), 1\)[\s\S]*currentVersion\.getId\(\)[\s\S]*renewalVersion\.getId\(\)/,
  'immediate activation must use the newly persisted candidate and incremented aggregate revision'
)
assert.match(
  renewalService,
  /return new DccRegistrationCertificateRenewalResult\([\s\S]*STATUS_CURRENT, false\);/,
  'immediate renewal result must report the renewed version as current'
)
assert.match(
  renewalService,
  /return new DccRegistrationCertificateRenewalResult\([\s\S]*STATUS_PENDING, false\);/,
  'future-effective renewals must remain pending'
)

const eligibility = read(listPath.replace('index/index.vue', 'handling/options.ts'))
assert.match(eligibility, /const current = row.status === 'CURRENT'/)
assert.match(eligibility, /const uploader = checkRole\(\['dcc_registration_certificate_upload'\]\)/)
assert.match(eligibility, /option\('renewal'[\s\S]*filing \? '一类备案不办理延续' : facts.certificateType === 'FDA' \? 'FDA 不办理延续' :\s*currentOnly \|\| \(uploader \|\| checkPermi\(\['dcc:registration-certificate:renewal:upload'\]\)[\s\S]*row.hasPendingRenewal/)
assert.match(list, /const enterAction[\s\S]*!actionsFor\(row\).some\(item => item.key === action && !item.disabled\)\) return[\s\S]*versionId: String\(row.versionId\)/)
assert.doesNotMatch(eligibility, /versionNo/, 'renewal is allowed on subsequent current versions')
const dialog = read(listPath.replace('index/index.vue', 'renewal/RenewalDialog.vue'))
assert.match(dialog, /payload.append\('currentVersionId', String\(props.certificate.versionId\)\)[\s\S]*payload.append\('file', selectedFile.value\)[\s\S]*await submitRegistrationCertificateRenewal\(\s*props.certificate.certificateId,\s*payload,\s*submissionKey.get\(\)/)
assert.doesNotMatch(dialog, /versionNo\s*(?:[<>]=?|[!=]+=)\s*1|snapshotPayload/)

console.log('registration certificate repeat renewal static contract passed')
