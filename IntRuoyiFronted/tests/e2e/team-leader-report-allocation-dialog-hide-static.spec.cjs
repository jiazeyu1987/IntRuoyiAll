const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const readUtf8 = (relativePath) => fs.readFileSync(path.join(repoRoot, relativePath), 'utf8')

const page = readUtf8('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const api = readUtf8('src/api/mes/pro/processpool/teamLeader.ts')

const approvalStart = page.indexOf('const openProductionApproval')
const approvalEnd = page.indexOf('const openCorrection', approvalStart)
assert(approvalStart >= 0 && approvalEnd > approvalStart, '必须能定位生产报工批准入口。')
const approvalOpen = page.slice(approvalStart, approvalEnd)
assert.match(approvalOpen, /reviewDialogMode\.value\s*=\s*'APPROVAL'/)
assert.match(approvalOpen, /requireProductionDisplayedReview\(\)/)

const submitStart = page.indexOf('const submitReview = async () => {')
const submitEnd = page.indexOf('const openCorrection =', submitStart)
assert(submitStart >= 0 && submitEnd > submitStart, '必须能定位生产报工批准提交逻辑。')
const submit = page.slice(submitStart, submitEnd)
assert.match(submit, /approveTeamLeaderProductionReport\([\s\S]*buildReviewSignaturePayload/)
assert.doesNotMatch(submit, /allocationRows|confirmTeamLeaderReportAllocation|allocationMode|allocations/)

const reviewDialogMarker = page.indexOf('data-team-leader-review-dialog')
const reviewDialogStart = page.lastIndexOf('<el-dialog', reviewDialogMarker)
const correctionDialogStart = page.indexOf('data-production-report-correction-dialog', reviewDialogStart)
assert(reviewDialogStart >= 0 && correctionDialogStart > reviewDialogStart, '必须能定位批准弹窗范围。')
const reviewDialog = page.slice(reviewDialogStart, correctionDialogStart)
assert.match(reviewDialog, /data-team-leader-submitted-order-context[\s\S]*报工订单[\s\S]*reviewEvent\?\.workOrderCode[\s\S]*本次报工数量/)
assert.doesNotMatch(reviewDialog, /data-team-leader-allocation-table|分配数量|新增分配行/)
assert.match(reviewDialog, /data-team-leader-review-signature/)

const approveRequest = api.match(/export interface TeamLeaderProductionReportApproveReqVO\s*\{[\s\S]*?\n\}/)?.[0] || ''
assert.match(approveRequest, /expectedReview:[\s\S]*eventId:[\s\S]*signaturePassword:\s*string/)
assert.doesNotMatch(approveRequest, /activeOrderId|allocations|allocationMode/)
assert.match(api, /\/submission\/approve/)
assert.doesNotMatch(api, /\/submission\/allocation\/confirm|confirmTeamLeaderReportAllocation/)

console.log('PASS: production approval keeps the employee-selected order')
