const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')

function workbook(roles = []) {
  const component = fs.readFileSync('src/views/dcc/registration-certificate/historical-import/WorkbookImport.vue', 'utf8')
  const source = component.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
  const exports = {}
  let calls = 0
  const dependencies = {
    vue: require('vue'),
    '@/utils/permission': { checkRole: values => roles.includes('super_admin') || values.some(value => roles.includes(value)) },
    '@/api/dcc/registrationCertificate/historicalImport': {
      importRegistrationWorkbook: async () => { calls++; return { inserted: 1, existing: 0, sheetCounts: {} } }
    }
  }
  const code = ts.transpileModule(source + '\nexport { canImport, open, submit, visible, file }', {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  vm.runInNewContext(code, {
    exports, defineEmits: () => () => {},
    require: name => { assert.ok(name in dependencies, name); return dependencies[name] }
  })
  assert.match(component, /<el-button v-if="canImport" @click="open">批量导入 Excel/)
  return { ...exports, calls: () => calls }
}

test('either registration role can open and submit workbook import', async () => {
  for (const role of ['dcc_registration_certificate_upload', 'dcc_registration_certificate_approver', 'super_admin']) {
    const page = workbook([role])
    assert.equal(page.canImport.value, true)
    page.open()
    assert.equal(page.visible.value, true)
    page.file.value = { name: 'certificates.xlsx' }
    await page.submit()
    assert.equal(page.calls(), 1)
  }
})

test('unrelated users cannot open or submit workbook import', async () => {
  for (const roles of [[], ['tenant_admin'], ['dcc_registration_certificate_historical_import']]) {
    const page = workbook(roles)
    assert.equal(page.canImport.value, false)
    page.open()
    assert.equal(page.visible.value, false)
    page.file.value = { name: 'certificates.xlsx' }
    await page.submit()
    assert.equal(page.calls(), 0)
  }
})
