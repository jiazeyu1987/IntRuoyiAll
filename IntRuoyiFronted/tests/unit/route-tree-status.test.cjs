const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/route/RouteTreePanel.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
function setup(status = 1) {
  const out = {}, requests = [], errors = [], successes = [], events = []
  const state = { permission: true }
  const context = { ...vue, exports: out, onMounted() {}, onActivated() {}, defineExpose() {},
    defineEmits: () => event => events.push(event), setTimeout, clearTimeout,
    useMessage: () => ({ success: value => successes.push(value), error: value => errors.push(value) }),
    require: name => {
      if (name === 'element-plus') return { ElMessageBox: { confirm: async () => {
        if (state.confirm) await state.confirm()
      } } }
      if (name === '@/api/mes/pro/route') return { ProRouteApi: {
        getRoute: async id => ({ id, status }), updateRouteStatus: async (...args) => {
          requests.push(args)
          if (state.save) await state.save()
        }
      } }
      if (name.endsWith('/constants')) return { CommonStatusEnum: { ENABLE: 0, DISABLE: 1 } }
      if (name.endsWith('/hasPermi')) return { hasPermission: () => state.permission }
      if (name.endsWith('/user')) return { useUserStore: () => ({ getUser: {} }) }
      if (name.endsWith('/auth')) return { authContextRevision: vue.ref(0) }
      if (name === './routeError') return {
        isRouteConfirmCancel: error => error === 'cancel' || error === 'close',
        resolveRouteOperationErrorMessage: error => error.message
      }
      return {}
    }
  }
  const source = descriptor.scriptSetup.content + '\nObject.assign(exports, {selected, rows, statusUpdating, loading, changeRouteStatus})'
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } }).outputText, context)
  out.rows.value = [{ id: 2, name: '测试流程', nodeType: 'FLOW', status, children: [] }]
  out.selected.value = out.rows.value[0]
  return { ...out, state, requests, errors, successes, events }
}

test('status switch template and script compile', () => {
  compileScript(descriptor, { id: 'tree-status' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'tree-status' }).errors, [])
})

test('enable and disable persist before displaying the new status', async () => {
  for (const status of [0, 1]) {
    const h = setup(status)
    let finish
    h.state.save = () => new Promise(resolve => { finish = resolve })
    const pending = h.changeRouteStatus()
    await new Promise(resolve => setImmediate(resolve))
    assert.equal(h.selected.value.status, status)
    assert.equal(h.statusUpdating.value, true)
    await h.changeRouteStatus()
    assert.equal(h.requests.length, 1)
    finish()
    assert.equal(await pending, false)
    assert.deepEqual(h.requests[0], [2, 1 - status])
    assert.equal(h.selected.value.status, 1 - status)
    assert.deepEqual(h.events, ['changed'])
    assert.equal(h.statusUpdating.value, false)
  }
})

test('cancel and backend rejection preserve the original status', async () => {
  for (const reason of ['cancel', 'close', Error('流程未完成配置，不能启用')]) {
    const h = setup()
    if (reason instanceof Error) h.state.save = async () => { throw reason }
    else h.state.confirm = async () => { throw reason }
    await h.changeRouteStatus()
    assert.equal(h.selected.value.status, 1)
    assert.equal(h.successes.length, 0)
    assert.equal(h.statusUpdating.value, false)
    assert.equal(h.errors.length, reason instanceof Error ? 1 : 0)
    if (reason instanceof Error) assert.equal(h.errors[0], reason.message)
  }
})

test('permission, unknown status, group and busy state block writes', async () => {
  for (const change of [h => { h.state.permission = false }, h => { h.selected.value.status = undefined },
    h => { h.selected.value.nodeType = 'GROUP' }, h => { h.loading.value = true }]) {
    const h = setup(); change(h)
    await h.changeRouteStatus()
    assert.equal(h.requests.length, 0)
  }
})

test('changing selection during a save does not change another flow status', async () => {
  const h = setup()
  h.rows.value.push({ id: 3, name: '其他流程', nodeType: 'FLOW', status: 1 })
  await vue.nextTick()
  const original = h.selected.value
  h.state.confirm = async () => { h.selected.value = h.rows.value[1] }
  await h.changeRouteStatus()
  assert.deepEqual(h.requests[0], [2, 0])
  assert.equal(original.status, 0)
  assert.equal(h.selected.value.status, 1)
})
