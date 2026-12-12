import type { ControlledFileApplicationRound, ControlledFileRoundFlowContract, DccApplicationType } from '@/api/dcc/controlledFile/applicationRead'
import type { DccTaskStageProgress } from '../shared/approval'
import type { DccEffectiveMode } from '@/api/dcc/controlledFile/workflow'

export interface ApprovalProgressScope {
  fileId: string
  bpmRound: string
  applicationType: DccApplicationType | 'LEGACY' | 'EXTERNAL_REVIEW'
  flowContract?: ControlledFileRoundFlowContract | null
}
export interface ApprovalProgressTask { id?: string; processInstanceId?: string; taskDefinitionKey?: string; status?: number; children?: ApprovalProgressTask[] }
export type ApprovalProgressStage = Omit<DccTaskStageProgress, 'stageCode'> & { stageCode: string }
export const resolveApprovalProgressScope = (input: {
  fileId: string; bpmRound: string; nativeBpmRound?: string; rounds: ControlledFileApplicationRound[]
  approvalDetail?: { processInstance?: { id?: string; businessKey?: string; processDefinitionId?: string }; processDefinition?: { id?: string; key?: string } } | null
}): ApprovalProgressScope => {
  if (!input.fileId || !input.bpmRound || !Array.isArray(input.rounds)) throw new Error('审批进度缺少当前申请轮次，无法读取审批步骤。')
  const matched = input.rounds.filter(row => String(row.controlledFileId) === input.fileId && row.bpmRound === input.bpmRound)
  if (matched.length === 1 && ['UPLOAD', 'REVISION', 'OBSOLETE'].includes(matched[0].applicationType)) {
    return { fileId: input.fileId, bpmRound: input.bpmRound, applicationType: matched[0].applicationType,
      flowContract: matched[0].flowContract }
  }
  const detail = input.approvalDetail
  if (matched.length === 0 && input.nativeBpmRound === input.bpmRound && detail?.processInstance?.id === input.bpmRound
    && detail.processInstance.businessKey === input.fileId && detail.processDefinition?.key === 'dcc-external-file-review'
    && detail.processDefinition.id && detail.processInstance.processDefinitionId === detail.processDefinition.id) {
    return { fileId: input.fileId, bpmRound: input.bpmRound, applicationType: 'EXTERNAL_REVIEW' }
  }
  if (matched.length === 0 && input.nativeBpmRound === input.bpmRound && detail?.processInstance?.id === input.bpmRound
    && detail.processDefinition?.key === 'dcc-controlled-file-approval' && detail.processDefinition.id
    && detail.processInstance.processDefinitionId === detail.processDefinition.id) {
    return { fileId: input.fileId, bpmRound: input.bpmRound, applicationType: 'LEGACY' }
  }
  throw new Error('当前文件与审批流程不匹配，无法读取审批进度，请刷新后重试。')
}
const flattenTasks = (tasks: ApprovalProgressTask[]): ApprovalProgressTask[] => tasks.flatMap(task => [task, ...flattenTasks(task.children || [])])
export const getNativeApprovalFlowUnavailableReason = (scope?: ApprovalProgressScope): string => {
  if (scope?.applicationType === 'EXTERNAL_REVIEW') return ''
  if (!scope || scope.applicationType === 'LEGACY') return '当前申请的审批流程信息未记录，暂时无法展示审批步骤。'
  const flow = scope.flowContract
  if (!flow) return '审批流程信息未记录，暂时无法展示审批顺序。'
  if (String(flow.controlledFileId) !== scope.fileId || flow.bpmRound !== scope.bpmRound
    || flow.applicationType !== scope.applicationType) throw new Error('审批流程与当前申请不匹配，无法展示审批顺序。')
  if (flow.status === 'NOT_RECORDED') return '当前申请的审批流程信息未记录，历史申请证据仍可查阅。'
  if (flow.status === 'UNSUPPORTED_DEFINITION') return '当前审批流程规则不支持展示审批进度，历史申请证据仍可查阅。'
  if (flow.status !== 'READY') throw new Error('当前审批流程状态不支持展示，请联系管理员核对。')
  if (!flow.processDefinitionId || !flow.deploymentId || !/^[a-f0-9]{64}$/.test(flow.definitionDigest))
    throw new Error('审批流程定义信息不完整，无法展示审批进度。')
  const obsolete = scope.applicationType === 'OBSOLETE'
  if (obsolete) {
    if (flow.executionContract !== 'PUBLIC_MATRIX_NATIVE_V1' || flow.flowRule !== 'PUBLIC_V5_OBSOLETE_APPROVAL_END'
      || flow.needTraining !== null || !flow.formInstanceId || !flow.formInstanceCode)
      throw new Error('当前作废申请的审批规则不一致，请联系管理员核对。')
  } else {
    if (typeof flow.needTraining !== 'boolean') throw new Error('当前申请是否需要培训尚未记录，无法展示审批步骤。')
    if (!((flow.executionContract === 'PUBLIC_MATRIX_NATIVE_V1' && flow.flowRule === 'PUBLIC_V5_TRAINING_AFTER_DOCUMENT_CONTROL')
      || (flow.executionContract === 'PUBLIC_MATRIX_NATIVE_V2' && flow.flowRule === 'PUBLIC_V6_DELAYED_EFFECTIVE_CONFIRM'
        && Number.isSafeInteger(flow.attributeRound) && flow.attributeRound > 0)
      || (flow.executionContract === 'LEGACY_V4_ACTION' && flow.flowRule === 'LEGACY_V4_TRAINING_BEFORE_DOCUMENT_CONTROL')))
      throw new Error('当前审批流程规则不支持，无法展示审批进度。')
  }
  return ''
}

