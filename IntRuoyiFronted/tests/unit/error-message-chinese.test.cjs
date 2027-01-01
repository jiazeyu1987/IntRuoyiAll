const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const axios = require('axios')
const root = path.resolve(__dirname, '../..')
function load(file, imports = {}, globals = {}) {
  const module = { exports: {} }
  const source = fs.readFileSync(path.join(root, file), 'utf8').replace(/import\.meta\.env\.VITE_APP_TENANT_ENABLE/g, "'true'")
  const compiled = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  Function('require', 'module', 'exports', ...Object.keys(globals), compiled)(id => {
    assert.ok(Object.hasOwn(imports, id), `unexpected import ${id}`)
    return imports[id]
  }, module, module.exports, ...Object.values(globals))
  return module.exports
}
const codes = load('src/config/axios/errorCode.ts')
const messages = load('src/utils/errorMessage.ts', { '../config/axios/errorCode': codes })

test('PDF conversion errors identify font and server routing problems', () => {
  for (const [raw, expected] of [
    ['yudao.dcc.conversion.text-font is missing or unreadable', /中文字体未配置或无法读取/],
    ['正文转 PDF 失败：yudao.dcc.conversion.text-font is missing or unreadable', /中文字体未配置或无法读取/],
    ['yudao.dcc.conversion.text-font cannot be loaded as an embeddable TrueType font', /字体无法加载/],
    ['yudao.dcc.conversion.text-font has no glyph for U+4E00', /字体不支持字符 U\+4E00/],
    ['NoRouteToHostException: No route to host', /网络不可达/]
  ]) {
    assert.match(messages.toChineseErrorMessage(raw, 500), expected)
    const error = Object.assign(new Error(raw), { response: { status: 500, data: { msg: raw } } })
    messages.localizeRequestError(error)
    assert.match(error.message, expected)
    assert.equal(error.originalMessage, raw)
    assert.equal(error.originalResponseData.msg, raw)
  }
})

test('network, timeout, HTTP titles and numeric codes all have Chinese explanations', () => {
  for (const text of ['Network Error', 'Failed to fetch', 'Load failed', 'timeout of 30000ms exceeded',
    'ETIMEDOUT', 'Internal Server Error', 'Bad Gateway', 'Service Unavailable', '123456',
    'unexpected upstream failure', ...Object.keys(codes.default).filter(key => key !== 'default'),
    'Request failed with status code 500', 'HTTP 502', 'Invalid URL',
    "Failed to construct 'URL': Invalid URL", 'URI malformed']) {
    const translated = messages.toChineseErrorMessage(text)
    assert.match(translated, /[\u3400-\u9fff]/, text)
    assert.doesNotMatch(translated, /Network Error|status code|Internal Server Error/)
  }
  assert.match(messages.toChineseErrorMessage('500'), /服务器处理失败/)
  assert.match(messages.toChineseErrorMessage(500), /服务器处理失败/)
  assert.match(messages.toChineseErrorMessage('502'), /服务连接异常/)
  assert.match(messages.toChineseErrorMessage('504'), /服务响应超时/)
})

test('specific Chinese business guidance and original diagnostic fields survive localization', () => {
  const detail = '订单 WO-123 尚未完成 PQC，请先复核'
  assert.equal(messages.toChineseErrorMessage(detail, 500), detail)
  assert.match(messages.toChineseErrorMessage('transport failure', 'ECONNABORTED'), /请求超时/)
  assert.match(messages.toChineseErrorMessage('transport failure', 'ERR_NETWORK'), /网络连接异常/)
  assert.equal(messages.toChineseErrorMessage('canceled', 'ERR_CANCELED'), '请求已取消')
  assert.match(messages.toChineseErrorMessage('constructor'), /操作失败/)
  const error = new axios.AxiosError('Network Error', 'ERR_NETWORK')
  assert.equal(messages.localizeRequestError(error), error)
  assert.equal(error.code, 'ERR_NETWORK')
  assert.equal(error.originalMessage, 'Network Error')
  messages.localizeRequestError(error)
  assert.equal(error.originalMessage, 'Network Error')
})

test('pages reading response messages also receive Chinese while raw response remains available', () => {
  const data = { code: 500, msg: 'Internal Server Error', message: '500', details: { reason: 'DB_FAILURE' } }
  const error = new axios.AxiosError('Request failed with status code 500', 'ERR_BAD_RESPONSE', {}, {}, { status: 500, data })
  messages.localizeRequestError(error)
  assert.match(error.response.data.msg, /服务器处理失败/)
  assert.match(error.response.data.message, /服务器处理失败/)
  assert.equal(error.originalResponseData, data)
  assert.equal(data.msg, 'Internal Server Error')
  assert.equal(error.response.data.details, data.details)
  assert.equal(error.response.data.code, 500)
  const blob = new Blob(['Internal Server Error'], { type: 'text/plain' })
  const binaryError = new axios.AxiosError('Request failed with status code 500', 'ERR_BAD_RESPONSE', {}, {}, { status: 500, data: blob })
  messages.localizeRequestError(binaryError)
  assert.equal(binaryError.response.data, blob)
})

function serviceHarness() {
  let responseHandlers
  const notices = []
  const instance = { interceptors: { request: { use() {} }, response: { use(...handlers) { responseHandlers = handlers } } } }
  load('src/config/axios/service.ts', {
    '@/utils/serviceAvailability': { isServiceUnavailable: () => false },
    '@/utils/errorMessage': messages,
    axios: { ...axios, default: { create: () => instance } },
    'element-plus': { ElMessage: { error: value => notices.push(value) }, ElNotification: { error: value => notices.push(value) } },
    qs: {}, '@/config/axios/config': { config: { result_code: 200 } },
    '@/utils/sessionExit': { sessionExit: { active: false, pending: false } },
    '@/utils/auth': { getAuthSessionId: () => 'error-message-test' }, './errorCode': codes,
    '@/hooks/web/useCache': {}, '@/utils/encrypt': { ApiEncrypt: { getEncryptHeader: () => 'encrypt' } }
  }, { useI18n: () => ({ t: key => key }), console: { log() {}, error() {} } })
  return { responseHandlers, notices }
}

test('conversion business failures reject with specific toast and inline text while retaining diagnostics', async () => {
  for (const [raw, expected] of [
    ['正文转 PDF 失败：yudao.dcc.conversion.text-font has no glyph for U+1F9EA', /字体不支持字符 U\+1F9EA/],
    ['正文转 PDF 失败：java.net.NoRouteToHostException: No route to host', /网络不可达/],
    ['yudao.dcc.conversion.text-font is missing or unreadable', /中文字体未配置或无法读取/],
    ['yudao.dcc.conversion.text-font cannot be loaded as an embeddable TrueType font', /字体无法加载/]
  ]) {
    for (const ignoreErrorMessage of [false, true]) {
      const h = serviceHarness()
      const data = { code: 1080000179, msg: raw, data: null }
      const before = JSON.stringify(data)
      let displayed
      await assert.rejects(h.responseHandlers[0]({ data, config: { ignoreErrorMessage }, headers: {} }), error => {
        assert.match(error.message, expected)
        assert.doesNotMatch(error.message, /错误信息无法直接识别/)
        assert.equal(error.originalMessage, raw)
        assert.equal(error.code, 1080000179)
        assert.equal(messages.toChineseErrorMessage(error.message), error.message)
        displayed = error.message
        return true
      })
      assert.equal(JSON.stringify(data), before)
      assert.deepEqual(h.notices, ignoreErrorMessage ? [] : [{ title: displayed }])
    }
  }
})

