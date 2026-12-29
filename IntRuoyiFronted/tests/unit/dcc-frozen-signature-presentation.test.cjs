const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), vm = require('node:vm'), ts = require('typescript'), vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')
const read = file => fs.readFileSync('src/views/dcc/controlled-file/detail/' + file, 'utf8')
const transpile = source => ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
const helperContext = { exports: {}, Error, String, Number, Set, Array }
vm.runInNewContext(transpile(read('native-approval-progress.ts')), helperContext)
const helpers = helperContext.exports
const times = {}
Function('exports', transpile(fs.readFileSync('src/views/signature-governance/components/signatureRecordEvidence.ts', 'utf8')))(times)
function declaration(file, name) {
  const ast = ts.createSourceFile(file, parse(read(file)).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
  const node = ast.statements.find(row => ts.isVariableStatement(row) && row.declarationList.declarations.some(decl => decl.name.text === name))
  assert.ok(node, 'Actual display declaration ' + name)
  return node.getText(ast)
}
const selected = { id: '2054545668044084260', processInstanceId: 'round-A2', versionNo: 'A/2', status: 'ACTIVE' }
const signature = { taskId: 'signed-task', processInstanceId: selected.processInstanceId, versionNo: 'A/2', actionType: 'ASSIGN', meaningCode: 'MATRIX_REVIEW_ASSIGN' }
function actualTraceRole(signed, file = selected) {
  const c = { exports: {}, ...helpers, ...times, fileDetail: vue.ref(file), approvalTaskList: vue.ref([]), approvalProgressScope: vue.ref(undefined),
    userNameMap: vue.ref(new Map()), getSignatureActorSummary: () => 'frozen actor', formatSignatureTraceComment: value => value,
    formatControlledFileDateTime: value => value, getSignatureEvidenceStatusLabel: value => value,
    buildSignatureTraceFileEvidenceText: () => '', hasSignatureTraceFileEvidence: () => false }
  vm.runInNewContext(transpile(declaration('index.vue', 'buildSignatureTraceRow') + '\nexports.row=buildSignatureTraceRow'), c)
  return c.exports.row(signed).traceRole
}
test('formal detail trace uses exact frozen signature meaning when live task scope is intentionally absent', () => {
  for (const [meaningCode, actionType, duty] of [
    ['SUPERVISOR_REVIEW_APPROVE', 'APPROVE', '所属部门主管'], ['MATRIX_REVIEW_ASSIGN', 'ASSIGN', '部门负责人指派'],
    ['MATRIX_REVIEW_APPROVE', 'APPROVE', '会签人'], ['MATRIX_APPROVAL_APPROVE', 'APPROVE', '批准人'],
    ['DOC_CONTROL_REVIEW_APPROVE', 'APPROVE', '文控审核人']
  ]) assert.equal(actualTraceRole({ ...signature, meaningCode, actionType }), duty)
})
test('missing, contradictory or other-round/version frozen facts never invent historical duty', () => {
  for (const patch of [{ meaningCode: undefined }, { processInstanceId: 'old-round' }, { versionNo: 'A/1' },
    { taskId: undefined }, { actionType: 'APPROVE' }, { meaningCode: 'UNKNOWN_ASSIGN' }])
    assert.equal(actualTraceRole({ ...signature, ...patch }), '签名职责未记录')
})
function loadRecords(name) {
  const c = { exports: {}, require: id => loadRecords(id.replace('./', '')) }
  vm.runInNewContext(transpile(read(name + '.ts')), c)
  return c.exports
}
const records = loadRecords('approval-records')
const node = { recordId: 'signature:984', controlledFileId: selected.id, bpmRound: selected.processInstanceId,
  taskId: 'assignment-task', signatureId: '984', actorId: '910512', stageCode: 'MATRIX_REVIEW', actionType: 'ASSIGN',
  confirmedFields: [], assignmentTarget: { userId: '910513', obligationDepartmentName: '原义务部门快照' },
  actorDeptNameSnapshot: '签名人当时另一部门' }
const evidence = nodes => ({ controlledFileId: selected.id, bpmRound: selected.processInstanceId, nodeRecords: nodes,
  signatures: [{ id: '984', taskId: node.taskId, processInstanceId: selected.processInstanceId }] })
const findNode = (node, predicate) => predicate(node) ? node : (node.children || []).map(child => findNode(child, predicate)).find(Boolean)
async function renderFragment(template, values) {
  const declarations = Object.keys(values).map(name => `const ${name}=__values.${name}`).join(';')
  const compiled = compileScript(parse('<template>' + template + '</template><script setup>' + declarations + '</script>').descriptor,
    { id: 'frozen-record', inlineTemplate: true })
  const c = { exports: {}, require: () => vue, __values: values }
  vm.runInNewContext(transpile(compiled.content), c)
  return require('vue/server-renderer').renderToString(vue.createSSRApp(c.exports.default))
}
const departmentColumn = findNode(parse(read('DetailApprovalRecords.vue')).descriptor.template.ast,
  node => node.type === 1 && node.tag === 'el-table-column' && node.props.some(prop => prop.type === 6 && prop.name === 'label' && prop.value?.content === '所属部门'))
const departmentTemplate = departmentColumn.children.find(child => child.type === 1 && child.tag === 'template').children.map(child => child.loc.source).join('')
test('approval records show frozen obligation separately from the signer department, including multiple assignees', async () => {
  const row = records.buildApprovalRecords(evidence([node]))[0]
  const text = await renderFragment(departmentTemplate, { row })
  assert.match(text, /签名人当时另一部门/); assert.match(text, /会签义务部门：原义务部门快照/)
  const multiple = { ...node, assignmentTarget: null,
    confirmedFields: [{ field: 'signoffAssignee', value: '甲、乙' }, { field: 'obligationDepartment', value: '原义务部门快照' }] }
  const multipleText = await renderFragment(departmentTemplate, { row: records.buildApprovalRecords(evidence([multiple]))[0] })
  assert.match(multipleText, /会签义务部门：原义务部门快照/)
  const missing = await renderFragment(departmentTemplate, { row: { ...row, assignmentTarget: { userId: '910513' } } })
  assert.match(missing, /会签义务部门：部门未记录/)
  assert.doesNotMatch(missing, /会签义务部门：签名人当时另一部门/)
})
test('approval records reject other-file, other-round, unbound or duplicate nodes before displaying frozen facts', () => {
  for (const patch of [{ controlledFileId: '2054545668044084261' }, { bpmRound: 'other' },
    { taskId: 'other' }, { signatureId: '985' }]) {
    assert.throws(() => records.buildApprovalRecords(evidence([{ ...node, ...patch }])))
  }
  assert.throws(() => records.buildApprovalRecords(evidence([node, node])))
})
test('readonly version records expose the selected checkout reason and hide any leftover reason on an unchecked version', () => {
  const descriptor = parse(read('ControlledFileBrowseRecords.vue')).descriptor
  const find = node => {
    if (node.type === 1 && node.props.some(prop => prop.type === 6 && prop.name === 'data-testid' && prop.value?.content === 'dcc-selected-checkout-reason')) return node
    return (node.children || []).map(find).find(Boolean)
  }
  const node = find(descriptor.template.ast)
  assert.ok(node, 'Readonly exact-version records must visibly expose 检出原因 for UI isolation acceptance')
  const valueTemplate = node.children.find(child => child.type === 1 && child.tag === 'dd').loc.source
  for (const [file, expected] of [[{ checkedOutBy: '910510', checkedOutReason: '仅A2本次原因' }, '仅A2本次原因'],
    [{ checkedOutBy: null, checkedOutReason: '不能借用A2原因' }, '未检出'],
    [{ checkedOutBy: '910510', checkedOutReason: null }, '未记录']]) {
    const compiled = compileScript(parse('<template>' + valueTemplate + '</template><script setup>const file=__file</script>').descriptor, { id: 'checkout-reason', inlineTemplate: true })
    const c = { exports: {}, require: () => vue, __file: file }
    vm.runInNewContext(transpile(compiled.content), c)
    const renderer = vue.createRenderer({ createElement: type => ({ type, children: [] }), createText: text => ({ text }), createComment: () => ({}),
      insert: (n, p) => p.children.push(n), remove() {}, setText() {}, setElementText(n, text) { n.text = text }, patchProp() {}, parentNode: () => null, nextSibling: () => null })
    const root = { children: [] }, app = renderer.createApp(c.exports.default)
    app.component('ElDescriptionsItem', { setup: (props, { slots }) => () => vue.h('span', slots.default?.()) })
    try { app.mount(root); const text = n => (n.text || '') + (n.children || []).map(text).join(''); assert.equal(text(root).trim(), expected) }
    finally { app.unmount() }
  }
})