export const getNativeApprovalProcessText = (scope?: ApprovalProgressScope): string => {
  if (scope?.applicationType === 'EXTERNAL_REVIEW') return '文控初审 → 会签 → 批准 → 文控终审；按本轮外来文件审批记录展示。'
  if (scope?.applicationType === 'LEGACY') return '按本轮原四级审批记录展示'
  const reason = getNativeApprovalFlowUnavailableReason(scope)
  if (reason) return reason
  const flow = scope!.flowContract!
  if (scope!.applicationType === 'OBSOLETE') return '所属部门主管审核 → 部门负责人签名指派 → 实际会签人会签 → 批准，批准后作废并结束流程。'
  if (flow.flowRule === 'LEGACY_V4_TRAINING_BEFORE_DOCUMENT_CONTROL')
    return '部门负责人签名指派 → 实际会签人会签 → 批准 → 培训（如需） → 文控审核 → 受控 → 文控下发（本轮原流程）。'
  if (flow.flowRule === 'PUBLIC_V6_DELAYED_EFFECTIVE_CONFIRM')
    return '所属部门主管审核 → 部门负责人签名指派 → 实际会签人会签 → 批准 → 文控审核 → 培训（如需） → 延迟方式由原编制人确认生效时间并签名 → 受控 → 生效后自动下发。'
  return '所属部门主管审核 → 部门负责人签名指派 → 实际会签人会签 → 批准 → 文控标准化审核 → 培训（如需） → 受控 → 生效后自动下发。'
}

