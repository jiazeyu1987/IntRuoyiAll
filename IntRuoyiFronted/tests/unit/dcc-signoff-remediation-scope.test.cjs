const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')
const read = file => fs.readFileSync(file, 'utf8')
const moduleFrom = (source, dependencies = {}) => {
  const c = { exports: {}, Error, JSON, String, Number, BigInt, Array, Object, Set, console,
    require: id => id === '@/components/SignatureCredentialInput/signatureTime'
      ? moduleFrom(read('src/components/SignatureCredentialInput/signatureTime.ts'))
      : id === '@/store/modules/user' ? { useUserStore: () => ({ getUser: { id: '99' } }) } : id === 'vue' ? vue : dependencies[id] || (id.endsWith('.vue') ? {} : (() => { throw new Error(id) })()) }
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText, c)
  return c.exports
}
const actions = moduleFrom(read('src/views/dcc/controlled-file/workflow/workflow-actions.ts'))
function mount(file, props, dependencies) {
  const compiled = compileScript(parse(read(file)).descriptor, { id: file })
  const component = moduleFrom(compiled.content, dependencies).default
  component.render = () => vue.h('section')
  const renderer = vue.createRenderer({ createElement: type => ({ type, children: [] }), createText: text => ({ text }), createComment: () => ({}), insert: (n, p) => p.children.push(n), remove() {}, setText() {}, setElementText() {}, patchProp() {}, parentNode: () => null, nextSibling: () => null })
  const reactive = vue.reactive(props), app = renderer.createApp({ render: () => vue.h(component, reactive) }), host = app.mount({ children: [] })
  return { state: host.$.subTree.component.setupState, props: reactive, app }
}
const drain = async () => { for (let i = 0; i < 40; i++) await Promise.resolve(); await vue.nextTick() }
function assignment(processDefinitionKey, fail = false, latest = { id: '81', masterId: '8', requesterId: '7' }) {
  const uploaderReads = []
  const reads = [], writes = [], context = { controlledFileId: '9007199254740993', processInstanceId: 'bpm-round', taskId: 'task-id', obligationId: 'obligation', departmentId: '100', departmentName: '质量部', assigned: false, canAssign: true, assigneeOptions: [{ id: '7', name: '会签甲' }], processDefinitionKey }
  const api = moduleFrom(read('src/api/dcc/controlledFile/workflowLifecycle.ts'), { '@/config/axios': { default: { post: async value => { writes.push(value); return true } } } })
  const panel = mount('src/views/dcc/controlled-file/detail/DetailSignoffAssignment.vue', { fileId: context.controlledFileId, processInstanceId: context.processInstanceId, taskId: context.taskId }, {
    '@/api/dcc/controlledFile/applicationRead': { getSignoffAssignmentContext: async () => context,
      getControlledFileRelationPermissions: async id => { uploaderReads.push(id); return { masterId: '8', latestControlledFileId: '81' } } },
    '@/api/dcc/controlledFile/workflow': { getControlledFile: async id => { uploaderReads.push(id); return latest } },
    '@/api/dcc/controlledFile/workflowLifecycle': api,
    '@/api/dcc/controlledFile/relations': {
      listHistoricalRelations: async () => { reads.push('history'); return [{ masterId: '8', controlledFileId: '80', fileName: '真实关联.docx', versionNo: 'A/1' }] },
      listRelationArrangements: async () => { reads.push('arrangements'); if (fail) throw new Error('整改安排真实读取拒绝'); return [] }
    },
    '@/api/system/user': { getSimpleUserList: async () => { reads.push('people'); return [{ id: '7', nickname: '会签甲' }] } },
    '../workflow/workflow-actions': actions
  })
  return { panel, reads, writes, context, uploaderReads }
}

test('default responsible person uses the latest version uploader while retaining the fixed review version', async () => {
  const h = assignment('dcc-controlled-file-upload')
  try {
    await drain()
    assert.equal(h.panel.state.ready, true)
    assert.deepEqual(h.uploaderReads, ['80', '81'])
    assert.equal(h.panel.state.relations[0].controlledFileId, '80')
    assert.equal(h.panel.state.relations[0].versionNo, 'A/1')
    assert.equal(h.panel.state.relations[0].defaultAssigneeUserId, '7')
  } finally { h.panel.app.unmount() }
})

