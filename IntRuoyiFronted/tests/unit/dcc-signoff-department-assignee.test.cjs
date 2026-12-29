const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')
const root = path.resolve(__dirname, '../..')
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
function moduleFrom(source, dependencies = {}) {
  const context = { exports: {}, Error, String, JSON, Array, Object, Set,
    require: name => name === '@/components/SignatureCredentialInput/signatureTime'
      ? moduleFrom(read('src/components/SignatureCredentialInput/signatureTime.ts'))
      : name === '@/store/modules/user' ? { useUserStore: () => ({ getUser: { id: '99' } }) } : name === 'vue' ? vue : dependencies[name] || (name.endsWith('.vue') ? {} : (() => { throw Error(name) })()) }
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, context)
  return context.exports
}
const actions = moduleFrom(read('src/views/dcc/controlled-file/workflow/workflow-actions.ts'))
const renderer = () => vue.createRenderer({ querySelector: () => ({ children: [] }), createElement: type => ({ type, children: [] }), createText: text => ({ text }),
  createComment: () => ({}), querySelector: () => ({ children: [] }), insert: (node, parent) => parent.children.push(node), remove() {}, setText() {},
  setElementText(node, text) { node.text = text }, patchProp() {}, parentNode: () => null, nextSibling: () => null })
function mount(file, props, dependencies = {}, inlineTemplate = false) {
  const component = moduleFrom(compileScript(parse(read(file)).descriptor, { id: file, inlineTemplate }).content, dependencies).default
  if (!inlineTemplate) component.render = () => vue.h('section')
  const reactive = vue.reactive(props)
  const app = renderer().createApp({ render: () => vue.h(component, reactive) })
  app.component('ContentWrap', { setup: (_props, { slots }) => () => vue.h('section', slots.default?.()) })
  app.component('el-alert', { render: () => vue.h('aside') })
  const host = app.mount({ children: [] })
  return { app, props: reactive, state: host.$.subTree.component.setupState }
}
function assignment() {
  const writes = [], externalLoads = []
  const panel = mount('src/views/dcc/controlled-file/workflow/SignoffAssignmentPanel.vue', {
    fileId: '10', processInstanceId: 'round-a', taskId: 'task-a', departmentName: 'A部门', assigned: false,
    users: [{ id: '99', name: '本人' }, { id: '100', name: '本部门成员' }],
    loadAllUsers: async () => { externalLoads.push(true); return [{ id: '200', name: 'B部门成员', departmentName: 'B部门' }] },
    save: async request => { writes.push(request); return true }
  }, { './workflow-actions': actions })
  panel.state.signatureFields.bind(() => ({}))
  panel.state.password = 'unit-only'; panel.state.reason = '本部门指派'
  return { ...panel, writes, externalLoads }
}
const drain = async () => { for (let i = 0; i < 12; i++) await Promise.resolve(); await vue.nextTick() }

test('actual assignment cannot load or sign a cross-department user through the former ALL selector', async () => {
  const panel = assignment()
  try {
    if (panel.state.changeCandidateScope) await panel.state.changeCandidateScope('ALL')
    panel.state.selected = ['200']
    await panel.state.submit()
    assert.equal(panel.externalLoads.length, 0, '会签不能加载全员目录')
    assert.equal(panel.writes.length, 0, '跨部门账号不能进入签名保存')
    assert.match(panel.state.error, /候选|本部门/)
  } finally { panel.app.unmount() }
})

test('actual signer never mounts assignment inputs or loads assignment relation directories', async () => {
  let assignmentForms = 0
  let unexpectedCalls = 0
  const unexpected = () => { unexpectedCalls++; throw Error('actual review must not load assignment data') }
  const states = []
  const panel = mount('src/views/dcc/controlled-file/detail/DetailSignoffAssignment.vue', {
    fileId: '10', processInstanceId: 'round-a', taskId: 'task-a', onState: value => states.push(value)
  }, {
    '@/api/dcc/controlledFile/applicationRead': { getSignoffAssignmentContext: async () => ({
      controlledFileId: '10', processInstanceId: 'round-a', taskId: 'task-a',
      processDefinitionKey: 'dcc-controlled-file-revision', departmentId: '5', assigned: true,
      canAssign: false, assigneeOptions: []
    }) },
    '@/api/dcc/controlledFile/relations': { listHistoricalRelations: unexpected, listRelationArrangements: unexpected },
    '@/api/dcc/controlledFile/workflowLifecycle': { assignWorkflowSignoff: unexpected },
    '@/api/dcc/controlledFile/workflow': { getControlledFile: unexpected },
    '@/api/system/user': { getSimpleUserList: unexpected },
    '../workflow/workflow-actions': actions,
    '../workflow/SignoffAssignmentPanel.vue': { setup: () => { assignmentForms++; return () => vue.h('input') } }
  }, true)
  try {
    await drain()
    assert.equal(assignmentForms, 0)
    assert.equal(unexpectedCalls, 0)
    assert.equal(states.at(-1).assigned, true)
  } finally { panel.app.unmount() }
})

