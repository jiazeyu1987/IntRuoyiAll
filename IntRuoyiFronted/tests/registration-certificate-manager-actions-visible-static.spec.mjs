import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd()
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8').replace(/\r\n/g, '\n')

const list = read('src/views/dcc/registration-certificate/index/index.vue')

assert.match(
  list,
  /import\s+\{\s*checkPermi,\s*checkRole\s*\}\s+from\s+'@\/utils\/permission'/,
  'registration certificate list must use shared permission and role helpers'
)

assert.match(
  list,
  /const REGISTRATION_CERTIFICATE_MANAGER_ROLE = 'dcc_registration_certificate_approver'/,
  'registration certificate list must name the manager role code explicitly'
)

const controllerRoot =
  '../IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/'
const upload = read(controllerRoot + 'upload/DccRegistrationCertificateUploadController.java')
const change = read(controllerRoot + 'change/DccRegistrationCertificateChangeController.java')
const renewal = read(controllerRoot + 'renewal/DccRegistrationCertificateRenewalController.java')
const modify = read('src/views/dcc/registration-certificate/modify/ModifyDialog.vue')

// 查询本人的申请、上传、变更和延续分别受对应的后端授权约束。
const actionRole = 'dcc_registration_certificate_upload'
for (const [name, suffix, controller, routes] of [
  ['Upload', 'upload:create', upload, ['/entrusted-enterprises', '/owner-companies', '/project-codes', '/project-product', '']],
  ['Change', 'change:submit', change, ['']],
  ['Renew', 'renewal:upload', renewal, ['']]
]) {
  const permission = 'dcc:registration-certificate:' + suffix
  const guard = "checkPermi(['" + permission + "']) || checkRole(['" + actionRole + "'])"
  const expected = 'const can' + name + 'RegistrationCertificate = computed(() => ' + guard + ' )'
  assert.ok(list.replace(/\s+/g, ' ').includes(expected), name + ' must match the service authorization')
  if (name !== 'Upload') assert.ok(modify.replace(/\s+/g, ' ').includes(guard))
  for (const route of routes) {
    const mapping = route ? '@GetMapping("' + route + '")' : '@PostMapping'
    const handler = controller.match(/@(?:Post|Get)Mapping[^{]+?\{/g)?.find((method) =>
      method.startsWith(mapping + '\n') || method.startsWith(mapping + '\r\n')
    )
    assert.ok(handler?.includes(
      "@PreAuthorize(\"@ss.hasRole('" + actionRole + "') or @ss.hasPermission('" + permission + "')\")"
    ), name + ' ' + mapping)
  }
}
assert.match(list, /v-if="canUploadRegistrationCertificate"[^>]*@click="openUploadDialog">[^<]*<Icon[^>]+\/>\s*上传注册证\s*<\/el-button>/)
assert.match(list, /const canReadOwnApplications = computed\(\(\) =>\s*checkPermi\(\['dcc:registration-certificate:upload:create',\s*'dcc:registration-certificate:change:submit'\]\)\s*\)/)
assert.match(list, /<el-tab-pane\s+v-if="canReadOwnApplications"\s+name="applications"\s+label="我的上传申请"/)
for (const action of ['my-requests', 'my-request']) {
  const declaration = upload.split('@GetMapping("/' + action + '")')[1]?.split('{')[0]
  assert.ok(declaration?.includes(
    "@PreAuthorize(\"@ss.hasAnyPermissions('dcc:registration-certificate:upload:create', 'dcc:registration-certificate:change:submit')\")"
  ), action + ' requires explicit upload or change permission')
}

assert.match(list, /v-if="row\.status === 'CURRENT' && \(canChangeRegistrationCertificate \|\| mayRenew\(row\)\)"[^>]*:disabled="row\.hasPendingChange \|\| row\.hasPendingRenewal \|\| !currentQuerySucceeded"[^>]*@click\.stop="openModify\(row\)">修改<\/el-button>/)
assert.match(list, /const mayRenew = [^\n]+\s*row\.status === 'CURRENT' && !isFiling\(parseFacts\(row\.factsJson\)\) &&\s*parseFacts\(row\.factsJson\)\.certificateType !== 'FDA' && canRenewRegistrationCertificate\.value/)
assert.match(list, /const openModify = [^\n]+\s*if \(!currentQuerySucceeded\.value \|\| row\.status !== 'CURRENT' \|\| row\.hasPendingChange \|\| row\.hasPendingRenewal \|\|\s*\(!canChangeRegistrationCertificate\.value && !mayRenew\(row\)\)\) return/)
assert.match(modify, /const canRenew = computed\(\s*\(\) =>\s*!filing\.value &&\s*certificateType\.value !== 'FDA' &&/)
assert.doesNotMatch(list, />\s*(延续|变更)\s*<\/el-button>/)

for (const forbidden of [
  /<el-button\s+v-hasPermi="\['dcc:registration-certificate:upload:create'\]"/,
  /v-hasPermi="\['dcc:registration-certificate:renewal:upload'\]"/,
  /v-hasPermi="\['dcc:registration-certificate:change:submit'\]"/
]) {
  assert.doesNotMatch(list, forbidden, 'manager-visible actions must not be hidden by permission-only directives')
}

assert.match(list,
  /const canRunRegistrationCertificateBusinessTimeSimulation = computed\(\(\) =>\s*checkPermi\(\['dcc:registration-certificate:config:update'\]\)\s*\)/,
  'business date simulation requires configuration permission; manager role alone is insufficient')

console.log('PASS: registration certificate manager action visibility static contract')
