import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd()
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

const eligibility = list.slice(list.indexOf('const mayRenew ='), list.indexOf('const openDetail ='))
assert.match(list, /const canRenewRegistrationCertificate = computed\(\(\) =>\s*checkPermi\(\['dcc:registration-certificate:renewal:upload'\]\) \|\|\s*checkRole\(\['dcc_registration_certificate_upload'\]\)/)
assert.match(list, /row\.status === 'CURRENT' && \(canChangeRegistrationCertificate \|\| mayRenew\(row\)\)"\s+link[^>]*:disabled="row\.hasPendingChange \|\| row\.hasPendingRenewal \|\| !currentQuerySucceeded"\s+@click\.stop="openModify\(row\)">修改/)
assert.match(eligibility, /row\.status === 'CURRENT' && !isFiling\(parseFacts\(row\.factsJson\)\) &&\s*parseFacts\(row\.factsJson\)\.certificateType !== 'FDA' && canRenewRegistrationCertificate\.value/)
assert.match(eligibility, /!canChangeRegistrationCertificate\.value && !mayRenew\(row\)[\s\S]*selectedModifyVersion\.value = row\.versionId[\s\S]*showModifyDialog\.value = true/)
assert.doesNotMatch(eligibility, /versionNo/, 'renewal is allowed on subsequent current versions')
const dialog = read(listPath.replace('index/index.vue', 'modify/ModifyDialog.vue'))
assert.match(dialog, /const renewing = computed\(\(\) => !!materialChanges\.value\.renewalFile\?\.length\)/)
assert.match(dialog, /if \(renewing\.value\) \{\s*if \(!canRenew\.value \|\| Object\.keys\(snapshotPayload\)\.length\)[\s\S]*buildRenewalPayload\([\s\S]*await submitRegistrationCertificateRenewal\(current\.certificateId, data, submissionKey\.get\(\)\)/)
assert.doesNotMatch(dialog, /versionNo\s*(?:[<>]=?|[!=]+=)\s*1/)

console.log('registration certificate repeat renewal static contract passed')
