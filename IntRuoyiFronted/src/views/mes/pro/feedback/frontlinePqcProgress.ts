import type { FrontlinePqcInspectionRuleKey, FrontlinePqcProcessVO } from '@/api/mes/pro/feedback'

export type PqcProcessFillStatus = 'empty' | 'partial' | 'complete'

// The picker summarizes first inspection and every active patrol round in this group.
// Defaults populated by opening a form are not evidence of user input.
export function getPqcProcessFillStatus(
  process: FrontlinePqcProcessVO,
  groupNo: number | undefined,
  touchedTaskIds: ReadonlySet<number>
): PqcProcessFillStatus {
  const tasks = process.pqcTaskOptions.filter((task) =>
    task.inspectionGroupNo === groupNo && task.taskStatus !== 'CANCELLED' &&
    (task.inspectionRuleKey === 'FIRST' || task.inspectionRuleKey === 'PATROL'))
  const isSubmitted = (task: (typeof tasks)[number]) =>
    task.taskStatus === 'SUBMITTED' || task.taskStatus === 'CONFIRMED'
  const applicableRules = (['FIRST', 'PATROL'] as const).filter((key) =>
    tasks.some((task) => task.inspectionRuleKey === key) ||
    (process.inspectionTypeRules.some((rule) => rule.key === key && rule.required) &&
      process.inspectionItems.some((item) => item.applicableInspectionTypes.includes(key))))
  if (applicableRules.length > 0 && applicableRules.every((key) => {
    const ruleTasks = tasks.filter((task) => task.inspectionRuleKey === key)
    return ruleTasks.length > 0 && ruleTasks.every(isSubmitted)
  })) return 'complete'
  if (tasks.some((task) => isSubmitted(task) || touchedTaskIds.has(task.pqcTaskId) ||
    Boolean(task.returnedSubmission || task.submittedEventId || task.submittedContentHash))) return 'partial'
  return 'empty'
}

export function getPqcProcessProgress(
  processes: FrontlinePqcProcessVO[],
  ruleKey: FrontlinePqcInspectionRuleKey,
  selectedPatrolRound?: number
) {
  const patrolRound =
    selectedPatrolRound ??
    Math.max(
      0,
      ...processes.flatMap((process) =>
        process.pqcTaskOptions
          .filter((task) => task.inspectionRuleKey === 'PATROL' && task.taskStatus !== 'CANCELLED')
          .map((task) => task.roundNo)
      )
    )
  let submittedCount = 0
  let totalCount = 0
  for (const process of processes) {
    const tasks = process.pqcTaskOptions.filter(
      (task) =>
        task.inspectionRuleKey === ruleKey && (ruleKey !== 'PATROL' || task.roundNo === patrolRound)
    )
    const applicable =
      tasks.length > 0 ||
      (ruleKey !== 'FIRST' &&
        process.inspectionTypeRules.some((rule) => rule.key === ruleKey && rule.required) &&
        process.inspectionItems.some((item) => item.applicableInspectionTypes.includes(ruleKey)))
    if (!applicable) continue
    totalCount++
    // A process can contain several item tasks; it counts only after all are submitted.
    if (
      tasks.length > 0 &&
      tasks.every((task) => task.taskStatus === 'SUBMITTED' || task.taskStatus === 'CONFIRMED')
    )
      submittedCount++
  }
  return { submittedCount, totalCount }
}