test('missing uploader and mismatched latest version block rather than guessing the current user', async () => {
  for (const latest of [{ id: '81', masterId: '8' }, { id: '82', masterId: '8', requesterId: '7' },
    { id: '81', masterId: '9', requesterId: '7' }, { id: '81', masterId: '8', requesterId: '99' }]) {
    const h = assignment('dcc-controlled-file-upload', false, latest)
    try { await drain(); assert.equal(h.panel.state.ready, false); assert.match(h.panel.state.error, /上传人|匹配/); assert.equal(h.writes.length, 0) }
    finally { h.panel.app.unmount() }
  }
})

test('uploader default remains editable and never overwrites saved or manually cleared selections', async () => {
  const h = mount('src/views/dcc/controlled-file/detail/DetailRelationArrangements.vue', {
    contextKey: 'upload', disabled: false, remediable: true,
    relations: [{ masterId: '8', fileName: '原关联', versionNo: 'A/1', defaultAssigneeUserId: '7' }],
    users: [{ id: '7', name: '最新上传人' }, { id: '9', name: '其他负责人' }],
    saved: [{ relatedMasterId: '8', assigneeUserId: '9', dueAt: '2026-12-11 18:00:00' }]
  }, { '../workflow/workflow-actions': actions, '../shared/version-display': { getDccVersionDisplayText: v => v } })
  try {
    assert.equal(h.state.selected('8').assigneeUserId, '9')
    h.state.toggle('8', false); h.state.toggle('8', true)
    assert.equal(h.state.selected('8').assigneeUserId, '7')
    h.state.selected('8').assigneeUserId = '9'
    h.state.selected('8').dueAt = '2026-12-11 18:00:00'
    assert.equal(h.state.validate()[0].assigneeUserId, '9')
    h.state.selected('8').assigneeUserId = undefined
    await vue.nextTick()
    assert.equal(h.state.selected('8').assigneeUserId, undefined)
    assert.throws(() => h.state.validate(), /对应行/)
  } finally { h.app.unmount() }
})
test('actual obsolete signed assignment does not read remediation or send an empty field', async () => {
  for (const key of ['dcc-controlled-file-obsolete']) {
    const h = assignment(key, true)
    let signing
    try {
      await drain()
      assert.deepEqual(h.reads, ['history'], 'Only fixed relation names are read; remediation remains inapplicable')
      assert.equal(h.panel.state.ready, true)
      signing = mount('src/views/dcc/controlled-file/workflow/SignoffAssignmentPanel.vue', { fileId: h.context.controlledFileId, processInstanceId: 'bpm-round', taskId: 'task-id', departmentName: '质量部', users: h.context.assigneeOptions, assigned: false, arrangementsReady: h.panel.state.ready, save: h.panel.state.saveAssignment }, { './workflow-actions': actions })
      signing.state.signatureFields.bind(() => ({ signatureBusinessOccurredAt: '2026-12-23T18:50:00' }))
      signing.state.selected = ['7']; signing.state.password = 'unit-only'; signing.state.reason = '真实指派意见'
      await signing.state.submit()
      assert.equal(h.writes.length, 1)
      assert.equal(h.writes[0].url, '/dcc/controlled-file/workflow-lifecycle/9007199254740993/assign-signoff')
      assert.equal(h.writes[0].data.signatureBusinessOccurredAt, '2026-12-23T18:50:00')
      assert.equal(Object.hasOwn(h.writes[0].data, 'relationArrangements'), false)
      assert.deepEqual(Array.from(h.writes[0].data.assigneeUserIds), ['7'])
    } finally { signing?.app.unmount(); h.panel.app.unmount() }
  }
})
for (const key of ['dcc-controlled-file-upload', 'dcc-controlled-file-revision']) {
test(`actual ${key} reads and signs validated remediation for original relations`, async () => {
  const h = assignment(key)
  try {
    await drain()
    assert.deepEqual(h.reads, ['history', 'people', 'arrangements'])
    h.panel.state.arrangementsRef = { validate: () => [{ relatedMasterId: '8', assigneeUserId: '7', dueAt: '2026-12-01 12:00:00' }] }
    await h.panel.state.saveAssignment({ taskId: 'task-id', assigneeUserIds: ['7'], password: 'unit-only', reason: '升版指派' })
    assert.equal(h.writes[0].data.relationArrangements[0].relatedMasterId, '8')
  } finally { h.panel.app.unmount() }
})
test(`actual ${key} remediation read failure blocks assignment`, async () => {
  const h = assignment(key, true)
  try {
    await drain()
    assert.equal(h.panel.state.ready, false)
    assert.equal(h.panel.state.error, '整改安排真实读取拒绝')
    await assert.rejects(h.panel.state.saveAssignment({ taskId: 'task-id', assigneeUserIds: ['7'], password: 'unit-only', reason: '意见' }), /上下文/)
    assert.equal(h.writes.length, 0)
  } finally { h.panel.app.unmount() }
})
}
test('actual missing or unknown current process scope refuses rather than guessing nonrevision', async () => {
  for (const key of [undefined, 'unknown-process']) {
    const h = assignment(key)
    try { await drain(); assert.equal(h.panel.state.ready, false); assert.match(h.panel.state.error, /流程|类型|适用/); assert.equal(h.writes.length, 0) }
    finally { h.panel.app.unmount() }
  }
})
test('actual signoff context wrapper requires the current formal task process definition', async () => {
  let response = { controlledFileId: '9007199254740993', processInstanceId: 'bpm-round', taskId: 'task-id', obligationId: 'obligation', departmentId: '100', assigned: false, canAssign: true, assigneeOptions: [] }
  const api = moduleFrom(read('src/api/dcc/controlledFile/applicationRead.ts'), {
    '@/config/axios': { default: { get: async () => response } },
    '@/views/dcc/controlled-file/project-attributes/state': { validateAttributes: v => v }
  })
  await assert.rejects(api.getSignoffAssignmentContext('9007199254740993', 'task-id'), /流程|资格|响应/)
  for (const key of ['dcc-controlled-file-upload', 'dcc-controlled-file-revision', 'dcc-controlled-file-obsolete']) {
    response = { ...response, processDefinitionKey: key }
    assert.equal((await api.getSignoffAssignmentContext('9007199254740993', 'task-id')).processDefinitionKey, key)
  }
})