test('actual component template has one department candidate selector and no ALL option', () => {
  const descriptor = parse(read('src/views/dcc/controlled-file/workflow/SignoffAssignmentPanel.vue')).descriptor
  const compiled = compileScript(descriptor, { id: 'department-template', inlineTemplate: true })
  const selectors = []
  const component = moduleFrom(compiled.content, { './workflow-actions': actions, '@/views/system/user/components/UserSelectV2.vue': { default: { props: ['userOptions'], setup(props) { selectors.push(props.userOptions); return () => vue.h('span') } } } }).default
  const values = [], optionLabels = [], mounted = []
  const app = renderer().createApp(component, { fileId: '10', processInstanceId: 'round-a', taskId: 'task-a',
    departmentName: 'A部门', users: [{ id: '99', name: '本人' }], assigned: false, save: async () => true,
    loadAllUsers: async () => [{ id: '200', name: 'B部门人员' }] })
  for (const name of ['ElSelect', 'ElOption', 'ElInput', 'ElButton', 'ElForm', 'ElFormItem']) app.component(name, {
    props: ['value', 'label'], setup(props, { slots }) {
      mounted.push(name)
      if (name === 'ElOption') { values.push(props.value); optionLabels.push(props.label) }
      return () => vue.h('span', slots.default?.())
    }
  })
  try {
    app.mount({ children: [] })
    assert.equal(selectors.length, 0)
    assert.equal(mounted.filter(name => name === 'ElSelect').length, 1)
    assert.deepEqual(values, ['99'])
    assert.deepEqual(optionLabels, ['本人'])
  } finally { app.unmount() }
})

test('department member and self can each sign but a selection removed from current candidates cannot', async () => {
  for (const id of ['99', '100']) {
    const panel = assignment()
    try {
      panel.state.selected = [id]
      await panel.state.submit()
      assert.equal(panel.writes.length, 1)
      assert.deepEqual(Array.from(panel.writes[0].assigneeUserIds), [id])
      assert.equal(panel.writes[0].taskId, 'task-a')
    } finally { panel.app.unmount() }
  }
  const panel = assignment()
  try {
    panel.state.selected = ['100']
    panel.props.users = [{ id: '99', name: '本人' }]
    await vue.nextTick()
    await panel.state.submit()
    assert.equal(panel.writes.length, 0)
  } finally { panel.app.unmount() }
})

test('candidate labels distinguish duplicate names with accounts and retain account-only names', async () => {
  const panel = assignment()
  try {
    panel.props.users = [
      { id: '99', name: '张三', username: 'zhang.a' },
      { id: '100', name: '张三', username: 'zhang.b' },
      { id: '101', name: 'reviewer101', username: 'reviewer101' },
      { id: '102', name: '李四', username: 'li.si' }
    ]
    await vue.nextTick()
    assert.deepEqual(panel.props.users.map(panel.state.userLabel), ['张三（zhang.a）', '张三（zhang.b）', 'reviewer101', '李四'])
  } finally { panel.app.unmount() }
})

for (const processDefinitionKey of ['dcc-controlled-file-upload', 'dcc-controlled-file-revision', 'dcc-controlled-file-obsolete']) {
test(`actual ${processDefinitionKey} detail save refuses an injected user outside the exact department context`, async () => {
  const writes = [], peopleReads = [], historyReads = []
  const context = { controlledFileId: '10', processInstanceId: 'round-a', taskId: 'task-a',
    obligationId: 'a', departmentId: '51', departmentName: 'A部门', assigned: false, canAssign: true,
    processDefinitionKey, assigneeOptions: [{ id: '99', name: '本人' }] }
  const panel = mount('src/views/dcc/controlled-file/detail/DetailSignoffAssignment.vue',
    { fileId: '10', processInstanceId: 'round-a', taskId: 'task-a' }, {
      '@/api/dcc/controlledFile/applicationRead': { getSignoffAssignmentContext: async () => context },
      '@/api/dcc/controlledFile/workflowLifecycle': { assignWorkflowSignoff: async (...args) => { writes.push(args); return true } },
      '@/api/dcc/controlledFile/workflow': { getControlledFile: () => { throw Error('empty relations must not read file details') } },
      '@/api/dcc/controlledFile/relations': { listHistoricalRelations: async (...args) => { historyReads.push(args); return [] }, listRelationArrangements: async () => [] },
      '@/api/system/user': { getSimpleUserList: async () => { peopleReads.push(true); return [{ id: '200', nickname: '跨部门整改负责人' }] } },
      '../workflow/workflow-actions': actions
    })
  try {
    await drain()
    assert.equal(panel.state.ready, true)
    assert.deepEqual(JSON.parse(JSON.stringify(historyReads)), processDefinitionKey === 'dcc-controlled-file-obsolete'
      ? [['10', { processInstanceId: 'round-a', taskId: 'task-a' }]] : [['10']])
    if (panel.state.canRemediate) panel.state.arrangementsRef = { validate: () => [] }
    await assert.rejects(panel.state.saveAssignment({ taskId: 'another-task', assigneeUserIds: ['99'], password: 'unit-only', reason: '指派' }), /上下文/)
    assert.equal(writes.length, 0)
    await assert.rejects(panel.state.saveAssignment({ taskId: 'task-a', assigneeUserIds: ['200'], password: 'unit-only', reason: '指派' }), /本部门|候选/)
    assert.equal(writes.length, 0)
    assert.equal(peopleReads.length, processDefinitionKey === 'dcc-controlled-file-obsolete' ? 0 : 1)
    assert.deepEqual(Array.from(panel.state.assignmentUsers, user => user.id), ['99'])
    await panel.state.saveAssignment({ taskId: 'task-a', assigneeUserIds: ['99'], password: 'unit-only', reason: '指派本人' })
    assert.equal(writes.length, 1)
    assert.equal(writes[0][0], '10')
    assert.deepEqual(Array.from(writes[0][1].assigneeUserIds), ['99'])
  } finally { panel.app.unmount() }
})

}

