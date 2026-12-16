const fs = require('fs')
const path = require('path')
const assert = require('assert')

const root = path.resolve(__dirname, '..', '..')
const page = fs.readFileSync(
  path.join(root, 'src/views/mes/pro/edhr-batch/BatchRecordTestPage.vue'),
  'utf8'
)

assert.match(
  page,
  /<el-tab-pane\s+label="生产作业"\s+name="frontlineProduction"[\s\S]*<el-tab-pane\s+label="报工订单"\s+name="orderAllocation"/,
  '报工订单测试必须作为一线生产后的第四个内部 Tab。'
)
assert.match(
  page,
  /type\s+BatchRecordTestListKey\s*=\s*\|?\s*'productionLeader'\s*\|\s*'frontlinePqc'\s*\|\s*'frontlineProduction'\s*\|\s*'orderAllocation'/,
  '测试列表联合类型必须包含 orderAllocation。'
)
assert.match(
  page,
  /orderAllocation:\s*\{[\s\S]*casePrefix:\s*'批记录测试-报工订单'[\s\S]*testScopePrefix:\s*'报工订单'[\s\S]*\}/,
  '报工订单测试必须具有隔离的测试项名称和测试范围前缀。'
)
assert.match(
  page,
  /data-edhr-batch-record-test-order-allocation-list/,
  '订单分配列表必须提供稳定 DOM 锚点。'
)
assert.match(
  page,
  /<UnifiedListTemplate[\s\S]*data-edhr-batch-record-test-order-allocation-list[\s\S]*table-key="mes\.pro\.edhrBatchRecordTest\.orderAllocation"[\s\S]*:query-model="orderAllocationQueryParams"[\s\S]*:filter-definitions="orderAllocationQuickFilterDefinitions"[\s\S]*:columns="orderAllocationColumns"[\s\S]*:show-column-settings="false"[\s\S]*:single-line-toolbar="true"[\s\S]*:total="filteredOrderAllocationRows\.length"[\s\S]*v-model:page="orderAllocationQueryParams\.pageNo"[\s\S]*v-model:limit="orderAllocationQueryParams\.pageSize"[\s\S]*@pagination="handleOrderAllocationPagination"/,
  '订单分配必须沿用标准列表并拥有独立筛选、列、分页和 table-key。'
)
assert.match(
  page,
  /data-edhr-batch-record-test-order-allocation-list[\s\S]*@click="openCreateRowDialog\('orderAllocation'\)"[\s\S]*data-user-table-key="mes\.pro\.edhrBatchRecordTest\.orderAllocation"[\s\S]*:data="resolveRows\(pagedOrderAllocationRows\)"[\s\S]*openDescriptionEditor\('orderAllocation', row\)[\s\S]*handleDeleteRow\('orderAllocation', row\)/,
  '订单分配列表必须接入新增、表格、修改和删除的正式共享能力。'
)
assert.match(
  page,
  /const\s+orderAllocationRows\s*=\s*ref<BatchRecordTestRow\[]>\(\[/,
  '订单分配必须声明独立的固定测试定义列表。'
)
assert.equal(
  (page.match(/caseName:\s*'批记录测试-报工订单-/g) || []).length,
  8,
  '订单分配测试定义必须固定为八行。'
)

const taskTitles = [
  '提交时选择并固定生产订单',
  '组长按原订单批准整份报工',
  '批准窗口不提供订单改派',
  '驳回补正仍沿用原订单',
  '管理列表与历史显示原报工订单',
  '数量和订单身份保持一致',
  '补正记录保留订单身份',
  '订单状态变化不触发自动改派'
]
for (const title of taskTitles) {
  assert.ok(page.includes(title), `订单分配测试任务必须包含：${title}`)
}

const requiredBusinessTexts = [
  '员工填写报工时必须选择本次生产订单',
  '批准后整份报工继续关联该订单',
  '不提供选择其他订单、拆分数量或修改订单归属的控件',
  '新版本仍绑定原订单',
  '审核状态变化不能改变原订单',
  '不得把数量拆到其他订单或改写原订单',
  '任何修改都不能生成其他订单的数量变更',
  '不能自动转到其他订单'
]
for (const text of requiredBusinessTexts) {
  assert.ok(page.includes(text), `订单分配测试描述必须包含可验证口径：${text}`)
}

assert.match(
  page,
  /const\s+orderAllocationQueryParams\s*=\s*reactive\(\{[\s\S]*pageNo:\s*1[\s\S]*pageSize:\s*10[\s\S]*keyword:\s*''[\s\S]*\}\)/,
  '订单分配必须拥有独立查询和分页状态。'
)
assert.match(
  page,
  /useUserTableColumns\(\s*'mes\.pro\.edhrBatchRecordTest\.orderAllocation'/,
  '订单分配必须拥有独立列配置状态。'
)
assert.match(
  page,
  /useTableQuickFilter\(\s*'mes\.pro\.edhrBatchRecordTest\.orderAllocation'[\s\S]*orderAllocationQuickFilterDefinitions[\s\S]*orderAllocationQueryParams[\s\S]*applyOrderAllocationListFilters/,
  '订单分配必须拥有独立快速筛选状态。'
)
assert.match(
  page,
  /const\s+filteredOrderAllocationRows\s*=\s*computed\([\s\S]*filterBatchRecordTestRows\(orderAllocationRows\.value, keyword\)/,
  '订单分配筛选必须复用正式测试定义筛选函数。'
)
assert.match(
  page,
  /const\s+pagedOrderAllocationRows\s*=\s*computed\([\s\S]*filteredOrderAllocationRows\.value\.slice/,
  '订单分配必须根据独立分页状态输出当前页。'
)
assert.match(
  page,
  /function\s+getBatchRecordTestRowsRef\([\s\S]*listKey\s*===\s*'orderAllocation'\)\s*return\s+orderAllocationRows/,
  '共享 CRUD 分派必须覆盖订单分配列表。'
)
assert.match(
  page,
  /function\s+getBatchRecordTestQueryParams\([\s\S]*listKey\s*===\s*'orderAllocation'\)\s*return\s+orderAllocationQueryParams/,
  '共享新增分页分派必须覆盖订单分配列表。'
)
assert.match(
  page,
  /function\s+captureDefaultBatchRecordTestRows\([\s\S]*orderAllocation:\s*cloneBatchRecordTestRows\(orderAllocationRows\.value\)/,
  '正式默认定义快照必须包含订单分配，保证持久化恢复和租户缓存覆盖第四个 Tab。'
)
assert.match(
  page,
  /function\s+buildCodeReadonlyCasePayload\([\s\S]*testDataText:[\s\S]*definition\.description[\s\S]*analysisMode:\s*'CODE_READONLY'[\s\S]*remark:\s*definition\.description/,
  '每段订单分配文字必须进入 CODE_READONLY 测试数据和结构化检查点。'
)
assert.match(
  page,
  /startCodeReadonlyCodexTestExecution\(\{[\s\S]*targetTenantId:\s*selectedTenantId\.value[\s\S]*caseDefinition:\s*buildCodeReadonlyCasePayload\(row\)/,
  '测试按钮必须继续使用正式 CODE_READONLY 原子执行入口。'
)
assert.doesNotMatch(page, /child_process|spawn\s*\(|execFile|codex(?:\.cmd)?\s+exec/, '浏览器不得裸调 Codex CLI。')
assert.doesNotMatch(page, /catch\s*\{\s*\}/, '页面不得使用空 catch 吞异常。')

console.log('edhr-batch-record-test-order-allocation-static PASS')
