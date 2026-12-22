const { test } = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { renderToString } = require('vue/server-renderer')
const { parse, compileScript, compileStyle, compileTemplate } = require('vue/compiler-sfc')

const source = readFileSync(__dirname + '/DownloadDialog.vue', 'utf8')
const { descriptor } = parse(source)
const script = compileScript(descriptor, { id: 'download' })
const template = compileTemplate({
  source: descriptor.template.content,
  id: 'download',
  compilerOptions: { bindingMetadata: script.bindings }
})
assert.deepEqual(template.errors, [])
assert.deepEqual(
  compileStyle({ id: 'download', scoped: true, source: descriptor.styles[0].content }).errors,
  []
)

function evaluate(source) {
  const exports = {}
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  new Function('exports', 'require', code)(exports, (id) => {
    if (id === 'vue') return vue
    if (id === '../shared/state')
      return evaluate(readFileSync(__dirname + '/../shared/state.ts', 'utf8'))
    if (id.endsWith('RegistrationFileIcon.vue')) return { default: () => vue.h('i') }
    throw Error('Unexpected dependency ' + id)
  })
  return exports
}
const dialog = evaluate(script.content).default
dialog.render = evaluate(template.code).render

const file = (id, historical = false, extra = {}) => ({
  id,
  fileKind: 'CE_DOC',
  originalName: '符合性声明.pdf',
  materialLabel: 'DOC',
  source: '延续',
  date: '2026-12-01',
  historical,
  groupId: historical ? 'v1' : 'v2',
  groupName: historical ? '历史材料 · CE-2025' : '当前适用材料',
  materialStatus: historical ? '已替换' : '当前适用',
  status: 'AVAILABLE',
  ...extra
})
const ce = [file(1), file('2'), file(3), file(4), file(5, true), file('1', true)]
const propsFor = (changes) => ({
  modelValue: true,
  certificateId: 91,
  certificateType: 'CE',
  productName: '样品',
  certificateNo: 'CE-2026',
  files: ce,
  ...changes
})
function setup(t, changes = {}) {
  const props = vue.reactive(propsFor(changes))
  const events = []
  const scope = vue.effectScope()
  t.after(() => scope.stop())
  const state = scope.run(() =>
    vue.proxyRefs(
      dialog.setup(props, {
        emit: (...event) => events.push(event),
        expose: () => {}
      })
    )
  )
  return { props, events, state, ids: () => state.selected.map((file) => file.id) }
}

test('CE 现行四份和历史一份合成一个申请，按 ID 去重，提交互斥并保留真实回执', async (t) => {
  const requests = []
  let finish
  const { state, events } = setup(t, {
    submitRequest: (input) =>
      new Promise((resolve) => {
        requests.push(input)
        finish = resolve
      })
  })
  assert.equal(state.canAdvance, false)
  assert.equal(state.rows.length, 5)
  for (const group of state.groups) state.setPicked(group.can, true)
  state.filter = '历史材料'
  await state.advance()
  assert.equal(state.groups.length, 2)
  assert.equal(state.currentCount, 4)
  state.purpose = '   '
  await state.advance()
  assert.equal(requests.length, 0)
  state.purpose = '  投标核对  '
  const pending = state.advance()
  await state.advance()
  state.toggle(file(1))
  state.close()
  assert.equal(state.selected.length, 5)
  assert.equal(events.length, 0)
  assert.deepEqual(requests, [{ businessFileIds: [1, '2', 3, 4, 5], purpose: '投标核对' }])
  finish({ requestId: '3000000000000000001', status: '审批中' })
  await pending
  assert.equal(state.receipt.requestId, '3000000000000000001')
  assert.equal(state.receipt.total, 5)
  assert.equal(events[0][0], 'success')
  state.close()
  assert.deepEqual(events[1], ['update:modelValue', false])
})

test('单份预选、半选、按搜索结果勾选和取消只影响可申请的组内文件', async (t) => {
  const { state, ids } = setup(t, {
    initialIds: ['1', 1],
    files: [
      file(1, false, { originalName: '保留.pdf' }),
      file(2),
      file(3, false, { status: 'PENDING' }),
      file(4, false, { status: 'BLOCKED' }),
      file(5, true)
    ]
  })
  assert.deepEqual(ids(), [1])
  assert.equal(state.groups[0].partial, true)
  state.query = '声明.PDF'
  assert.equal(state.groups[0].can.length, 1)
  for (const group of state.groups) state.setPicked(group.can, true)
  assert.deepEqual(ids(), [1, 2, 5])
  state.setPicked(state.groups[0].can, false)
  assert.deepEqual(ids(), [1, 5])
  state.filter = '已选'
  assert.equal(state.groups.length, 1)
  await state.advance()
  assert.equal(state.groups.length, 2)
  state.purpose = '核对'
  state.confirming = false
  assert.equal(state.query, '声明.PDF')
  await state.advance()
  state.toggle(file(1))
  state.toggle(file(5, true))
  assert.equal(state.step, 0)
  assert.equal(state.query, '')
  assert.equal(state.purpose, '核对')
  state.toggle(file(1))
  state.picked.clear()
  assert.equal(state.canAdvance, false)
})

