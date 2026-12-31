const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '../..')
const workspaceRoot = path.resolve(frontendRoot, '..')
const readUtf8 = (absolutePath) => fs.readFileSync(absolutePath, 'utf8').replace(/\r\n/g, '\n')

const page = readUtf8(path.join(
  frontendRoot,
  'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'
))
const timelineApi = readUtf8(path.join(
  frontendRoot,
  'src/api/mes/pro/processpool/index.ts'
))
const timelineMapper = readUtf8(path.join(
  workspaceRoot,
  'IntRuoyiBackend/yudao-module-mes/src/main/resources/mapper/pro/processpool/MesProProcessPoolTimelineReadMapper.xml'
))
const timelineReadDO = readUtf8(path.join(
  workspaceRoot,
  'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/dal/mysql/pro/processpool/ProcessPoolTimelineEventReadDO.java'
))
const timelineRespVO = readUtf8(path.join(
  workspaceRoot,
  'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/controller/admin/pro/processpool/vo/ProcessPoolTimelineEventRespVO.java'
))
const timelineService = readUtf8(path.join(
  workspaceRoot,
  'IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/processpool/ProcessPoolTimelineServiceImpl.java'
))

const managementTabCount = (page.match(/data-pqc-leader-module-tab-management\b/g) || []).length
const historyTabCount = (page.match(/data-pqc-leader-module-tab-history\b/g) || []).length
assert.ok(managementTabCount > 0, 'PQC management tab must exist.')
assert.equal(
  historyTabCount,
  managementTabCount,
  '每一组 PQC 模块页签都必须在 PQC管理 同级暴露历史表单页签。'
)

assert.match(
  page,
  /<el-tab-pane\s+label="历史表单"\s+name="history"\s+data-pqc-leader-module-tab-history\s*\/>/,
  '历史表单必须是独立 PQC module tab，不能复用 PQC管理 文案。'
)
assert.match(
  page,
  /const activePqcModuleTab = ref<'personnel' \| 'management' \| 'equipment' \| 'detail' \| 'history'>\(\s*props\.showPqcModuleTabs && !Object\.keys\(route\.query\)\.length\s*\? preferredOption\('leader\.inspectionTab', \['personnel', 'management', 'history'\] as const, 'management'\)\s*: 'management'\s*\)/,
  '历史表单可作为个人偏好页签，未设置偏好和带查询参数时默认进入管理。'
)
assert.match(
  page,
  /const showPqcFormHistoryModule = computed\([\s\S]*activePqcModuleTab\.value === 'history'[\s\S]*\)/,
  '历史表单必须有独立显示状态，不能只靠 PQC管理 条件。'
)
assert.match(
  page,
  /showPqcFormHistoryModule\.value[\s\S]*activePqcModuleTab\.value === 'management'/,
  'PQC管理和历史表单必须复用正式 PQC 表格区域。'
)

assert.match(
  page,
  /const PQC_FORM_HISTORY_TABLE_KEY = `\$\{PQC_SUBMISSION_TABLE_KEY\}\.history`/,
  '历史表单必须使用独立列配置 tableKey，避免污染 PQC管理列设置。'
)
assert.match(
  page,
  /const pqcFormHistoryDefaultColumns[\s\S]*key: 'approvedAt'[\s\S]*label: '审核签名'/,
  '历史表单必须保留审核时间字段供筛选，默认列设置同步显示审核签名。'
)
assert.match(
  page,
  /activeLeaderTab\.value === 'PQC'\s*\?[\s\S]*isPqcFormHistoryTab\.value\s*\?\s*pqcFormHistoryColumnControl\s*:\s*pqcSubmissionColumnControl/,
  'PQC管理与历史表单必须选择不同列池。'
)

