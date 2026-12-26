import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd()
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const exists = (relativePath) => existsSync(join(root, relativePath))
const appRoot = exists('src') ? '' : 'IntRuoyiFronted'
const backendRoot = exists('IntRuoyiBackend') ? 'IntRuoyiBackend' : '../IntRuoyiBackend'

const sqlPath = `${backendRoot}/sql/mysql/20260816_dcc_registration_certificate_menu.sql`
const profileIndexPath = `${appRoot ? `${appRoot}/` : ''}src/views/Profile/Index.vue`
const componentIndexPath = `${appRoot ? `${appRoot}/` : ''}src/views/Profile/components/index.ts`
const configComponentPath = `${appRoot ? `${appRoot}/` : ''}src/views/dcc/registration-certificate/config/components/ReminderScheduleSetting.vue`
const configApiPath = `${appRoot ? `${appRoot}/` : ''}src/api/dcc/registrationCertificate/reminderConfig.ts`
const listPagePath = `${appRoot ? `${appRoot}/` : ''}src/views/dcc/registration-certificate/index/index.vue`
const configControllerPath =
  backendRoot + '/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/config/DccRegistrationCertificateReminderConfigController.java'

for (const file of [
  sqlPath,
  profileIndexPath,
  componentIndexPath,
  configComponentPath,
  configApiPath,
  listPagePath,
  configControllerPath
]) {
  assert.equal(exists(file), true, `${file} must exist`)
}

