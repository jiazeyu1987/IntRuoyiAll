const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const apiPath = path.resolve(process.cwd(), 'src/api/mes/pro/scheduleorder/index.ts')
const pagePath = path.resolve(process.cwd(), 'src/views/mes/pro/scheduleorder/index.vue')
const homeShortcutPath = path.resolve(process.cwd(), 'src/views/mes/home/HomeShortcuts.vue')
const routeEditPagePath = path.resolve(process.cwd(), 'src/views/mes/pro/route/RouteEditPage.vue')
const routeFormContentPath = path.resolve(process.cwd(), 'src/views/mes/pro/route/RouteFormContent.vue')
const routeFlowGraphDesignerPath = path.resolve(process.cwd(), 'src/views/mes/pro/route/RouteFlowGraphDesigner.vue')
const calendarPagePath = path.resolve(process.cwd(), 'src/views/mes/pro/task/calendar/index.vue')
const puhuiPagePath = path.resolve(process.cwd(), 'src/views/mes/pro/puhui-schedule/index.vue')
const columnSettingsPath = path.resolve(process.cwd(), 'src/components/UserTableColumnSettings/index.vue')

assert(fs.existsSync(apiPath), 'Schedule order API module must exist.')
assert(fs.existsSync(pagePath), 'Schedule order pool page must exist.')

const apiSource = fs.readFileSync(apiPath, 'utf8')
const pageSource = fs.readFileSync(pagePath, 'utf8')
const homeShortcutSource = fs.readFileSync(homeShortcutPath, 'utf8')
const routeEditPageSource = fs.readFileSync(routeEditPagePath, 'utf8')
const routeFormContentSource = fs.readFileSync(routeFormContentPath, 'utf8')
const routeFlowGraphDesignerSource = fs.readFileSync(routeFlowGraphDesignerPath, 'utf8')
const calendarPageSource = fs.readFileSync(calendarPagePath, 'utf8')
const puhuiPageSource = fs.readFileSync(puhuiPagePath, 'utf8')
const columnSettingsSource = fs.readFileSync(columnSettingsPath, 'utf8')

assert(
  apiSource.includes('/mes/pro/schedule-order/create-from-work-order'),
  'API must call backend create-from-work-order endpoint.'
)
assert(apiSource.includes('/mes/pro/schedule-order/page'), 'API must expose schedule order page query.')
assert(
  apiSource.includes('/mes/pro/schedule-order/process-list'),
  'API must expose schedule order process snapshot query.'
)
assert(
  apiSource.includes('/mes/pro/schedule-order/sync-progress'),
  'API must expose schedule order progress sync endpoint.'
)
assert(
  apiSource.includes('/mes/pro/schedule-order/daily-compare'),
  'API must expose schedule order daily compare endpoint.'
)
assert(
  apiSource.includes('/mes/pro/schedule-order/update'),
  'API must expose schedule order update endpoint.'
)
assert(apiSource.includes('/mes/pro/schedule-order/freeze'), 'API must expose schedule order freeze endpoint.')
assert(apiSource.includes('/mes/pro/schedule-order/batch-delete'), 'API must expose schedule order batch delete endpoint.')
assert(apiSource.includes('/mes/pro/schedule-order/operation-log'), 'API must expose schedule order operation log endpoint.')
assert(apiSource.includes('updateScheduleOrder'), 'API must expose updateScheduleOrder for schedule order pool.')

