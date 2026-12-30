const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const filename = path.resolve(__dirname, '../../src/views/mes/pro/route/components/RouteProcessSopEditor.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))

function setup(metadata, download = async () => new Blob(['PDF'])) {
  const calls = []
  const events = []
  const api = { get: async options => { calls.push(options); return metadata() }, download }
  const props = vue.reactive({ routeId: '1', routeVersionId: '2', routeProcessId: '3', fileUrl: '/SOP.docx' })
  const authContextRevision = vue.ref(1)
  const context = {
    ...vue, Blob, defineProps: () => props, defineEmits: () => (...args) => events.push(args),
    defineExpose: () => {},
    useMessage: () => ({}), onBeforeUnmount: () => {}, exports: {},
    require: name => ({
      '@/utils/errorMessage': { toChineseErrorMessage: msg => msg },
      '@/config/axios': { default: api },
      '@/utils/fileName': { resolveUrlPathFileName: url => url.split('/').pop() },
      '@/utils/uuid': { createSecureUuid: () => 'request-id' },
      '@/utils/auth': { authContextRevision },
      '@/api/dcc/controlledFile/workflow': { parseControlledFilePreviewMetadata: value => value }
    }[name] || {})
  }
  function load(component, keys) {
    const env = { ...context, exports: {} }
    const code = component.scriptSetup.content + '\nObject.assign(exports,{' + keys + '})'
    vm.runInNewContext(ts.transpileModule(code, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, env)
    return env.exports
  }
  const preview = parse(fs.readFileSync(path.join(path.dirname(filename), 'RouteSopPreviewDialog.vue'), 'utf8')).descriptor
  const reader = load(preview, 'open,openPqcRegulation,openPqcSop,closePreview,previewVisible,previewTitle,previewMetadata,previewBlob,previewError')
  const editor = load(descriptor, 'viewer,openPreview,beforeUpload,openDelete,confirmDelete,deleting,reason')
  editor.viewer.value = reader
  return { ...reader, ...editor, calls, props, events, authContextRevision }
}

test('SOP links open the inline viewer instead of navigating to the download URL', () => {
  assert.match(descriptor.template.content, /<el-link[^>]+@click="openPreview"/)
  assert.doesNotMatch(descriptor.template.content, /:href="fileUrl"|target="_blank"/)
  compileScript(descriptor, { id: 'sop-preview' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'sop-preview' }).errors, [])
})

test('Word uses the existing online Office reader without fetching a download blob', async () => {
  const h = setup(async () => ({ previewKind: 'OFFICE', onlyofficeBaseUrl: '/office', onlyofficeDocumentUrl: '/signed.docx' }), () => assert.fail('Word must open Office reader'))
  await h.openPreview()
  assert.equal(h.previewVisible.value, true)
  assert.equal(h.previewMetadata.value.previewKind, 'OFFICE')
  assert.equal(h.calls[0].params.routeVersionId, '2')
  assert.equal(h.calls[0].params.routeProcessId, '3')
})

test('PDF bytes are supplied to the inline reader with the correct content type', async () => {
  const h = setup(async () => ({ previewKind: 'PDF', contentType: 'application/pdf' }))
  await h.openPreview()
  assert.equal(h.previewBlob.value.type, 'application/pdf')
  assert.equal(await h.previewBlob.value.text(), 'PDF')
})

function renderPqcOriginals(applicationId, orderDetail, reader) {
  const page = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/production-release/PqcProductionReleasePage.vue'), 'utf8')
  const slot = page.match(/<template #inspection-regulations>([\s\S]*?)<\/template>/)[1]
  const render = vue.compile(slot, { isCustomElement: name => ['el-button', 'RouteSopPreviewDialog'].includes(name) })
  const script = parse(page).descriptor.scriptSetup.content
  const ast = ts.createSourceFile('PqcProductionReleasePage.ts', script, ts.ScriptTarget.Latest, true)
  const names = ['availableInspectionRegulations', 'availableProcessSops']
  const declarations = ast.statements.filter(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(item => names.includes(item.name.getText(ast))))
  const code = ts.transpileModule(declarations.map(item => item.getText(ast)).join('\n'), {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const detail = vue.ref(orderDetail)
  const links = vm.runInNewContext(code + '\n({ ' + names.join(', ') + ' })', {
    computed: vue.computed, orderDetail: detail
  })
  return render(vue.proxyRefs({ detailApplicationId: applicationId, orderDetail: detail, regulationViewer: reader, ...links }), [])
}

test('PQC links open the submitted regulation by application and task, without displaying a version', async () => {
  const downloads = []
  const reader = setup(async () => ({ previewKind: 'PDF', contentType: 'application/pdf' }), async options => {
    downloads.push(options)
    return new Blob(['original PDF'])
  })
  const applicationId = '9007199254740995'
  const taskId = '9007199254740997'
  const orderDetail = { inspectionRegulations: [{ available: true, taskId, processNames: ['清洗'], versionNo: 'V99' }] }
  const draw = () => {
    const nodes = []
    function visit(node) {
      nodes.push(node)
      if (Array.isArray(node.children)) node.children.forEach(visit)
    }
    visit(renderPqcOriginals(applicationId, orderDetail, reader))
    return nodes
  }
  const links = draw().filter(node => node.type === 'el-button')
  assert.equal(links.length, 1)
  assert.equal(links[0].children.trim(), '检验规程')
  await links[0].props.onClick()
  assert.equal(reader.previewTitle.value, '检验规程')
  assert.equal(reader.calls[0].url, '/mes/pro/production-release/pqc/inspection-regulation/metadata')
  assert.equal(downloads[0].url, '/mes/pro/production-release/pqc/inspection-regulation/content')
  for (const call of [reader.calls[0], downloads[0]]) {
    assert.deepEqual({ ...call.params }, { applicationId, taskId })
  }
  assert.equal(await reader.previewBlob.value.text(), 'original PDF')
  orderDetail.inspectionRegulations.push({ available: false, taskId: '77', processNames: ['包装'] })
  const mixed = draw()
  assert.equal(mixed.filter(node => node.type === 'el-button').length, 1)
  const text = mixed.map(node => typeof node.children === 'string' ? node.children : '').join('')
  assert.match(text, /检验规程/)
  assert.doesNotMatch(text, /未找到|包装|检验规程1/)
  assert.doesNotMatch(text, /V99/)
})

test('missing Office service reports an error without downloading', async () => {
  const h = setup(async () => ({ previewKind: 'OFFICE', previewUnavailableReason: 'Office service missing' }), () => assert.fail('No download on preview failure'))
  await h.openPreview()
  assert.equal(h.previewError.value, 'Office service missing')
  assert.equal(h.previewMetadata.value, undefined)
})

test('PQC process documents open the execution original and hide missing originals and versions', async () => {
  const downloads = []
  const reader = setup(async () => ({ previewKind: 'PDF', contentType: 'application/pdf' }), async options => {
    downloads.push(options)
    return new Blob(['executed SOP'])
  })
  const applicationId = '9007199254740995'
  const eventId = '9007199254740997'
  const orderDetail = {
    inspectionRegulations: [],
    processSops: [
      { eventId, available: true, processNames: ['清洗'], versionNo: 'V99' },
      { eventId: '77', available: false, processNames: ['包装'], missingReason: '本次报工未保存执行的工艺版本，无法确认 SOP 原件' }
    ]
  }
  const nodes = []
  function visit(node) {
    nodes.push(node)
    if (Array.isArray(node.children)) node.children.forEach(visit)
  }
  visit(renderPqcOriginals(applicationId, orderDetail, reader))
  const links = nodes.filter(node => node.type === 'el-button')
  assert.equal(links.length, 1)
  await links[0].props.onClick()
  assert.equal(reader.previewTitle.value, '工艺文件')
  assert.equal(reader.calls[0].url, '/mes/pro/production-release/pqc/process-sop/metadata')
  assert.equal(downloads[0].url, '/mes/pro/production-release/pqc/process-sop/content')
  for (const call of [reader.calls[0], downloads[0]]) assert.deepEqual({ ...call.params }, { applicationId, eventId })
  assert.equal(await reader.previewBlob.value.text(), 'executed SOP')
  const text = nodes.map(node => typeof node.children === 'string' ? node.children : '').join('')
  assert.match(text, /清洗/)
  assert.doesNotMatch(text, /无法确认 SOP 原件|包装|工艺文件1/)
  assert.doesNotMatch(text, /V99/)
})

test('closing the reader discards a late metadata response', async () => {
  let resolve
  const pending = new Promise(done => { resolve = done })
  const h = setup(() => pending)
  const loading = h.openPreview()
  h.closePreview()
  resolve({ previewKind: 'OFFICE', onlyofficeBaseUrl: '/office', onlyofficeDocumentUrl: '/signed.doc' })
  await loading
  assert.equal(h.previewVisible.value, false)
  assert.equal(h.previewMetadata.value, undefined)
})

test('changing the file or tenant closes the current preview', async () => {
  const h = setup(async () => ({ previewKind: 'OFFICE', onlyofficeBaseUrl: '/office', onlyofficeDocumentUrl: '/signed.doc' }))
  await h.openPreview()
  h.props.fileUrl = '/another.doc'
  await vue.nextTick()
  assert.equal(h.previewVisible.value, false)
  await h.openPreview()
  h.authContextRevision.value++
  await vue.nextTick()
  assert.equal(h.previewVisible.value, false)
  assert.equal(h.previewMetadata.value, undefined)
})

test('bound file requires deletion with a reason before another upload', () => {
  const h = setup()
  const file = { name: 'new.pdf', size: 40 }
  h.props.editable = true
  assert.equal(h.beforeUpload(file), false)
  h.openDelete()
  h.reason.value = '取消删除'
  h.deleting.value = false
  h.openDelete()
  assert.equal(h.reason.value, '')
  h.reason.value = '  '
  h.confirmDelete()
  assert.deepEqual(h.events, [])
  h.reason.value = '  工序选错  '
  h.confirmDelete()
  assert.deepEqual(h.events, [['change', null, '工序选错']])
  assert.equal(h.deleting.value, false)
  h.props.fileUrl = null
  assert.equal(h.beforeUpload(file), true)
  h.props.editable = false
  assert.equal(h.beforeUpload(file), false)
})
