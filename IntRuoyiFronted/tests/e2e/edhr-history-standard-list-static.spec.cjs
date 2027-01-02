const fs = require('fs')
const path = require('path')
const assert = require('assert')

const repoRoot = path.resolve(__dirname, '..', '..', '..')

const read = (...segments) => fs.readFileSync(path.join(repoRoot, ...segments), 'utf8')

const historyPage = read('IntRuoyiFronted', 'src', 'views', 'mes', 'pro', 'edhr-batch', 'BatchRecordHistoryPage.vue')
const apiFile = read('IntRuoyiFronted', 'src', 'api', 'mes', 'pro', 'edhr', 'batchExecution.ts')
const reqVo = read(
  'IntRuoyiBackend',
  'yudao-module-mes',
  'src',
  'main',
  'java',
  'cn',
  'iocoder',
  'yudao',
  'module',
  'mes',
  'controller',
  'admin',
  'pro',
  'batchrecord',
  'vo',
  'EdhrBatchExecutionPageReqVO.java'
)
const respVo = read(
  'IntRuoyiBackend',
  'yudao-module-mes',
  'src',
  'main',
  'java',
  'cn',
  'iocoder',
  'yudao',
  'module',
  'mes',
  'controller',
  'admin',
  'pro',
  'batchrecord',
  'vo',
  'EdhrBatchHistoryRowRespVO.java'
)
const mapper = read(
  'IntRuoyiBackend',
  'yudao-module-mes',
  'src',
  'main',
  'java',
  'cn',
  'iocoder',
  'yudao',
  'module',
  'mes',
  'dal',
  'mysql',
  'pro',
  'batchrecord',
  'MesProEdhrBatchExecutionMapper.java'
)

assert(historyPage.includes('data-edhr-history-standard-list'), '历史追溯页必须声明标准列表根标识')
const historySources = read('IntRuoyiFronted', 'src', 'views', 'mes', 'pro', 'edhr-batch', 'historySources.ts')
assert(historySources.includes('releasedOnly: filters.releaseApprovedTime?.length ? true : undefined'), '仅指定放行时间时才限定已放行，加入时间筛选须保留作废记录')
assert(historyPage.includes("label: '加入活跃订单时间'") && historySources.includes('joinedDateRange: filters.joinedDateRange'), '历史追溯必须传递加入日期范围')
assert(historyPage.includes('releaseApprovedTime'), '历史追溯页必须发送放行时间过滤参数')
assert(historyPage.includes('data-edhr-history-detail-action'), '历史追溯列表必须提供行内详情按钮')
assert(historyPage.includes('暂无追溯记录'), '合并列表必须显示追溯记录空态')
assert.match(historyPage, /<template #empty>\s*<span v-if="loading \|\| columnLoading" aria-hidden="true"><\/span>\s*<el-empty v-else/, '加载时要有可渲染节点，避免表格显示默认空文案')
assert(historyPage.includes("key: 'statusLabel', label: '状态'"), '合并列表必须展示放行或作废状态')
assert(!historyPage.includes('<EdhrBatchRecordTabs'), '合并列表不得再展示五个页签')

const removedWorkbenchTokens = [
  'getEdhrBatchReviewTimeline',
  'getLatestEdhrBatchArchive',
  'printEdhrBatchArchive',
  'EdhrExecutionReadonlyForm',
  '统一时间线',
  '归档目录',
  '正式批记录',
  '详情批记录',
  '打印'
]
for (const token of removedWorkbenchTokens) {
  assert(!historyPage.includes(token), `历史追溯页不得再包含旧工作台内容: ${token}`)
}

assert(apiFile.includes('productName?: string'), '前端分页请求类型必须支持产品名称过滤')
assert(apiFile.includes('releasedOnly?: boolean'), '前端分页请求类型必须支持 releasedOnly')
assert(apiFile.includes('releaseApprovedTime?: string[]'), '前端分页请求类型必须支持放行时间范围')
assert(apiFile.includes('releaseTransactionId?: number'), '前端分页响应类型必须包含放行事务 ID')
assert(apiFile.includes('releaseStatus?: string'), '前端分页响应类型必须包含放行状态')
assert(apiFile.includes('releaseApprovedAt?: string'), '前端分页响应类型必须包含放行时间')

assert(reqVo.includes('private String productName;'), '后端分页请求必须支持产品名称过滤')
assert(reqVo.includes('private Boolean releasedOnly;'), '后端分页请求必须支持 releasedOnly')
assert(reqVo.includes('private LocalDateTime[] releaseApprovedTime;'), '后端分页请求必须支持放行时间范围')
assert(reqVo.includes('private LocalDate[] joinedDateRange;') && mapper.includes('a.joined_at >= {0} AND a.joined_at < {1}'), '后端必须按正式活跃订单的加入日期筛选')
assert(respVo.includes('private Long releaseTransactionId;'), '后端分页响应必须返回放行事务 ID')
assert(respVo.includes('private String releaseStatus;'), '后端分页响应必须返回放行状态')
assert(respVo.includes('private LocalDateTime releaseApprovedAt;'), '后端分页响应必须返回放行时间')
assert(mapper.includes('Boolean.TRUE.equals(reqVO.getReleasedOnly())'), 'Mapper 必须按 releasedOnly 过滤')
assert(mapper.includes('releasedTransactionExistsSql(reqVO.getReleaseApprovedTime())'), 'Mapper 必须把放行时间范围绑定到正式 RELEASED 事务')
assert(mapper.includes('MesProEdhrBatchExecutionDO::getProductName'), 'Mapper 必须按产品名称过滤')

console.log('edhr-history-standard-list-static: PASS')