test('network errors use a short toast and retain detailed Chinese guidance for inline callers', async () => {
  for (const ignoreErrorMessage of [false, true]) {
    const h = serviceHarness()
    const error = new axios.AxiosError('Network Error', 'ERR_NETWORK', { ignoreErrorMessage })
    await assert.rejects(h.responseHandlers[1](error), caught => {
      assert.equal(caught, error)
      assert.equal(caught.message, '网络连接异常，未收到服务响应，请检查网络或联系管理员')
      assert.equal(caught.originalMessage, 'Network Error')
      return true
    })
    assert.deepEqual(h.notices, ignoreErrorMessage ? [] : ['网络连接异常'])
  }
})

test('business failure preserves its code, structured details and original response', async () => {
  const h = serviceHarness()
  const data = { code: 500, msg: 'Internal Server Error', data: { backendErrorCode: 'DB_FAILURE' } }
  await assert.rejects(h.responseHandlers[0]({ data, config: { ignoreErrorMessage: true }, headers: {} }), error => {
    assert.match(error.message, /服务器处理失败/)
    assert.equal(error.code, 500)
    assert.equal(error.originalMessage, data.msg)
    assert.equal(error.details, data.data)
    assert.equal(error.backendErrorCode, 'DB_FAILURE')
    return true
  })
  assert.deepEqual(h.notices, [])
})

