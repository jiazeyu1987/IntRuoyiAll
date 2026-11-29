const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm')
const ts = require('typescript'), vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')
const { body } = require('./dcc-detail-read-test-loader.cjs')
const root = path.join(__dirname, '../../src/views/dcc/controlled-file/detail')
const ast = name => ts.createSourceFile(name, parse(fs.readFileSync(path.join(root, name), 'utf8')).descriptor.scriptSetup.content,
  ts.ScriptTarget.Latest, true)
const parent = ast('index.vue'), child = ast('DetailSignoffAssignment.vue')
function declaration(source, name) {
  const node = source.statements.find(s => ts.isVariableStatement(s)
    && s.declarationList.declarations.some(d => d.name.getText(source) === name))
  assert.ok(node, name)
  return node.getText(source)
}
function evaluate(source, env) {
  vm.runInNewContext(ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, env)
}
const deferred = () => {
  let resolve
  const promise = new Promise(done => { resolve = done })
  return { promise, resolve }
}
const settle = async () => { await vue.nextTick(); await Promise.resolve(); await vue.nextTick() }

function handoff() {
  const navigation = deferred(), reload = deferred(), requests = [], successes = []
  let reloads = 0, saved
  const task = { id: 'department-task', taskDefinitionKey: 'MATRIX_REVIEW', assigneeUserId: 'leader', processInstanceId: 'round-1' }
  const env = { computed: vue.computed, approvalTodoTask: vue.ref(task), signoffAssignmentState: vue.ref(undefined),
    ...body, controlledFileId: vue.ref('101'), detailLoadSequence: 1,
    workingBrowserLoadedContext: vue.ref({ sequence: 1 }),
    route: { query: { taskId: task.id, processInstanceId: 'round-1' } },
    viewerMode: vue.ref(false), canUploadApplicantTrainingRecord: vue.ref(false),
    approvalProgressScope: vue.ref({ fileId: '101', bpmRound: 'round-1', applicationType: 'UPLOAD' }),
    buildDccControlledFilePreviewSource: (id, context) => ({ id, context }),
    fileDetail: vue.ref({ id: '101', versionNo: 'A/1', processInstanceId: 'round-1', changeType: 'NEW' }),
    isExternalReviewProcess: vue.ref(false), isApprovalUploadHandlingPage: vue.ref(true),
    syncStageProgress: () => {}, message: { success: text => successes.push(text) },
    returnToCompletedTaskInbox: () => navigation.promise,
    reloadAll: () => { reloads++; return reload.promise } }
  env.isWorkingBrowserDetailCurrent = vue.computed(() => Boolean(env.workingBrowserLoadedContext.value && env.fileDetail.value))
  evaluate(['isSignoffTask', 'signoffReadyForReview', 'isActualSignoffReviewPage', 'resolveDetailBodyReadContext', 'detailBodyPreviewState',
    'handleSignoffAssignmentState', 'handleSignoffAssignmentSaved'].map(name => declaration(parent, name)).join('\n')
    + '\nglobalThis.page = { isActualSignoffReviewPage, handleSignoffAssignmentState, handleSignoffAssignmentSaved, detailBodyPreviewState }', env)
  const obsoleteReads = []
  const stopBody = vue.watch(() => env.page.detailBodyPreviewState.value.context, context => {
    if (context?.intent === 'APPROVAL_HISTORY') obsoleteReads.push(context)
  }, { flush: 'sync' })

  const descriptor = parse(fs.readFileSync(path.join(root, 'SupervisorReviewActions.vue'), 'utf8')).descriptor
  const module = { exports: {}, require: name => {
    if (name === 'vue') return vue
    if (name === '@/api/dcc/controlledFile/workflow') return { getControlledFileTaskActionReadiness: async (fileId, payload) => {
      requests.push({ fileId, taskId: payload.taskId })
      return { ready: true, blockers: [] }
    } }
    if (name === './presentation') return { resolveReadSideErrorMessage: error => error.message }
    throw new Error(`Unexpected dependency: ${name}`)
  }, ResizeObserver: class { observe() {} disconnect() {} } }
  evaluate(compileScript(descriptor, { id: 'handoff-actions' }).content, module)
  const Actions = module.exports.default
  Actions.render = () => vue.h('section')
  const renderer = vue.createRenderer({
    createElement: type => ({ type, children: [] }), createText: text => ({ text }), createComment: () => ({}),
    insert: (node, target) => { node.parent = target; target.children.push(node) },
    remove: node => { node.parent.children = node.parent.children.filter(child => child !== node) },
    setText() {}, setElementText() {}, patchProp() {}, parentNode: node => node.parent, nextSibling: () => null
  })
  const app = renderer.createApp({ render: () => env.page.isActualSignoffReviewPage.value
    ? vue.h(Actions, { fileId: '101', taskId: env.approvalTodoTask.value.id, taskName: '实际会签人会签',
      contextKey: 'current-round', blockedReason: '', submitting: false }) : vue.h('section') })
  app.mount({ children: [] })

  const event = { fileId: '101', taskId: task.id, processInstanceId: 'round-1' }
  const assignment = { props: event, context: vue.ref({ assigned: false }), emit: (name, value) => {
    if (name === 'state') env.page.handleSignoffAssignmentState(value)
    if (name === 'saved') saved = env.page.handleSignoffAssignmentSaved()
  } }
  evaluate(declaration(child, 'onSaved') + '\nglobalThis.saved = onSaved', assignment)
  return { env, requests, obsoleteReads, stopBody, successes, navigation, reload, app, get reloads() { return reloads },
    saved: () => saved, complete: () => assignment.saved(event),
    refreshForSigner: user => {
      env.workingBrowserLoadedContext.value = { sequence: env.detailLoadSequence }
      env.fileDetail.value = { id: '101', versionNo: 'A/1', processInstanceId: 'round-1', changeType: 'NEW' }
      env.approvalTodoTask.value = { ...task, assigneeUserId: user }
      env.signoffAssignmentState.value = { fileId: '101', taskId: task.id, assigned: true }
    } }
}

