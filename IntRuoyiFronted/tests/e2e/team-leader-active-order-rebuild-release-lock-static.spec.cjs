const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')

const source = fs.readFileSync(
  path.resolve(__dirname, '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'),
  'utf8'
)

assert(
  source.includes('preview.hasHistoricalRuntimeData || preview.releaseApplicationCount > 0') &&
    source.includes('已有报工、检验或放行证据，禁止重建；历史记录必须保留。'),
  '当前冲突处理入口必须在已有放行证据时阻止重建并说明保留历史记录'
)

assert(
  !source.includes('将删除 ${preview.releaseApplicationCount} 条放行申请历史'),
  '重建确认文案不能再提示会删除放行申请历史'
)