test('merged original and supplemental remediation shows both required errors, validates dates and prunes removed rows', async () => {
  const counts = []
  const h = mount('src/views/dcc/controlled-file/detail/DetailRelationArrangements.vue', {
    contextKey: 'revision-task', disabled: false, saved: [],
    relations: [{ masterId: '8', fileName: '原有关联', versionNo: 'A/1' }, { masterId: '9', fileName: '补充关联', versionNo: 'A/2', supplemental: true }],
    users: [{ id: '7', name: '负责人' }], onCountChange: count => counts.push(count)
  }, { '../workflow/workflow-actions': actions, '../shared/version-display': { getDccVersionDisplayText: v => v } })
  try {
    h.state.toggle('9', true); await vue.nextTick()
    assert.equal(counts.at(-1), 1)
    assert.throws(() => h.state.validate(), /对应行/)
    assert.match(h.state.rowErrors['9'].assignee, /负责人/)
    assert.match(h.state.rowErrors['9'].dueAt, /期限/)
    h.state.selected('9').assigneeUserId = '7'
    h.state.selected('9').dueAt = '2026-02-30 12:00:00'
    assert.throws(() => h.state.validate(), /有效日期/)
    h.state.selected('9').dueAt = '2026-12-01 12:00:00'
    assert.equal(h.state.validate()[0].relatedMasterId, '9')
    h.props.relations = [h.props.relations[0]]; await vue.nextTick()
    assert.equal(h.state.validate().length, 0)
    assert.equal(counts.at(-1), 0)
    h.props.remediable = false; await vue.nextTick(); h.state.toggle('8', true)
    assert.equal(h.state.validate().length, 0)
  } finally { h.app.unmount() }
})

test('removing an original association signs its identity, prunes its remediation and resets for another task', async () => {
  const h = assignment('dcc-controlled-file-upload')
  try {
    await drain()
    h.panel.state.arrangementsRef = { validate: () => [] }
    h.panel.state.removeRelation('8')
    await vue.nextTick()
    assert.equal(h.panel.state.displayRelations.length, 0)
    await h.panel.state.saveAssignment({ taskId: 'task-id', assigneeUserIds: ['7'], password: 'unit-only', reason: '移除原有关联' })
    assert.equal(h.writes[0].data.removedRelatedMasterIds[0], '8')
    assert.equal(h.writes[0].data.relationArrangements.length, 0)
    h.panel.props.taskId = 'other-task'
    await drain()
    assert.equal(h.panel.state.removedRelatedMasterIds.length, 0)
  } finally { h.panel.app.unmount() }
})
