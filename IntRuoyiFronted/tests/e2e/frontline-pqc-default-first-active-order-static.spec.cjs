const assert = require('node:assert/strict')
const { test } = require('node:test')
const { panel, loadPanelFunctions } = require('./frontline-production-panel.cjs')
const mounted = panel.slice(panel.indexOf('onMounted(async'), panel.indexOf('onUnmounted('))
assert.match(
  mounted,
  /const pending = refreshPqcActiveOrdersAndEnsureSelection\(\)[\s\S]*await pending[\s\S]*Object.assign\(draft.fieldValues, buildPqcFieldValues\(\)\)/
)
// 普通入口仅恢复当前员工上次选择的可用订单，不能随意选列表第一行。
for (const [last, expected] of [
  [2, [2]],
  [3, []],
  [4, []],
  [undefined, []]
]) {
  test(`PQC entry: previous order ${last}`, async () => {
    const selected = []
    const ctx = {
      initialHandoffEpoch: 1,
      route: { path: '/pqc', query: { workOrderId: 1 } },
      frontlinePagePath: '/pqc',
      hasReturnNotification: { value: false },
      isPqcMode: { value: true },
      pqcPatrolRoundCreating: { value: false },
      pqcActiveOrderRefreshPromise: undefined,
      hasInitialHandoffQuery: { value: false },
      deviceState: {},
      pqcAutomaticOrderSelectionAttempted: false,
      currentLoginUserId: { value: 17 },
      loadFrontlinePqcActiveOrders: async () => [
        { activeOrderId: 1 },
        { activeOrderId: 2 },
        { activeOrderId: 3, readBlocked: true }
      ],
      readLastSelectedPqcActiveOrderId: (id) => {
        assert.equal(id, 17)
        return last
      },
      handleSelectActiveOrder: async (order) => selected.push(order.activeOrderId)
    }
    const { refreshPqcActiveOrdersAndEnsureSelection: refresh } = loadPanelFunctions(
      ['refreshPqcActiveOrdersAndEnsureSelection'],
      ctx
    )
    await refresh()
    await refresh()
    assert.deepEqual(selected, expected)
  })
}
