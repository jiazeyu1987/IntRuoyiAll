const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const test = require('node:test')
const ts = require('typescript')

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
const loadResolver = (relativePath, startMarker, endMarker) => {
  const source = fs.readFileSync(path.resolve(__dirname, relativePath), 'utf8')
  const start = source.indexOf(startMarker)
  const end = source.indexOf(endMarker, start)
  assert.ok(start >= 0 && end > start)
  const compiled = ts.transpileModule(source.slice(start, end) + '\nreturn resolveErrorMessage', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  return Function('toChineseErrorMessage', compiled)(toChineseErrorMessage)
}
const frontline = loadResolver('../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue',
  'const GENERIC_FRONTLINE_ERROR_MESSAGES =', 'const showFrontlineError =')
const leader = loadResolver('../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue',
  'const resolveErrorMessage =', 'const normalizePositiveNumber =')
const message = '活跃订单汇总尚未同步，暂时无法读取订单。请联系管理员同步订单汇总后刷新。'

test('production and PQC initialization retain pending summary guidance in server error shapes', () => {
  for (const error of [
    { response: { data: { msg: message } } },
    { msg: message },
    new Error(message),
    { message: '系统异常', details: { msg: message } }
  ]) {
    assert.equal(frontline(error, '页面加载失败'), message)
  }
})

test('leader active pool retains pending summary guidance from response and Error', () => {
  for (const error of [
    { response: { data: { msg: message } } },
    { response: { data: { message } } },
    new Error(message)
  ]) {
    assert.equal(leader(error, '活跃订单加载失败'), message)
  }
})
