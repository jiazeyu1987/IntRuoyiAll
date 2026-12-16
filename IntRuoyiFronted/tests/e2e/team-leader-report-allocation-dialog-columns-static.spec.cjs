const assert = require('node:assert')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const page = fs.readFileSync(
  path.join(repoRoot, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'),
  'utf8'
)
const approvalApi = fs.readFileSync(
  path.join(repoRoot, 'src/api/mes/pro/processpool/teamLeader.ts'),
  'utf8'
)

assert.match(page, /data-team-leader-review-dialog/, '生产组长必须保留正式报工审核窗口。')
assert.match(page, /data-team-leader-submitted-order-context/, '审核窗口必须展示员工提交时选择的订单。')
assert.match(page, /<span>报工订单<\/span>[\s\S]*reviewEvent\.workOrderCode/, '审核窗口必须显示唯一报工订单。')
assert.match(page, /<span>本次报工数量<\/span>[\s\S]*reviewEvent\?\.outputQuantity/, '审核窗口必须显示本次报工数量。')
assert.match(page, /data-team-leader-review-signature/, '审核窗口必须保留电子签名输入。')
assert.doesNotMatch(
  page,
  /data-team-leader-allocation-table|data-team-leader-allocation-summary|formatAllocationOrder|label="分配数量"|新增分配行|确认分配/,
  '审核窗口不得再出现订单和数量分配控件。'
)
assert.match(approvalApi, /url:\s*'\/mes\/pro\/process-pool\/team-leader\/submission\/approve'/,
  '生产报工必须通过固定订单批准接口提交。')
assert.doesNotMatch(approvalApi, /url:\s*'\/mes\/pro\/process-pool\/team-leader\/submission\/allocation\/confirm'/,
  '前端不得再调用可修改订单归属的批准接口。')

console.log('PASS: approval window displays the submitted order without allocation controls')