export const buildNativeApprovalProgress = (scope: ApprovalProgressScope, facts: {
  fileId: string; fileBpmRound?: string; needTraining?: boolean; status?: string; controlledTime?: string | null
  activatedTime?: string | null; distributedTime?: string | null; trainingRecordAvailable?: boolean
  effectiveMode?: DccEffectiveMode | null
  signoffAssignment?: { taskId: string; assigned: boolean }
}, tasks: ApprovalProgressTask[]): ApprovalProgressStage[] => {
  if (scope.applicationType === 'LEGACY' || scope.applicationType === 'EXTERNAL_REVIEW' || scope.fileId !== facts.fileId) throw new Error('原生审批进度上下文无效')
  if (facts.effectiveMode === 'CONTROLLED_IMPORT' && scope.applicationType !== 'OBSOLETE')
    throw new Error('受控导入不是上传或变更申请的生效方式')
  const unavailable = getNativeApprovalFlowUnavailableReason(scope)
  if (unavailable) throw new Error(unavailable)
  const flow = scope.flowContract!
  const currentFacts = facts.fileBpmRound === scope.bpmRound
  const publicFlow = flow.executionContract === 'PUBLIC_MATRIX_NATIVE_V1' || flow.executionContract === 'PUBLIC_MATRIX_NATIVE_V2'
  const confirmationFlow = flow.executionContract === 'PUBLIC_MATRIX_NATIVE_V2'
  const actualTasks = flattenTasks(tasks)
  if (actualTasks.some(task => !task.id || task.processInstanceId !== scope.bpmRound)) throw new Error('审批任务不属于当前BPM轮次')
  const confirmationTasks=actualTasks.filter(task=>task.taskDefinitionKey==='DELAYED_EFFECTIVE_CONFIRM')
  if(confirmationFlow && currentFacts && !['DELAYED','AFTER_STANDARDIZATION_SIGNATURE'].includes(facts.effectiveMode || ''))
    throw new Error('本次新流程生效方式未记录，不能推断延迟确认分支')
  if(confirmationTasks.length>1 || confirmationTasks.length>0 && (!confirmationFlow || currentFacts && facts.effectiveMode!=='DELAYED'))
    throw new Error('延迟确认任务与本次精确执行合同或生效方式不一致')
  if(confirmationFlow && currentFacts && facts.status==='PENDING_DELAYED_EFFECTIVE_CONFIRM' && confirmationTasks.length!==1)
    throw new Error('延迟确认状态缺少本次原编制人的真实确认任务')
  const stages: Array<[string, string]> = [
    ['MATRIX_REVIEW_ASSIGN', '部门负责人签名指派'], ['MATRIX_REVIEW', '实际会签人会签'], ['MATRIX_APPROVAL', '批准']
  ]
  if (publicFlow) stages.unshift(['SUPERVISOR_REVIEW', '所属部门主管审核'])
  if (scope.applicationType !== 'OBSOLETE') {
    if (publicFlow) stages.push(['DOC_CONTROL_REVIEW', '文控标准化审核'])
    if (flow.needTraining) stages.push(['APPLICANT_TRAINING_RECORD', '培训（本次上传人上传线下记录）'])
    if (!publicFlow) stages.push(['DOC_CONTROL_REVIEW', '文控审核'])
    if(confirmationFlow && (currentFacts ? facts.effectiveMode==='DELAYED' : confirmationTasks.length===1))
      stages.push(['DELAYED_EFFECTIVE_CONFIRM','延迟生效确认（原编制人）'])
    stages.push(['CONTROLLED', '受控'], ['DISTRIBUTED', publicFlow ? '生效后自动下发' : '文控下发'])
  }
  return stages.map(([stageCode, stageName], index) => {
    const assignmentNode = stageCode === 'MATRIX_REVIEW_ASSIGN'
    const rows = actualTasks.filter(task => task.taskDefinitionKey === (assignmentNode ? 'MATRIX_REVIEW' : stageCode))
    const exactAssignmentTask = assignmentNode && facts.signoffAssignment
      ? rows.find(task => task.id === facts.signoffAssignment!.taskId)
      : undefined
    const knownAssignedCount = assignmentNode
      ? rows.filter(task => task.status === 2).length + Number(Boolean(exactAssignmentTask && facts.signoffAssignment?.assigned
        && exactAssignmentTask.status !== 2))
      : 0
    const awaitingAssignmentCount = assignmentNode && exactAssignmentTask && facts.signoffAssignment?.assigned === false
      && (exactAssignmentTask.status === 1 || exactAssignmentTask.status === 7) ? 1 : 0
    const waitingForAssignment = !assignmentNode && facts.signoffAssignment?.assigned === false
      && rows.some(task => task.id === facts.signoffAssignment?.taskId)
    const activeRows = rows.filter(task => task.status === 1 || task.status === 7)
    const activeSignoffRows = waitingForAssignment
      ? activeRows.filter(task => task.id !== facts.signoffAssignment?.taskId) : activeRows
    const trainingNode = stageCode === 'APPLICANT_TRAINING_RECORD'
    const trainingCompleted = currentFacts && trainingNode && facts.trainingRecordAvailable === true
      && ((!publicFlow && facts.status === 'PENDING_DOC_CONTROL_REVIEW')
        || ['PENDING_DELAYED_EFFECTIVE_CONFIRM','READY_TO_PUBLISH', 'FINALIZING', 'FINALIZATION_FAILED', 'CONTROLLED_PENDING_EFFECTIVE', 'ACTIVE'].includes(facts.status || '')
        || Boolean(facts.controlledTime))
    const completedFact = currentFacts && (stageCode === 'CONTROLLED' ? Boolean(facts.controlledTime)
      : stageCode === 'DISTRIBUTED' ? Boolean(facts.distributedTime) : trainingCompleted)
    const factNode = trainingNode || stageCode === 'CONTROLLED' || stageCode === 'DISTRIBUTED'
    const totalCount = factNode ? 1 : rows.length
    const approvedCount = assignmentNode ? knownAssignedCount : factNode ? Number(completedFact) : rows.filter(task => task.status === 2).length
    const rejectedCount = assignmentNode ? 0 : rows.filter(task => task.status === 3).length
    const runningCount = assignmentNode ? awaitingAssignmentCount : activeSignoffRows.length
    const isCompleted = totalCount > 0 && approvedCount === totalCount
    const isCurrent = runningCount > 0 || (currentFacts && (
      (trainingNode && facts.status === 'PENDING_APPLICANT_TRAINING_RECORD')
      || (!isCompleted && stageCode === 'CONTROLLED' && ['READY_TO_PUBLISH', 'FINALIZING', 'FINALIZATION_FAILED'].includes(facts.status || ''))
      || (!isCompleted && stageCode === 'DISTRIBUTED' && Boolean(facts.controlledTime)
        && (!publicFlow || (facts.status === 'ACTIVE' && Boolean(facts.activatedTime))))))
    return { stageCode, stageName, stageOrder: index + 1, totalCount, approvedCount, rejectedCount, runningCount,
      waitingCount: Math.max(totalCount - approvedCount - rejectedCount - runningCount, 0), completionText: `${approvedCount}/${totalCount}`,
      sameLayerHint: assignmentNode && approvedCount < totalCount
        ? awaitingAssignmentCount > 0 ? '当前任务等待负责人完成签名指派' : '其余指派状态未由当前任务上下文核验'
        : factNode && !currentFacts ? '本轮阶段证据未记录'
        : isCompleted ? '本阶段已完成' : isCurrent ? '当前阶段待处理' : '待进入本阶段',
      isCurrent, isCompleted, isPending: !isCurrent && !isCompleted }
  })
}
export const resolveSignatureDuty = (signature: { taskId?: string; actionType?: string }, tasks: ApprovalProgressTask[], scope?: ApprovalProgressScope): string => {
  if (!scope || !signature.taskId) return '签名职责未记录'
  const matched = flattenTasks(tasks).filter(task => task.id === signature.taskId && task.processInstanceId === scope.bpmRound)
  if (matched.length !== 1) return '签名职责未记录'
  if (scope.applicationType === 'LEGACY') return '四级审批人'
  const key = matched[0].taskDefinitionKey
  if (key === 'MATRIX_REVIEW') {
    if (signature.actionType === 'ASSIGN') return '部门负责人指派'
    return ['APPROVE', 'REJECT'].includes(signature.actionType || '') ? '会签人' : '签名职责未记录'
  }
  if (!['APPROVE', 'REJECT'].includes(signature.actionType || '')) return '签名职责未记录'
  return ({ SUPERVISOR_REVIEW: '所属部门主管', MATRIX_APPROVAL: '批准人', DOC_CONTROL_REVIEW: '文控审核人', DOC_CONTROL_APPROVAL: '文控批准人', APPLICANT_TRAINING_RECORD: '本次上传人培训记录', DELAYED_EFFECTIVE_CONFIRM: '原编制人延迟生效确认' } as Record<string, string>)[key || ''] || '签名职责未记录'
}