test('successful assignment does not mount review actions with the leader task while inbox navigation is pending', async () => {
  const h = handoff()
  try {
    h.complete()
    await settle()
    assert.equal(h.env.approvalTodoTask.value, null)
    assert.equal(h.env.signoffAssignmentState.value, undefined)
    assert.equal(h.requests.length, 0, '不能以旧负责人身份请求实际会签就绪检查')
    assert.deepEqual(h.obsoleteReads, [], '不能把刚指派成功的旧任务降为历史上下文重新读取正文/申请')
    assert.equal(h.successes.length, 1)
    h.navigation.resolve(true)
    await h.saved()
    assert.equal(h.reloads, 0)
  } finally { h.stopBody(); h.app.unmount() }
})

test('direct-detail assignment waits for reload and the actual recipient still gets readiness checks', async () => {
  const h = handoff()
  try {
    h.complete()
    h.navigation.resolve(false)
    await settle()
    assert.equal(h.reloads, 1)
    assert.equal(h.requests.length, 0)
    h.reload.resolve()
    await h.saved()
    assert.equal(h.env.page.isActualSignoffReviewPage.value, false)
    h.refreshForSigner('recipient')
    await settle()
    assert.deepEqual(h.requests, [{ fileId: '101', taskId: 'department-task' }])
  } finally { h.stopBody(); h.app.unmount() }
})

test('self assignment also requires a fresh task read before enabling independent review', async () => {
  const h = handoff()
  try {
    h.complete()
    h.navigation.resolve(false)
    await settle()
    assert.equal(h.requests.length, 0)
    h.refreshForSigner('leader')
    h.reload.resolve()
    await h.saved()
    await settle()
    assert.equal(h.env.page.isActualSignoffReviewPage.value, true)
    assert.equal(h.requests.length, 1, '刷新后本人仍可独立会签，不能禁掉正常就绪检查')
  } finally { h.stopBody(); h.app.unmount() }
})
