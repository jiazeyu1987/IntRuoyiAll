const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const test = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/route/RouteTreePublishPreview.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
const transpile = source => ts.transpileModule(source, { compilerOptions: {
  module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
} }).outputText
const fileNames = { exports: {} }
vm.runInNewContext(transpile(fs.readFileSync(path.resolve(__dirname, '../../src/utils/fileName.ts'), 'utf8')),
  { ...fileNames, URL, window: { location: { origin: 'http://localhost' } } })

function setup(changes) {
  const out = {}
  vm.runInNewContext(transpile(descriptor.scriptSetup.content +
    '\nObject.assign(exports, {parentChanges, matrixNodes, fieldLabel})'), {
    exports: out,
    defineProps: () => ({ preview: { changes, affected: [{ routeId: 2, changes }], blockers: [] } }),
    defineEmits() {},
    require: name => name === 'vue' ? vue : name === '@/utils/fileName' ? fileNames.exports : {}
  })
  return out
}
const sop = name => '/admin-api/infra/file/28/get/mes/route-sop/123/' + encodeURIComponent(name)
const nodes = url => [{ processId: 1, processName: '粗洗工序', sopFileUrl: url }]
const nodeChange = (before, after) => ({ field: 'configSnapshots.flowGraph.nodes', before: nodes(before), after: nodes(after) })

test('publish preview script and template compile', () => {
  compileScript(descriptor, { id: 'sop-preview' })
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'sop-preview' }).errors, [])
})

test('SOP upload shows one named business change in parent and child previews', () => {
  const h = setup([
    { field: 'configSnapshots.craftChangeId', before: 397, after: null },
    nodeChange(null, sop('模拟SOP-仅测试.png'))
  ])
  for (const rows of [h.parentChanges.value, h.matrixNodes.value[0].changes]) {
    assert.equal(rows.length, 1)
    assert.equal(h.fieldLabel(rows[0].field), '工序结构 / 粗洗工序 / SOP附件')
    assert.equal(rows[0].before, null)
    assert.equal(rows[0].after, '模拟SOP-仅测试.png')
    assert.doesNotMatch(JSON.stringify(rows), /admin-api|craftChangeId/)
  }
})

test('production record replacement compares identities and shows names only', () => {
  const field = 'configSnapshots.productionRecord'
  const before = { fileId: '4321', name: '生产记录.xlsx' }
  const after = { fileId: '8765', name: before.name }
  const h = setup([{ field, before, after }])
  assert.equal(h.parentChanges.value.length, 1)
  assert.equal(h.fieldLabel(field), '生产记录表')
  assert.equal(h.parentChanges.value[0].before, before.name)
  assert.equal(h.parentChanges.value[0].after, after.name)
  assert.equal(setup([{ field, before, after: before }]).parentChanges.value.length, 0)
  assert.equal(setup([{ field, before, after: { fileId: '' } }]).parentChanges.value[0].after, undefined)
})

test('internal change records alone do not count as business changes', () => {
  const h = setup([{ field: 'configSnapshots.craftChangeId', before: 397, after: null }])
  assert.equal(h.parentChanges.value.length, 0)
})

test('same-name attachment replacement remains visible and removal keeps the old name', () => {
  const url = sop('作业指导书.pdf')
  for (const after of [url.replace('/123/', '/456/'), null]) {
    const row = setup([nodeChange(url, after)]).parentChanges.value[0]
    assert.equal(row.before, '作业指导书.pdf')
    assert.equal(row.after, after == null ? null : '作业指导书.pdf')
  }
})

test('new process details display attachment names without URLs or internal change records', () => {
  const h = setup([{ field: 'configSnapshots.flowGraph.nodes', before: [],
    after: [{ ...nodes(sop('指导书.pdf'))[0], craftChangeId: 397 }] }])
  const row = h.parentChanges.value[0]
  assert.equal(row.after.SOP附件, '指导书.pdf')
  assert.doesNotMatch(JSON.stringify(row.after), /admin-api|craftChangeId|sopFileUrl/)
})

test('attachment comparison renders readable file names and explicit empty state', async () => {
  const { renderToString } = require('vue/server-renderer')
  const matrix = { exports: {} }
  vm.runInNewContext(transpile(fs.readFileSync(path.resolve(__dirname,
    '../../src/views/mes/pro/route/routeTreePublishMatrix.ts'), 'utf8')), matrix)
  const component = { exports: {} }
  vm.runInNewContext(transpile(compileScript(descriptor, { id: 'sop-preview', inlineTemplate: true }).content), {
    exports: component.exports,
    require: name => {
      if (name === 'vue') return vue
      if (name === '@/utils/fileName') return fileNames.exports
      if (name === './routeTreePublishMatrix') return matrix.exports
      if (name === '@/components/BusinessData/ReadableData.vue') return { default: () => {
        throw new Error('SOP attachments must render directly instead of the generic data table')
      } }
      throw new Error(`Unexpected dependency: ${name}`)
    }
  })
  const passThrough = (_, { slots }) => slots.default?.()
  const app = vue.createSSRApp(component.exports.default, {
    preview: { changes: [nodeChange(null, sop('模拟SOP-仅测试.png'))], affected: [], blockers: [] },
    reason: '', readOnly: true
  })
  for (const name of ['el-collapse', 'el-collapse-item', 'el-alert', 'el-table-column',
    'el-tag', 'el-table', 'el-input', 'el-form-item']) app.component(name, passThrough)
  const html = await renderToString(app)
  assert.match(html, /未上传附件/)
  assert.match(html, /附件名称：模拟SOP-仅测试\.png/)
  assert.match(html, /工序结构 \/ 粗洗工序 \/ SOP附件/)
  assert.doesNotMatch(html, /admin-api|%E[0-9A-F]|记录内容|修改后配置|sopFileUrl/)
})
