import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = fileURLToPath(new URL('../', import.meta.url))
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
const options = read('src/views/dcc/registration-certificate/handling/options.ts')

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
  if (name === 'Upload') assert.ok(list.replace(/\s+/g, ' ').includes(expected), name + ' authorization')
  else {
    assert.ok(options.includes("const uploader = checkRole(['" + actionRole + "'])"))
    assert.ok(options.includes("uploader || checkPermi(['" + permission + "'])"))
  }
  for (const route of routes) {
    const mapping = route ? '@GetMapping("' + route + '")' : '@PostMapping'
    const handler = controller.match(/@(?:Post|Get)Mapping[^{]+?\{/g)?.find((method) =>
      method.startsWith(mapping + '\n') || method.startsWith(mapping + '\r\n')
    )
    const additional = ['/entrusted-enterprises', '/project-codes'].includes(route)
      ? " or @ss.hasPermission('dcc:registration-certificate:change:submit') or @ss.hasAnyRoles('super_admin', 'tenant_admin')" : ''
    assert.ok(handler?.includes(
      "@PreAuthorize(\"@ss.hasRole('" + actionRole + "') or @ss.hasPermission('" + permission + "')" + additional + "\")"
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

assert.match(list, /v-if="actionsFor\(row\).some\(item => item.visible\)"[\s\S]*:disabled="!currentQuerySucceeded \|\| !actionsFor\(row\).some\(item => !item.disabled\)"\s*@click.stop="openModify\(row\)">修改/)
assert.match(list, /const openModify = [^\n]+\s*if \(!currentQuerySucceeded.value \|\| !actionsFor\(row\).some\(item => !item.disabled\)\) return/)
assert.match(options, /option\('renewal'[\s\S]*filing \? '一类备案不办理延续' : facts.certificateType === 'FDA' \? 'FDA 不办理延续' :\s*currentOnly[\s\S]*row.hasPendingRenewal/)
assert.match(options, /option\('change'[\s\S]*currentOnly[\s\S]*row.hasPendingChange/)
assert.match(options, /option\('modify'[\s\S]*!admin \? '仅管理员可修改'/)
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
