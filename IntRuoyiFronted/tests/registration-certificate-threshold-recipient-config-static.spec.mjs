import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import test from 'node:test'

const pagePath = resolve('src/views/dcc/registration-certificate/index/index.vue')
const apiPath = resolve('src/api/dcc/registrationCertificate/reminderConfig.ts')
const dialogPath = resolve('src/views/dcc/registration-certificate/config/ReminderConfigDialog.vue')

test('registration certificate page configures all fixed expiry thresholds with multi-select recipients', async () => {
  const [page, api, dialog] = await Promise.all([
    readFile(pagePath, 'utf8'),
    readFile(apiPath, 'utf8'),
    readFile(dialogPath, 'utf8')
  ])

  assert.match(page, /通知设置/)
  assert.match(page, /dcc:registration-certificate:config:query/)
  assert.match(dialog, /dcc:registration-certificate:config:update/)
  assert.match(dialog, /if \(!hasExplicitConfigPermission\('dcc:registration-certificate:config:query'\)\)\s*\{[^}]*return/)
  assert.match(dialog, /if \(!hasExplicitConfigPermission\('dcc:registration-certificate:config:update'\)\)\s*\{[^}]*return/)
  assert.match(dialog, /getRegistrationCertificateCompanyReminderConfig\(ownerCompanyId\.value\)/)
  assert.match(dialog, /updateRegistrationCertificateReminderConfig\(\{\s*ownerCompanyId: ownerCompanyId\.value,/)
  for (const [region, months] of [['国内', [30, 8, 2, 1]], ['CE', [18, 12, 3]]]) {
    for (const month of months) {
      const key = (region === 'CE' ? 'CE_T_' : 'T_') + month
      const label = new RegExp("key: '" + key + "', label: '" + region + "\\s*到期前 " + month + " 个月'")
      assert.match(dialog, label)
      assert.ok(dialog.includes(key + ': normalizeUserIds(formData.thresholdRecipientUserIds.' + key + ')'))
      assert.ok(api.includes(key + ': number[]'))
    }
  }
  assert.match(dialog, /CHANGE_CONFIRMATION: normalizeUserIds\(\s*formData\.thresholdRecipientUserIds\.CHANGE_CONFIRMATION\s*\)/)
  // 旧配置只允许缺少 CE 或变更确认字段。错误类型和缺失的国内字段应进入校验。
  assert.match(dialog, /normalizeUserIds\(\s*\(key === 'CHANGE_CONFIRMATION' \|\| key\.startsWith\('CE_'\)\) &&\s*config\.thresholdRecipientUserIds\[key\] === undefined\s*\? \[\]\s*: config\.thresholdRecipientUserIds\[key\]\s*\)/)
  assert.doesNotMatch(dialog, /config\.thresholdRecipientUserIds\[key\]\s*(\|\||\?\?)\s*\[\]/)
  assert.match(dialog, /if \(!Array\.isArray\(userIds\)\)/)
  assert.match(dialog, /阈值收件人必须为数组/)
  assert.match(dialog, /getSimpleUserList/)
  assert.match(dialog, /users\.filter\(\(user\) => user\.disabled !== true\)/)
  assert.doesNotMatch(dialog, /user\.status === 0/)
  assert.match(dialog, /selected-recipient-tags/)
  assert.match(dialog, /<UserSelectV2/)
  assert.match(dialog, /:multiple="true"/)
  assert.match(dialog, /:hide-selected-label="true"/)
  assert.match(dialog, /:user-options="userOptions"/)
  assert.match(dialog, /normalizeUserId\(candidate\.id\) === normalizeUserId\(userId\)/)
  assert.doesNotMatch(dialog, /recipient-candidate-dialog/)
  assert.match(api, /thresholdRecipientUserIds/)
})

test('schedule settings reject malformed threshold recipients before spreading values', async () => {
  const profileConfigPath = resolve('src/views/dcc/registration-certificate/config/components/ReminderScheduleSetting.vue')
  const profileConfig = await readFile(profileConfigPath, 'utf8')

  assert.match(profileConfig, /for \(const key of \['T_30', 'T_8', 'T_2', 'T_1'\]/)
  assert.match(profileConfig, /Array\.isArray\(data\.thresholdRecipientUserIds\[key\]\)/)
  assert.match(profileConfig, /for \(const key of \['CE_T_18', 'CE_T_12', 'CE_T_3'\]/)
  assert.match(profileConfig, /!Array\.isArray\(data\.thresholdRecipientUserIds\.CHANGE_CONFIRMATION\)/)
  assert.match(profileConfig, /收件人必须为数组/)
})

test('user selector can hide selected names from input and resolve string long ids', async () => {
  const userSelectV2Path = resolve('src/views/system/user/components/UserSelectV2.vue')
  const userSelectDialogV2Path = resolve('src/views/system/user/components/UserSelectDialogV2.vue')
  const [selector, dialog, picker] = await Promise.all([
    readFile(userSelectV2Path, 'utf8'),
    readFile(userSelectDialogV2Path, 'utf8'),
    readFile(resolve('src/views/system/user/components/userPicker.ts'), 'utf8')
  ])

  assert.match(selector, /hideSelectedLabel\?: boolean/)
  assert.match(selector, /props\.hideSelectedLabel\s*\?\s*''\s*:\s*ids\.value/)
  assert.match(picker, /type UserId = string \| number/)
  assert.match(picker, /interface UserPickerProps\s*\{[^}]*userOptions\?:/)
  assert.match(picker, /Number\.isSafeInteger\(row\.id\)/)
  assert.match(picker, /ids\.has\(String\(row\.id\)\)/)
  for (const view of [selector, dialog]) assert.match(view, /defineProps<\s*UserPickerProps &/)
  assert.match(selector, /known\.find\(\(item\) => String\(item\.id\) === String\(id\)\)/)
  assert.match(selector, /emit\('update:modelValue', props\.multiple \? rows\.map\(\(row\) => row\.id\) : rows\[0\]\?\.id\)/)
  assert.match(dialog, /filtered\.slice\(\s*\(queryParams\.pageNo - 1\) \* queryParams\.pageSize,\s*queryParams\.pageNo \* queryParams\.pageSize\s*\)/)
})

test('notification recipient selector uses preloaded enabled users without system user query permission', async () => {
  const [configDialog, selector, userDialog] = await Promise.all([
    readFile(resolve('src/views/dcc/registration-certificate/config/ReminderConfigDialog.vue'), 'utf8'),
    readFile(resolve('src/views/system/user/components/UserSelectV2.vue'), 'utf8'),
    readFile(resolve('src/views/system/user/components/UserSelectDialogV2.vue'), 'utf8')
  ])

  assert.match(configDialog, /:user-options="userOptions"/)
  assert.match(selector, /<UserSelectDialogV2\s+ref="dialog"\s+v-bind="pickerProps"/)
  assert.match(selector, /userOptions: props\.userOptions,/)
  for (const view of [selector, userDialog]) {
    assert.match(view, /props\.userOptions !== undefined \|\| props\.loadUserOptions !== undefined/)
  }
  assert.match(selector, /if \(missing\.length && !businessMode\)\s*known = \[\.\.\.known, \.\.\.\(await UserApi\.getSelectionList\(missing\)\)\]/)
  assert.match(userDialog, /if \(businessMode\.value\) \{\s*const loaded = normalizeOptions\(\s*props\.loadUserOptions \? await props\.loadUserOptions\(\) : props\.userOptions!/)
  const localPage = userDialog.match(/if \(businessMode\.value\) \{(\s*const filtered = [\s\S]*?)\} else \{\s*const loadPage = canQueryUsers\.value \? UserApi\.getUserPage : UserApi\.getSelectionPage/)
  assert.ok(localPage, '预载候选使用本地分页，只有远程模式根据查询权限选择接口')
  assert.match(localPage[1], /filteredBusinessCandidates\(\)/)
  assert.doesNotMatch(localPage[1], /UserApi\./)
})
