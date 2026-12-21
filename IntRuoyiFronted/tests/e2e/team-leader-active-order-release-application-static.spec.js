const assert = require('node:assert')
const fs = require('node:fs')
const path = require('node:path')

const repoRoot = path.resolve(__dirname, '../..')
const readUtf8 = (relativePath) =>
  fs.readFileSync(path.join(repoRoot, relativePath), 'utf8').replace(/\r\n/g, '\n')

const api = readUtf8('src/api/mes/pro/processpool/teamLeader.ts')
const page = readUtf8('src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')

const extractInterface = (source, name) => {
  const matched = source.match(new RegExp(`export interface ${name}\\s*\\{([\\s\\S]*?)\\n\\}`))
  assert.ok(matched, `missing interface ${name}`)
  return matched[1]
}

const extractBlock = (source, start, end) => {
  const startIndex = source.indexOf(start)
  assert.notStrictEqual(startIndex, -1, `missing block start: ${start}`)
  const endIndex = source.indexOf(end, startIndex)
  assert.notStrictEqual(endIndex, -1, `missing block end: ${end}`)
  return source.slice(startIndex, endIndex)
}

const applyRequest = extractInterface(api, 'TeamLeaderActiveOrderReleaseApplyReqVO')
const requestFields = [...applyRequest.matchAll(/^\s*(\w+)\??\s*:/gm)].map((match) => match[1])
assert.deepStrictEqual(
  requestFields,
  ['activeOrderId', 'idempotencyKey', 'applyRemark', 'confirmNoReplenishmentInfo', 'confirmIncompleteProgress',
    'outputSnapshotId', 'wholeOrderRework', 'simulationLossReviewKey'],
  'release apply accepts the selected snapshot and rework confirmation, never a client-supplied quantity.'
)
assert.match(applyRequest, /activeOrderId:\s*number/)
assert.match(applyRequest, /idempotencyKey:\s*string/)
assert.match(applyRequest, /applyRemark\?:\s*string/)
assert.match(applyRequest, /confirmNoReplenishmentInfo\?:\s*boolean/)
assert.match(applyRequest, /confirmIncompleteProgress\?:\s*boolean/)
assert.match(applyRequest, /outputSnapshotId\?:\s*number\s*\|\s*string/)
assert.match(applyRequest, /wholeOrderRework\?:\s*boolean/)
assert.match(applyRequest, /simulationLossReviewKey\?:\s*string/)
assert.doesNotMatch(
  api,
  /clientRequestId/,
  'the frontend must not introduce a second client request id.'
)

const blockerResponse = extractInterface(api, 'TeamLeaderActiveOrderReleaseBlockerRespVO')
for (const field of [
  'blockerType',
  'objectType',
  'objectId',
  'objectCode',
  'reason',
  'suggestion',
  'routeProcessId',
  'processId',
  'fieldCode',
  'cellKey'
]) {
  assert.match(blockerResponse, new RegExp(`\\b${field}\\??\\s*:`), `blocker must type ${field}.`)
}
assert.match(blockerResponse, /routeProcessId\?:\s*string/)
assert.match(blockerResponse, /processId\?:\s*string/)
assert.match(blockerResponse, /fieldCode\?:\s*string/)
assert.match(blockerResponse, /cellKey\?:\s*string/)

assert.match(
  api,
  /export type TeamLeaderActiveOrderReleaseApplicationStatus\s*=\s*\|?\s*'PQC_RELEASE_PENDING'[\s\S]*'PQC_RELEASE_REJECTED'[\s\S]*'REPORT_UPLOAD_PENDING'[\s\S]*'MANAGER_RELEASE_PENDING'[\s\S]*'RELEASED'/,
  'release application status must expose the five persistent workflow states.'
)
const applyResponse = extractInterface(api, 'TeamLeaderActiveOrderReleaseApplyRespVO')
for (const field of [
  'applicationId',
  'activeOrderId',
  'workOrderId',
  'routeId',
  'routeVersionId',
  'pqcReleaseWorkTaskId',
  'status',
  'sourceSnapshotHash',
  'version',
  'appliedAt'
]) {
  assert.match(
    applyResponse,
    new RegExp(`^\\s*${field}\\s*:`, 'm'),
    `${field} must be a required receipt field.`
  )
}
assert.doesNotMatch(applyResponse, /generatedDocuments/, 'V4 must not invent generatedDocuments.')

assert.match(page, /data-team-leader-active-order-release-error/)
assert.match(page, /:title="releaseApplicationErrorMessage"/)
assert.match(page, /blocker\.reason/)
assert.match(page, /blocker\.suggestion/)
assert.doesNotMatch(page, /v-for="blocker in releaseApplicationBlockers"|申请放行阻塞/)

