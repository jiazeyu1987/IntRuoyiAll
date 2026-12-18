const assert = require('node:assert/strict')
const { test } = require('node:test')
const { loadPanelFunctions } = require('./frontline-production-panel.cjs')

// Hold the switch at the async boundary to observe what the operator sees before it settles.
function selection(isPqc) {
  const events = []
  const requests = []
  const deviceState = {
    selectedActiveOrder: {},
    selectedProcess: {},
    employeeSwitchRequestToken: 0
  }
  const context = {}
  const task = { taskId: 5 }
  function pendingSwitch(state, ...args) {
    assert.equal(state, deviceState)
    state.employeeSwitchRequestToken++
    events.push(args)
    return new Promise((resolve, reject) => requests.push({ resolve, reject }))
  }
  const { handleSelectEmployee } = loadPanelFunctions(
    [
      'productionEmployeeSelectionRequestId',
      'confirmPqcPieceContextSwitch',
      'isCurrentLoginEmployee',
      'resolveTemplateCode',
      'handleSelectEmployee'
    ],
    {
      deviceState,
      context,
      isPqcMode: { value: isPqc },
      currentLoginUserId: { value: 10 },
      activePqcTaskOption: { value: task },
      pqcSelectedTaskReadonly: { value: false },
      showingProductionReturn: { value: false },
      employeeTemplateCode: {},
      payloadPreview: {},
      FRONTLINE_TEMPLATE_CODES: { PRODUCTION_SIMPLIFIED: 'PRODUCTION', PQC_SIMPLIFIED: 'PQC' },
      closePicker: () => events.push('closed'),
      showFrontlineError: (error) => events.push(error),
      switchFrontlineActualEmployee: pendingSwitch,
      switchFrontlinePqcActualEmployee: pendingSwitch
    }
  )
  return { select: handleSelectEmployee, context, events, requests, task, deviceState }
}

test('Production closes immediately; only the current switch may update the signer', async () => {
  const { select, context, requests, events, deviceState } = selection(false)
  const first = select({ userId: 10, systemUserId: 10 })
  assert.deepEqual(events, ['closed', [10, 'SYSTEM_USER']])
  const second = select({ userId: 20 })
  assert.deepEqual(events.slice(2), ['closed', [20, 'MES_EMPLOYEE_PROFILE']])
  assert.equal(context.actualEmployeeId, undefined)
  requests[1].resolve({ actualEmployeeId: 20 })
  await second
  requests[0].resolve({ actualEmployeeId: 10 })
  await first
  assert.equal(context.actualEmployeeId, 20)
  const stale = select({ userId: 30 })
  deviceState.selectedProcess = {}
  requests[2].resolve({ actualEmployeeId: 30 })
  await stale
  assert.equal(context.actualEmployeeId, 20)
  const failed = select({ userId: 40 })
  const error = new Error('切换失败')
  requests[3].reject(error)
  await failed
  assert.equal(events.at(-1), error)
  assert.equal(context.actualEmployeeId, 20)
})

test('PQC rejects another employee and waits for the current login before closing', async () => {
  const { select, events, context, requests, task } = selection(true)
  await select({ userId: 20 })
  assert.deepEqual(events, ['过程检验员工必须使用当前登录账号。'])
  const current = select({ userId: 10 })
  assert.deepEqual(events.slice(1), [[task, 10]])
  requests[0].resolve({ actualEmployeeId: 10 })
  await current
  assert.equal(context.actualEmployeeId, 10)
  assert.equal(events.at(-1), 'closed')
})
