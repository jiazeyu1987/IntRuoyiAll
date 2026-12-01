const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate, compileStyle } = require('vue/compiler-sfc')
const base = path.resolve(__dirname, '../../src/views/mes/pro/route')
const transpile = source => ts.transpileModule(source, { compilerOptions: {
  module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
} }).outputText

function setup({ parentId, confirmFailure, submitFailure } = {}) {
  const calls = [], out = {}, dialog = {}
  const api = {
    getRoute: async id => { calls.push(['route', id]); return { name: '美联定制按压式压力泵工艺流程', nodeType: 'FLOW', parentId } },
    submitAndPublishRouteCandidateVersion: async data => {
      calls.push(['submit', data.id])
      if (submitFailure) throw submitFailure
      return { lifecycleStatus: 'ACTIVE' }
    }
  }
  vm.runInNewContext(transpile(fs.readFileSync(path.join(base, 'routeTreePublish.ts'), 'utf8')), {
    exports: out,
    require: name => {
      if (name === 'vue') return vue
      if (name === 'element-plus') return { ElMessageBox: { confirm: async (message, title, options) => {
        Object.assign(dialog, { content: message(), title, options })
        calls.push(['confirm'])
        if (confirmFailure) throw confirmFailure
      } } }
      if (name === '@/api/mes/pro/route') return { ProRouteApi: api }
      if (name === '@/api/mes/pro/route/tree') return { RouteTreeApi: {} }
      if (name.endsWith('.vue')) return { default: {} }
      throw new Error(`Unexpected dependency: ${name}`)
    }
  })
  return { submit: out.submitRouteVersionWithTreeReview, calls, dialog }
}
const version = { id: 11, routeId: 1, versionNo: 'V3' }

test('flow publication always asks once, with or without a parent, without loading differences', async () => {
  for (const parentId of [undefined, 2]) {
    const h = setup({ parentId })
    assert.equal((await h.submit(version)).lifecycleStatus, 'ACTIVE')
    assert.deepEqual(h.calls, [['route', 1], ['confirm'], ['submit', 11]])
    assert.equal(h.dialog.title, '发布工艺流程')
    assert.equal(h.dialog.options.confirmButtonText, '确定')
    assert.equal(h.dialog.options.cancelButtonText, '取消')
    assert.equal(h.dialog.options.closeOnClickModal, false)
    assert.equal(h.dialog.content.props.versionNo, 'V3')
  }
})

test('cancel and close never submit; submission errors remain visible to callers', async () => {
  for (const confirmFailure of ['cancel', 'close']) {
    const h = setup({ confirmFailure })
    await assert.rejects(h.submit(version), error => error === confirmFailure)
    assert.deepEqual(h.calls, [['route', 1], ['confirm']])
  }
  const error = Error('发布失败')
  await assert.rejects(setup({ submitFailure: error }).submit(version), error)
})

test('confirmation component, template and responsive styles compile', () => {
  const filename = path.join(base, 'RoutePublishConfirm.vue')
  const { descriptor, errors } = parse(fs.readFileSync(filename, 'utf8'))
  assert.deepEqual(errors, [])
  compileScript(descriptor, { id: 'publish-confirm' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'publish-confirm' }).errors, [])
  for (const style of descriptor.styles) {
    assert.deepEqual(compileStyle({ source: style.content, filename, id: 'publish-confirm', scoped: style.scoped }).errors, [])
  }
})
