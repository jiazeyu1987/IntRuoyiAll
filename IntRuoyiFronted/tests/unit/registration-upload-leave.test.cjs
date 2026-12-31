const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')

const src = path.resolve(__dirname, '../../src')
const upload = src + '/views/dcc/registration-certificate/upload/'
const flush = () => new Promise(setImmediate)
const renderer = vue.createRenderer({
  createComment: () => ({}), insert() {}, remove() {}, parentNode: () => null, nextSibling: () => null
})

function mount(t, filename, props, api = {}) {
  const hooks = { session: { pending: false } }, messages = []
  const browser = new EventTarget()
  const load = file => {
    let source = fs.readFileSync(file, 'utf8')
    if (file.endsWith('.vue')) source = compileScript(parse(source).descriptor, { id: filename }).content
    const code = ts.transpileModule(source, {
      compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
    }).outputText
    const exports = {}
    new Function('exports', 'require', 'window', 'useMessage', code)(exports, id => {
      if (id === '@/utils/sessionExit') return { sessionExit: hooks.session }
      if (id === '../shared/interruptedSubmission') return require('./registration-form-session.cjs')
      if (id === 'vue') return vue
      if (id === 'vue-router') return {
        onBeforeRouteLeave: fn => { hooks.leave = fn },
        onBeforeRouteUpdate: fn => { hooks.update = fn }
      }
      if (id.endsWith('.vue')) return { default: {} }
      if (id === '@/api/dcc/registrationCertificate') return {
        getUploadOwnerCompanies: async () => [], getUploadProjectCodes: async () => [], ...api
      }
      return load(path.resolve(path.dirname(file), id.replace(/^@\//, src + '/') + '.ts'))
    }, browser, () => ({ success() {}, error: msg => messages.push(msg) }))
    return exports
  }
  const component = load(upload + filename).default
  component.render = () => null
  const app = renderer.createApp(component, props)
  const vm = app.mount({})
  t.after(() => app.unmount())
  return { s: app._instance.setupState, props: app._instance.props, hooks, messages, browser, vm }
}

test('关闭和页面返回共用确认，继续编辑或暂存失败都不放行，重复退出不能绕过', async t => {
  let closes = 0, saved = false
  const { s, hooks, browser, vm } = mount(t, 'UploadLeaveGuard.vue', {
    dirty: true, busy: false, saveDisabled: false, onLeave: () => closes++, save: async () => saved
  })
  const e = new Event('beforeunload', { cancelable: true })
  Object.defineProperty(e, 'returnValue', { writable: true })
  browser.dispatchEvent(e)
  assert.equal(e.defaultPrevented, true)
  let result = hooks.leave({ path: '/other' })
  assert.equal(s.confirming, true)
  assert.equal(await hooks.update(), false)
  s.finish(false)
  assert.equal(await result, false)
  result = vm.requestLeave()
  await s.saveAndLeave()
  assert.equal(await result, false)
  assert.equal(closes, 0)
  saved = true
  result = hooks.update()
  await s.saveAndLeave()
  assert.equal(await result, true)
  assert.equal(closes, 1)
  result = hooks.leave({ path: '/other' })
  s.finish(true)
  assert.equal(await result, true)
  assert.equal(closes, 2)
})

for (const type of ['DOMESTIC', 'CE', 'FDA']) {
  test(type + ' 未填写不提示，附件和字段都参与判断，断网保留输入，重试成功更新基准', async t => {
    let offline = true
    const { s, props, messages } = mount(t, 'UploadDialog.vue', { modelValue: false }, {
      saveUploadDraft: async data => {
        if (offline) throw Error('断网')
        return { id: data.get('id'), revision: 1, files: [{ id: 7, slot: 'file', name: 'a.pdf', size: 1 }] }
      }
    })
    props.modelValue = true
    await flush()
    s.facts.certificateType = type
    await flush()
    if (type === 'CE') s.facts.ceCertificates = [{ revision: 'Rev.00' }]
    assert.equal(s.dirty, false)
    const file = Object.assign(new File(['x'], 'a.pdf'), { uid: 13 })
    s.files = [{ name: file.name, raw: file, uid: file.uid }]
    assert.equal(s.dirty, true)
    s.productName = '测试'
    assert.equal(await s.saveDraft(), false)
    assert.equal(s.files[0].raw, file)
    assert.equal(s.productName, '测试')
    assert.equal(s.dirty, true)
    assert.equal(messages.length, 1)
    offline = false
    assert.equal(await s.saveDraft(), true)
    assert.equal(s.dirty, false)
    s.files[0].uid = 99
    assert.equal(s.dirty, false)
    s.productName = '测试2'
    assert.equal(s.dirty, true)
    s.productName = '测试'
    assert.equal(s.dirty, false)
    s.files = []
    assert.equal(s.dirty, true)
  })
}

test('恢复期间不渲染默认类型，旧草稿响应不能覆盖新草稿，切换后不携带旧字段和文件', async t => {
  let resolveOld
  const { s, props } = mount(t, 'UploadDialog.vue', { modelValue: false, draftId: 'old' }, {
    getUploadDraft: id => id === 'old' ? new Promise(resolve => { resolveOld = resolve }) : {
      id, revision: 3, form: { facts: { certificateType: 'CE', productNameEn: 'CE-test' } },
      files: [{ id: 88, slot: 'file', name: 'ce.pdf', size: 5 }]
    }
  })
  props.modelValue = true
  await flush()
  assert.equal(s.restoring, true)
  props.draftId = 'new'
  await flush()
  assert.equal(s.restoring, false)
  assert.equal(s.dirty, false)
  resolveOld({ id: 'old', revision: 1, form: { facts: { certificateType: 'FDA' } }, files: [] })
  await flush()
  assert.equal(s.editingDraftId, 'new')
  assert.equal(s.facts.certificateType, 'CE')
  assert.equal(s.files[0].draftFileId, 88)
  s.facts.certificateType = 'FDA'
  await flush()
  assert.equal(s.facts.productNameEn, undefined)
  assert.equal(s.files.length, 0)
  assert.equal(s.dirty, true)
})

test('跨类型退出保存非当前类型，部分失败后重试不重复保存，不混用草稿编号', async t => {
  const calls = []
  let offline = true
  const { s, props } = mount(t, 'UploadDialog.vue', { modelValue: false }, {
    saveUploadDraft: async data => {
      const form = JSON.parse(data.get('formJson'))
      calls.push([form.facts.certificateType, data.get('id'), form.productName])
      if (offline && calls.length === 2) throw Error('断网')
      return { id: data.get('id'), revision: 1, files: [] }
    }
  })
  props.modelValue = true
  await flush()
  s.productName = '国内名称'
  s.facts.certificateType = 'CE'
  await flush()
  assert.equal(s.dirty, true)
  s.productName = 'CE名称'
  s.facts.certificateType = 'FDA'
  await flush()
  assert.equal(s.dirty, true)
  assert.equal(await s.saveAndLeave(), false)
  assert.equal(s.dirty, true)
  assert.equal(s.productName, 'CE名称')
  offline = false
  assert.equal(await s.saveAndLeave(), true)
  assert.deepEqual(calls.map(([type,,name]) => [type,name]), [['DOMESTIC','国内名称'],['CE','CE名称'],['CE','CE名称']])
  assert.notEqual(calls[0][1], calls[1][1])
  assert.equal(calls[1][1], calls[2][1])
  assert.equal(s.dirty, false)
})

for (const [from, to] of [['DOMESTIC','CE'],['DOMESTIC','FDA'],['CE','DOMESTIC'],['FDA','CE']]) {
  test(from + ' → ' + to + ' 空白页退出检查隐藏的附件，移除后不再提示', async t => {
    const { s, props } = mount(t, 'UploadDialog.vue', { modelValue: false })
    props.modelValue = true
    await flush()
    s.facts.certificateType = from
    await flush()
    const file = Object.assign(new File(['x'], 'only.pdf'), { uid: 14 })
    s.files = [{ name: file.name, raw: file, uid: file.uid }]
    s.facts.certificateType = to
    await flush()
    assert.equal(s.files.length, 0)
    assert.equal(s.dirty, true)
    s.facts.certificateType = from
    await flush()
    assert.equal(s.files[0].raw, file)
    s.files = []
    assert.equal(s.dirty, false)
  })
}

test('只有统一退出前往登录页时放行，不绕过正常业务离开确认', async t => {
  const { hooks } = mount(t, 'UploadLeaveGuard.vue', { dirty: true, busy: true })
  assert.equal(await hooks.leave({ path: '/login' }), false)
  hooks.session.pending = true
  assert.equal(await hooks.leave({ path: '/other' }), false)
  assert.equal(await hooks.leave({ path: '/login' }), true)
})