assert(pageSource.includes('排产工单'), 'Page must show the schedule order area.')
assert(!pageSource.includes('ContentWrap title="来源生产订单"'), 'Schedule order tab must not render the source production work order card.')
assert(!pageSource.includes('ContentWrap title="差异提示"'), 'Schedule order tab must not render the difference hint card.')
assert(!pageSource.includes('activeDiffOrders'), 'Page must not keep a hidden difference hint data path.')
assert(!pageSource.includes('ERP工单编码'), 'Visible copy must use 工单编码 instead of ERP工单编码.')
assert(!pageSource.includes('请输入ERP工单编码'), 'Visible copy must not use ERP工单编码 placeholder.')
const queryFormStart = pageSource.indexOf('<UnifiedListTemplate')
const queryToolbarStart = pageSource.indexOf('<template #table=', queryFormStart)
assert(queryFormStart >= 0 && queryToolbarStart > queryFormStart, 'Schedule order query form must exist.')
const queryFilterSource = pageSource.slice(queryFormStart, queryToolbarStart)
assert(!queryFilterSource.includes('label="排产编码"'), 'Schedule order query form must fold duplicate 排产编码 into quick filter.')
assert(!queryFilterSource.includes('placeholder="请输入排产编码"'), 'Schedule order query form must not render duplicate 排产编码 input.')
assert(!queryFilterSource.includes('label="工单编码"'), 'Schedule order query form must fold duplicate 工单编码 into quick filter.')
assert(!queryFilterSource.includes('placeholder="请输入工单编码"'), 'Schedule order query form must not render duplicate 工单编码 input.')
assert(!queryFilterSource.includes('label="承诺交期"'), 'Schedule order query form must fold duplicate 承诺交期 into quick filter.')
assert(
  pageSource.includes('UnifiedListTemplate') &&
    pageSource.includes(':quick-filter-state="scheduleOrderQuickFilter.state"'),
  'Schedule order page must keep the unified quick filter entry through the list template.'
)
assert(!queryFilterSource.includes('label="快速过滤"'), 'Schedule order query form must not render duplicate quick filter label.')
assert(pageSource.includes(':show-quick-filter-label="false"'), 'Schedule order quick filter must hide its inner 快速过滤 label.')
assert(pageSource.includes("{ key: 'code', label: '排产工单号'"), 'Quick filter must still cover 排产编码.')
assert(pageSource.includes("key: 'completionFilter'"), 'Quick filter must cover 完成状态.')
assert(pageSource.includes("queryParamKey: 'completionFilter'"), '完成状态 must keep the backend completionFilter query contract.')
assert(pageSource.includes("{ key: 'erpWorkOrderCode', label: '来源生产订单号'"), 'Quick filter must still cover 生产订单号.')
assert(pageSource.includes("{ key: 'promiseDate', label: '承诺交期'"), 'Quick filter must still cover 承诺交期.')
assert(!queryFilterSource.includes('label="完成状态"'), 'Schedule order query form must fold 完成状态 into quick filter.')
assert(!pageSource.includes('schedule-order-pool__toolbar-group--query'), 'Schedule order page must not render duplicate search/reset query buttons.')
assert(pageSource.includes(':show-column-reset="false"'), 'Schedule order page must hide column reset action.')
assert(columnSettingsSource.includes('v-if="showReset"'), 'Column settings component must support hiding reset action.')
assert(pageSource.includes('label="数量/进度"'), 'Schedule order list must show a combined quantity/progress column.')
assert(pageSource.includes('schedule-order-pool__quantity-progress'), 'Schedule order list must render quantity/progress composite content.')
assert(pageSource.includes('<el-progress'), 'Schedule order list must render a progress bar.')
for (const key of ['quantity', 'totalQuantity', 'completedQuantity', 'uncompletedQuantity']) {
  assert.ok(pageSource.includes(`formatQuantity(row.${key})`), `Missing formal schedule quantity: ${key}`)
}
assert(pageSource.includes('label="最晚开工"'), 'Schedule order list must show latest start time.')
assert(pageSource.includes('label="计划开工"'), 'Schedule order list must show planned start time.')
assert(pageSource.includes('label="计划完成"'), 'Schedule order list must show planned finish time.')
assert(pageSource.includes('路线版本'), 'Schedule order list must show the frozen route version.')
assert(pageSource.includes('label="差异"'), 'Schedule order list must keep the difference status column.')
assert(
  pageSource.includes('schedule-order-pool__risk-text') &&
    pageSource.includes('schedule-order-pool__warning-text'),
  'Schedule order list must keep start and delivery risk visual indicators.'
)
assert(pageSource.includes('label="当前工序"'), 'Schedule order list must show current running process.')
assert(pageSource.includes('currentProcessName'), 'Schedule order list must render current process name.')
assert(
  pageSource.includes('openCurrentProcessRouteDetail') && pageSource.includes('openRouteDetail'),
  'Schedule order current process name must keep the route detail link.'
)
assert(pageSource.includes("name: 'MesProRouteEdit'"), 'Schedule order route link must open the route edit page.')
assert(pageSource.includes("tab: 'flow'"), 'Schedule order route link must open the route flow tab.')
assert(
  pageSource.includes('routeProcessId: row.currentRouteProcessId ? String(row.currentRouteProcessId) : undefined'),
  'Schedule order route link must pass the current route process id.'
)
assert(routeEditPageSource.includes('route.query.routeProcessId'), 'Route edit page must consume routeProcessId query.')
assert(
  routeEditPageSource.includes(':target-route-process-id="targetRouteProcessId"'),
  'Route edit page must pass target route process id into shared content.'
)
assert(
  routeFormContentSource.includes(':target-route-process-id="targetRouteProcessId"'),
  'Route form content must pass target route process id into the schedule config panel.'
)
assert.match(routeFlowGraphDesignerSource, /props.targetRouteProcessId \|\| normalizeRouteQueryText\(route.query.routeProcessId\)/)
assert.match(routeFlowGraphDesignerSource, /'is-highlight': highlightedRouteProcessId === data.routeNode.routeProcessId/)
assert.match(routeFlowGraphDesignerSource, /流转关系图定位失败：路线工序不存在[\s\S]*highlightedRouteProcessId.value = routeProcessId/)
assert.ok(routeFlowGraphDesignerSource.includes('scrollIntoView'))
assert(
  pageSource.includes("action.targetRouteName === 'MesProRouteEdit'") &&
    pageSource.includes('params: { id: routeId }') &&
    pageSource.includes('delete targetQuery.routeId'),
  'Issue action route config entries must pass routeId as MesProRouteEdit route params.'
)
assert(!pageSource.includes('openAdjustDialog'), 'Schedule order list must not expose legacy adjust action.')
assert(!pageSource.includes('submitScheduleOrderAdjust'), 'Schedule order page must not keep adjust submit code.')
assert(pageSource.includes('调整排产工单'), 'Schedule order page must expose the adjust dialog.')
assert(pageSource.includes('调整'), 'Schedule order list must expose adjust action.')
assert(pageSource.includes('openPriorityDialog'), 'Schedule order page must open the adjust dialog.')
assert(pageSource.includes('submitPriorityAdjust'), 'Schedule order page must submit adjust updates.')
assert(pageSource.includes('plannedStartTime: priorityForm.plannedStartTime'), 'Adjust action must submit planned start time.')
assert(pageSource.includes('交期'), 'Schedule order list must expose promise date action.')
assert(pageSource.includes('冻结'), 'Schedule order list must expose freeze action.')
assert.match(pageSource, /@click="openManualFinishDialog\(row\)"/)
assert.match(pageSource, /@click="openRevokeManualFinishDialog\(row\)"/)
assert.match(pageSource, /await MesProScheduleOrderApi.manualFinishScheduleOrder\(/)
assert(pageSource.includes('openPromiseDateDialog'), 'Schedule order page must open a promise date dialog.')
assert(pageSource.includes('submitPromiseDateReset'), 'Schedule order page must submit promise date updates.')
assert(pageSource.includes('openFreezeDialog'), 'Schedule order page must open a freeze dialog.')
assert(pageSource.includes('submitScheduleOrderFreeze'), 'Schedule order page must submit freeze requests.')
assert(pageSource.includes('submitScheduleOrderDelete'), 'Schedule order page must submit delete requests.')
assert.match(pageSource, /await MesProScheduleOrderApi.revokeManualFinishScheduleOrder\(/)
assert(pageSource.includes('manualFinishDialogVisible'), 'Schedule order page must expose the manual finish dialog state.')
assert(pageSource.includes("label: '完成状态'"), 'Schedule order page must expose completion filtering through quick filter.')
assert(
  (pageSource.match(/v-hasPermi="\['mes:pro-schedule-order:update'\]"/g) || []).length >= 2,
  'Promise date and freeze actions must be protected by mes:pro-schedule-order:update permission.'
)
assert(
  pageSource.includes("v-hasPermi=\"['mes:pro-auto-schedule:replan']\""),
  'Manual replan entry must be protected by mes:pro-auto-schedule:replan permission.'
)
assert(pageSource.includes('label="班次产能"'), 'Process snapshot dialog must show shift capacity total.')
assert(pageSource.includes('label="需要多少个"'), 'Process snapshot dialog must show planned quantity.')
assert(pageSource.includes('label="做了多少个"'), 'Process snapshot dialog must show real completed quantity.')
assert(pageSource.includes('label="状态"'), 'Process snapshot dialog must show per-process status.')
assert(pageSource.includes('label="预计结束"'), 'Process snapshot dialog must show planned end time.')
assert.ok(pageSource.includes('该工单已手工结束；汇总和工序均展示真实生产进度，可撤销结束。'))
assert(
  pageSource.includes('生成排产工单') || pageSource.includes('加入排产工单池'),
  'Schedule order page must expose a source work order admission action.'
)
for (const field of [
  'progressPercent',
  'routeVersion',
  'hourlyCapacityTotal',
  'shiftHours',
  'shiftCapacityTotal',
  'resourceSnapshotJson',
  'latestStartTime',
  'plannedStartTime',
  'plannedEndTime',
  'totalQuantity',
  'completedQuantity',
  'uncompletedQuantity',
  'manualFinished',
  'manualFinishedTime',
  'manualFinishedBy',
  'manualFinishedReason',
  'currentProcessId',
  'currentProcessName',
  'currentProcessProgressPercent',
  'plannedQuantity',
  'actualQuantity',
  'diffQuantity'
]) {
  assert(apiSource.includes(field), `Schedule order API type must include ${field}.`)
}
assert(
  !/v-model="createForm\.quantity"|quantity\s*:\s*createForm\.quantity/.test(pageSource),
  'Schedule quantity must not be user editable or submitted by the frontend.'
)
const admissionSubmitStart = pageSource.indexOf('const submitWorkOrderAdmission')
const admissionSubmitEnd = pageSource.indexOf('\n}', admissionSubmitStart)
assert(admissionSubmitStart >= 0 && admissionSubmitEnd > admissionSubmitStart, 'Admission submit handler must exist.')
const admissionSubmitSource = pageSource.slice(admissionSubmitStart, admissionSubmitEnd)
assert(
  !admissionSubmitSource.includes('priorityNo'),
  'Admission submit must not submit priorityNo.'
)
assert(
  !admissionSubmitSource.includes('promiseDate'),
  'Admission submit must not require or submit promiseDate.'
)
assert(
  !apiSource.includes('totalQuantity: Number(row.totalQuantity ?? row.quantity') &&
    !apiSource.includes('completedQuantity: Number(row.completedQuantity ?? 0') &&
    !apiSource.includes('uncompletedQuantity: Number(row.uncompletedQuantity ?? row.quantity'),
  'Schedule order quantity summary fields must not be synthesized when backend omits them.'
)
assert(
  apiSource.includes('排产工单接口缺少必需字段'),
  'Schedule order API must fail fast when required quantity/progress fields are missing.'
)
assert(
  apiSource.includes('/mes/pro/schedule-order/manual-finish') &&
    apiSource.includes('/mes/pro/schedule-order/revoke-manual-finish'),
  'Schedule order API must expose manual finish and revoke endpoints.'
)
assert(
  pageSource.includes(':row-key="getDailyCompareRowKey"') &&
    pageSource.includes('`${row.planDate}-${row.scheduleOrderProcessId}`'),
  'Daily compare table must use a composite row key for same-day multi-process rows.'
)
assert(
  !/catch\s*\{\s*return null\s*\}/.test(pageSource),
  'Schedule order page must not silently swallow replan request build errors.'
)
// Manual replan now previews and applies in one action. Neither a stale preview nor a
// globally blocked request may reach the write endpoint.
assert.ok(pageSource.includes("const hasReplanPermission = computed(() => checkPermi(['mes:pro-auto-schedule:replan']))"))
assert.match(pageSource, /v-hasPermi="\['mes:pro-auto-schedule:replan'\]"[\s\S]*?@click="applyReplan"/)
const applyStart = pageSource.indexOf('const applyReplan = async () => {')
assert.ok(applyStart >= 0)
const apply = pageSource.slice(applyStart, pageSource.indexOf('\n}', applyStart))
let previous = -1
for (const token of [
  "if (!hasReplanPermission.value) throw new Error('当前账号没有手动重排权限')",
  'await MesProScheduleOrderApi.preflightScheduleOrders(',
  'if (preflightHasGlobalBlockedIssue.value)',
  'await ProTaskAutoScheduleApi.replanPreview(applyRequest, true)',
  'if (!freshPreview?.calendarContextToken)',
  'if (hasGlobalReplanBlockingIssue(freshPreview))',
  'calendarContextToken: freshPreview.calendarContextToken',
  'idempotencyKey: buildReplanApplyIdempotencyKey()',
  'pendingReplanApply.value = pending',
  'await ProTaskAutoScheduleApi.replanApply(pending.payload, true)',
  'pendingReplanApply.value = null',
  'emitter.emit(MES_PRO_TASK_GANTT_REFRESH_EVENT',
  'await getScheduleOrderList(true)'
]) {
  const index = apply.indexOf(token, previous + 1)
  assert.ok(index > previous, `Missing or out of sequence: ${token}`)
  previous = index
}
assert.match(apply, /if \(preflightHasGlobalBlockedIssue.value\) \{\s*throw new Error/)
assert.match(apply, /if \(hasGlobalReplanBlockingIssue\(freshPreview\)\) \{\s*throw new Error/)
assert.match(pageSource, /issue.severity === 'BLOCKING'[\s\S]*blockingIssueCount \?\? 0\) > 0 && !blockingIssues.length\) \{\s*return true/)
assert.match(pageSource, /blockingIssues.some\(\(issue\) => !isAutoScheduleIssueAttributableToWorkOrder\(issue\)\)/)
assert.match(pageSource, /pendingReplanApply \? '重试原请求' : '手动重排'/)
assert(
  /function replanFromToday\(\)[\s\S]*applyScenario\(\(prev\) => \(\{ \.\.\.prev, horizonStart: today \}\), `已从今天 \$\{today\} 开始重排。`\)/.test(
    puhuiPageSource
  ),
  'Puhui top-level manual replan entry must keep the local scenario mutation flow.'
)
assert(
  /<el-button[\s\S]*@click="replanFromToday"[\s\S]*ep:refresh-right[\s\S]*从今天重排/.test(puhuiPageSource),
  'Puhui top-level manual replan entry must keep the original local replan copy and icon.'
)
assert(
  /<el-button type="primary" @click="submitInsertOrder">插入并重排<\/el-button>/.test(puhuiPageSource) &&
    /async function submitInsertOrder\(\)[\s\S]*buildInsertOrderMutation/.test(puhuiPageSource),
  'Puhui insert-and-replan dialog action must keep its local scenario mutation behavior.'
)
assert(
  calendarPageSource.includes('route.query.date') &&
    calendarPageSource.includes('route.query.openShiftEditor'),
  'Schedule calendar page must consume incoming date and shift-editor query context.'
)
assert(
  calendarPageSource.includes('calendarShiftEditorDate.value = editable ? nextDate :') ||
    calendarPageSource.includes('calendarShiftEditorDate.value = openShiftEditor && canEditCalendarDate'),
  'Schedule calendar page must reopen the targeted date in editable shift mode when requested.'
)
assert(
  homeShortcutSource.includes('MesProScheduleOrder'),
  'MES home shortcuts must include the schedule order pool entry.'
)

console.log('PASS: MES schedule order pool static contract')