export const resolveRecordedSignatureDuty = (
  signature: { taskId?: string; actionType?: string; meaningCode?: string; processInstanceId?: string | null; versionNo?: string },
  selected?: { processInstanceId?: string | null; versionNo?: string } | null
): string => {
  if (!signature.taskId || !selected?.processInstanceId || !selected.versionNo
    || signature.processInstanceId !== selected.processInstanceId || signature.versionNo !== selected.versionNo)
    return '签名职责未记录'
  const action = signature.actionType
  if (action === 'ASSIGN') return signature.meaningCode === 'MATRIX_REVIEW_ASSIGN' ? '部门负责人指派' : '签名职责未记录'
  if (!['APPROVE', 'REJECT'].includes(action || '')) return '签名职责未记录'
  const stage = ['SUPERVISOR_REVIEW', 'MATRIX_REVIEW', 'MATRIX_APPROVAL', 'DOC_CONTROL_REVIEW', 'DOC_CONTROL_APPROVAL', 'DELAYED_EFFECTIVE_CONFIRM']
    .find(key => signature.meaningCode === `${key}_${action}`)
  return ({ SUPERVISOR_REVIEW: '所属部门主管', MATRIX_REVIEW: '会签人', MATRIX_APPROVAL: '批准人',
    DOC_CONTROL_REVIEW: '文控审核人', DOC_CONTROL_APPROVAL: '文控批准人', DELAYED_EFFECTIVE_CONFIRM: '原编制人延迟生效确认' } as Record<string, string>)[stage || ''] || '签名职责未记录'
}
