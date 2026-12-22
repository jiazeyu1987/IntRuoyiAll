// Vue component contract only. No network requests or tenant mutations.
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../src/views/system/tenant/BusinessTenantCopy.vue')
const { descriptor, errors } = parse(fs.readFileSync(filename, 'utf8'), { filename })
assert.deepEqual(errors, [])
const id = 'tenant-approval-copy'
const script = compileScript(descriptor, { id })
const template = compileTemplate({
  source: descriptor.template.content, filename, id,
  compilerOptions: { bindingMetadata: script.bindings }
})
assert.deepEqual(template.errors, [])
assert.match(template.code, /APPROVAL_POLICIES/)
assert.match(template.code, /result.approvalPolicies/)
assert.match(template.code, /result.approvalProcesses/)

const calls = []
const imports = {
  vue,
  '@/config/axios': {
    default: {
      post: async ({ url, data }) => {
        calls.push({ url, ...data, scopes: [...data.scopes] })
        return data.previewId ? { tenantId: 9 } : { previewId: 'ticket', approvalPolicies: 4, approvalProcesses: 1 }
      }
    }
  }
}
const component = {}
vm.runInNewContext(ts.transpileModule(script.content, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText, {
  ...vue, exports: component, require: name => {
    assert.ok(Object.hasOwn(imports, name))
    return imports[name]
  }
})

async function check() {
  const form = component.default.setup({ packages: [{ id: 2, name: '套餐' }] }, { emit() {}, expose() {} })
  const source = { id: 7, name: '来源', packageId: 2, accountCount: 100 }
  form.open(source)
  assert.equal(form.has('APPROVAL_POLICIES'), false)
  form.scopes.value = ['ACCOUNTS', 'APPROVAL_POLICIES']
  form.name.value = '新租户'
  await form.submit()
  assert.match(calls[0].url, /\/preview$/)
  assert.equal(form.result.value.approvalPolicies, 4)
  assert.equal(form.result.value.approvalProcesses, 1)
  await form.submit()
  assert.match(calls[1].url, /\/execute$/)
  assert.equal(calls[1].previewId, 'ticket')
  for (const call of calls) assert.deepEqual(call.scopes, ['ACCOUNTS', 'APPROVAL_POLICIES'])
  form.open(source)
  assert.equal(form.has('APPROVAL_POLICIES'), false)
  assert.equal(form.result.value, undefined)
}

check().then(() => console.log('Tenant approval copy component: PASS'))
