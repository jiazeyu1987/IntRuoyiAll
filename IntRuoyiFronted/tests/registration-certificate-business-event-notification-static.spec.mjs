import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const exists = (relativePath) => existsSync(join(root, relativePath))

const notifierPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/notification/event/DccRegistrationCertificateBusinessEventNotifier.java'
const configPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/notification/event/DccRegistrationCertificateBusinessEventNotificationConfigService.java'
const uploadPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/upload/DccRegistrationCertificateUploadService.java'
const renewalPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/renewal/DccRegistrationCertificateRenewalService.java'
const activationPath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/activation/DccRegistrationCertificateActivationService.java'
const changePath =
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/change/DccRegistrationCertificateChangeService.java'

for (const file of [notifierPath, configPath, uploadPath, renewalPath, activationPath, changePath]) {
  assert.equal(exists(file), true, `${file} must exist`)
}

const notifier = read(notifierPath)
assert.match(notifier, /DccRegistrationCertificateBusinessEventNotificationService/,
  'business event notifier must use the existing notification sender')
assert.match(notifier, /DccRegistrationCertificateBusinessEventNotificationConfigService/,
  'business event notifier must load the configured recipient scope')
for (const method of [
  'notifyNewCertificateFormalized',
  'notifyRenewalCandidateUploaded',
  'notifyRenewalCandidateActivated',
  'notifyChangeApprovalRecorded'
]) {
  assert.match(notifier, new RegExp(`\\b${method}\\b`),
    `business event notifier must expose ${method}`)
}

const config = read(configPath)
assert.match(config, /FROM dcc_registration_certificate_reminder_config/,
  'business event recipients must come from the persisted reminder recipient configuration')
assert.match(config, /resolveRecipientUserIds\(Long tenantId\)[\s\S]*?resolveConfiguredRecipients\(tenantId, null\)/,
  'ordinary notifications must use the ordinary recipient query path')
assert.match(config, /resolveChangeConfirmationRecipientUserIds\(Long tenantId\)[\s\S]*?resolveConfiguredRecipients\(tenantId,[\s\S]*?CHANGE_CONFIRMATION_RECIPIENTS/,
  'change confirmation must select its dedicated configured recipients')
assert.match(config, /selectedKey != null && !selectedKey\.equals\(key\)/,
  'dedicated recipient queries must exclude other configured groups')
assert.match(config, /selectedKey == null && DccRegistrationCertificateConfigService\.CHANGE_CONFIRMATION_RECIPIENTS\.equals\(key\)/,
  'ordinary recipient queries must exclude the change-confirmation-only group')
assert.match(config, /REGISTRATION_CERTIFICATE_REMINDER_CONFIG_REVISION_CONFLICT/,
  'missing or ambiguous persisted configuration must fail fast')
assert.match(config, /recipients\.isEmpty\(\)[\s\S]*?REGISTRATION_CERTIFICATE_REMINDER_RECIPIENT_REQUIRED/,
  'missing dedicated change confirmation recipients must fail fast')

const upload = read(uploadPath)
assert.match(upload, /notifyNewCertificateFormalized/,
  'new certificate approval must notify authorized recipients')

const renewal = read(renewalPath)
assert.match(renewal, /notifyRenewalCandidateUploaded/,
  'approved renewal candidate upload must notify authorized recipients')

const activation = read(activationPath)
assert.match(activation, /notifyRenewalCandidateActivated/,
  'renewal activation must notify authorized recipients')

const change = read(changePath)
assert.match(change, /notifyChangeApprovalRecorded/,
  'approved change record must notify authorized recipients')

console.log('registration certificate business event notification static contract passed')
