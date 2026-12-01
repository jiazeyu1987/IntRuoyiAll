const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { compileTemplate, parse } = require('vue/compiler-sfc')
const { createSSRApp, h } = require('vue')
const { renderToString } = require('vue/server-renderer')
const ts = require('typescript')
const vm = require('node:vm')

const page = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/form-center/parser/SimpleParserPage.vue'), 'utf8')
const { descriptor } = parse(page)
const start = descriptor.template.content.indexOf('<template v-if="publishPreview">')
const end = descriptor.template.content.indexOf('<el-tabs', start)
const disclosure = descriptor.template.content.slice(start, end) + '</template>'
const compiled = compileTemplate({ source: disclosure, filename: 'disclosures.vue', id: 'disclosures' })
assert.deepEqual(compiled.errors, [])
const context = { exports: {}, require }
vm.runInNewContext(ts.transpileModule(compiled.code, {
  compilerOptions: { module: ts.ModuleKind.CommonJS }
}).outputText, context)
async function render(publishPreview) {
  const app = createSSRApp({ data: () => ({ publishPreview }), render: context.exports.render })
  app.component('ElAlert', { props: ['title'], setup: props => () => h('div', props.title) })
  return renderToString(app)
}

test('preview exposes directory renaming and omitted material warnings before confirmation', async () => {
  const warning = '识别名称“A001.02.034.203”按目录显示为“弹簧”'
  const unmatched = '编码：MISSING，目录中不存在匹配物料，本次不绑定'
  const notice = '目录匹配不唯一，本次不绑定，可在工艺路线中补充'
  const html = await render({ warnings: [warning], unmatchedMaterials: [unmatched], materialNotices: [notice] })
  assert.ok(html.includes(warning))
  assert.ok(html.includes(unmatched))
  assert.ok(html.includes(notice))
})

test('preview without material notices renders without invented warnings', async () => {
  assert.doesNotMatch(await render({}), /按目录显示|本次不绑定/)
  assert.doesNotMatch(await render(undefined), /按目录显示|本次不绑定/)
})

test('complete production parser template compiles after adding material comparison', () => {
  const result = compileTemplate({ source: descriptor.template.content,
    filename: 'SimpleParserPage.vue', id: 'simple-parser' })
  assert.deepEqual(result.errors, [])
})
