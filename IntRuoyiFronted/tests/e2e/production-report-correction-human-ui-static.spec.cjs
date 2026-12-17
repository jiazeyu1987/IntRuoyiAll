const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const workspace = path.resolve(__dirname, '../..')
const pageSource = fs.readFileSync(
  path.join(workspace, 'src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'),
  'utf8'
)
const apiSource = fs.readFileSync(
  path.join(workspace, 'src/api/mes/pro/processpool/eventRevision.ts'),
  'utf8'
)
const teamLeaderApiSource = fs.readFileSync(
  path.join(workspace, 'src/api/mes/pro/processpool/teamLeader.ts'),
  'utf8'
)

const correctionDialog = () => {
  const start = pageSource.indexOf('data-production-report-correction-dialog')
  assert.notEqual(start, -1, '修改报工弹窗应提供稳定的真实路径定位标记')
  const end = pageSource.indexOf('</el-dialog>', start)
  assert.notEqual(end, -1, '修改报工弹窗模板应完整闭合')
  return pageSource.slice(start, end)
}

test('production report correction dialog exposes business fields instead of internal protocol fields', () => {
  const dialog = correctionDialog()

  for (const expected of [
    '报工信息',
    '完成数量',
    '损耗明细',
    '设备参数',
    '本次整改修改差异',
    '修改前',
    '修改后',
    '修改原因',
    '签名凭据',
    '确认修改'
  ]) {
    assert.match(dialog, new RegExp(expected))
  }

  for (const forbidden of [
    '提交事件编号',
    '修改人用户ID',
    '修改签名ID',
    '签名用户ID',
    'payload JSON',
    '签名快照JSON',
    '字段变更JSON'
  ]) {
    assert.doesNotMatch(dialog, new RegExp(forbidden))
  }
})

test('production leader correction uses the business endpoint and signed correction request', () => {
  assert.match(apiSource, /ProcessPoolProductionReportCorrectionReqVO/)
  assert.match(apiSource, /signaturePassword:\s*string/)
  assert.match(apiSource, /\/event-revision\/correct-production-report/)
  assert.match(pageSource, /correctProcessPoolProductionReport\(buildProductionCorrectionRequest\(\)\)/)

  const requestContract = apiSource.slice(
    apiSource.indexOf('export interface ProcessPoolProductionReportCorrectionReqVO'),
    apiSource.indexOf('export const correctProcessPoolProductionReport')
  )
  assert.doesNotMatch(requestContract, /modifiedByUserId/)
  assert.doesNotMatch(requestContract, /revisionSignatureId/)
  assert.doesNotMatch(requestContract, /revisionSignatureUserId/)
  assert.doesNotMatch(requestContract, /revisionSignatureSnapshot/)
  assert.doesNotMatch(requestContract, /changedFields/)
  assert.doesNotMatch(requestContract, /afterPayload/)
})