const releaseFlow = extractBlock(
  page,
  'const releaseApplicationIdempotencyKeys',
  'const submitActiveOrderVersionUpgrade'
)
assert.match(
  releaseFlow,
  /const getOrCreateActiveOrderReleaseIdempotencyKey[\s\S]*releaseApplicationIdempotencyKeys\.get\(row\.id\)[\s\S]*releaseApplicationIdempotencyKeys\.set\(row\.id, idempotencyKey\)/,
  'a retry must reuse one stable idempotency key for the active order.'
)
assert.doesNotMatch(
  releaseFlow,
  /idempotencyKey:\s*buildActiveOrderReleaseIdempotencyKey\(row\)/,
  'the submit call must not generate a fresh idempotency key on every retry.'
)
assert.match(
  releaseFlow,
  /applyTeamLeaderActiveOrderRelease\(\{\s*activeOrderId:\s*request\.activeOrderId,[\s\S]*idempotencyKey:\s*request\.idempotencyKey,[\s\S]*confirmIncompleteProgress,[\s\S]*applyRemark\s*:/,
  'the page must submit the three formal M0 request fields.'
)
const applyCall =
  releaseFlow.match(/applyTeamLeaderActiveOrderRelease\(\{([\s\S]*?)\n\s*\},\s*\{/)?.[1]
assert.ok(applyCall, 'the formal apply request payload must be found before checking its fields.')
assert.match(applyCall, /preview\.simulationLossReviewKey \? \{ simulationLossReviewKey: preview\.simulationLossReviewKey \} : \{\}/)
assert.doesNotMatch(
  applyCall,
  /(?:batchExecutionId|releaseTransactionId|releaseApprovalWorkTaskId|sourceSnapshotHash|signatureEvidenceCount|confirmedQuantity|outputQuantity)\s*:/,
  'the apply request must not construct backend ids, source hashes, or signature evidence.'
)
assert.doesNotMatch(
  releaseFlow,
  /result\.(?:batchExecutionId|releaseTransactionId|releaseApprovalWorkTaskId|status|dossierSummary)\s*=(?!=)/,
  'the page must never overwrite ids, status, or evidence from the formal backend receipt.'
)

assert.match(
  releaseFlow,
  /const confirmActiveOrderReleaseApplicationReceipt[\s\S]*await getTeamLeaderActiveOrderRelease\(request\.activeOrderId,/,
  'an uncertain apply response must use the formal read-only active-order receipt keyed by activeOrderId.'
)
assert.match(
  releaseFlow,
  /const isActiveOrderReleaseTransportTimeout[\s\S]*candidate\.isAxiosError === true[\s\S]*candidate\.response == null[\s\S]*candidate\.request != null/,
  'only an Axios transport timeout without a response may enter receipt recovery.'
)
assert.match(
  releaseFlow,
  /catch \(writeError\) \{[\s\S]*if \(isActiveOrderReleaseTransportTimeout\(writeError\)\)[\s\S]*recoverUncertainActiveOrderReleaseApplication\(request, writeError, isCurrent\)[\s\S]*resolveActiveOrderReleaseFailure\(writeError\)[\s\S]*releaseApplicationLocks\.delete\(request\.rowId\)/,
  'the write-error branch must show definitive completion/configuration failures directly and only recover genuinely uncertain responses.'
)
assert.match(
  releaseFlow,
  /releaseApplicationLocks\.set\(row\.id, 'UNCERTAIN'\)/,
  'failed or ambiguous receipt confirmation must enter an explicit uncertain lock state.'
)
assert.match(releaseFlow, /申请响应不确定[\s\S]*请人工核对/)
assert.match(
  page,
  /:disabled="\s*!canApplyActiveOrderRelease\(row\)\s*\|\|\s*isActiveOrderReleaseApplicationLocked\(row\.id\)/,
  'a locally confirmed or uncertain write must disable duplicate submission.'
)
assert.match(page, /data-team-leader-active-order-release-uncertain/)

assert.match(
  releaseFlow,
  /releaseApplicationLocks\.set\(row\.id, 'CONFIRMED_REFRESH_FAILED'\)[\s\S]*`申请已提交，但列表刷新失败：\$\{resolveErrorMessage\(refreshError, '列表刷新失败'\)\}`/,
  'a refresh failure after a formal write receipt must preserve and state the successful write fact.'
)
assert.match(
  releaseFlow,
  /const applyActiveOrderReleaseReceiptToRow\s*=\s*\(\s*row:\s*TeamLeaderActiveOrderRespVO,\s*result:\s*TeamLeaderActiveOrderReleaseApplyRespVO\s*\)\s*=>\s*\{[\s\S]*row\.releaseApplicationId\s*=\s*result\.applicationId[\s\S]*row\.pqcReleaseWorkTaskId\s*=\s*result\.pqcReleaseWorkTaskId[\s\S]*row\.releaseApplicationStatus\s*=\s*result\.status[\s\S]*row\.releaseSourceSnapshotHash\s*=\s*result\.sourceSnapshotHash[\s\S]*row\.releaseApplicationVersion\s*=\s*result\.version/,
  'the page must project the formal backend receipt into the current active-order row.'
)
assert.match(
  releaseFlow,
  /applyActiveOrderReleaseReceiptToRow\(row, result\)[\s\S]*await loadActiveOrders\(\)[\s\S]*const refreshedReceipt = activeOrderOptions\.value\.find\([\s\S]*if \(refreshedReceipt\)\s*(?:\{\s*)?applyActiveOrderReleaseReceiptToRow\(refreshedReceipt, result\)[\s\S]*releaseApplicationLocks\.delete\(row\.id\)/,
  'a successful list request must retain the formal write receipt even when list projection lags.'
)
assert.doesNotMatch(
  releaseFlow,
  /CONFIRMED_NOT_PROJECTED|申请已提交，但列表状态尚未同步，请刷新页面/,
  'a stale list projection must not be shown as a user-facing error after a confirmed write.'
)
assert.match(
  releaseFlow,
  /assertActiveOrderReleaseApplicationReceipt\(result, request\.activeOrderId, !recovered\)/,
  'the UI must consume a formal backend receipt rather than fabricate success state.'
)
assert.doesNotMatch(
  releaseFlow,
  /完工后系统将|以活跃工单明细保存生产、检验、用料和签名记录|无需逐工序绑定批记录模板/,
  'the completion confirmation must not display the removed explanation block.'
)

console.log('PASS: team leader active-order release application static contract')
