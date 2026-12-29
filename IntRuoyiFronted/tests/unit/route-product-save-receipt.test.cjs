const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')

const root = path.resolve(__dirname, '../..')
const readScript = name => parse(fs.readFileSync(path.join(root,
  `src/views/mes/pro/route/${name}.vue`), 'utf8')).descriptor.scriptSetup.content
const productScript = readScript('RouteProductList')
const formScript = readScript('RouteFormContent')
const graphScript = readScript('RouteFlowGraphDesigner')

function declarations(source, names) {
  const ast = ts.createSourceFile('component.ts', source, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
  return names.map(name => {
    const statement = ast.statements.find(statement => ts.isVariableStatement(statement) &&
      statement.declarationList.declarations.some(declaration => declaration.name.getText(ast) === name))
    assert.ok(statement, `${name} must be taken from the production component`)
    return statement.getText(ast)
  }).join('\n')
}

function evaluate(source, context, names) {
  context.exports = {}
  vm.runInNewContext(ts.transpileModule(source +
    `\nObject.assign(exports, { ${names.join(', ')} })`, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, context)
  return context.exports
}

function setup({ failItemId, beforeWrite, afterWrite, snapshotError } = {}) {
  const calls = { writes: [], receipts: [], errors: [], success: [] }
  const draft = { routeProcessId: 31, outputMaterials: [{ materialCode: 'UNSAVED' }] }
  const snapshot = { routeVersionId: 12, routeSnapshotSha256: 'hash-0', schemaVersion: 1,
    productionProcessConfigs: [{ routeProcessId: 31, outputMaterials: [] }] }
  const cache = vue.ref({ productionProcessConfigSnapshot: snapshot })
  const graphNames = ['getRouteSnapshotSha256', 'acknowledgeCandidateSnapshotSave', 'buildFlowProductionProcessConfig']
  const graph = evaluate(declarations(graphScript, graphNames), {
    selectedProcessRouteConfigCache: cache,
    ensureSelectedProcessRouteConfigCache: async () => {
      if (snapshotError) throw snapshotError
      return cache.value
    },
    sameRouteProcessId: (a, b) => String(a) === String(b),
    resolveRouteVersionIdForSave: () => cache.value.productionProcessConfigSnapshot.routeVersionId,
    routeNodes: vue.ref([{ routeProcessId: 31, processName: '未保存配置' }]),
    isActiveRouteNode: () => true,
    ensureProductionProcessConfigJsonDraft() {},
    parseProductionProcessConfigDraft: () => draft
  }, graphNames)
  const formNames = ['getRouteProductSnapshotSha256', 'handleRouteProductCandidateSaved']
  const form = evaluate(declarations(formScript, formNames), {
    routeFlowGraphDesignerRef: vue.ref(graph)
  }, formNames)
  const props = vue.reactive({ routeId: 7, formType: 'update',
    routeVersionEditContext: { routeVersionId: 12, lifecycleStatus: 'DRAFT' },
    getRouteSnapshotSha256: form.getRouteProductSnapshotSha256 })
  const server = { hash: 'hash-0', products: [] }
  const write = async payload => {
    calls.writes.push({ ...payload })
    if (beforeWrite) beforeWrite({ server, props, cache })
    if (payload.expectedRouteSnapshotSha256 !== server.hash) throw new Error('候选版本内容或状态已变化')
    if (failItemId != null && payload.itemId === failItemId) throw new Error('产品写入失败')
    const receipt = { routeVersionId: payload.routeVersionId,
      previousRouteSnapshotSha256: server.hash, routeSnapshotSha256: `hash-${calls.writes.length}` }
    server.hash = receipt.routeSnapshotSha256
    server.products.push({ ...payload })
    if (afterWrite) afterWrite({ server, props, cache })
    return receipt
  }
  const api = {
    getRouteProductListByRoute: async () => [...server.products],
    saveCandidateRouteProduct: write,
    copyCandidateRouteProductWithReceipt: write,
    unbindRouteProductWithReceipt: (routeId, itemId, routeVersionId, expectedRouteSnapshotSha256) =>
      write({ routeId, itemId, routeVersionId, expectedRouteSnapshotSha256 })
  }
  const product = evaluate(productScript, {
    ...vue, defineOptions() {}, watch() {}, defineProps: () => props,
    defineEmits: () => (event, receipt) => {
      if (event === 'candidate-saved') {
        calls.receipts.push(receipt)
        form.handleRouteProductCandidateSaved(receipt)
      }
    },
    useI18n: () => ({ t: value => value }), useRouter: () => ({ push: async () => {} }),
    useMessage: () => ({ warning() {}, error: value => calls.errors.push(value),
      success: value => calls.success.push(value), delConfirm: async () => {} }),
    require(id) {
      if (id === '@/api/mes/pro/route/product') return { ProRouteProductApi: api }
      if (id === '@/api/mes/pro/route') return { ProRouteApi: {
        getRouteDccProjectBinding: async () => ({ bound: true, dccProjectCodeId: 5 })
      } }
      if (id === '@/api/mes/md/item') return { MdItemApi: {
        getItemByCode: async () => ({ id: 21, code: 'P21', status: 0 })
      } }
      if (id === '@/utils/constants') return { CommonStatusEnum: { ENABLE: 0 } }
      if (id === './routeError') return {
        resolveRouteOperationErrorMessage: error => error.message,
        isRouteConfirmCancel: error => error === 'cancel'
      }
      return {}
    }
  }, ['submitSelectedProducts', 'submitForm', 'submitCopyForm', 'handleDelete', 'formRef',
    'copyFormRef', 'formData', 'copyFormData', 'productSelectorVisible'])
  product.formRef.value = product.copyFormRef.value = { validate: async () => true }
  return { ...product, calls, graph, cache, props, server, draft }
}

test('confirmed products advance the graph fingerprint and preserve unsaved process configuration', async () => {
  const h = setup()
  h.productSelectorVisible.value = true
  await h.submitSelectedProducts([{ id: 20, code: 'P20' }, { id: 21, code: 'P21' }])
  assert.deepEqual(h.calls.writes.map(row => row.expectedRouteSnapshotSha256), ['hash-0', 'hash-1'])
  const payload = h.graph.buildFlowProductionProcessConfig()
  assert.equal(payload.expectedRouteSnapshotSha256, 'hash-2')
  assert.equal(payload.productionProcessConfigs[0], h.draft)
  assert.equal(h.cache.value.productionProcessConfigSnapshot.productionProcessConfigs[0].outputMaterials.length, 0)
  assert.equal(h.calls.errors.length, 0)
  assert.equal(h.productSelectorVisible.value, false)
})

test('a partial batch acknowledges each successful product before a later failure', async () => {
  const h = setup({ failItemId: 21 })
  await h.submitSelectedProducts([{ id: 20 }, { id: 21 }])
  assert.equal(h.calls.receipts.length, 1)
  assert.equal(h.graph.buildFlowProductionProcessConfig().expectedRouteSnapshotSha256, 'hash-1')
  assert.equal(h.server.products.length, 1)
  assert.match(h.calls.errors[0], /已关联 1 个编号.*产品写入失败/)
  assert.equal(h.calls.success.length, 0)
})

test('a stale page cannot overwrite another editor and does not advance its fingerprint', async () => {
  const h = setup({ beforeWrite: ({ server }) => { server.hash = 'other-editor' } })
  await h.submitSelectedProducts([{ id: 20 }])
  assert.equal(h.server.products.length, 0)
  assert.equal(h.calls.receipts.length, 0)
  assert.equal(h.graph.buildFlowProductionProcessConfig().expectedRouteSnapshotSha256, 'hash-0')
  assert.match(h.calls.errors[0], /已变化/)
  assert.equal(h.calls.success.length, 0)
})

test('a subsequent external save remains a conflict after acknowledging our own receipt', async () => {
  const h = setup({ afterWrite: ({ server }) => { server.hash = 'external-later' } })
  await h.submitSelectedProducts([{ id: 20 }])
  assert.equal(h.graph.buildFlowProductionProcessConfig().expectedRouteSnapshotSha256, 'hash-1')
  assert.notEqual(h.graph.buildFlowProductionProcessConfig().expectedRouteSnapshotSha256, h.server.hash)
})

test('an out-of-order receipt or another version cannot advance the current graph', async () => {
  const h = setup()
  h.graph.acknowledgeCandidateSnapshotSave(12, 'other-hash', 'new-hash')
  h.graph.acknowledgeCandidateSnapshotSave(99, 'hash-0', 'wrong-version')
  h.graph.acknowledgeCandidateSnapshotSave(12, '', 'empty-before')
  h.graph.acknowledgeCandidateSnapshotSave(12, 'hash-0', '')
  assert.equal(await h.graph.getRouteSnapshotSha256(12), 'hash-0')
  await assert.rejects(h.graph.getRouteSnapshotSha256(99), /尚未加载/)
})

test('a response arriving after version switch leaves the new version fingerprint intact', async () => {
  const h = setup({ afterWrite: ({ cache, props }) => {
    props.routeVersionEditContext.routeVersionId = 99
    cache.value.productionProcessConfigSnapshot = { routeVersionId: 99, routeSnapshotSha256: 'version-99' }
  } })
  await h.submitSelectedProducts([{ id: 20 }])
  assert.equal(await h.graph.getRouteSnapshotSha256(99), 'version-99')
  assert.equal(h.calls.success.length, 0)
  assert.match(h.calls.errors[0], /版本已切换/)
})

test('product editing, copying and immediate unbinding use the same receipt chain', async () => {
  const h = setup()
  h.formData.value = { routeId: 7, productCode: 'P21' }
  await h.submitForm()
  h.copyFormData.value = { sourceItemId: 21, targetProductCode: 'P21' }
  await h.submitCopyForm()
  await h.handleDelete({ itemId: 21, itemCode: 'P21' })
  assert.deepEqual(h.calls.writes.map(row => row.expectedRouteSnapshotSha256), ['hash-0', 'hash-1', 'hash-2'])
  assert.equal(await h.graph.getRouteSnapshotSha256(12), 'hash-3')
  assert.equal(h.calls.receipts.length, 3)
})

test('the product panel passes the saved receipt through the parent without reloading graph drafts', () => {
  const template = parse(fs.readFileSync(path.join(root,
    'src/views/mes/pro/route/RouteFormContent.vue'), 'utf8')).descriptor.template.content
  assert.match(template, /:get-route-snapshot-sha256="getRouteProductSnapshotSha256"/)
  assert.match(template, /@candidate-saved="handleRouteProductCandidateSaved"/)
  const handler = declarations(formScript, ['handleRouteProductCandidateSaved'])
  assert.doesNotMatch(handler, /getRouteProductionProcessConfig|refreshProductionProcessConfigSnapshot/)
})

test('the first product save loads an absent snapshot once and then reuses its acknowledged fingerprint', async () => {
  const cache = vue.ref()
  let reads = 0
  const names = ['ensureSelectedProcessRouteConfigCache', 'getRouteSnapshotSha256', 'acknowledgeCandidateSnapshotSave']
  const graph = evaluate(declarations(graphScript, names), {
    selectedProcessRouteConfigCache: cache,
    selectedProcessRouteConfigCachePromise: undefined,
    buildSelectedProcessRouteConfigCacheKey: () => 'route-7-version-12',
    sameRouteProcessId: (a, b) => String(a) === String(b),
    loadSelectedProcessRouteConfigCache: async key => {
      reads++
      cache.value = { key, productionProcessConfigSnapshot: { routeVersionId: 12, routeSnapshotSha256: 'initial' } }
      return cache.value
    }
  }, names)
  assert.equal(await graph.getRouteSnapshotSha256(12), 'initial')
  graph.acknowledgeCandidateSnapshotSave(12, 'initial', 'own-save')
  assert.equal(await graph.getRouteSnapshotSha256(12), 'own-save')
  assert.equal(reads, 1)
})

test('snapshot loading failure prevents product writes and reports the actual error', async () => {
  const h = setup({ snapshotError: new Error('版本读取失败') })
  await h.submitSelectedProducts([{ id: 20 }])
  assert.equal(h.calls.writes.length, 0)
  assert.equal(h.calls.receipts.length, 0)
  assert.equal(h.calls.success.length, 0)
  assert.match(h.calls.errors[0], /版本读取失败/)
})

test('receipt API requests carry the expected fingerprint and preserve the existing product endpoints', async () => {
  const requests = []
  const source = fs.readFileSync(path.join(root, 'src/api/mes/pro/route/product/index.ts'), 'utf8')
  const { ProRouteProductApi: api } = evaluate(source, {
    require: () => ({ default: {
      post: async request => { requests.push(request); return {} },
      delete: async request => { requests.push(request); return {} }
    } })
  }, ['ProRouteProductApi'])
  const payload = { routeId: 7, routeVersionId: 12, itemId: 20, expectedRouteSnapshotSha256: 'before' }
  await api.saveCandidateRouteProduct(payload)
  await api.copyCandidateRouteProductWithReceipt({ ...payload, sourceItemId: 20, targetItemId: 21 })
  await api.unbindRouteProductWithReceipt(7, 20, 12, 'before')
  await api.createRouteProduct({ routeId: 7, routeVersionId: 12, itemId: 20 })
  assert.deepEqual(requests.map(request => request.url), [
    '/mes/pro/route-product/save-candidate', '/mes/pro/route-product/copy-candidate-with-receipt',
    '/mes/pro/route-product/unbind-with-receipt', '/mes/pro/route-product/create'
  ])
  assert.equal(requests[0].data.expectedRouteSnapshotSha256, 'before')
  assert.equal(requests[1].data.expectedRouteSnapshotSha256, 'before')
  assert.equal(requests[2].params.expectedRouteSnapshotSha256, 'before')
})
