const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = 'src/views/erp/components/DataSyncDelete.vue'
const source = fs.readFileSync(path.resolve(__dirname, '../..', filename), 'utf8')
const { descriptor } = parse(source, { filename })
const script = compileScript(descriptor, { id: filename })
const template = compileTemplate({ source: descriptor.template.content, id: filename, filename,
  compilerOptions: { bindingMetadata: script.bindings } })
assert.deepEqual(template.errors, [])
const js = ts.transpileModule(script.content, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
}).outputText

function mount(confirm, remove) {
  const events = []
  const message = {
    delConfirm: confirm,
    error: text => events.push(['error', text]),
    success: text => events.push(['success', text])
  }
  const props = vue.reactive({ permission: 'erp:data-pick:operate', label: '领料单 A', description: '包含全部明细。', remove })
  const component = {}
  new Function('exports', 'require', 'ref', 'useMessage', js)(component, () => vue, vue.ref, () => message)
  const state = component.default.setup(props, { expose() {}, emit: name => events.push(['emit', name]) })
  return { state, props, events }
}

test('确认期间重复点击和行复用不改变目标，只删除点击时选中的单据一次', async () => {
  let finish
  const removed = []
  const { state, props, events } = mount((question, title) => {
    assert.equal(title, '确认删除')
    assert.equal(question, '确定删除领料单 A？\n包含全部明细。')
    return new Promise(resolve => { finish = resolve })
  }, async () => { removed.push('A'); return true })
  const first = state.confirmDelete()
  props.label = '领料单 B'
  props.remove = async () => { removed.push('B'); return true }
  assert.equal(state.pending.value, true)
  await state.confirmDelete()
  assert.deepEqual(removed, [])
  finish()
  await first
  assert.deepEqual(removed, ['A'])
  assert.deepEqual(events, [['success', '删除成功'], ['emit', 'success']])
  assert.equal(state.pending.value, false)
})

for (const action of ['cancel', 'close']) {
  test('确认弹窗 ' + action + ' 不发请求，不刷新列表', async () => {
    const { state, events } = mount(() => Promise.reject(action), () => assert.fail('已取消'))
    await state.confirmDelete()
    assert.deepEqual(events, [])
    assert.equal(state.pending.value, false)
  })
}

test('删除接口异常向外传播，按钮恢复可用且不提示成功', async () => {
  const { state, events } = mount(async () => {}, async () => { throw new Error('已被引用') })
  await assert.rejects(state.confirmDelete(), /已被引用/)
  assert.deepEqual(events, [])
  assert.equal(state.pending.value, false)
})

test('服务未确认成功时明确提示失败，不触发成功事件', async () => {
  const { state, events } = mount(async () => {}, async () => false)
  await state.confirmDelete()
  assert.deepEqual(events, [['error', '删除未成功，请刷新列表后重试']])
  assert.equal(state.pending.value, false)
})
