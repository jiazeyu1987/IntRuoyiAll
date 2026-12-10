const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { ref, computed } = require('vue')
const dayjs = require('dayjs')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/scheduleorder/index.vue'), 'utf8')
const script = source.match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1]
const ast = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
const names = ['applyReplan', 'buildReplanApplySuccessMessage', 'buildReplanApplyIdempotencyKey',
  'REPLAN_UNAPPLIED_CALENDAR_ERROR_CODES', 'isPreflightIssueAttributableToWorkOrder',
  'preflightHasGlobalBlockedIssue', 'hasErpSourceWarning', 'hasGlobalReplanBlockingIssue',
  'isAutoScheduleIssueAttributableToWorkOrder', 'resolveReplanParticipatingScheduleOrderIds',
  'normalizePositiveId', 'resolveReplanTaskWorkOrderId']
const selected = names.map(name => {
  const node = ast.statements.find(item => item.name?.text === name || item.declarationList?.declarations.some(d => d.name.text === name))
  assert.ok(node, `Missing handler: ${name}`)
  return node.getText(ast)
}).join('\n')
const js = ts.transpileModule(selected + '\nreturn { applyReplan }', {
  compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
}).outputText
function deferred() {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
function harness(options = {}) {
  const calls = [], alerts = [], confirmations = []
  const settings = { manualReplanStartOffsetDays: 1, manualReplanRuntimeCapacityBasis: 'PLANNED',
    manualReplanPreserveManualTasks: true, manualReplanReason: '', ...options.settings }
  const state = { selectedScheduleOrders: ref([{ id: 1, workOrderId: 11, code: 'A' }]),
    replanApplyLoading: ref(false), replanError: ref(''), pendingReplanApply: ref(null),
    preflightResult: ref(null), hasReplanPermission: ref(true), lastReplanParticipatingScheduleOrderIds: ref([]) }
  const preview = options.preview || { calendarContextToken: 'calendar-1', tasks: [{ parent: '301_11' }], issues: [], summary: { blockingIssueCount: 0 } }
  const result = options.result || { applied: true, summary: { appliedWorkOrderCount: 1, blockedWorkOrderCount: 0, skippedWorkOrderCount: 0, blockingIssueCount: 0 } }
  let serial = 0
  const bindings = { ...state, dayjs, computed, generateUUID: () => String(++serial),
    console: { error: (...args) => calls.push(['error', ...args]) },
    SchedulerWorkbenchApi: { getPolicySettings: async silent => { calls.push(['settings', silent]); return options.loadSettings ? options.loadSettings() : { ...settings } } },
    MesProScheduleOrderApi: { preflightScheduleOrders: async (request, silent) => {
      calls.push(['preflight', request, silent]); return options.preflight || { result: 'PASS', issues: [] }
    } },
    ProTaskAutoScheduleApi: {
      replanPreview: async (request, silent) => { calls.push(['preview', request, silent]); if (options.previewError) throw options.previewError; return preview },
      replanApply: async (request, silent) => { calls.push(['apply', request, silent]); return options.apply ? options.apply(request) : result }
    },
    isScheduleOrderReplanable: row => row.allowed !== false,
    getScheduleOrderReplanBlockReason: () => '已完成',
    clearScheduleOrderSelection: () => { state.selectedScheduleOrders.value = [] },
    getScheduleOrderList: async silent => { calls.push(['list', silent]); if (options.refreshError) throw new Error('list unavailable'); return true },
    loadLatestSuccessfulScheduleApplyTime: async silent => { calls.push(['latest', silent]); if (options.latestError) throw new Error('latest unavailable') },
    emitter: { emit: (...args) => calls.push(['emit', ...args]) }, MES_PRO_TASK_GANTT_REFRESH_EVENT: 'gantt',
    ElMessageBox: { confirm: async (...args) => { confirmations.push(args); if (options.confirm) return options.confirm(); return 'confirm' }, alert: async (...args) => alerts.push(args) }, h: (_tag, _props, text) => text }
  const handlers = new Function(...Object.keys(bindings), js)(...Object.values(bindings))
  return { ...state, ...handlers, calls, alerts, confirmations, settings }
}
const cases = {
  async cancellation() {
    for (const action of ['cancel', 'close']) {
      const h = harness({ confirm: async () => { throw action } })
      await h.applyReplan()
      assert.equal(h.confirmations.length, 1)
      assert.equal(h.confirmations[0][0], '是否确认重排？')
      assert.equal(h.calls.length, 0, '取消不得发出预检、预览或应用请求')
      assert.equal(h.pendingReplanApply.value, null)
      assert.equal(h.replanError.value, '')
      assert.equal(h.replanApplyLoading.value, false)
    }
  },
  async confirmationFailure() {
    const h = harness({ confirm: async () => { throw new Error('dialog unavailable') } })
    await h.applyReplan()
    assert.match(h.replanError.value, /dialog unavailable/)
    assert.equal(h.calls.some(c => c[0] === 'apply'), false)
  },
  async warningDetails() {
    const h = harness({ result: { applied: true, summary: { blockingIssueCount: 0 },
      issues: [{ severity: 'WARNING', workOrderCode: 'WO-1', materialCode: 'MAT-1', message: '缺少 3 件' },
               { severity: 'WARNING', message: '<script>仅作为文本</script>' }] } })
    await h.applyReplan()
    assert.equal(h.alerts[0][2].type, 'warning')
    assert.match(h.alerts[0][0], /告警 2 条/)
    assert.match(h.alerts[0][0], /WO-1 \/ MAT-1：缺少 3 件/)
    assert.match(h.alerts[0][0], /<script>仅作为文本<\/script>/)
  },
  async success() {
    const h = harness(); await h.applyReplan()
    assert.deepEqual(h.calls.map(c => c[0]), ['settings', 'preflight', 'preview', 'apply', 'emit', 'list', 'latest'])
    const request = h.calls.find(c => c[0] === 'apply')[1]
    assert.deepEqual(request.scheduleOrderIds, [1]); assert.equal(request.startTime, dayjs().add(1, 'day').startOf('day').format('YYYY-MM-DD HH:mm:ss'))
    assert.equal(request.runtimeCapacityBasis, 'PLANNED'); assert.equal(request.preserveManualLockedTasks, true)
    assert.equal(request.erpSourceRiskConfirmed, undefined)
    assert.equal(h.alerts.length, 1); assert.equal(h.alerts[0][1], '排产完成'); assert.equal(h.alerts[0][2].type, 'success')
    assert.deepEqual(h.lastReplanParticipatingScheduleOrderIds.value, [1]); assert.equal(h.replanApplyLoading.value, false)
    for (const call of h.calls.filter(c => ['settings', 'preflight', 'preview', 'apply', 'list', 'latest'].includes(c[0]))) assert.equal(call.at(-1), true)
  },
  async settings() {
    const h = harness({ settings: { manualReplanStartOffsetDays: 0, manualReplanRuntimeCapacityBasis: 'ACTUAL', manualReplanPreserveManualTasks: false, manualReplanReason: ' 调整 ' } })
    await h.applyReplan(); const first = h.calls.find(c => c[0] === 'apply')[1]
    assert.equal(first.startTime, dayjs().startOf('day').format('YYYY-MM-DD HH:mm:ss')); assert.equal(first.reason, undefined)
    assert.equal(first.runtimeCapacityBasis, 'ACTUAL'); assert.equal(first.preserveManualLockedTasks, true)
    h.settings.manualReplanStartOffsetDays = 3; h.selectedScheduleOrders.value = [{ id: 2, workOrderId: 12 }]
    await h.applyReplan(); assert.equal(h.calls.filter(c => c[0] === 'settings').length, 2)
    const last = h.calls.filter(c => c[0] === 'apply').at(-1)[1]
    assert.equal(last.startTime, dayjs().add(3, 'day').startOf('day').format('YYYY-MM-DD HH:mm:ss')); assert.deepEqual(last.scheduleOrderIds, [2])
  },
  async reasonNotRequired() {
    for (const reason of [undefined, 'x'.repeat(501)]) {
      const h = harness({ settings: { manualReplanReason: reason } })
      await h.applyReplan()
      const request = h.calls.find(c => c[0] === 'apply')?.[1]
      assert.ok(request)
      assert.equal(Object.hasOwn(request, 'reason'), false)
    }
  },
  async alwaysPreserveManualTasks() {
    for (const value of [false, undefined, true]) {
      const h = harness({ settings: { manualReplanPreserveManualTasks: value } })
      await h.applyReplan()
      const request = h.calls.find(c => c[0] === 'apply')?.[1]
      assert.ok(request)
      assert.equal(request.preserveManualLockedTasks, true)
    }
  },
  async guards() {
    for (const mode of ['empty', 'permission', 'completed']) {
      const h = harness(); if (mode === 'empty') h.selectedScheduleOrders.value = []
      if (mode === 'permission') h.hasReplanPermission.value = false
      if (mode === 'completed') h.selectedScheduleOrders.value[0].allowed = false
      await h.applyReplan(); assert.ok(h.replanError.value); assert.equal(h.alerts.length, 0)
      assert.equal(h.calls.filter(c => c[0] !== 'error').length, 0)
    }
  },
  async invalidSettings() {
    for (const settings of [{ manualReplanStartOffsetDays: -1 }, { manualReplanStartOffsetDays: 0.5 }, { manualReplanStartOffsetDays: undefined },
      { manualReplanRuntimeCapacityBasis: 'UNKNOWN' }]) {
      const h = harness({ settings }); await h.applyReplan()
      assert.match(h.replanError.value, /设置无效/); assert.equal(h.alerts.length, 0); assert.equal(h.calls.filter(c => c[0] === 'apply').length, 0)
    }
    const h = harness({ loadSettings: () => { throw new Error('settings unavailable') } }); await h.applyReplan()
    assert.match(h.replanError.value, /settings unavailable/); assert.equal(h.calls.some(c => c[0] === 'preflight'), false)
  },
  async blockers() {
    for (const preflight of [{ result: 'BLOCKED', issues: [{ severity: 'BLOCKED', message: '全局日历缺失' }] },
      { result: 'WARN', issues: [{ reasonCode: 'WARN_ERP_SYNC_RECORD_MISSING', workOrderId: 11, message: 'A 缺来源' }] }]) {
      const h = harness({ preflight }); await h.applyReplan()
      assert.match(h.replanError.value, /全局日历缺失|A 缺来源/)
      assert.equal(h.calls.some(c => c[0] === 'apply' || c[0] === 'preview'), false); assert.equal(h.alerts.length, 0)
    }
    for (const preview of [{ tasks: [], issues: [], summary: {} }, { calendarContextToken: 'token', issues: [{ severity: 'BLOCKING', message: '全局冲突' }], summary: { blockingIssueCount: 1 } }]) {
      const h = harness({ preview }); await h.applyReplan(); assert.ok(h.replanError.value)
      assert.equal(h.calls.some(c => c[0] === 'apply'), false); assert.equal(h.alerts.length, 0)
    }
    const h = harness({ previewError: new Error('preview unavailable') }); await h.applyReplan()
    assert.match(h.replanError.value, /preview unavailable/); assert.equal(h.alerts.length, 0)
  },
  async partial() {
    const h = harness({ preflight: { result: 'BLOCKED', issues: [{ severity: 'BLOCKED', workOrderId: 12, message: 'B 不可排' }] },
      preview: { calendarContextToken: 'token', tasks: [{ parent: '301_11' }], issues: [{ severity: 'BLOCKING', workOrderId: 12, message: 'B 不可排' }], summary: { blockingIssueCount: 1 } },
      result: { applied: true, summary: { appliedWorkOrderCount: 1, blockedWorkOrderCount: 1, skippedWorkOrderCount: 2, blockingIssueCount: 1 } } })
    await h.applyReplan(); assert.equal(h.alerts.length, 1); assert.equal(h.alerts[0][2].type, 'warning')
    assert.match(h.alerts[0][0], /应用工单 1 个.*标记阻断 1 个.*跳过 2 个/)
  },
  async unapplied() {
    const h = harness({ result: { applied: false, summary: { appliedWorkOrderCount: 0, blockedWorkOrderCount: 1, skippedWorkOrderCount: 2 } } })
    await h.applyReplan(); assert.equal(h.alerts.length, 1); assert.equal(h.alerts[0][1], '本次未应用排产')
    assert.equal(h.alerts[0][2].type, 'warning'); assert.deepEqual(h.lastReplanParticipatingScheduleOrderIds.value, [])
  },
  async retry() {
    let attempts = 0
    const h = harness({ apply: async () => { if (!attempts++) throw new Error('timeout'); return { applied: true, summary: {} } } })
    await h.applyReplan(); assert.match(h.replanError.value, /timeout/); assert.equal(h.alerts.length, 0); assert.ok(h.pendingReplanApply.value)
    h.settings.manualReplanStartOffsetDays = 5; h.selectedScheduleOrders.value = [{ id: 2, workOrderId: 12 }]
    await h.applyReplan(); const applied = h.calls.filter(c => c[0] === 'apply')
    assert.deepEqual(applied[0][1], applied[1][1]); assert.equal(h.calls.filter(c => c[0] === 'settings').length, 1)
    assert.equal(h.calls.filter(c => c[0] === 'preview').length, 1); assert.equal(h.pendingReplanApply.value, null)
    assert.equal(h.confirmations.length, 1, '原请求重试不重复创建新的确认与预览')
    assert.deepEqual(h.lastReplanParticipatingScheduleOrderIds.value, [1]); assert.equal(h.alerts.length, 1)
  },
  async calendarRetry() {
    let attempts = 0
    const h = harness({ apply: async () => { if (!attempts++) throw Object.assign(new Error('calendar expired'), { code: '1040250011' }); return { applied: true, summary: {} } } })
    await h.applyReplan(); assert.equal(h.pendingReplanApply.value, null)
    await h.applyReplan(); const applied = h.calls.filter(c => c[0] === 'apply')
    assert.notEqual(applied[0][1].idempotencyKey, applied[1][1].idempotencyKey); assert.equal(h.calls.filter(c => c[0] === 'preview').length, 2)
  },
  async refreshFailure() {
    for (const options of [{ refreshError: true }, { latestError: true }]) {
      const h = harness(options); await h.applyReplan()
      assert.match(h.replanError.value, /已应用成功.*页面刷新失败/); assert.equal(h.pendingReplanApply.value, null)
      assert.equal(h.alerts.length, 1); assert.equal(h.alerts[0][1], '排产完成'); assert.equal(h.alerts[0][2].type, 'warning')
      assert.equal(h.calls.filter(c => c[0] === 'emit').length, 1)
    }
  },
  async concurrent() {
    const gate = deferred(); const h = harness({ loadSettings: () => gate.promise })
    const first = h.applyReplan(); assert.equal(h.replanApplyLoading.value, true)
    h.selectedScheduleOrders.value = [{ id: 2, workOrderId: 12 }]
    await h.applyReplan(); assert.equal(h.calls.length, 1)
    assert.equal(h.confirmations.length, 1)
    gate.resolve(h.settings); await first
    const request = h.calls.find(c => c[0] === 'apply')[1]; assert.deepEqual(request.scheduleOrderIds, [1])
    assert.deepEqual(h.lastReplanParticipatingScheduleOrderIds.value, [1])
  }
}
module.exports = { cases, source }