const sql = read(sqlPath)
assert.match(sql, /release-migration: allowedEnvironments=test,backup,prod;/, 'menu migration must declare release metadata')
assert.match(sql, /dependsOn=20260818_dcc_registration_certificate_reminder/, 'menu migration must depend on reminder/API schema')
assert.match(sql, /dependsOn=.*20260626_dcc_basic_data_global_submenu/, 'menu migration must depend on 基础数据 parent menu')
for (const token of [
  '基础数据',
  '注册证',
  'registration-certificate',
  'registration-certificate/detail/:id',
  'registration-certificate/history/:id',
  'dcc/registration-certificate/index/index',
  'dcc/registration-certificate/detail/index',
  'dcc/registration-certificate/history/index',
  'DccRegistrationCertificateIndex',
  'DccRegistrationCertificateDetail',
  'DccRegistrationCertificateHistory',
  'dcc:registration-certificate:query-current',
  'dcc:registration-certificate:create',
  'dcc:registration-certificate:update',
  'dcc:registration-certificate:delete-draft',
  'dcc:registration-certificate:formalize',
  'dcc:registration-certificate:access-request:create',
  'dcc:registration-certificate:access-request:approve',
  'dcc:registration-certificate:config:query',
  'dcc:registration-certificate:config:update'
]) {
  assert.match(sql, new RegExp(token.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')), `menu SQL must contain ${token}`)
}
assert.match(
  sql,
  /`permission`\s+varchar\(128\)\s+CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci\s+NOT NULL/,
  'temporary permission menu must use the same collation as system_menu.permission'
)
assert.doesNotMatch(sql, /golden-finger|mes:pro-batch-record-execution:golden-finger/, 'registration certificate menu must not reuse golden-finger permission')
assert.match(sql, /visible`\s*=\s*b'0'|b'0'\s+AS `visible`|,\s*b'0'\s*,\s*b'1'/, 'detail/history route rows must be hidden dynamic routes')

const profileIndex = read(profileIndexPath)
const configPage = read(`${appRoot ? `${appRoot}/` : ''}src/views/dcc/registration-certificate/config/index.vue`)
assert.match(configPage, /<div v-if="canQuery"[^>]*>\s*<header[\s\S]*?<ReminderScheduleSetting\s+ref="scheduleRef"\s+:can-update="canUpdate"/)
assert.match(configPage, /<ReminderConfigDialog\s+ref="reminderRef"\s+embedded\b/)
assert.match(configPage, /const canQuery = computed\(\(\) =>\s*hasExplicitConfigPermission\('dcc:registration-certificate:config:query'\)\s*\)/)
assert.match(configPage, /const canUpdate = computed\(\(\) =>\s*hasExplicitConfigPermission\('dcc:registration-certificate:config:update'\)\s*\)/)
const access = read(join(appRoot, 'src/utils/businessConfigAccess.ts'))
assert.match(access, /export const hasExplicitConfigPermission = \(permission: string\) =>\s*useUserStore\(\)\.permissions\.has\(permission\)\s*(?:\/\/|export|$)/)
assert.doesNotMatch(configPage, /query-current/, 'standalone configuration does not demand list permission')
assert.doesNotMatch(profileIndex, /RegistrationCertificateConfig|REGISTRATION_CERTIFICATE_CONFIG_QUERY_PERMISSION/, 'Profile no longer imports DCC configuration')
assert.match(profileIndex, /<el-tab-pane\s+name="workbench"\s+lazy>/, 'workbench remains lazy')
assert.match(profileIndex, /activeName\.value\s*===\s*'workbench'[\s\S]{0,180}refreshProfileWorkbenchTodoBadge\(\)/, 'badge queries still require visible workbench')
assert.doesNotMatch(read(componentIndexPath), /RegistrationCertificateConfig/, 'Profile barrel no longer carries DCC configuration')

const configApi = read(configApiPath)
for (const token of [
  'DccRegistrationCertificateReminderConfigRespVO',
  'DccRegistrationCertificateReminderConfigUpdateReqVO',
  'getRegistrationCertificateReminderConfig',
  'updateRegistrationCertificateReminderConfig',
  'updateRegistrationCertificateReminderSchedule',
  '/dcc/registration-certificates/reminder-config',
  'expectedRowVersion'
]) {
  assert.match(configApi, new RegExp(token.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')), `config API must contain ${token}`)
}
assert.doesNotMatch(configApi, /localStorage|sessionStorage|mock|placeholder|defaultSuccess/, 'config API must not persist, mock or default-success')

const configController = read(configControllerPath)
assert.match(
  configController,
  /@RequestMapping\("\/dcc\/registration-certificates\/reminder-config"\)/,
  'config controller must expose the exact reminder-config API route'
)
assert.match(
  configController,
  /@PreAuthorize\("@ss\.hasPermission\('dcc:registration-certificate:config:query'\)"\)[\s\S]{0,220}getConfig/,
  'config query API must require the independent registration-certificate config query permission'
)
assert.match(
  configController,
  /@PreAuthorize\("@ss\.hasPermission\('dcc:registration-certificate:config:update'\)"\)[\s\S]{0,220}updateConfig/,
  'config update API must require the independent registration-certificate config update permission'
)
assert.doesNotMatch(
  configController,
  /golden-finger|mes:pro-batch-record-execution:golden-finger|hasRole\('doc_control'\)|isAuthenticated\(\)/,
  'config APIs must not inherit golden-finger, doc-control role or authenticated-only authorization'
)

assert.match(configController, /@PutMapping\("\/schedule"\)[^{}]*@PreAuthorize\("@ss\.hasPermission\('dcc:registration-certificate:config:update'\)"\)[^{}]*updateSchedule\(/)
assert.match(configController, /configService\.updateForCompany\(TenantContextHolder\.getRequiredTenantId\(\), getLoginUserId\(\),\s*reqVO\.getOwnerCompanyId\(\)/)
assert.match(configApi, /updateRegistrationCertificateReminderSchedule = async [^{]*\{\s*return await request\.put<[^>]+>\(\{\s*url: .\$\{REMINDER_CONFIG_URL\}\/schedule./)

const configComponent = read(configComponentPath)
for (const token of [
  'data-testid="registration-certificate-config"',
  'getRegistrationCertificateReminderConfig',
  'updateRegistrationCertificateReminderSchedule',
  'dailyRunTime',
  'Asia/Shanghai',
  'expectedRowVersion',
  'canUpdate',
  'thresholdRecipientUserIds'
]) {
  assert.match(configComponent, new RegExp(token.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')), `config component must contain ${token}`)
}
assert.match(configComponent, /onMounted\(loadConfig\)/, 'config component must load only after the authorized pane mounts')
assert.doesNotMatch(configComponent, /catch\s*\(\s*\)\s*\{\s*\}|mock|placeholder|defaultSuccess|admin/, 'config component must not swallow errors, mock, or default to admin recipients')

assert.match(configComponent, /if \(!props\.canUpdate\)\s*\{[^}]*return\s*\}/)
assert.match(configComponent, /await updateRegistrationCertificateReminderSchedule\(\{\s*enabled: form\.enabled,\s*dailyRunTime: form\.dailyRunTime,\s*expectedRowVersion: form\.rowVersion\s*\}\)/)
const recipients = read(join(appRoot, 'src/views/dcc/registration-certificate/config/ReminderConfigDialog.vue'))
assert.match(recipients, /通知接收规则/)
assert.match(recipients, /if \(!hasExplicitConfigPermission\('dcc:registration-certificate:config:query'\)\)\s*\{[^}]*return/)
assert.match(recipients, /if \(!hasExplicitConfigPermission\('dcc:registration-certificate:config:update'\)\)\s*\{[^}]*return/)
assert.match(recipients, /await updateRegistrationCertificateReminderConfig\(\{\s*ownerCompanyId: ownerCompanyId\.value,[^}]*expectedRowVersion: formData\.rowVersion,[^}]*thresholdRecipientUserIds:/)
assert.doesNotMatch(recipients, /catch\s*\(\s*\)\s*\{\s*\}|mock|defaultSuccess|['"]admin['"]|注册部经理/)

const listPage = read(listPagePath)
assert.match(listPage, /\/mdm\/registration-certificate\/detail\/\$\{certificateId\}/, 'list detail navigation must match the 基础数据 dynamic route')
assert.doesNotMatch(listPage, /\/dcc\/registration-certificate\/detail\/\$\{certificateId\}/, 'list page must not navigate to an unowned /dcc static route')