assert.match(
  page,
  /const isPqcFormHistoryTab = computed\(\s*\(\)\s*=>\s*activeLeaderTab\.value === 'PQC' &&\s*\(activePqcModuleTab\.value === 'history' \|\|\s*\(activePqcModuleTab\.value === 'detail' && pqcDetailSourceTab\.value === 'history'\)\)\s*\)/,
  '历史表单必须有稳定 computed 状态供查询与操作边界复用。'
)
assert.match(
  page,
  /submissionReviewStatus:\s*isPqcFormHistoryTab\.value\s*\?\s*'APPROVED'\s*:\s*activeLeaderTab\.value === 'PQC' \|\| showProductionReportModule\.value\s*\? 'PENDING'\s*:\s*queryParams\.submissionReviewStatus \|\| undefined/,
  '历史表单查询必须强制提交 submissionReviewStatus=APPROVED。'
)
assert.match(
  page,
  /if \(isPqcFormHistoryTab\.value\) \{[\s\S]*queryParams\.submissionReviewStatus = 'APPROVED'[\s\S]*return[\s\S]*\}/,
  '历史表单切换或重置时必须把查询状态保持为 APPROVED。'
)

const approvedAtMarker = page.indexOf('v-if="isPqcFormHistoryTab && isSubmissionColumnVisible(\'approvedAt\')"')
assert.ok(approvedAtMarker >= 0, '历史表单必须存在审核签名列。')
const approvedAtBlock = page.slice(page.lastIndexOf('<el-table-column', approvedAtMarker), page.indexOf('</el-table-column>', approvedAtMarker))
assert.match(approvedAtBlock, /label="审核签名"/, '历史表单审核人员与时间合并为审核签名列。')
assert.match(approvedAtBlock, /v-for="signature in row\.reviewSignatures"/, '历史表单必须逐项显示真实复核签名。')
assert.match(approvedAtBlock, /<SignatureTimeLink[\s\S]*:signature-id="signature\.signatureId"[\s\S]*:signer="signature\.signerName"[\s\S]*:signed-at="signature\.signedAt"[\s\S]*:completed-at="signature\.completedAt" show-signer \/>/,
  '审核签名必须使用每笔正式签名的编号、姓名及时间，入口显示签名人及选择时间，未选时显示同笔签署时间。')
assert.doesNotMatch(approvedAtBlock, /formatDateTime\(row\.submissionReviewedAt\)|\{\{\s*row\.submissionReviewLeaderUser/,
  '审核签名列不得额外叠加审核人字段、人员编号或提交时间。')
assert.match(
  page,
  /const canReviewSubmission = \(row: ProcessPoolTimelineEventVO\) =>\s*route\.query\.handoffReadOnly !== '1' &&\s*!\(isProductionReportHistoryTab\.value \|\| isPqcFormHistoryTab\.value\)[^;]*?!row\.released[^;]*?Boolean\(row\.id\)/,
  '历史表单行不得出现复核入口。'
)
assert.match(
  page,
  /const canCorrectSubmission = \(row: ProcessPoolTimelineEventVO\) =>\s*checkPermi\(\['mes:pro-process-pool:event-revision:update'\]\) &&\s*route\.query\.handoffReadOnly !== '1' &&\s*!isPqcFormHistoryTab\.value &&\s*!row\.released &&[^;]*?Boolean\(row\.id\)/,
  '历史表单行不得出现修改入口。'
)

assert.match(
  timelineApi,
  /submissionReviewLeaderUserName\?:\s*string/,
  '前端时间轴 VO 必须暴露审核通过人姓名字段。'
)
assert.match(
  timelineMapper,
  /review_leader\.nickname AS submissionReviewLeaderUserName/,
  '后端时间轴 mapper 必须读取审核通过人姓名，不能只返回 leader_user_id。'
)
assert.match(
  timelineMapper,
  /LEFT JOIN\s+system_users\s+review_leader[\s\S]*review_leader\.id\s*=\s*latest_submission_review\.leader_user_id[\s\S]*review_leader\.tenant_id\s*=\s*pool_event\.tenant_id[\s\S]*review_leader\.deleted\s*=\s*0/,
  '审核通过人姓名必须按租户和 deleted 标记关联 system_users。'
)
assert.match(
  timelineReadDO,
  /private String submissionReviewLeaderUserName;/,
  '后端读模型必须承载审核通过人姓名。'
)
assert.match(
  timelineRespVO,
  /private String submissionReviewLeaderUserName;/,
  '后端响应 VO 必须返回审核通过人姓名。'
)
assert.match(
  timelineService,
  /\.setSubmissionReviewLeaderUserName\(event\.getSubmissionReviewLeaderUserName\(\)\)/,
  '时间轴服务必须把审核通过人姓名从读模型复制到响应 VO。'
)

console.log('PASS: PQC leader form history tab static contract')
