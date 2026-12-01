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
  const api = { get: async options => { calls.push(options); return metadata() }, download }
  const props = vue.reactive({ routeId: '1', routeVersionId: '2', routeProcessId: '3', fileUrl: '/SOP.docx' })
  const authContextRevision = vue.ref(1)
  const context = {
    ...vue, Blob, defineProps: () => props, defineEmits: () => () => {},
    useMessage: () => ({}), onBeforeUnmount: () => {}, exports: {},
    require: name => ({
      '@/config/axios': { default: api },
      '@/utils/fileName': { resolveUrlPathFileName: url => url.split('/').pop() },
      '@/utils/uuid': { createSecureUuid: () => 'request-id' },
      '@/utils/auth': { authContextRevision },
      '@/api/dcc/controlledFile/workflow': { parseControlledFilePreviewMetadata: value => value }
    }[name] || {})
  }
  const code = descriptor.scriptSetup.content + '\nObject.assign(exports,{openPreview,closePreview,previewVisible,previewMetadata,previewBlob,previewError})'
  vm.runInNewContext(ts.transpileModule(code, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, context)
  return { ...context.exports, calls, props, authContextRevision }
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
