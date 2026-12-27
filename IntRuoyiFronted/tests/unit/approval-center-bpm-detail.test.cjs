const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

const read = { exports: {} }
vm.runInNewContext(ts.transpileModule(fs.readFileSync('src/views/approval-center/approvalReadDisplay.ts', 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
}).outputText, read)
const source = parse(fs.readFileSync('src/views/approval-center/index.vue', 'utf8')).descriptor.scriptSetup.content
const ast = ts.createSourceFile('center.ts', source, ts.ScriptTarget.Latest, true)
const names = ['canReview', 'canReviewInModule', 'canReviewAction', 'openReviewAction', 'openDecisionDetail']
const code = ast.statements.filter(node => ts.isVariableStatement(node)
  && node.declarationList.declarations.some(declaration => names.includes(declaration.name.text)))
  .map(node => node.getText(ast)).join('\n') + '\nexports = {' + names.join(',') + '}'

test('BPM tasks needing forms or selections use the complete detail page with the original instance and task', () => {
  const navigations = [], errors = []
  let signatureDialogs = 0
  const context = {
    ...read.exports, queryParams: { viewType: 'TODO' },
    router: { push: location => navigations.push(JSON.parse(JSON.stringify(location))) },
    openReviewDialog: () => { signatureDialogs++ }, ElMessage: { error: error => errors.push(error) }
  }
  vm.runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText, context)
  const row = { moduleCode: 'BPM', sourceTaskType: 'BPM_TASK_TODO', sourceTaskId: 'original-task',
    availableActions: ['OPEN_DETAIL', 'PROCESS_IN_MODULE'], decisionDetailRoute: '/bpm/process-instance/detail',
    decisionDetailQuery: { id: 'original-instance', taskId: 'original-task' } }
  assert.equal(context.exports.canReview(row), false)
  assert.equal(context.exports.canReviewAction(row), true)
  context.exports.openReviewAction(row)
  assert.deepEqual(navigations, [{ path: '/bpm/process-instance/detail', query: row.decisionDetailQuery }])
  assert.equal(signatureDialogs, 0)
  assert.deepEqual(errors, [])
  context.queryParams.viewType = 'DONE'
  assert.equal(context.exports.canReviewAction(row), false)
  context.queryParams.viewType = 'TODO'
  row.decisionDetailQuery.requiredPermissionsMissing = 'bpm:task:update'
  assert.equal(context.exports.canReviewAction(row), false)
})
