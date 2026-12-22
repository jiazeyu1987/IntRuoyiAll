const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')

const manager = 'dcc_registration_certificate_approver'
const upload = 'dcc_registration_certificate_upload'
const grant = 'dcc:registration-certificate:historical-import:workbook'
function workbook(roles = [], permissions = [grant]) {
  const component = fs.readFileSync('src/views/dcc/registration-certificate/historical-import/WorkbookImport.vue', 'utf8')
  const source = component.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const exports = {}
  const calls = [], events = []
  const user = require('vue').reactive({ getRoles: roles, permissions: new Set(permissions) })
  const dependencies = {
    vue: require('vue'),
    '@/hooks/web/useCache': {},
    '@/store/modules/user': { useUserStore: () => user },
    '@/api/dcc/registrationCertificate/historicalImport': {
      importRegistrationWorkbook: async file => { calls.push(file); return { inserted: 1, existing: 0, sheetCounts: {} } }
    }
  }
  const load = name => {
    assert.ok(Object.hasOwn(dependencies, name), 'input dependency ' + name)
    return dependencies[name]
  }
  // 与页面一致地运行 checkPermi、通配符判断及授权变化，仅注入本地人员状态。
  for (const name of ['@/utils/erpDataPermission', '@/directives/permission/hasPermi', '@/utils/permission']) {
    const src = fs.readFileSync('src/' + name.slice(2) + '.ts', 'utf8')
    const code = ts.transpileModule(src, {
      compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
    }).outputText
    const functions = {}
    vm.runInNewContext(code, { exports: functions, require: load, useI18n: () => ({ t: key => key }) })
    dependencies[name] = functions
  }
  const local = source.replaceAll('import.meta.env.BASE_URL', JSON.stringify('/offline/'))
  const code = ts.transpileModule(local + '\nexport { canImport, open, submit, visible, file, templateUrl, result, error }', {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  vm.runInNewContext(code, {
    exports, defineEmits: () => event => events.push(event), require: load
  })
  assert.match(component, /<el-button v-if="canImport" v-hasPermi="\['dcc:registration-certificate:historical-import:workbook'\]" @click="open">批量导入 Excel/)
  assert.equal(exports.templateUrl, '/offline/templates/registration-certificate-import.xlsx')
  return { ...exports, user, calls, events }
}

test('an approver with workbook permission can open and submit once, including dual-role accounts', async () => {
  for (const roles of [[manager], [upload, manager]]) {
    const page = workbook(roles)
    assert.equal(page.canImport.value, true)
    page.open()
    assert.equal(page.visible.value, true)
    page.file.value = { name: 'certificates.xlsx' }
    await page.submit()
    assert.equal(page.calls.length, 1)
    assert.equal(page.calls[0], page.file.value)
    assert.equal(page.result.value.inserted, 1)
    assert.equal(page.error.value, '')
    assert.deepEqual(page.events, ['imported'])
  }
})

test('unrelated users cannot open or submit workbook import', async () => {
  for (const [roles, permissions] of [
    [[], [grant]], [['tenant_admin'], [grant]], [['dcc_registration_certificate_historical_import'], [grant]],
    [[upload], [grant]], [['super_admin'], ['*:*:*']], [['dcc_registration_certificate_visitor'], [grant]],
    [[manager], []], [[manager], ['dcc:registration-certificate:upload:create']]
  ]) {
    const page = workbook(roles, permissions)
    assert.equal(page.canImport.value, false)
    page.open()
    assert.equal(page.visible.value, false)
    page.file.value = { name: 'certificates.xlsx' }
    await page.submit()
    assert.deepEqual(page.calls, [])
    assert.deepEqual(page.events, [])
  }
})

test('revocation while the import dialog is open blocks the selected workbook', async () => {
  for (const revoke of [user => user.permissions.delete(grant), user => user.getRoles.splice(0)]) {
    const page = workbook([manager])
    page.open()
    assert.equal(page.visible.value, true)
    page.file.value = { name: 'certificates.xlsx' }
    revoke(page.user)
    assert.equal(page.canImport.value, false)
    await page.submit()
    assert.deepEqual(page.calls, [])
    assert.deepEqual(page.events, [])
    assert.equal(page.result.value, undefined)
  }
})
