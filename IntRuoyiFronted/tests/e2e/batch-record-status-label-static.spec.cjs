const assert = require('assert')
const fs = require('fs')
const path = require('path')

const repoRoot = path.resolve(__dirname, '..', '..', '..')
const detailPanelPath = path.join(
  repoRoot,
  'IntRuoyiFronted',
  'src',
  'views',
  'mes',
  'pro',
  'processpool',
  'components',
  'ActiveOrderSubmissionDetailPanel.vue'
)
const detailPanel = fs.readFileSync(detailPanelPath, 'utf8')

assert.doesNotMatch(
  detailPanel,
  /<strong>\s*批记录状态\s*<\/strong>|<span>当前状态<\/span>|detail\.activeOrderStatus\?\.statusLabel/,
  '详情页签上方不展示状态标签和状态值'
)
for (const file of ['edhr-batch/BatchExecutionDetailPage.vue', 'edhr/form-trace/BatchExecutionTraceDrawer.vue']) {
  const page = fs.readFileSync(path.join(repoRoot, 'IntRuoyiFronted/src/views/mes/pro', file), 'utf8')
  assert.match(page, /data-edhr-source-detail-record\s*>\s*<(?:ActiveOrderSubmissionDetailPanel|component\s+:is="ActiveOrderSubmissionDetailPanel")/, file + ' 详情区直接展示页签，不插入来源标题、标签或订单号')
}

console.log('PASS batch-record-status-label-static')
