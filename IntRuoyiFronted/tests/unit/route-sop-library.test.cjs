const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../../src/views/mes/pro/route')
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
const component = parse(read('components/RouteSopLibrary.vue')).descriptor

function run(code, keys, context) {
  const env = { ...vue, ...context, exports: {} }
  const script = code + '\nObject.assign(exports,{' + keys + '})'
  vm.runInNewContext(ts.transpileModule(script, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, env)
  return env.exports
}

function setup(scope, get, allowed = false) {
  const props = vue.reactive(scope)
  const authContextRevision = vue.ref(0)
  const downloads = []
  const api = { get, download: opts => downloads.push(opts) }
  const state = run(component.scriptSetup.content, 'tab,open,load,rows,visible,fileParams,canDownload,download,error', {
    defineProps: () => props, useMessage: () => ({}), onBeforeUnmount: () => {},
    require: name => ({
      '@/utils/permission': { checkPermi: () => allowed },
      '@/utils/auth': { authContextRevision },
      '@/utils/errorMessage': { toChineseErrorMessage: msg => msg },
      '@/config/axios': { default: api }
    }[name] || {})
  })
  return { ...state, props, downloads, authContextRevision }
}

test('read-only library and reader templates compile', () => {
  for (const filename of ['components/RouteSopLibrary.vue', 'components/RouteSopPreviewDialog.vue']) {
    const { descriptor } = parse(read(filename))
    compileScript(descriptor, { id: 'sop' })
    assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'sop' }).errors, [])
  }
  assert.doesNotMatch(component.template.content, /<el-upload|@click="(remove|delete|replace)/)
})

test('empty current project view retains both historical versions, using their frozen node IDs', async () => {
  const history = [{ versionId: 2, routeProcessId: 20 }, { versionId: 1, routeProcessId: 10 }]
  const h = setup({ projectId: 5 }, async ({ params }) => {
    assert.equal(params.projectId, 5)
    assert.equal(params.routeId, undefined)
    return params.history ? history : []
  })
  await h.open()
  assert.equal(h.rows.value.length, 0)
  h.tab.value = 'history'
  await h.load()
  assert.deepEqual(h.rows.value, history)
  assert.deepEqual({ ...h.fileParams(history[1]) }, { projectId: 5, routeId: undefined, versionId: 1, nodeId: 10 })
  assert.equal(h.canDownload.value, false)
  await h.download(history[1])
  assert.equal(h.downloads.length, 0)
  h.props.projectId = 7
  await vue.nextTick()
  assert.equal(h.visible.value, false)
  assert.equal(h.rows.value.length, 0)
})

test('late current response cannot replace history or carry it across tenants', async () => {
  let finish
  const pending = new Promise(resolve => { finish = resolve })
  const h = setup({ projectId: 5 }, ({ params }) => params.history ? [{ versionId: 2 }] : pending, true)
  const current = h.open()
  h.tab.value = 'history'
  await h.load()
  finish([{ versionId: 3 }])
  await current
  assert.equal(h.rows.value[0].versionId, 2)
  assert.equal(h.canDownload.value, true)
  h.authContextRevision.value++
  await vue.nextTick()
  assert.equal(h.visible.value, false)
  assert.equal(h.rows.value.length, 0)
})

test('route opens on history and shows a failed query', async () => {
  const h = setup({ routeId: 9 }, async () => null)
  await h.open()
  assert.equal(h.tab.value, 'history')
  assert.match(h.error.value, /数据格式错误/)
})

test('draft deletion keeps reason through re-upload, drops it only after successful save', async () => {
  const source = read('RouteFlowGraphDesigner.vue')
  const section = (a, b) => source.slice(source.indexOf(a), source.indexOf(b, source.indexOf(a)))
  const draft = section('const productionRecord =', 'const assertSopUploadComplete =')
  const payload = 'const buildPayload = () => ({' + section('  productionRecord: productionRecord.value', '  edges: routeEdges.value') + '})'
  const save = section('const persistRouteProcessDraftChanges =', 'const fullFlowReadinessVisible =')
  const selectedNode = vue.ref({ routeProcessId: 21, processId: 10, sopFileUrl: '/original.pdf' })
  let valid = false
  const h = run([draft, payload, save].join('\n'), 'productionRecord,savedProductionRecord,setProductionRecord,setSelectedProcessSop,buildPayload,persistRouteProcessDraftChanges', {
    selectedNode, routeNodes: vue.ref([selectedNode.value]), isActiveRouteNode: () => true,
    saving: vue.ref(false), loading: vue.ref(false), canEditProcessSop: vue.ref(true), props: {},
    markGraphDraftChanged() {}, assertSopUploadComplete() {},
    ProRouteApi: { saveRouteProcessFlowGraph: async () => ({ valid }) }
  })
  h.savedProductionRecord.value = { fileId: '1', name: '生产.ods' }
  h.setProductionRecord({ fileId: '2', name: '生产.ods' })
  assert.equal(h.buildPayload().productionRecord.fileId, '2')
  h.setSelectedProcessSop(null, '文件有误')
  assert.equal(h.buildPayload().sopBindings[0].sopFileUrl, null)
  h.setSelectedProcessSop('/wrong.pdf')
  h.setSelectedProcessSop(null, '重新选择')
  h.setSelectedProcessSop('/final.pdf')
  await h.persistRouteProcessDraftChanges()
  assert.deepEqual({ ...h.buildPayload().sopBindings[0] }, {
    routeProcessId: 21, processId: 10, sopFileUrl: '/final.pdf',
    deletedSopFileUrl: '/original.pdf', deleteReason: '文件有误'
  })
  assert.equal(h.savedProductionRecord.value.fileId, '1')
  assert.equal(h.buildPayload().productionRecord.fileId, '2')
  valid = true
  await h.persistRouteProcessDraftChanges()
  assert.equal(h.buildPayload().sopBindings.length, 0)
  assert.equal(h.savedProductionRecord.value.fileId, '2')
  assert.equal(h.buildPayload().productionRecord, undefined)
  h.setProductionRecord({ fileId: '' })
  assert.equal(h.buildPayload().productionRecord.fileId, '')
})
