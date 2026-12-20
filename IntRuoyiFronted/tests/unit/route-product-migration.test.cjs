const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/route/RouteProductMigration.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
const base = '/mes/pro/route-product/migration'
const product = { routeId: 1, itemId: 30, itemCode: 'P30' }
const flow = { id: 2, nodeType: 'FLOW', status: 0, activeRouteVersionId: 12 }
const draft = { id: 91, itemCode: 'P30', sourceLabel: '流程1', targetLabel: '流程2', status: 'DRAFT' }

function setup() {
  const props = vue.reactive({ routeId: 1, publishing: false, canEdit: true })
  const state = {
    posts: [], reads: [], messages: [], events: [], denied: new Set(), routes: [flow], entries: [],
    expired: false, cancel: false, publishStatus: 'PENDING'
  }
  const api = {
    async get(options) {
      state.reads.push(options)
      return state.entries
    },
    async post(options) {
      state.posts.push(options)
      switch (options.url) {
        case `${base}/correction/preview`:
          return { fingerprint: state.blocked ? null : 'hash', checks: options.data.lines }
        case `${base}/correction/create`:
          state.entries = [{ ...draft, correctionId: 91 }, { ...draft, id: 92, correctionId: 91 }]
          return 91
        case `${base}/preview`: return { fingerprint: 'verified', bomCount: 1, specification: 'M1' }
        case `${base}/create`:
          if (state.expired) throw Error('预览已过期')
          state.entries = [draft]
          return draft.id
        case `${base}/submit`:
        case `${base}/cancel`:
          state.entries = [{ ...draft, status: options.url.endsWith('submit') ? state.publishStatus : 'CANCELLED' }]
          return options.url.endsWith('submit') ? state.publishStatus : true
        default: throw Error(`非迁移接口 ${options.url}`)
      }
    }
  }
  const deps = {
    '@/config/axios': { default: api },
    '@/api/mes/pro/route/tree': { RouteTreeApi: { list: async () => state.routes } },
    '@/directives/permission/hasPermi': { hasPermission: perms => !perms.some(key => state.denied.has(key)) },
    './routeError': { isRouteConfirmCancel: e => e === 'cancel', resolveRouteOperationErrorMessage: e => e.message }
  }
  let dispose
  const out = {}
  const source = descriptor.scriptSetup.content + `
    Object.assign(exports, { open, closed, inspect, create, decide, targets, target, preview, resetPreview,
      entries, reason, error, visible, loading, beginCorrection, manifest, correction, futureOnly, checkCorrection, saveCorrection })`
  const { outputText } = ts.transpileModule(source, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } })
  vm.runInNewContext(outputText, {
    ...vue, exports: out, require: name => deps[name], defineProps: () => props,
    defineEmits: () => (...args) => state.events.push(args), defineExpose() {},
    onBeforeUnmount: callback => { dispose = callback },
    useMessage: () => ({
      success: text => state.messages.push(text),
      confirm: async () => { if (state.cancel) throw 'cancel' }
    })
  })
  return { ...out, props, state, dispose }
}