test('production report correction blocks an unchanged submission before calling the API', () => {
  assert.match(pageSource, /correctionChangePreview/)
  assert.match(pageSource, /没有可提交的变更/)
  assert.match(pageSource, /if \(correctionChangePreview.value.length === 0\) \{\s*throw new Error\('没有可提交的变更'\)/)
  assert.match(correctionDialog(), /v-if="correctionEvent && requiresOwnProductionReturnCorrection\(correctionEvent\)" :data="correctionChangePreview"/)
  assert.match(
    pageSource,
    /const canCorrectSubmission = \(row: ProcessPoolTimelineEventVO\) =>[\s\S]*checkPermi\(\['mes:pro-process-pool:event-revision:update'\]\) &&\s*route.query.handoffReadOnly !== '1' &&\s*!isPqcFormHistoryTab.value &&\s*!row.released &&\s*!\(row.reportAllocations \|\| \[\]\).some\(\(allocation\) => allocation.released\)/
  )
})

test('production report row action moves revision history out of the workbench', () => {
  assert.doesNotMatch(pageSource, /data-production-report-revision-log-dialog/)
  assert.doesNotMatch(pageSource, /data-production-report-revision-log-event-id/)
  assert.doesNotMatch(pageSource, /openRevisionLogs\(row\)/)
  assert.doesNotMatch(pageSource, /getProcessPoolProductionReportRevisionLogs/)
  assert.doesNotMatch(pageSource, />\s*修改记录\s*</)
})

test('production report approval keeps its submitted order through the approval flow', () => {
  assert.doesNotMatch(pageSource, /data-production-report-allocation-event-id/)
  assert.doesNotMatch(pageSource, />\s*分配\s*</)
  assert.match(pageSource, /const openProductionApproval = \(event: ProcessPoolTimelineEventVO\)/)
  assert.match(pageSource, /data-production-report-approve-event-id="String\(row\.id\)"[\s\S]*@click="openProductionApproval\(row\)"/)
  assert.match(pageSource, /reviewDialogMode\.value\s*=\s*'APPROVAL'/)
  assert.match(pageSource, /data-team-leader-submitted-order-context[\s\S]*reviewEvent\?\.workOrderCode/)
  assert.match(pageSource, /approveTeamLeaderProductionReport\(/)
  assert.doesNotMatch(pageSource, /hasOverallocatedProductionAllocation|buildAllocationSubmitLines|allocationSnapshot/)
  assert.match(teamLeaderApiSource, /\/submission\/approve/)
  assert.doesNotMatch(teamLeaderApiSource, /\/submission\/allocation\/confirm|confirmTeamLeaderReportAllocation/)
})

test('disabled batch checkboxes stand out and corrected reports can be approved on their original order', () => {
  assert.match(pageSource, /class="team-leader-workbench__submission-table"[\s\S]*:selectable="canBatchApproveSubmission"/)
  assert.match(
    pageSource,
    /\.team-leader-workbench__submission-table :deep\(\.el-table__body \.el-checkbox\.is-disabled:not\(\.is-checked\) \.el-checkbox__inner\)\s*\{[\s\S]*border:\s*2px solid #[0-9a-f]{6};[\s\S]*background-color:\s*#[0-9a-f]{6};/
  )

  const approveEligibilityStart = pageSource.indexOf('const canApproveProductionSubmission =')
  const approveEligibilityEnd = pageSource.indexOf('const batchApprovalVisible', approveEligibilityStart)
  assert.ok(approveEligibilityStart >= 0 && approveEligibilityEnd > approveEligibilityStart)
  assert.doesNotMatch(pageSource.slice(approveEligibilityStart, approveEligibilityEnd), /isProductionAllocationWithinOutput|hasApprovableProductionAllocation/)
  assert.match(pageSource, /const canBatchApproveSubmission = \(row: ProcessPoolTimelineEventVO\) =>[\s\S]*canApproveProductionSubmission\(row\)/)
  assert.doesNotMatch(pageSource, /confirmTeamLeaderReportAllocation|getCurrentTeamLeaderReportAllocation/)
})

test('production report revision log readable contract remains service-side only', () => {
  assert.match(apiSource, /ProcessPoolProductionReportRevisionLogVO/)
  assert.match(apiSource, /modifiedByName:\s*string/)
  assert.match(apiSource, /signatureConfirmed:\s*boolean/)
  assert.match(apiSource, /\/event-revision\/production-report-logs/)

  const responseContract = apiSource.slice(
    apiSource.indexOf('export interface ProcessPoolProductionReportRevisionLogVO'),
    apiSource.indexOf('export const getProcessPoolProductionReportRevisionLogs')
  )
  for (const forbidden of [
    /eventId/,
    /revisionId/,
    /modifiedByUserId/,
    /revisionSignatureId/,
    /revisionSignatureSnapshot/,
    /fieldCode/,
    /beforePayload/,
    /afterPayload/
  ]) {
    assert.doesNotMatch(responseContract, forbidden)
  }
})
