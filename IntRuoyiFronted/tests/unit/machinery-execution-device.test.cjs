const assert = require('node:assert/strict')
const { test } = require('node:test')
const { readFileSync } = require('node:fs')
const { resolve } = require('node:path')
const { parse, compileTemplate, compileScript } = require('vue/compiler-sfc')
const { ref } = require('vue')
const ts = require('typescript')

const filename = resolve(__dirname, '../../src/views/mes/dv/machinery/index.vue')
const { descriptor, errors } = parse(readFileSync(filename, 'utf8'), { filename })
const row = { id: 188, code: 'A05219', name: '光固机', status: 2, workshopId: 8 }

test('台账操作仅向具备编辑权限的生产中设备显示，模板和脚本可编译', () => {
  assert.deepEqual(errors, [])
  const source = descriptor.template.content
  const script = compileScript(descriptor, { id: 'machinery' })
  const template = compileTemplate({ source, filename, id: 'machinery', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const button = source.match(/<el-button\b[^>]*@click="linkExecutionDevice\(scope.row\)"[^>]*>/)?.[0]
  assert.match(button, /v-if="Number\(scope.row.status\) === producingStatus"/)
  assert.match(button, /v-hasPermi="\['mes:dv-machinery:update'\]"/)
  assert.match(script.content, /const producingStatus = 2\b/)
})

// 仅测试前端交互逻辑；真实事务、执行设备查询和审计由后端集成测试覆盖。
function setup(confirm, post) {
  const script = descriptor.scriptSetup.content
  const ast = ts.createSourceFile(filename, script, ts.ScriptTarget.ES2022, true)
  const actions = ast.statements.filter(node => ts.isVariableStatement(node) &&
    ['linkingId', 'linkExecutionDevice'].includes(node.declarationList.declarations[0].name.getText(ast)))
  const api = readFileSync(resolve(__dirname, '../../src/api/mes/dv/machinery/index.ts'), 'utf8')
  const body = api + '\n' + actions.map(node => node.getText(ast)).join('\n') + '\nexports.run = linkExecutionDevice'
  const js = ts.transpileModule(body, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS } }).outputText
  const output = {}
  const messages = []
  new Function('exports', 'require', 'ref', 'ElMessageBox', 'message', js)(output, name => {
    assert.equal(name, '@/config/axios')
    return { default: { post } }
  }, ref, { confirm }, { success: text => messages.push(text) })
  return { run: output.run, messages }
}

test('取消不发请求；重复点击只提交一次，提交的台账快照不含组长或状态', async () => {
  let calls = 0
  let cancel = true
  const { run, messages } = setup(async text => {
    assert.match(text, /A05219（光固机）/)
    if (cancel) throw 'cancel'
  }, async request => {
    calls++
    assert.deepEqual(request, {
      url: '/mes/dv/machinery/link-execution-device',
      data: { id: 188, code: 'A05219', name: '光固机' }
    })
    return { deviceId: 901, created: calls === 1 }
  })
  await run(row)
  assert.equal(calls, 0)
  cancel = false
  await Promise.all([run(row), run(row)])
  assert.equal(calls, 1)
  assert.match(messages[0], /已关联执行设备/)
  await run(row)
  assert.match(messages[1], /已有关联/)
})

test('冲突直接报错，不能提示成功或让按钮一直锁定', async () => {
  let attempts = 0
  const { run, messages } = setup(async () => {}, async () => {
    attempts++
    throw new Error('设备台账已变更')
  })
  await assert.rejects(run(row), /设备台账已变更/)
  await assert.rejects(run(row), /设备台账已变更/)
  assert.equal(attempts, 2)
  assert.deepEqual(messages, [])
})
