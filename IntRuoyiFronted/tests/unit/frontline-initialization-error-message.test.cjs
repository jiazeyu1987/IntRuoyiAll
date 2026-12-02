const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const test = require('node:test')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
const start = source.indexOf('const GENERIC_FRONTLINE_ERROR_MESSAGES =')
const end = source.indexOf('const showFrontlineError =', start)
assert.ok(start >= 0 && end > start)
const context = {}
vm.runInNewContext(ts.transpileModule(source.slice(start, end) +
  '\nglobalThis.resolve = resolveErrorMessage', {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText, context)

test('initialization system errors say loading failed; submission errors retain their context', () => {
  for (const error of [{ message: '系统异常' }, { response: { data: { msg: '操作失败，系统异常！' } } }]) {
    assert.match(context.resolve(error, '页面加载失败'), /^页面加载失败：后端返回系统异常/)
    assert.match(context.resolve(error), /^提交失败：后端返回系统异常/)
  }
  assert.equal(context.resolve(undefined, '页面加载失败'), '页面加载失败')
})

test('specific server guidance is preserved during loading', () => {
  assert.equal(context.resolve({ message: '系统异常', details: { msg: '工序快照缺失' } },
    '页面加载失败'), '工序快照缺失')
})

test('the mount error boundary uses loading context in both production and PQC', () => {
  const mounted = source.slice(source.indexOf('onMounted(async () => {'), source.indexOf('onUnmounted(() => {'))
  assert.match(mounted, /resolveErrorMessage\(error, '页面加载失败'\)/)
  assert.match(mounted, /deviceState\.lastError = loadErrorMessage/)
  assert.match(mounted, /showFrontlineError\(loadErrorMessage\)/)
})
