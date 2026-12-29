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
const loadMessages = (relativePath, imports = {}) => {
  const exports = {}
  const compiled = ts.transpileModule(fs.readFileSync(path.resolve(__dirname, relativePath), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  Function('require', 'exports', compiled)(id => imports[id], exports)
  return exports
}
const codes = loadMessages('../../src/config/axios/errorCode.ts')
const { toChineseErrorMessage } = loadMessages('../../src/utils/errorMessage.ts', {
  '../config/axios/errorCode': codes
})
const context = { toChineseErrorMessage }
vm.runInNewContext(ts.transpileModule(source.slice(start, end) +
  '\nglobalThis.resolve = resolveErrorMessage\nglobalThis.receiptError = productionReceiptErrorMessage', {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText, context)

test('报工异常和回执查询分开说明，不能把查无回执说成失败或允许重报', () => {
  const message = context.receiptError({ msg: '系统异常' }, { message: '尚未查到有效报工回执。' })
  assert.match(message, /待核实.*禁止重复提交.*系统处理报工时出现异常.*尚未查到有效报工回执。请点击“核对原报工”/)
  assert.match(message, /订单、工序和提交时间.*管理员/)
  assert.doesNotMatch(message, /系统未返回具体原因|报工失败|重新提交|。。/)
  assert.equal(message.split('组长').length, 2)
})

test('报工具体原因保留，查询服务异常不误称没有报工记录', () => {
  const message = context.receiptError({ msg: '报工状态已变化' }, { response: { data: { msg: '操作失败，系统异常！' } } })
  assert.match(message, /报工状态已变化.*系统查询报工记录时出现异常/)
  assert.doesNotMatch(message, /查无记录|尚未查到|重新提交/)
})

test('initialization system errors say loading failed; submission errors retain their context', () => {
  for (const error of [{ message: '系统异常' }, { response: { data: { msg: '操作失败，系统异常！' } } }]) {
    assert.match(context.resolve(error, '页面加载失败'), /^页面加载失败：系统未返回具体原因/)
    assert.match(context.resolve(error), /^提交失败：系统未返回具体原因/)
  }
  assert.equal(context.resolve(undefined, '页面加载失败'), '页面加载失败')
})

test('检验提示不输出项目内部编码或技术字段', () => {
  const message = context.resolve({ msg: 'PQC 检验结果不符合正式合同：PQC-4c518e1d-fe0a-4bbe-9d1f-48def82b1990.selectedEquipment' })
  assert.match(message, /检验器具.*核对检验设备/)
  assert.doesNotMatch(message, /PQC|selectedEquipment|4c518e1d/)
  assert.match(context.resolve({ msg: '系统异常' }, '报工未收到确认'), /报工未收到确认.*核对订单和工序/)
})

test('设备和检验任务校验提示给出处理办法，隐藏内部字段', () => {
  for (const [msg, expected] of [
    ['PQC 检验任务身份与提交上下文不一致：taskId=123', /重新选择订单和检验项目/],
    ['设备账号上下文不完整或不一致：deviceId=123', /核对当前登录账号和设备/],
    ['一线提交身份上下文缺少必填字段：employeeId=123', /重新选择订单、工序和员工/]
  ]) {
    const result = context.resolve({ response: { data: { msg } } })
    assert.match(result, expected)
    assert.doesNotMatch(result, /PQC|Id|123|上下文/)
  }
  const guidance = '检验项目“外观”的器具与检验规程不一致，请刷新后核对规程中的器具。'
  assert.equal(context.resolve({ msg: guidance }), guidance)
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
