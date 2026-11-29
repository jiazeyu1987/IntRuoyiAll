const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const assert = require('node:assert/strict')
const ts = require('typescript')
const { getTransformForBounds } = require('@vue-flow/core')

const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/route/RouteFlowGraphDesigner.vue'), 'utf8')
const start = source.indexOf('const handleFitScreen =')
const handler = source.slice(start, source.indexOf('\nconst ', start + 1))

function runFit(width, height, nodes) {
  let minZoom = 0.2
  let result
  const state = {
    displayFlowNodes: { value: nodes }, dimensions: { value: { width, height } },
    routeFlowMinZoom: { value: minZoom }, NODE_WIDTH: 156, NODE_HEIGHT: 68,
    BOUNDARY_NODE_WIDTH: 132, BOUNDARY_NODE_HEIGHT: 54,
    isBoundaryNodeId: (id) => id.startsWith('process-'), getTransformForBounds,
    setMinZoom: (value) => { minZoom = value },
    fitBounds: (bounds, options) => { result = { bounds, transform: getTransformForBounds(bounds, width, height, minZoom, 1.2, options.padding) } }
  }
  vm.runInNewContext(ts.transpileModule(handler + '\nhandleFitScreen()', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, state)
  return { minZoom, result }
}

// Synthetic canvas sizes exercise the fit constraint; these are not the unrecorded UI viewport.
const nodes = [
  { id: 'process-start', position: { x: -100, y: 40 } },
  { id: '1', position: { x: 80, y: 40 } },
  { id: '15', position: { x: 1400, y: 500 } },
  { id: 'process-end', position: { x: 1600, y: 500 } }
]

for (const [width, height] of [[180, 300], [900, 90], [900, 600]]) {
  test(`all node bounds remain within synthetic ${width}x${height} canvas`, () => {
    const { minZoom, result: { bounds, transform: t } } = runFit(width, height, nodes)
    assert.ok(minZoom > 0 && minZoom <= 0.2)
    assert.ok(t.x + bounds.x * t.zoom >= -1)
    assert.ok(t.y + bounds.y * t.zoom >= -1)
    assert.ok(t.x + (bounds.x + bounds.width) * t.zoom <= width + 1)
    assert.ok(t.y + (bounds.y + bounds.height) * t.zoom <= height + 1)
    if (width === 180) {
      const old = getTransformForBounds(bounds, width, height, 0.2, 1.2, 0.18)
      assert.ok(bounds.width * old.zoom > width, 'old 20% floor clips this graph')
      assert.ok(minZoom < 0.2)
    }
  })
}

test('hidden/unmeasured canvas and empty graph do not change the viewport', () => {
  for (const [width, height, data] of [[0, 300, nodes], [300, 0, nodes], [300, 300, []]]) {
    assert.equal(runFit(width, height, data).result, undefined)
  }
})