test('migration dialog compiles and connects selection changes to preview invalidation', () => {
  const script = compileScript(descriptor, { id: 'migration' })
  const template = compileTemplate({ source: descriptor.template.content, filename, id: 'migration',
    compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  assert.match(descriptor.template.content, /@change="resetPreview"/)
  assert.match(descriptor.template.content, /:disabled="!!route.pendingStatus"/)
})

test('only other published flows are listed, and opening or inspecting never unbinds', async () => {
  const h = setup()
  h.state.routes.push({ ...flow, id: 1 }, { ...flow, id: 3, nodeType: 'GROUP' },
    { ...flow, id: 4, status: 1 }, { ...flow, id: 5, activeRouteVersionId: null })
  await h.open(product)
  assert.deepEqual(Array.from(h.targets.value, row => row.id), [2])
  assert.equal(h.state.posts.length, 0)
  h.target.value = 2
  await h.inspect()
  assert.deepEqual(JSON.parse(JSON.stringify(h.state.posts)), [
    { url: `${base}/preview`, data: { itemId: 30, sourceRouteId: 1, targetRouteId: 2, futureOnly: false } }
  ])
  h.reason.value = '  产线调整  '
  await h.create()
  assert.deepEqual(JSON.parse(JSON.stringify(h.state.posts[1])), {
    url: `${base}/create`, data: { selection: { itemId: 30, sourceRouteId: 1, targetRouteId: 2, futureOnly: false },
      fingerprint: 'verified', reason: '产线调整' }
  })
  assert.equal(h.state.posts.length, 2)
  assert.equal(h.state.reads[0].url, `${base}/list`)
  assert.equal(h.state.reads[0].params.routeId, 1)
  assert.equal(h.entries.value[0].status, 'DRAFT')
  assert.match(h.state.messages[0], /尚未生效/)
  h.closed()
  assert.deepEqual(h.state.events, [['busy', true], ['busy', false]])
})

test('no save without current preview, reason or when server rejects stale fingerprint', async () => {
  const h = setup()
  await h.open(product)
  h.target.value = 2
  await h.inspect()
  h.reason.value = '  '
  await h.create()
  assert.equal(h.state.posts.length, 1)
  h.reason.value = '更新产线'
  await h.inspect()
  h.resetPreview()
  await h.create()
  assert.equal(h.state.posts.length, 2)
  await h.inspect()
  h.state.expired = true
  await h.create()
  assert.match(h.error.value, /预览已过期/)
  assert.equal(h.preview.value, undefined)
  assert.equal(h.state.messages.length, 0)
  assert.equal(h.loading.value, false)
})

for (const action of ['submit', 'cancel']) {
  test(`${action} requires permission, editable draft and explicit confirmation`, async () => {
    const blocked = setup()
    blocked.state.denied.add(`mes:pro-route:version-${action}`)
    await blocked.decide(draft, action)
    assert.equal(blocked.state.posts.length, 0)
    const h = setup()
    await h.open()
    await h.decide({ ...draft, status: 'PENDING' }, action)
    h.state.cancel = true
    await h.decide(draft, action)
    assert.equal(h.state.posts.length, 0)
    h.state.cancel = false
    await h.decide(draft, action)
    assert.equal(h.state.posts.length, 1)
    assert.equal(h.state.posts[0].url, `${base}/${action}`)
    assert.equal(h.state.posts[0].params.id, 91)
    assert.equal(h.entries.value[0].status, action === 'submit' ? 'PENDING' : 'CANCELLED')
  })
}

test('direct migration reports applied, refreshes the route and never treats an unknown response as success', async () => {
  const h = setup()
  await h.open()
  h.state.publishStatus = 'APPLIED'
  await h.decide(draft, 'submit')
  assert.equal(h.entries.value[0].status, 'APPLIED')
  assert.deepEqual(h.state.messages, ['产品迁移已发布生效'])
  h.closed()
  assert.deepEqual(h.state.events.at(-1), ['changed'])
  const failed = setup()
  failed.state.publishStatus = 'UNKNOWN'
  await failed.decide(draft, 'submit')
  assert.match(failed.error.value, /未确认迁移发布结果/)
  assert.equal(failed.state.messages.length, 0)
})

test('read-only, publishing and destroyed panels cannot start a migration', async () => {
  const h = setup()
  h.props.canEdit = false
  await h.open(product)
  assert.match(h.error.value, /编辑权限/)
  h.props.canEdit = true
  h.props.publishing = true
  await h.open(product)
  h.props.publishing = false
  h.dispose()
  await h.open(product)
  assert.equal(h.visible.value, false)
  assert.equal(h.state.posts.length, 0)
})

test('correction checks every source/target and only saves a verified batch', async () => {
  const h = setup()
  await h.open()
  h.beginCorrection()
  h.manifest.value = 'P30,R1,R2\nP31\tR1\tR3'
  h.reason.value = '核对'
  h.state.blocked = true
  await h.checkCorrection()
  await h.saveCorrection()
  assert.equal(h.state.posts.length, 1)
  h.state.blocked = false
  await h.checkCorrection()
  await h.saveCorrection()
  const data = h.state.posts[2].data
  assert.equal(data.selection.sourceRouteId, 1)
  assert.equal(data.selection.futureOnly, false)
  assert.equal(data.selection.lines.length, 2)
  assert.equal(data.selection.lines[1].targetCode, 'R3')
  assert.equal(data.fingerprint, 'hash')
  await h.decide(h.entries.value[1], 'submit')
  assert.equal(h.state.posts.length, 3)
  await h.decide(h.entries.value[0], 'submit')
  assert.equal(h.state.posts[3].params.id, 91)
})

test('duplicate, incomplete or unauthorized correction lists cannot be posted', async () => {
  const h = setup()
  await h.open()
  h.beginCorrection()
  for (const list of ['P30,R1,R2\nP30,R1,R3', 'P30,R2', 'P30,,R3']) {
    h.manifest.value = list
    await h.checkCorrection()
    assert.ok(h.error.value)
  }
  h.props.canEdit = false
  h.manifest.value = 'P30,R1,R3'
  await h.checkCorrection()
  assert.equal(h.state.posts.length, 0)
})

test('single product migration carries snapshot mode and resets it on reopening', async () => {
  const h = setup()
  await h.open(product)
  h.target.value = 2
  h.futureOnly.value = true
  h.reason.value = '保留活跃订单'
  await h.inspect()
  await h.create()
  assert.equal(h.state.posts[0].data.futureOnly, true)
  assert.equal(h.state.posts[1].data.selection.futureOnly, true)
  await h.open(product)
  assert.equal(h.futureOnly.value, false)
  assert.match(descriptor.template.content, /v-model="futureOnly" @change="resetPreview"/)
})

test('batch snapshot mode is opt-in and carried by both preview and save', async () => {
  const h = setup()
  await h.open()
  h.beginCorrection()
  assert.equal(h.futureOnly.value, false)
  h.futureOnly.value = true
  h.manifest.value = 'P30,R1,R2'
  h.reason.value = '活跃订单保留原工艺'
  await h.checkCorrection()
  await h.saveCorrection()
  assert.equal(h.state.posts[0].data.futureOnly, true)
  assert.equal(h.state.posts[1].data.selection.futureOnly, true)
  h.beginCorrection()
  assert.equal(h.futureOnly.value, false)
})