test('FDA 当前 K 号快捷勾选不选已授权、历史同名或其他附件，支持手动追加历史件', (t) => {
  const trio = { currentFdaTrio: true }
  const { state, ids } = setup(t, {
    certificateType: 'FDA',
    files: [
      file(1, false, { ...trio, status: 'AUTHORIZED' }),
      file(2, false, trio),
      file(3, false, trio),
      file(4),
      file(5, true, { status: 'REJECTED', rejectReason: '用途不明确' }),
      file(6, true, { status: 'WITHDRAWN' })
    ]
  })
  state.setPicked(state.groups[0].trio, true)
  assert.deepEqual(ids(), [2, 3])
  assert.equal(state.groups[1].trio.length, 0)
  state.setPicked(state.groups[1].can, true)
  assert.deepEqual(ids(), [2, 3, 5, 6])
})

test('提交失败必须刷新，失效项有提示，保留其他有效项和用途，用户重新确认后才可提交', async (t) => {
  const { state, props, events, ids } = setup(t, {
    initialIds: [1, 2, 3],
    submitRequest: async () => {
      throw Error('文件状态已改变')
    }
  })
  await state.advance()
  state.purpose = '保存用途'
  await state.advance()
  assert.match(state.submissionError, /文件状态已改变/)
  assert.deepEqual(events, [['refresh']])
  assert.equal(state.canAdvance, false)
  props.error = '读取状态失败'
  await vue.nextTick()
  assert.equal(state.canAdvance, false)
  props.error = ''
  props.files = [file(1), file(2, false, { status: 'PENDING' }), file(9)]
  await vue.nextTick()
  assert.equal(state.removed, 2)
  assert.deepEqual(ids(), [1])
  assert.equal(state.step, 0)
  await state.advance()
  assert.equal(state.purpose, '保存用途')
  assert.equal(events.length, 1)
})

test('切证重置选择和用途，上一证件迟到的提交回执不影响新证件', async (t) => {
  let finish
  const { state, props, events, ids } = setup(t, {
    submitRequest: () =>
      new Promise((resolve) => {
        finish = resolve
      })
  })
  state.toggle(file(1))
  await state.advance()
  state.purpose = '仅旧证件'
  const result = state.advance()
  props.certificateId = 92
  props.files = [file(6)]
  await vue.nextTick()
  finish({ requestId: 88, status: '审批中' })
  await result
  assert.deepEqual(events, [])
  assert.deepEqual(ids(), [])
  assert.equal(state.purpose, '')
  assert.equal(state.step, 0)
})

test('异步载入后才核对预选，空白和超长用途不发送，缺少单号不能进入成功页', async (t) => {
  const { props, state, ids, events } = setup(t, {
    initialIds: ['2'],
    files: [],
    loading: true,
    submitRequest: async () => ({ status: '审批中' })
  })
  assert.equal(state.canAdvance, false)
  props.files = ce
  props.loading = false
  await vue.nextTick()
  assert.deepEqual(ids(), ['2'])
  assert.equal(state.removed, 0)
  await state.advance()
  state.purpose = '　 '
  assert.equal(state.canAdvance, false)
  state.purpose = '用'.repeat(513)
  assert.equal(state.canAdvance, false)
  state.purpose = '用'.repeat(512)
  await state.advance()
  assert.deepEqual(events, [['refresh']])
  assert.equal(state.step, 0)
  assert.match(state.submissionError, /未能核实申请编号/)
})

test('Vue 模板展示沿用来源、历史编号、上次驳回原因、禁选原因及正确分组计数', async () => {
  const app = vue.createSSRApp(
    dialog,
    propsFor({
      certificateType: 'DOMESTIC',
      certificateNo: '国械注准 2026',
      initialIds: [1, 2],
      submitRequest: assert.fail,
      files: [
        file(1, false, { source: '变更 · 沿用', status: 'REJECTED', rejectReason: '请补充用途' }),
        file(2, true, { groupName: '历史材料 · 国械注准 2025' }),
        file(3, true, { status: 'BLOCKED', reason: '无申请权限' })
      ]
    })
  )
  app.component('el-dialog', {
    inheritAttrs: false,
    setup: (_, ctx) => () =>
      vue.h('section', {}, [ctx.slots.header({ titleId: 'title' }), ctx.slots.default()])
  })
  const html = await renderToString(app)
  for (const label of [
    '变更 · 沿用',
    '历史材料 · 国械注准 2025',
    '请补充用途',
    '无申请权限',
    '已选 2 份',
    '当前适用 1 份　历史材料 1 份'
  ])
    assert.ok(html.includes(label), label)
})