test('frontline inline resolver translates raw network and server response messages', () => {
  const panel = fs.readFileSync(path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'), 'utf8')
  const start = panel.indexOf('const GENERIC_FRONTLINE_ERROR_MESSAGES =')
  const end = panel.indexOf('const showFrontlineError =', start)
  const compiled = ts.transpileModule(panel.slice(start, end) + '\nreturn resolveErrorMessage', {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  const resolve = Function('toChineseErrorMessage', compiled)(messages.toChineseErrorMessage)
  assert.match(resolve(new Error('Network Error')), /网络连接异常/)
  assert.match(resolve({ response: { data: { msg: 'Internal Server Error' } } }), /服务器处理失败/)
  assert.equal(resolve({ details: { msg: '工序快照缺失' } }), '工序快照缺失')
})

function errorResolvers(file, names) {
  const source = fs.readFileSync(path.join(root, file), 'utf8')
  const script = source.match(/<script[^>]*>([\s\S]*?)<\/script>/)?.[1] ?? source
  const ast = ts.createSourceFile('resolver.ts', script, ts.ScriptTarget.Latest, true)
  const selected = ast.statements.filter(s => ts.isVariableStatement(s) &&
    s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
  assert.equal(selected.length, names.length)
  const compiled = ts.transpileModule(selected.map(s => s.getText(ast).replace(/^export\s+/, '')).join('\n') +
    `\nreturn { ${names.join(', ')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return Function('toChineseErrorMessage', compiled)(messages.toChineseErrorMessage)
}

test('login retains account guidance and translates other raw service failures', () => {
  const { resolveLoginErrorMessage: resolve } = errorResolvers('src/views/Login/components/useLogin.ts', ['resolveLoginErrorMessage'])
  assert.match(resolve({ response: { status: 500, data: { msg: 'Internal Server Error' } } }), /服务器处理失败/)
  assert.match(resolve(new Error('Failed to fetch')), /网络连接异常/)
  assert.match(resolve({ response: { status: 403 } }), /没有访问此页面的权限/)
  assert.match(resolve(new Error('TENANT_NOT_FOUND'), 'tenant'), /核对租户名称/)
})

test('office reader errors explain failure in Chinese and retain diagnostic identifiers', () => {
  const resolvers = errorResolvers('src/views/dcc/controlled-file/view/OnlyOfficeReadOnlyViewer.vue',
    ['resolveOnlyOfficeErrorMessage', 'resolveOnlyOfficeDocumentErrorMessage'])
  assert.match(resolvers.resolveOnlyOfficeErrorMessage(new Error('Failed to fetch')), /网络连接异常/)
  const detail = resolvers.resolveOnlyOfficeDocumentErrorMessage({ data: { errorCode: -4, errorDescription: 'Download failed' } })
  assert.match(detail, /文档加载失败/)
  assert.match(detail, /错误码 -4/)
  assert.doesNotMatch(detail, /Download failed/)
  assert.match(messages.toChineseErrorMessage('Invalid PDF structure.'), /文件结构损坏/)
  assert.match(messages.toChineseErrorMessage('Incorrect Password'), /文件密码错误/)
})

test('showroom errors show Chinese explanation before a diagnostic code', () => {
  const { formatShowroomStructuredError: format } = load('src/views/showroom-admin/shared/structuredError.ts', {
    '@/utils/errorMessage': messages
  })
  const error = Object.assign(new Error('ASSET_NOT_READY'), { details: { backendErrorCode: 'ASSET_NOT_READY', fileId: 17 } })
  const result = format(error, '生成讲解')
  assert.match(result.split('\n')[0], /生成讲解失败：操作失败/)
  assert.match(result, /错误编号：ASSET_NOT_READY/)
  assert.match(result, /文件编号=17/)
  assert.doesNotMatch(result, /fileId=/)
  assert.equal(error.message, 'ASSET_NOT_READY')
})

function vueBindings(file, names, scope) {
  const source = fs.readFileSync(path.join(root, file), 'utf8')
  const script = source.match(/<script[^>]*>([\s\S]*?)<\/script>/)[1]
  const ast = ts.createSourceFile('component.ts', script, ts.ScriptTarget.Latest, true)
  const selected = ast.statements.filter(s =>
    (ts.isFunctionDeclaration(s) && names.includes(s.name?.text)) ||
    (ts.isVariableStatement(s) && s.declarationList.declarations.some(d => names.includes(d.name.getText(ast)))))
  assert.equal(selected.length, names.length)
  const compiled = ts.transpileModule(selected.map(s => s.getText(ast)).join('\n') +
    `\nreturn { ${names.join(', ')} }`, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  return Function('toChineseErrorMessage', 'toChineseUploadErrorMessage', 'businessDisplayText', ...Object.keys(scope), compiled)(
    messages.toChineseErrorMessage, messages.toChineseUploadErrorMessage, messages.businessDisplayText, ...Object.values(scope))
}

for (const kind of ['write', 'mindmap']) {
  test(`${kind} stream business errors show Chinese and stop; successful content is preserved`, async () => {
    const notices = [], controller = { value: undefined }, running = { value: false }, content = { value: '' }
    let callbacks
    const api = options => { callbacks = options }
    const scope = {
      AbortController, console: { error() {} }, message: { alert: text => notices.push(text) }, nextTick: async () => {},
      rightRef: { value: undefined }, isStart: { value: false }, isEnd: { value: false },
      abortController: controller, ctrl: controller, isWriting: running, isGenerating: running,
      writeResult: content, generatedContent: content,
      WriteApi: { writeStream: api }, AiMindMapApi: { generateMindMap: api }
    }
    const { submit } = vueBindings(`src/views/ai/${kind}/index/index.vue`, ['stopStream', 'submit'], scope)
    for (const payload of [{ code: 500, msg: 'Internal Server Error' }, { code: 500 }]) {
      submit({})
      await callbacks.onMessage({ data: JSON.stringify(payload) })
      assert.match(notices.at(-1), /服务器处理失败/)
      assert.doesNotMatch(notices.at(-1), /Internal Server Error|undefined/)
      assert.equal(running.value, false)
      assert.equal(controller.value.signal.aborted, true)
    }
    submit({})
    await callbacks.onMessage({ data: JSON.stringify({ code: 0, data: 'hello 中文结果' }) })
    assert.equal(content.value, 'hello 中文结果')
    assert.equal(running.value, true)
    const original = new Error('Failed to fetch')
    assert.throws(() => callbacks.onError(original), error => error === original)
    assert.equal(controller.value.signal.aborted, true)
  })
}

test('both parser pages localize native failures in inline alerts and clear busy state', async () => {
  for (const kind of ['simple-common-parser', 'simple-pqc-parser']) {
    const notices = [], error = { value: '' }, busy = { value: false }
    const { run } = vueBindings(`src/views/form-center/${kind}/index.vue`, ['run'], {
      error, busy, busyText: { value: '' }, message: { error: text => notices.push(text) }
    })
    await run(async () => { throw new Error('Failed to fetch') })
    assert.match(error.value, /网络连接异常/)
    assert.equal(notices.at(-1), error.value)
    assert.equal(busy.value, false)
    await run(async () => { throw new Error('工序 PQC-12 尚未完成') })
    assert.equal(error.value, '工序 PQC-12 尚未完成')
    await run(async () => {})
    assert.equal(error.value, '')
  }
})

test('local business file read errors show Chinese and never emit a successful import', async () => {
  const fileError = { value: '' }, events = []
  const { importFile } = vueBindings('src/components/BusinessData/BusinessJsonInput.vue', ['importFile'], {
    fileError, emit: (...args) => events.push(args)
  })
  const input = { value: 'selected.json', files: [{ text: async () => { throw new DOMException('The requested file could not be read', 'NotReadableError') } }] }
  await importFile({ target: input })
  assert.match(fileError.value, /资料导入失败：操作失败/)
  assert.doesNotMatch(fileError.value, /requested file|NotReadableError/)
  assert.equal(input.value, '')
  assert.deepEqual(events, [['update:modelValue', '']])
})

test('history and release table cells render Chinese failures, preserve raw rows and leave success empty', async () => {
  const vue = require('vue'), { renderToString } = require('vue/server-renderer')
  const files = [
    ...['write', 'mindmap', 'image', 'music'].map(kind => `src/views/ai/${kind}/manager/index.vue`),
    'src/views/dcc/controlled-file/workflow/WorkflowDistributionPanel.vue',
    'src/views/mes/pro/edhr-batch/BatchExecutionDetailPage.vue',
    'src/views/mes/pro/edhr/form-trace/FormTraceReleaseTab.vue',
    'src/views/mes/pro/edhr-release/ReleasePage.vue', 'src/views/form-center/effect/index.vue',
    'src/views/mdm/product/index.vue', 'src/views/dcc/controlled-file/browser/index.vue',
    'src/views/dcc/controlled-file/basic-data/components/ProjectCodeTabPanel.vue',
    'src/views/infra/runtime-control/components/OpsProbeStatusPanel.vue',
    'src/views/mes/pro/production-release/components/ReleaseTaskNotificationEntry.vue',
    'src/views/dcc/controlled-file/publication-followup/index.vue',
    'src/views/mes/pro/handoff/ActiveOrderHandoffPanel.vue',
    'src/views/pay/demo/withdraw/index.vue'
  ]
  for (const file of files) {
    const source = fs.readFileSync(path.join(root, file), 'utf8')
    const column = source.match(/<el-table-column\b[^>]*\bprop="(errorMessage|failureReason|lastErrorSummary|transferErrorMsg|error)"[^>]*>[\s\S]*?<\/el-table-column>/)
    assert.ok(column, file)
    const cell = column[0].match(/<template #default="\{ row \}">([\s\S]*?)<\/template>/)[1]
    const render = vue.compile(`<span>${cell}</span>`)
    for (const reason of ['Network Error', '500', '具体业务原因 PQC-12', '']) {
      const row = { [column[1]]: reason }
      const html = await renderToString(vue.createSSRApp({ setup: () => ({ row, toChineseErrorMessage: messages.toChineseErrorMessage }), render }))
      if (reason === 'Network Error') assert.match(html, /网络连接异常/, file)
      if (reason === '500') assert.match(html, /服务器处理失败/, file)
      if (reason === '具体业务原因 PQC-12') assert.match(html, /具体业务原因 PQC-12/, file)
      if (!reason) assert.doesNotMatch(html, /失败|异常/, file)
      assert.equal(row[column[1]], reason)
    }
  }
})

test('batch import dialogs translate only reason columns and preserve identifiers and raw results', () => {
  const dialogs = []
  const api = load('src/utils/importResult.ts', {
    vue: require('vue'),
    'element-plus': { ElMessageBox: { alert: vnode => dialogs.push(vnode.props.result) } },
    '@/components/ImportResultContent/ImportResultContent.vue': { default: {} },
    '@/utils/errorMessage': messages
  })
  const failures = { 'USER-500': '500', 'Network Error': 'Network Error', 'ITEM-1': '物料已停用，请核对' }
  api.showRecordImportResult({ entity: '编码', created: ['CREATED-500'], updated: ['UPDATED-1'], failures })
  const result = dialogs.at(-1)
  assert.match(result.title, /部分记录导入失败/)
  assert.match(result.summary, /失败 3 条/)
  const rows = result.sections[0].rows
  assert.deepEqual(rows.map(row => row[0]), Object.keys(failures))
  assert.match(rows[0][1], /服务器处理失败/)
  assert.match(rows[1][1], /网络连接异常/)
  assert.equal(rows[2][1], failures['ITEM-1'])
  assert.equal(failures['USER-500'], '500')
  assert.deepEqual(result.sections[1].rows, [['CREATED-500']])
  const section = { title: '未设置负责人的部门', columns: ['部门', '原因'], rows: [['DEPT-1', 'Forbidden']] }
  api.showImportResult({ title: '导入结果', summary: '已完成', stats: [], sections: [section] })
  assert.match(dialogs.at(-1).sections[0].rows[0][1], /没有权限/)
  assert.equal(section.rows[0][1], 'Forbidden')
})

test('all seven material upload callbacks translate business failures before adding Chinese prefixes', () => {
  const files = [
    'src/views/mp/material/components/UploadFile.vue', 'src/views/mp/material/components/UploadVideo.vue',
    'src/views/mp/draft/components/CoverSelect.vue',
    ...['Image', 'Voice', 'Video', 'Music'].map(type => `src/views/mp/components/wx-reply/components/Tab${type}.vue`)
  ]
  for (const file of files) {
    const errors = [], events = []
    const { onUploadSuccess } = vueBindings(file, ['onUploadSuccess'], {
      message: { error: text => errors.push(text), alertError: text => errors.push(text) },
      emit: (...args) => events.push(args), selectMaterial: (...args) => events.push(args)
    })
    const response = { code: 500, msg: 'Internal Server Error' }
    assert.equal(onUploadSuccess(response), false, file)
    assert.match(errors[0], /上传出错：.*服务器处理失败/, file)
    assert.doesNotMatch(errors[0], /Internal Server Error/, file)
    assert.deepEqual(events, [], file)
    assert.equal(response.msg, 'Internal Server Error')
  }
})

test('direct browser upload errors show parsed Chinese reasons without exposing JSON or mutating errors', () => {
  for (const file of ['src/views/mp/material/components/UploadFile.vue', 'src/views/mp/material/components/UploadVideo.vue', 'src/views/mp/draft/components/CoverSelect.vue']) {
    const errors = []
    const { onUploadError } = vueBindings(file, ['onUploadError'], { message: { error: text => errors.push(text) } })
    for (const [raw, expected] of [
      ['Network Error', /网络连接异常/], ['unexpected upstream failure', /服务器处理失败/],
      ['{"msg":"上传权限不足，请联系管理员"}', /上传权限不足/], ['{"code":500}', /服务器处理失败/],
      ['{"msg":"Bad Gateway"}', /服务连接异常/], ['{invalid-json', /错误信息格式无效/]
    ]) {
      const error = Object.assign(new Error(raw), { status: 500 })
      onUploadError(error)
      assert.match(errors.at(-1), expected, file)
      assert.doesNotMatch(errors.at(-1), /[{}]|Network Error|Bad Gateway|upstream/)
      assert.equal(error.message, raw)
      assert.equal(error.status, 500)
    }
  }
})

test('NAS file failure reasons retain priority and raw diagnostics while empty rows stay empty', () => {
  const { resolveNasControlAuditFileReason: resolve } = vueBindings('src/views/system/nas/index.vue', ['resolveNasControlAuditFileReason'], {})
  assert.equal(resolve({}), '-')
  for (const field of ['originalPathSyncError', 'archiveError', 'localWriteError', 'classificationReason']) {
    const row = { [field]: 'Network Error' }
    assert.match(resolve(row), /网络连接异常/)
    assert.equal(row[field], 'Network Error')
  }
  assert.equal(resolve({ originalPathSyncError: '原路径冲突 NAS-12', archiveError: 'Network Error' }), '原路径冲突 NAS-12')
})

test('ERP failure retry displays Chinese failure and preserves successful outcome and busy cleanup', async () => {
  for (const status of ['FAILED', 'SUCCESS']) {
    const notices = [], busy = { value: false }
    let loads = 0
    const outcome = { status, reason: status === 'FAILED' ? '500' : '成功同步 1 条记录' }
    const { retry } = vueBindings('src/views/erp/sync/FailureRetryPanel.vue', ['retry'], {
      busy, props: { runId: 1, failureId: 2 }, retryFailure: async () => outcome,
      load: async () => { loads++ }, ElMessage: { error: text => notices.push(text), success: text => notices.push(text) }
    })
    await retry()
    if (status === 'FAILED') assert.match(notices[0], /服务器处理失败/)
    else assert.equal(notices[0], '成功更新 1 条记录')
    assert.equal(busy.value, false)
    assert.equal(loads, 1)
    assert.equal(outcome.reason, status === 'FAILED' ? '500' : '成功同步 1 条记录')
  }
})


test('audit, refund and timeline failure descriptions render Chinese without changing records', async () => {
  const vue = require('vue'), { renderToString } = require('vue/server-renderer')
  const cases = [
    ['src/views/mes/pro/edhr/OperationAuditPage.vue', 'detail', 'failureMessage'],
    ['src/views/mes/pro/edhr/components/OperationAuditListPane.vue', 'detail', 'failureMessage'],
    ['src/views/pay/refund/RefundDetail.vue', 'refundDetail', 'channelErrorMsg'],
    ['src/views/dcc/controlled-file/shared/PublicationFollowupTimeline.vue', 'event', 'errorSummary'],
    ['src/views/dcc/controlled-file/detail/ControlledDetailDistributionPanel.vue', 'row', 'errorMessage']
  ]
  for (const [file, name, field] of cases) {
    const source = fs.readFileSync(path.join(root, file), 'utf8')
    const expressions = [...source.matchAll(/{{([^]*?)}}/g)].map(match => match[1])
    const expression = expressions.find(value => value.includes('toChineseErrorMessage(' + name + '.' + field + ')'))
    assert.ok(expression, file)
    const render = vue.compile('<span>{{' + expression + '}}</span>')
    for (const reason of ['Network Error', '500', '业务条件未满足 PQC-12', '']) {
      const record = { [field]: reason }
      const html = await renderToString(vue.createSSRApp({ setup: () => ({ [name]: record, toChineseErrorMessage: messages.toChineseErrorMessage }), render }))
      if (reason === 'Network Error') assert.match(html, /网络连接异常/, file)
      if (reason === '500') assert.match(html, /服务器处理失败/, file)
      if (reason.includes('业务')) assert.match(html, /业务条件未满足 PQC-12/, file)
      if (!reason && field !== 'errorSummary') assert.doesNotMatch(html, /失败|异常/, file)
      assert.equal(record[field], reason)
    }
  }
})

test('batch record and runtime error resolvers localize native errors before Chinese prefixes', () => {
  for (const [file, name] of [
    ['src/views/mes/pro/batchrecordformlist/index.vue', 'resolveErrorMessage'],
    ['src/views/mes/pro/batchrecordformlist/BatchRecordVersionReviewDialog.vue', 'errorText'],
    ['src/views/infra/runtime-control/index.vue', 'errorMessage']
  ]) {
    const resolve = vueBindings(file, [name], {})[name]
    const cause = new Error('Network Error')
    assert.match(resolve(cause, '请求失败'), /网络连接异常/)
    assert.equal(cause.message, 'Network Error')
    assert.match(resolve('500', '请求失败'), /服务器处理失败/)
    assert.equal(resolve('工单 WO-500 已关闭', '请求失败'), '工单 WO-500 已关闭')
    if (name !== 'errorMessage') {
      assert.match(resolve({ response: { data: { msg: 'Bad Gateway' } } }, '请求失败'), /服务连接异常/)
      assert.match(resolve({ msg: '500' }, '请求失败'), /服务器处理失败/)
    }
  }
})

test('native preview failures keep failure state and translate PDF and file reader errors', () => {
  const error = { value: '' }, ready = { value: true }, busy = { value: true }
  const { fail } = vueBindings('src/views/dcc/controlled-file/controlled-upload/ControlledUploadPreview.vue', ['fail'], { error, ready, busy })
  for (const [raw, expected] of [['Invalid PDF structure.', /PDF 文件结构损坏/], ['Failed to fetch', /网络连接异常/], ['The requested file could not be read', /错误信息无法直接识别/]]) {
    ready.value = true; busy.value = true
    const cause = new Error(raw)
    fail(cause)
    assert.match(error.value, /正文预览失败：/)
    assert.match(error.value, expected)
    assert.equal(ready.value, false)
    assert.equal(busy.value, false)
    assert.equal(cause.message, raw)
  }
})

test('native PDF search failure shows Chinese and releases the searching state', async () => {
  const status = { value: '' }, searching = { value: false }, cause = new Error('Failed to fetch')
  // The actual function owns and increments searchSequence; supply it in the same lexical scope.
  const file = 'src/views/dcc/controlled-file/controlled-upload/ControlledUploadPreview.vue'
  const source = fs.readFileSync(path.join(root, file), 'utf8')
  const script = source.match(/<script[^>]*>([^]*?)<\/script>/)[1]
  const ast = ts.createSourceFile('preview.ts', script, ts.ScriptTarget.Latest, true)
  const statement = ast.statements.find(s => ts.isVariableStatement(s) && s.declarationList.declarations.some(d => d.name.getText(ast) === 'search'))
  const code = ts.transpileModule('let searchSequence = 0;\n' + statement.getText(ast) + '; return search', { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
  const scope = { toChineseErrorMessage: messages.toChineseErrorMessage, ready: { value: true }, query: { value: 'text' }, searching, searchStatus: status, matches: { value: [] }, pageCount: { value: 1 }, kind: { value: 'pdf' }, pdf: { getPage: async () => { throw cause } } }
  const search = Function(...Object.keys(scope), code)(...Object.values(scope))
  await search()
  assert.match(status.value, /正文搜索失败：网络连接异常/)
  assert.equal(searching.value, false)
  assert.equal(cause.message, 'Failed to fetch')
})


test('ERP automatic sync failures translate only failed runs and preserve raw run facts', () => {
  const file = 'src/views/erp/sync/config/components/TableAutoSyncSetting.vue'
  const { resolveFailureReason, resolveErrorMessage } = vueBindings(file, ['resolveFailureReason', 'resolveErrorMessage'], {})
  for (const [reason, expected] of [['500', /服务器处理失败/], ['Network Error', /网络连接异常/], ['具体同步条件 ERP-1', /具体更新条件 ERP-1/]]) {
    const run = { status: 30, failureMessage: reason }
    assert.match(resolveFailureReason(run), expected)
    assert.equal(run.failureMessage, reason)
  }
  for (const status of [10, 20, 40]) assert.equal(resolveFailureReason({ status, failureMessage: '500' }), '-')
  assert.equal(resolveFailureReason({ status: 30, failureMessage: '' }), '-')
  assert.equal(resolveFailureReason(), '-')
  assert.match(resolveErrorMessage(new Error('Network Error'), '请求失败'), /网络连接异常/)
  assert.match(resolveErrorMessage({ response: { data: { msg: '500' } } }, '请求失败'), /服务器处理失败/)
})

test('NAS run once displays failed response in Chinese, releases busy state and never announces success', async () => {
  const running = { value: false }, failures = [], successes = []
  const result = { status: 'FAILED', failureMessage: 'Network Error' }
  const { handleRunOnce } = vueBindings('src/views/Profile/components/ProfileNasTableAutoSyncSetting.vue', ['handleRunOnce'], {
    running, ErpNasTableSyncApi: { runOnce: async () => result },
    ElMessage: { error: text => failures.push(text), success: text => successes.push(text) }
  })
  await handleRunOnce()
  assert.match(failures[0], /网络连接异常/)
  assert.equal(result.failureMessage, 'Network Error')
  assert.deepEqual(successes, [])
  assert.equal(running.value, false)
})

test('both finance assistant pages translate native URL and status failures without requesting tickets', async () => {
  for (const [kind, apiName] of [['invoice-voucher-print', 'getInvoiceVoucherPrintAssistantStatus'], ['fenbeitong-voucher', 'getFenbeitongAssistantStatus']]) {
    const errorMessage = { value: '' }, loading = { value: false }, assistantBaseUrl = { value: '' }, assistantAccessUrl = { value: '' }
    let tickets = 0
    let status = { running: true, publicUrl: 'invalid-url' }
    const { loadAssistantEntry } = vueBindings('src/views/erp/finance/' + kind + '/index.vue', ['applyPublicUrl', 'loadAssistantEntry'], {
      URL, errorMessage, loading, assistantBaseUrl, assistantAccessUrl, assistantNeedsLaunch: { value: false }, assistantStatusMessage: { value: '' },
      [apiName]: async () => status, openAssistant: async () => { tickets++ }
    })
    await loadAssistantEntry()
    assert.match(errorMessage.value, /地址格式无效/)
    assert.equal(loading.value, false)
    assert.equal(assistantAccessUrl.value, '')
    assert.equal(tickets, 0)
    status = { running: false, launchable: false, publicUrl: 'https://example.test/', message: '500' }
    await loadAssistantEntry()
    assert.match(errorMessage.value, /服务器处理失败/)
    assert.equal(status.message, '500')
    assert.equal(tickets, 0)
  }
})

test('certificate export terminal failures display Chinese without downloading or retrying generation', async () => {
  const file = 'src/views/dcc/registration-certificate/index/ExcelExportButton.vue'
  const { reason } = vueBindings(file, ['reason'], {})
  assert.match(reason(new URIError('URI malformed')), /文件名或地址编码无效/)
  const error = { value: '' }, busy = { value: false }, status = { value: undefined }
  let downloads = 0
  const result = { state: 'FAILED', reason: '500' }
  const { retry } = vueBindings(file, ['retry'], {
    preview: { value: { requestId: 'EXPORT-500' } }, busy, error, status, terminal: { value: true },
    getExcelExportStatus: async () => result, receive: async () => { downloads++ }
  })
  await retry()
  assert.match(error.value, /服务器处理失败/)
  assert.equal(result.reason, '500')
  assert.equal(busy.value, false)
  assert.equal(downloads, 0)
})

test('access logs explain failures in Chinese and preserve successful results, codes and raw response', async () => {
  const vue = require('vue'), { renderToString } = require('vue/server-renderer')
  for (const [file, name, needle] of [
    ['src/views/infra/apiAccessLog/index.vue', 'scope', 'scope.row.resultCode === 0'],
    ['src/views/infra/apiAccessLog/ApiAccessLogDetail.vue', 'detailData', 'toChineseErrorMessage(detailData.resultMsg']
  ]) {
    const source = fs.readFileSync(path.join(root, file), 'utf8')
    const expression = [...source.matchAll(/{{([^]*?)}}/g)].map(match => match[1]).find(text => text.includes(needle))
    assert.ok(expression, file)
    const render = vue.compile('<span>{{' + expression + '}}</span>')
    for (const code of [500, 0]) {
      const row = { resultCode: code, resultMsg: code ? 'Internal Server Error' : 'Success', responseBody: 'raw diagnostics' }
      const html = await renderToString(vue.createSSRApp({ setup: () => ({ [name]: name === 'scope' ? { row } : row, toChineseErrorMessage: messages.toChineseErrorMessage }), render }))
      if (code) assert.match(html, /服务器处理失败/)
      else if (name === 'scope') assert.match(html, /成功/)
      assert.equal(row.resultCode, code)
      assert.equal(row.resultMsg, code ? 'Internal Server Error' : 'Success')
      assert.equal(row.responseBody, 'raw diagnostics')
    }
  }
})

test('mall withdrawal failure text translates service messages and preserves payment facts', async () => {
  const vue = require('vue'), { renderToString } = require('vue/server-renderer')
  const source = fs.readFileSync(path.join(root, 'src/views/mall/trade/brokerage/withdraw/index.vue'), 'utf8')
  const expression = [...source.matchAll(/{{([^]*?)}}/g)].map(match => match[1]).find(value => value.includes('toChineseErrorMessage(scope.row.transferErrorMsg)'))
  assert.ok(expression)
  const row = { transferErrorMsg: 'Bad Gateway' }
  const html = await renderToString(vue.createSSRApp({ setup: () => ({ scope: { row }, toChineseErrorMessage: messages.toChineseErrorMessage }), render: vue.compile('<span>{{' + expression + '}}</span>') }))
  assert.match(html, /服务连接异常/)
  assert.equal(row.transferErrorMsg, 'Bad Gateway')
})


test('mixed Chinese error descriptions translate known English fragments without losing business identifiers', () => {
  for (const [raw, expected] of [
    ['工单 WO-500 保存失败：Network Error', /工单 WO-500 保存失败：网络连接异常/],
    ['导出失败：Request failed with status code 500；请求 EXPORT-500', /导出失败：服务器处理失败.*请求 EXPORT-500/],
    ['读取失败：timeout of 30000ms exceeded', /读取失败：请求超时/],
    ['校验失败：Bad Gateway；原编号 FILE-502', /校验失败：服务连接异常.*FILE-502/],
    ['启动失败：Invalid URL', /启动失败：地址格式无效/]
  ]) {
    assert.match(messages.toChineseErrorMessage(raw), expected)
    const original = new Error(raw)
    messages.localizeRequestError(original)
    assert.match(original.message, expected)
    assert.equal(original.originalMessage, raw)
    assert.equal(messages.toChineseErrorMessage(original.message), original.message)
  }
  const business = '工单 WO-500 的字段 HTTP_STATUS 与错误编号 500、ERP-HTTP500 必须保留'
  assert.equal(messages.toChineseErrorMessage(business), business)
})

test('download JSON parse failures show Chinese while retaining original response and parse cause', async () => {
  const h = serviceHarness()
  const response = { data: new Blob(['{invalid-json'], { type: 'application/json' }), config: { responseType: 'blob', ignoreErrorMessage: true }, headers: {} }
  await assert.rejects(h.responseHandlers[0](response), error => {
    assert.match(error.message, /下载错误信息格式无效/)
    assert.equal(error.response, response)
    assert.ok(error.cause instanceof SyntaxError)
    return true
  })
  assert.equal(await response.data.text(), '{invalid-json')
  assert.deepEqual(h.notices, [])
  const attachment = { data: new Blob(['{literal attachment'], { type: 'application/json' }), config: { responseType: 'blob' }, headers: { 'content-disposition': 'attachment; filename=data.json', 'content-type': 'application/json' } }
  assert.equal(await h.responseHandlers[0](attachment), attachment.data)
  const denied = { data: new Blob([JSON.stringify({ code: 500, msg: 'Internal Server Error' })], { type: 'application/json' }), config: { responseType: 'blob', ignoreErrorMessage: true }, headers: {} }
  await assert.rejects(h.responseHandlers[0](denied), error => {
    assert.match(error.message, /服务器处理失败/)
    assert.equal(error.code, 500)
    assert.equal(error.originalMessage, 'Internal Server Error')
    return true
  })
})

test('precheck, import, NAS and document blocker descriptions render Chinese and preserve their source text', async () => {
  const vue = require('vue'), { renderToString } = require('vue/server-renderer')
  const cases = [
    ['src/views/system/config-package/index.vue', 'error', 'error'],
    ['src/views/system/role/EdhrPermissionTransfer.vue', 'error', 'error'],
    ['src/views/system/nas/components/NasPermissionRestorePanel.vue', 'blocker', 'blocker.message'],
    ['src/views/system/nas/index.vue', 'item', 'item.reason'],
    ['src/views/dcc/controlled-file/upload/index.vue', 'blocker', 'blocker.message'],
    ['src/views/showroom-admin/version-center/RepublishConfirmDialog.vue', 'blocker', 'blocker.message'],
    ['src/views/form-center/parser/components/ParserIssueList.vue', 'issue', 'issue.message'],
    ['src/views/infra/runtime-control/components/OpsLogDiskRiskPanel.vue', 'props', 'props.capacity.disk.reason']
  ]
  for (const [file, name, target] of cases) {
    const source = fs.readFileSync(path.join(root, file), 'utf8')
    const expression = [...source.matchAll(/{{([^]*?)}}/g)].map(match => match[1]).find(text => text.includes('toChineseErrorMessage(' + target + ')'))
    assert.ok(expression, file)
    const render = vue.compile('<span>{{' + expression + '}}</span>')
    for (const reason of ['500', 'Network Error', '业务条件未满足 ITEM-500']) {
      const value = name === 'error' ? reason : name === 'props' ? { capacity: { disk: { reason } } } : { message: reason, reason }
      const raw = JSON.stringify(value)
      const html = await renderToString(vue.createSSRApp({ setup: () => ({ [name]: value, toChineseErrorMessage: messages.toChineseErrorMessage }), render }))
      if (reason === '500') assert.match(html, /服务器处理失败/, file)
      if (reason === 'Network Error') assert.match(html, /网络连接异常/, file)
      if (reason.includes('业务')) assert.match(html, /业务条件未满足 ITEM-500/, file)
      assert.equal(JSON.stringify(value), raw)
    }
  }
})

test('runtime risk explanations and version blocker scopes use Chinese labels while preserving inputs', () => {
  const shared = load('src/views/infra/runtime-control/components/shared.ts', {
    '@/utils/errorMessage': messages, '@/utils/formatTime': {}
  })
  const reasons = ['Network Error', '500', '磁盘剩余空间不足 DIR-500']
  assert.match(shared.joinReasons(reasons), /网络连接异常.*服务器处理失败.*DIR-500/)
  assert.deepEqual(reasons, ['Network Error', '500', '磁盘剩余空间不足 DIR-500'])
  assert.equal(shared.joinReasons([]), '-')
  assert.equal(shared.joinReasons(undefined), '-')
  assert.deepEqual(['local', 'test', 'prod'].map(shared.environmentText), ['本地环境', '测试环境', '生产环境'])
  const { blockerScopeLabels } = vueBindings('src/views/showroom-admin/version-center/RepublishConfirmDialog.vue', ['blockerScopeLabels'], {})
  assert.deepEqual(blockerScopeLabels, { SELECTED_VERSION: '所选版本', CURRENT_CONTENT: '当前内容', CURRENT_RELEASE: '当前发布', GLOBAL_RELEASE: '全局发布' })
})

test('AI workflow save failure gives Chinese warning without success or navigation', async () => {
  const warnings = [], successes = [], navigation = []
  const { handleSave } = vueBindings('src/views/ai/workflow/form/index.vue', ['handleSave'], {
    validateAllSteps: async () => true, formData: { value: { name: '工作流-500' } }, workflowData: { value: {} }, actionType: 'update',
    WorkflowApi: { updateWorkflow: async () => { throw new Error('500') } },
    message: { warning: text => warnings.push(text), success: text => successes.push(text) },
    console: { error() {} }, delView: () => navigation.push('close'), router: { push: () => navigation.push('navigate') }
  })
  await handleSave()
  assert.match(warnings[0], /服务器处理失败/)
  assert.deepEqual(successes, [])
  assert.deepEqual(navigation, [])
})

// Exercise the actual page boundaries: native errors do not pass through Axios.
const pageErrorResolvers = [
  ["src/views/showroom-admin/components/HallCanvasLayoutDialog.vue","resolveUploadErrorMessage"],
  ["src/views/report/jmreport/index.vue","resolveErrorMessage"],
  ["src/views/signature-governance/components/SignatureGovernanceRecordsPane.vue","resolvePdfPreviewErrorMessage"],
  ["src/views/signature-governance/components/SignatureGovernanceMySignaturePane.vue","resolveSignatureImageErrorMessage"],
  ["src/views/signature-governance/components/RetentionGovernanceListPane.vue","resolveErrorMessage"],
  ["src/views/signature-governance/components/PolicyGovernanceListPane.vue","resolveErrorMessage"],
  ["src/views/signature-governance/components/PeriodicReviewGovernanceListPane.vue","resolveErrorMessage"],
  ["src/views/signature-governance/components/CsvPackageGovernanceListPane.vue","resolveErrorMessage"],
  ["src/views/bpm/processInstance/detail/index.vue","resolveDccApprovalFileError"],
  ["src/views/approval-center/index.vue","resolveErrorMessage"],
  ["src/views/dcc/registration-certificate/config/components/ReminderScheduleSetting.vue","resolveErrorMessage"],
  ["src/views/form-center/template/index.vue","resolveErrorMessage"],
  ["src/views/form-center/template/components/FormTemplateFillConfigDialog.vue","resolveErrorMessage"],
  ["src/views/form-center/parser/components/QaInspectionRegulationParserPanel.vue","resolveQaParseErrorMessage"],
  ["src/views/infra/config/basic/components/IdleLogoutSetting.vue","resolveErrorMessage"],
  ["src/views/mes/pro/scheduler-workbench/index.vue","resolveSchedulerWorkbenchErrorMessage"],
  ["src/views/mes/pro/edhr-nonconformance/NonconformanceReviewPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-init-batch/InitBatchPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-form/FormPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-flow-intervention/FlowInterventionPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-dhr-template/DhrTemplatePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-deployment/DeploymentPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-delivery/DeliveryPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-config/components/RecordbookGlobalSetting.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-batch/BatchVoidedPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-batch/BatchExecutionTemplateSimulatePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-batch/BatchExecutionTemplatePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-batch/BatchExecutionListPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-batch/BatchExecutionDetailPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/TrackingPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/SignaturePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/RecordChangePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/PermissionMatrixPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/OperationAuditPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/form-trace/FormTraceReleaseTab.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/form-trace/FormTraceChangeTab.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/form-trace/FormTraceAuditTab.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/form-trace/BatchExecutionTraceDrawer.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/FieldAuditPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/FieldAuditDetailPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/ExecutionPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/DomainTracePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/DomainTraceDetailPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/components/ReleaseEventListPane.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/components/OperationAuditListPane.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/components/DomainTraceListPane.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr/ApprovalDetailPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/batchrecordformlist/BatchRecordCellRulesConfirmDialog.vue","resolveErrorMessage"],
  ["src/views/mes/pro/feedback/index.vue","resolveErrorMessage"],
  ["src/views/mes/pro/feedback/frontlineDeviceEmployeeContext.ts","resolveFrontlineErrorMessage"],
  ["src/views/mes/pro/feedback/FeedbackForm.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-validation/ValidationPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-unified-change/UnifiedChangePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-traveler/TravelerPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-report/ReportPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-release/ReleasePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/edhr-oq-pq/OqPqPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/processpool/TimelinePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/processpool/ReviewCopyPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/processpool/QaRegulationPage.vue","resolveDccProjectCodeErrorMessage"],
  ["src/views/mes/pro/processpool/EventRevisionPage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/process/ProProcessForm.vue","resolveErrorMessage"],
  ["src/views/mes/pro/production-release/PqcProductionReleasePage.vue","resolveErrorMessage"],
  ["src/views/mes/pro/route/RouteWorkbookExcelImportForm.vue","getErrorMessage"],
  ["src/views/mes/pro/route/RouteTaskRulesDialog.vue","resolveErrorMessage"],
  ["src/views/mes/pro/route/RouteProcessTemplateImportForm.vue","getErrorMessage"],
  ["src/views/mes/pro/route/RouteFlowGraphDesigner.vue","resolveErrorMessage"],
  ["src/views/mes/pro/route/index.vue","getErrorMessage"],
  ["src/views/Profile/components/ProfileWorkbench.vue","resolveErrorMessage"],
  ["src/views/Profile/components/ProfileNasTableAutoSyncSetting.vue","resolveErrorMessage"],
  ["src/views/dcc/controlled-file/workbench/presentation.ts","resolveWorkbenchErrorMessage"],
  ["src/views/dcc/controlled-file/view/presentation.ts","resolveViewerErrorMessage"],
  ["src/views/dcc/controlled-file/training/presentation.ts","resolveTrainingPageErrorMessage"],
  ["src/views/dcc/controlled-file/signatures/index.vue","resolveSignaturePageErrorMessage"],
  ["src/views/dcc/controlled-file/browser/index.vue","resolveBrowserErrorMessage"],
  ["src/views/dcc/controlled-file/shared/handlingSummary.ts","resolveControlledFileActionErrorMessage"],
  ["src/views/dcc/controlled-file/detail/presentation.ts","resolveReadSideErrorMessage"],
  ["src/views/dcc/controlled-file/routes/index.vue","resolveErrorMessage"],
  ["src/views/dcc/controlled-file/categories/components/CategoryTrainingRulesTab.vue","resolveErrorMessage"],
  ["src/views/dcc/controlled-file/categories/components/CategoryMatrixDialog.vue","resolveErrorMessage"],
  ["src/views/dcc/controlled-file/categories/components/CategoryDistributionRulesTab.vue","resolveErrorMessage"],
  ["src/views/dcc/controlled-file/admin/index.vue","resolveErrorMessage"],
  ["src/views/dcc/controlled-file/print-template/index.vue","resolveErrorMessage"]
]
for (const [file, name] of pageErrorResolvers) {
  test(file + ' translates native network/numeric errors without changing business details', () => {
    const resolve = file.endsWith('.ts') ? errorResolvers(file, [name])[name] : vueBindings(file, [name], {
      isRecordValue: value => value !== null && typeof value === 'object' && !Array.isArray(value)
    })[name]
    for (const [raw, expected] of [['Network Error', /网络连接异常/], ['500', /服务器处理失败/],
      ['Request failed with status code 502', /服务连接异常/], ['Invalid URL', /地址格式无效/]]) {
      const error = new Error(raw)
      assert.match(resolve(error, '页面操作失败'), expected)
      assert.equal(error.message, raw)
    }
    const business = '订单 WO-500 尚未完成 PQC，请先复核'
    assert.equal(resolve(new Error(business), '页面操作失败'), business)
    const arity = resolve.length
    if (arity > 1) {
      assert.equal(resolve(undefined, '页面数据加载失败'), '页面数据加载失败')
      assert.equal(resolve(undefined, ''), '')
    }
  })
}

test('template parsing and response-message branches show Chinese without mutating error payloads', () => {
  for (const [file, name] of [
    ['src/views/form-center/template/index.vue', 'resolveErrorMessage'],
    ['src/views/form-center/template/components/FormTemplateFillConfigDialog.vue', 'resolveErrorMessage'],
    ['src/views/form-center/parser/components/QaInspectionRegulationParserPanel.vue', 'resolveQaParseErrorMessage'],
    ['src/views/infra/config/basic/components/IdleLogoutSetting.vue', 'resolveErrorMessage'],
    ['src/views/mes/pro/process/ProProcessForm.vue', 'resolveErrorMessage']
  ]) {
    const resolve = vueBindings(file, [name], { isRecordValue: value => value !== null && typeof value === 'object' })[name]
    const data = { msg: 'Internal Server Error' }
    const error = file.endsWith('template/index.vue') ? data : { response: { data } }
    assert.match(resolve(error, '操作失败'), /服务器处理失败/)
    assert.equal(data.msg, 'Internal Server Error')
    // Use the engine's real exception text, which differs across supported browsers.
    try { JSON.parse('{invalid json') } catch (cause) {
      assert.match(resolve(cause, '表单解析失败'), /[\u3400-\u9fff]/)
    }
  }
})

test('signature failure classification uses original evidence while displayed details use Chinese', async () => {
  class DccTaskActionError extends Error {
    constructor(message, code) { super(message); this.code = code }
  }
  let rejected
  const actions = load('src/views/dcc/controlled-file/detail/approval-actions.ts', {
    '@/utils/errorMessage': messages,
    '@/api/dcc/controlledFile/workflow': {
      DccTaskActionError,
      isControlledFileTaskPasswordInvalidError: () => false,
      approveControlledFileTask: async () => { throw rejected }
    },
    '../shared/lifecycle': {}
  })
  for (const [raw, expected] of [
    ['signature_image invalid', /签名图片失效/],
    ['authorization locked', /电子签名未授权/],
    ['snapshot persist failure', /证据快照失败/],
    ['1080000199', /未配置系统岗位/],
    ['1080000201', /审批路线快照/],
    ['Network Error', /网络连接异常/],
    ['500', /服务器处理失败/]
  ]) {
    rejected = new DccTaskActionError(raw, 500)
    const result = await actions.submitDccApprovalAction({
      fileId: 'unit-file', taskId: 'unit-task', action: 'approve',
      form: { password: 'unit-only', reason: '' }
    })
    assert.equal(result.success, false)
    assert.equal(result.response, undefined)
    assert.match(result.inlineError, expected)
    assert.doesNotMatch(result.inlineError, /signature_image|authorization locked|snapshot persist failure|Network Error/)
    assert.equal(rejected.message, raw)
    assert.equal(rejected.code, 500)
  }
})

test('localized approval failures retain expired-preview invalidation and uncertain-result handling', async () => {
  const file = 'src/views/approval-center/index.vue'
  const script = fs.readFileSync(path.join(root, file), 'utf8').match(/<script[^>]*>([\s\S]*?)<\/script>/)[1]
  const ast = ts.createSourceFile('approval.ts', script, ts.ScriptTarget.Latest, true)
  let handler
  const visit = node => {
    if (ts.isCatchClause(node) && node.block.getText(ast).includes('const originalMessage')) handler = node.block
    ts.forEachChild(node, visit)
  }
  visit(ast)
  assert.ok(handler)
  const compiled = ts.transpileModule(`return async (error) => ${handler.getText(ast)}`, {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText
  for (const raw of ['STALE_CONTENT', 'APPROVAL_PREPARE_EXPIRED', '审批资料已变化', '审批预览已过期', 'Network Error']) {
    const notices = [], form = { signaturePassword: 'unit-only', passwordFocused: true }
    const preview = { value: 'old-preview' }, inline = { value: '' }, dialog = { value: true }
    const scope = {
      isCurrent: () => true, isPageCurrent: () => true, reviewForm: form,
      reviewPreview: preview, reviewPreviewError: inline, reviewDialogVisible: dialog,
      resolveErrorMessage: vueBindings(file, ['resolveErrorMessage'], {}).resolveErrorMessage,
      ElMessage: { error: text => notices.push(text), warning: text => notices.push(text) },
      getList: async () => true, loadError: { value: '' }
    }
    const error = new Error(raw)
    if (raw === 'Network Error') error.code = 'ETIMEDOUT'
    const run = Function(...Object.keys(scope), compiled)(...Object.values(scope))
    await run(error)
    assert.equal(form.signaturePassword, '')
    assert.equal(form.passwordFocused, false)
    if (raw === 'Network Error') {
      assert.equal(dialog.value, false)
      assert.match(notices[0], /办理结果待确认/)
    } else {
      assert.equal(preview.value, undefined)
      assert.match(inline.value, /[\u3400-\u9fff]/)
    }
    assert.equal(error.message, raw)
    assert.equal(notices.length, 1)
  }
})

test('上传策略缺失时提示配置入口和单独上传变更单的用途', () => {
  const raw = 'DCC upload size policy is missing or invalid'
  const message = messages.toChineseErrorMessage(raw, 1080000108)
  assert.match(message, /文控权限 → 类别列表 → 上传策略/)
  assert.match(message, /单独上传的文件变更单按附件处理/)
  assert.equal(messages.toChineseErrorMessage(raw), message)
  assert.equal(messages.toChineseErrorMessage('附件大小超过限制', 1080000109), '附件大小超过限制')
})
