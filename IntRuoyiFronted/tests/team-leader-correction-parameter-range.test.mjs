import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { runInNewContext } from 'node:vm'
import { parse, compileScript } from 'vue/compiler-sfc'
import { createSSRApp, h } from 'vue'
import { renderToString } from 'vue/server-renderer'
import ts from 'typescript'

const require = createRequire(import.meta.url)
const { requireDisplay } = require('./helpers/decimalDisplay.cjs')
const filename = 'CorrectionParameterInput.vue'
const source = readFileSync(new URL('../src/views/mes/pro/processpool/' + filename, import.meta.url), 'utf8')
const { descriptor } = parse(source, { filename })
const script = compileScript(descriptor, { id: 'correction', inlineTemplate: true }).content
const context = { require: requireDisplay, exports: {} }
runInNewContext(ts.transpileModule(script, { compilerOptions: {
  module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020
} }).outputText, context)
const component = context.exports.default
const { ElInputNumber, ElInput, ElSelect, ElOption } = require('element-plus')
async function render(value, lowerLimit, upperLimit, valueType = 'DECIMAL') {
  const app = createSSRApp({ render: () => h(component, { value, lowerLimit, upperLimit, valueType, unit: '℃', options: [] }) })
  for (const control of [ElInputNumber, ElInput, ElSelect, ElOption]) app.component(control.name, control)
  return await renderToString(app)
}
test('numeric corrections mark values outside either configured limit, including one-sided and zero limits', async () => {
  assert.match(await render(-0.1, '0', undefined), /低于下限，下限 0℃/)
  assert.match(await render(3.1, undefined, '3'), /高于上限，上限 3℃/)
  assert.match(await render(4, 0, 3), /class="numeric-reading is-out-of-range"/)
  for (const value of [0, 1, 3, undefined]) assert.doesNotMatch(await render(value, 0, 3), /is-out-of-range/)
  assert.match(await render(100, undefined, undefined), /未设上下限/)
  assert.doesNotMatch(await render('100', 0, 3, 'TEXT_STANDARD'), /is-out-of-range|高于上限/)
})
