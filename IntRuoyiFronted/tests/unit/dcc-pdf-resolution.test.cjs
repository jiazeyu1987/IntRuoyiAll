const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')
const filename = 'src/views/dcc/controlled-file/view/index.vue'
const descriptor = parse(fs.readFileSync(filename, 'utf8')).descriptor
const ast = ts.createSourceFile('viewer.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
function harness({ dpr = 1 } = {}) {
  const names = ['measurePdfWidth', 'getPdfScale', 'clonePdfBytesForWorker', 'renderPdfPages', 'paintPdfPages']
  const functions = names.map(name => ast.statements.find(s => s.declarationList?.declarations.some(d => d.name.text === name)).getText(ast)).join('\n')
  const canvas = { style: {}, dataset: {}, getContext: () => ({}) }
  const renders = []
  let current = true, active = 0, maxActive = 0, fail = false
  const page = {
    getViewport: ({ scale }) => ({ width: 600 * scale, height: 800 * scale }),
    getTextContent: async () => ({ items: [] }), cleanup() {},
    render: ({ viewport }) => ({ promise: (async () => {
      maxActive = Math.max(maxActive, ++active)
      await Promise.resolve()
      active--
      if (fail) throw Error('render failed')
      renders.push(viewport)
    })() })
  }
  const doc = { numPages: 1, getPage: async () => page }
  const host = {
    ...vue, exports: {}, protectedViewerWorkerBaseUrl: "/", window: { devicePixelRatio: dpr },
    viewerFrameRef: {}, viewerShellRef: {}, pdfAvailableWidth: { value: 0 },
    pdfOutputPixelRatio: { value: dpr }, pdfLoadingTask: {}, pdfDocument: {},
    pageEntries: { value: [] }, pdfTextGeometry: { value: {} },
    viewerScale: { value: 1 }, viewerRotationDegrees: { value: 0 },
    pdfPaintQueue: Promise.resolve(), canvasRefMap: new Map([[1, canvas]]),
    isCurrentRenderVersion: () => current,
    getProtectedPdfFitScale: (w, h, width, rotation) => width / (rotation % 180 ? h : w),
    getDocument: () => ({ promise: Promise.resolve(doc) }),
    // This is the original bug: the frame is unavailable until pages mount.
    nextTick: async () => { host.viewerFrameRef.value = { clientWidth: 1641 } }
  }
  vm.runInNewContext(ts.transpileModule(functions + '\nexports.api = {renderPdfPages, paintPdfPages, measurePdfWidth}', {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS }
  }).outputText, host)
  return { host, canvas, renders, doc, ...host.exports.api,
    stale: () => { current = false }, fail: value => { fail = value }, maxActive: () => maxActive }
}
test('first PDF paint waits for the mounted width and matches physical screen pixels', async () => {
  for (const dpr of [1, 2]) {
    const r = harness({ dpr })
    await r.renderPdfPages(new Uint8Array([37, 80, 68, 70]), 1, 1)
    assert.equal(r.canvas.width, 1577 * dpr)
    assert.equal(r.canvas.style.width, '600px')
    assert.equal(r.renders[0].width, 1577 * dpr)
    assert.equal(r.host.pageEntries.value[0].width, 600)
  }
})
test('resize, zoom and rotation redraw pixels without reloading bytes or repainting unchanged sizes', async () => {
  const r = harness()
  await r.renderPdfPages(new Uint8Array([37]), 1, 1)
  r.host.viewerFrameRef.value.clientWidth = 1024
  r.measurePdfWidth()
  await r.paintPdfPages(r.doc, 1, 1)
  assert.equal(r.canvas.width, 960)
  r.host.viewerScale.value = 1.25
  r.host.window.devicePixelRatio = 2
  r.measurePdfWidth()
  await r.paintPdfPages(r.doc, 1, 1)
  assert.equal(r.canvas.width, 2400)
  r.host.viewerRotationDegrees.value = 90
  await r.paintPdfPages(r.doc, 1, 1)
  assert.equal(r.canvas.width, 1800)
  const count = r.renders.length
  await r.paintPdfPages(r.doc, 1, 1)
  assert.equal(r.renders.length, count)
})
test('concurrent redraws serialize; errors reject the caller and stale documents cannot paint', async () => {
  const r = harness()
  await r.renderPdfPages(new Uint8Array([37]), 1, 1)
  r.host.viewerScale.value = 1.5
  await Promise.all([r.paintPdfPages(r.doc, 1, 1), r.paintPdfPages(r.doc, 1, 1)])
  assert.equal(r.maxActive(), 1)
  r.fail(true)
  r.host.viewerScale.value = 2
  await assert.rejects(r.paintPdfPages(r.doc, 1, 1), /render failed/)
  r.fail(false)
  await r.paintPdfPages(r.doc, 1, 1)
  const count = r.renders.length
  r.stale()
  r.host.viewerScale.value = 2.5
  await r.paintPdfPages(r.doc, 1, 1)
  assert.equal(r.renders.length, count)
})
test('viewer script and template compile after resolution changes', () => {
  const script = compileScript(descriptor, { id: 'resolution' })
  const result = compileTemplate({ source: descriptor.template.content, filename, id: 'resolution', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(result.errors, [])
})
