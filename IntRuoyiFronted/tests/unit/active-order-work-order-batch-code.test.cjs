const test = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')

const filename = resolve(__dirname, '../../src/views/mes/pro/processpool/components/ActiveOrderWorkOrderDialog.vue')
const { descriptor } = parse(readFileSync(filename, 'utf8'), { filename })
const script = compileScript(descriptor, { id: 'work-order', inlineTemplate: true })
const js = ts.transpileModule(script.content, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022, esModuleInterop: true }
}).outputText

async function dialog(options = {}) {
  const writes = []
  const events = []
  const deps = {
    vue,
    '@/utils/decimalDisplay': { displayDecimal: String },
    '@/utils/formatTime': { formatDate: () => '' },
    '@/utils/permission': { checkPermi: codes => {
      assert.deepEqual(codes, ['mes:pro-process-pool-team-leader:maintain'])
      return options.permission !== false
    } },
    '@/config/axios': {
      get: async () => ({ batchCode: 'OLD', remark: '金蝶备注', batchCodeCorrectable: true, ...options.detail }),
      put: async request => {
        writes.push(request)
        return options.save ? options.save() : true
      }
    }
  }
  const exports = {}
  new Function('require', 'exports', 'useMessage', js)(name => {
    assert.ok(name in deps, name)
    return deps[name]
  }, exports, () => ({ success: message => events.push(message) }))
  const buttons = new Map()
  let input, exposed, render
  const host = {
    setup() {
      if (!render) render = exports.default.setup({ readonly: options.readonly }, {
        expose: value => { exposed = value },
        emit: name => events.push(name)
      })
      return render
    }
  }
  async function draw() {
    buttons.clear()
    input = undefined
    const app = vue.createSSRApp(host)
    app.directive('loading', {})
    app.component('ElDialog', (_, { slots }) => [...slots.default(), ...slots.footer()])
    app.component('ElButton', (props, { slots }) => {
      const content = slots.default()
      buttons.set(content[0].children, props)
      return content
    })
    app.component('ElInput', props => { input = props; return props.modelValue })
    app.component('ElAlert', props => props.title)
    return (await renderToString(app)).replace(/<[^>]*>/g, '')
  }
  await draw()
  await exposed.open('9007199254740993')
  return { draw, buttons, writes, events, type: value => input['onUpdate:modelValue'](value) }
}

test('隐藏备注，修改时回填原值，取消不写入，保存后刷新并显示新批次号', async () => {
  const h = await dialog()
  assert.doesNotMatch(await h.draw(), /备注/)
  await h.buttons.get('修改').onClick()
  assert.match(await h.draw(), /OLD/)
  assert.equal(h.buttons.get('保存批次号').disabled, true)
  h.type('暂不保存')
  h.buttons.get('取消').onClick()
  assert.match(await h.draw(), /OLD/)
  assert.equal(h.writes.length, 0)
  await h.buttons.get('修改').onClick()
  await h.draw()
  h.type('  00123 ')
  await h.draw()
  const save = h.buttons.get('保存批次号')
  assert.equal(save.disabled, false)
  await Promise.all([save.onClick(), save.onClick()])
  assert.equal(h.writes.length, 1)
  assert.match(h.writes[0].url, /\/batch-code\/correction$/)
  assert.deepEqual(h.writes[0].data, { activeOrderId: '9007199254740993', batchCode: '00123', expectedBatchCode: 'OLD' })
  assert.deepEqual(h.events, ['批次号保存成功', 'saved'])
  assert.match(await h.draw(), /00123/)
  assert.ok(h.buttons.has('修改'))
})

test('无维护权限、交接只读和不可修改的订单不显示修改按钮', async () => {
  for (const options of [{ permission: false }, { readonly: true }, { detail: { batchCodeCorrectable: false } }]) {
    const h = await dialog(options)
    assert.match(await h.draw(), /OLD/)
    assert.deepEqual([...h.buttons.keys()], ['关闭'])
  }
})

test('冲突或未收到成功回执时保留输入，不触发成功事件', async () => {
  for (const save of [() => { throw new Error('批次号已变化') }, () => false]) {
    const h = await dialog({ save })
    await h.draw()
    await h.buttons.get('修改').onClick()
    await h.draw()
    h.type('NEW')
    await h.buttons.get('保存批次号').onClick()
    assert.match(await h.draw(), /NEW.*(批次号已变化|未收到)/s)
    assert.deepEqual(h.events, [])
  }
})

test('空批次号仍通过原补填入口保存', async () => {
  const h = await dialog({ detail: { batchCode: null } })
  await h.draw()
  assert.equal(h.buttons.has('修改'), false)
  h.type('001')
  await h.buttons.get('保存批次号').onClick()
  assert.match(h.writes[0].url, /\/batch-code$/)
  assert.deepEqual(h.writes[0].data, { activeOrderId: '9007199254740993', batchCode: '001' })
  assert.match(await h.draw(), /001/)
  assert.ok(h.buttons.has('修改'))
})