test('task changes close the signing dialog and erase the assignment opinion and credential', async () => {
  const panel=assignment()
  try {
    assert.equal(panel.state.reasonFocused, false)
    assert.equal(panel.state.signatureOpen, false)
    panel.state.reasonFocused = true
    panel.state.signatureOpen = true
    panel.props.taskId='task-b';await vue.nextTick()
    assert.equal(panel.state.reason,'');assert.equal(panel.state.password,'')
    assert.equal(panel.state.reasonFocused, false)
    assert.equal(panel.state.signatureOpen, false)
  } finally {panel.app.unmount()}
})


test('self shortcut follows exact current candidate membership and selected values', async () => {
  const panel = assignment()
  try {
    panel.props.currentUserId = '99'; await vue.nextTick()
    assert.equal(panel.state.selfCandidate.id, '99')
    panel.state.selected = [panel.state.selfCandidate.id]
    assert.equal(panel.state.isSelfAssigned, true)
    panel.state.selected = []
    assert.equal(panel.state.isSelfAssigned, false)
    panel.props.users = [{ id: '100', name: '本部门成员' }]; await vue.nextTick()
    assert.equal(panel.state.selfCandidate, undefined)
  } finally { panel.app.unmount() }
})


test('department display uses business names or codes without exposing internal identity', async () => {
  const panel = assignment()
  try {
    panel.props.departmentId = '910380'
    panel.props.departmentCode = 'QA-01'
    assert.equal(panel.state.departmentLabel, 'A部门')
    panel.props.departmentName = ' '; await vue.nextTick()
    assert.equal(panel.state.departmentLabel, '部门编码：QA-01')
    panel.props.departmentCode = ''; await vue.nextTick()
    assert.equal(panel.state.departmentLabel, '部门名称及业务编码未提供')
    assert.equal(panel.state.userLabel({ id: '1', name: '', username: 'reviewer' }), 'reviewer')
    assert.equal(panel.state.userLabel({ id: '1', username: 'reviewer' }), 'reviewer')
  } finally { panel.app.unmount() }
})

test('assignment card contains flow notes and persistent clear control while action order stays unchanged', () => {
  const { descriptor } = parse(read('src/views/dcc/controlled-file/workflow/SignoffAssignmentPanel.vue'))
  const template = descriptor.template.content
  assert.doesNotMatch(template, /label="提交后流转"|\{\{ departmentId \}\}/)
  assert.match(template, /class="signature-flow-note"[\s\S]*下一节点：实际会签人会签。指派本人时同样进入该环节。[\s\S]*本次关联文件的增减及整改安排随指派签名提交。/)
  assert.match(template, /<ElectronicSignatureDialog[\s\S]*:signature="signatureFields"/)
  assert.match(template, /v-model="reason"[^>]+:maxlength="1000"\s+show-word-limit/)
  assert.match(template, /class="assignee-clear"[\s\S]*aria-label="清空会签人"/)
  assert.ok(template.indexOf("确认指派并签名") < template.indexOf('slot name="actions"'))
})


test('multiple signers can include self without replacing other selected people', async () => {
  const panel = assignment()
  try {
    panel.props.currentUserId = '99'; await vue.nextTick()
    panel.state.selected = ['100']
    panel.state.includeSelf(); panel.state.includeSelf()
    assert.deepEqual(Array.from(panel.state.selected), ['100', '99'])
    await panel.state.submit()
    assert.equal(panel.writes.length, 1)
    assert.deepEqual(Array.from(panel.writes[0].assigneeUserIds), ['100', '99'])
  } finally { panel.app.unmount() }
})
