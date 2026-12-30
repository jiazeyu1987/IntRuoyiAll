const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { test } = require('node:test')
const { compile, createSSRApp, computed, ref } = require('vue')
const { renderToString } = require('vue/server-renderer')
const { parse } = require('vue/compiler-sfc')
const file = path.resolve(__dirname, '../../src/views/mes/pro/production-release/PqcProductionReleasePage.vue')
const { descriptor } = parse(fs.readFileSync(file, 'utf8'))
const ast = ts.createSourceFile('page.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = ['availableInspectionRegulations', 'availableProcessSops']
const declarations = ast.statements.filter(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
const code = ts.transpileModule(declarations.map(s => s.getText(ast)).join('\n'), { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const template = descriptor.template.content.match(/<template #inspection-regulations>([\s\S]*?)<\/template>/)[1]
const render = compile(template)
async function html(detail) {
  const orderDetail = ref(detail)
  const links = Function('computed', 'orderDetail', code + '; return { availableInspectionRegulations, availableProcessSops }')(computed, orderDetail)
  const app = createSSRApp({ render, setup: () => ({ detailApplicationId: '469', orderDetail, ...links, regulationViewer: null }) })
  app.component('el-button', { template: '<button><slot /></button>' })
  app.component('RouteSopPreviewDialog', { render: () => null })
  return renderToString(app)
}
const regulation = (taskId, available) => ({ taskId, available, processNames: ['清洁'] })
const sop = (eventId, available) => ({ eventId, available, processNames: ['粗洗'], missingReason: '缺少正式报工' })

test('missing originals render no labels, missing messages or empty section', async () => {
  for (const detail of [undefined, {}, { inspectionRegulations: [], processSops: [] }, {
    inspectionRegulations: [regulation('1', false)], processSops: Array.from({ length: 14 }, () => sop(null, false))
  }]) assert.doesNotMatch(await html(detail), /pqc-regulations|检验依据|工艺文件|未找到|缺少/)
})

test('mixed originals show only usable links with contiguous numbering', async () => {
  const result = await html({ inspectionRegulations: [regulation('1', false), regulation('2', true)],
    processSops: [sop(null, false), sop('3', true), sop(null, true), sop('4', true)] })
  assert.match(result.replace(/<!--[\s\S]*?-->/g, ''), /检验规程<\/button>/)
  assert.doesNotMatch(result, /检验规程1|未找到|缺少|工艺文件3/)
  assert.match(result, /工艺文件1/)
  assert.match(result, /工艺文件2/)
  assert.equal((result.match(/<button/g) || []).length, 3)
})

test('a category without usable originals has no empty label', async () => {
  assert.doesNotMatch(await html({ inspectionRegulations: [regulation('1', false)], processSops: [sop('3', true)] }), /检验依据|检验规程/)
  assert.doesNotMatch(await html({ inspectionRegulations: [regulation('2', true)], processSops: [sop(null, false)] }), /工艺文件|粗洗/)
})

test('links retain preview actions and identifiers without version labels', () => {
  assert.match(template, /openPqcRegulation\(detailApplicationId, link.taskId\)/)
  assert.match(template, /openPqcSop\(detailApplicationId, link.eventId\)/)
  assert.doesNotMatch(template, /版本|missingReason|未找到/)
})
