// EdhrReleaseContentResolver emits Long IDs and the release version as strings.
module.exports = function marketPreview(row, prepareId = `prepared-${row.releaseApprovalWorkTaskId}`) {
  const { releaseApprovalWorkTaskId: task, releaseTransactionId: transaction,
    batchExecutionId, workOrderId, workOrderCode, batchCode, releaseStatus, version } = row
  const snapshot = {
    scopeCode: 'EDHR_RELEASE',
    identity: { sourceTaskId: task, domainSubjectId: transaction },
    workTask: { id: task, businessScopeId: transaction, batchExecutionId, workOrderId },
    release: { id: transaction, version: String(version), releaseStatus,
      batch: { id: batchExecutionId, workOrderId, workOrderCode, batchCode } }
  }
  return { prepareId, content: {
    subjectVersion: `version-${version}`, contentHash: 'preview-hash',
    contentPolicyVersion: 'approval-content-active-order-v2', allowedActions: ['APPROVE'],
    canonicalBusinessContentJson: JSON.stringify(snapshot)
  } }
}
