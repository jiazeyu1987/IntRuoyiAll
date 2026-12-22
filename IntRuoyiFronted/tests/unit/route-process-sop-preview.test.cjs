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
  const reader = load(preview, 'open,closePreview,previewVisible,previewMetadata,previewBlob,previewError')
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

test('missing Office service reports an error without downloading', async () => {
  const h = setup(async () => ({ previewKind: 'OFFICE', previewUnavailableReason: 'Office service missing' }), () => assert.fail('No download on preview failure'))
  await h.openPreview()
  assert.equal(h.previewError.value, 'Office service missing')
  assert.equal(h.previewMetadata.value, undefined)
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
