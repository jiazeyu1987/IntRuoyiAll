import type { FrontlinePqcProcessVO } from '@/api/mes/pro/feedback'
import { getPqcProcessProgress } from './frontlinePqcProgress'

export type PqcGroupFillState = 'empty' | 'partial' | 'complete'

// The caller supplies one group's processes; final inspection does not affect this indicator.
export function getPqcGroupFillState(
  processes: FrontlinePqcProcessVO[],
  touchedTaskIds: ReadonlySet<number>
): PqcGroupFillState {
  const tasks = processes.flatMap(process => process.pqcTaskOptions).filter(task =>
    (task.inspectionRuleKey === 'FIRST' || task.inspectionRuleKey === 'PATROL') &&
    task.taskStatus !== 'CANCELLED')
  const rounds = [...new Set(tasks.filter(task => task.inspectionRuleKey === 'PATROL').map(task => task.roundNo))]
  const stages = [
    getPqcProcessProgress(processes, 'FIRST'),
    ...(rounds.length ? rounds.map(round => getPqcProcessProgress(processes, 'PATROL', round))
      : [getPqcProcessProgress(processes, 'PATROL')])
  ].filter(stage => stage.totalCount > 0)
  if (stages.length && stages.every(stage => stage.submittedCount === stage.totalCount)) return 'complete'
  if (tasks.some(task => touchedTaskIds.has(task.pqcTaskId) ||
    task.taskStatus !== 'PENDING' || task.submittedEventId || task.submittedContentHash)) return 'partial'
  return 'empty'
}

export function getPqcInspectionGroups(processes: FrontlinePqcProcessVO[]) {
  const groups = new Map<number, { groupNo: number; hasSubmission: boolean }>()
  for (const process of processes) {
    for (const task of process.pqcTaskOptions) {
      if (!Number.isSafeInteger(task.inspectionGroupNo) || task.inspectionGroupNo <= 0)
        throw new Error('检验任务缺少有效的分组编号，请检查数据库迁移与后端版本。')
      const group = groups.get(task.inspectionGroupNo) || { groupNo: task.inspectionGroupNo, hasSubmission: false }
      group.hasSubmission ||= Boolean(task.submittedEventId || task.submittedContentHash ||
        !['PENDING', 'CANCELLED'].includes(task.taskStatus))
      groups.set(group.groupNo, group)
    }
  }
  return [...groups.values()].sort((a, b) => a.groupNo - b.groupNo)
}

export function getPqcGroupProcesses(processes: FrontlinePqcProcessVO[], groupNo?: number) {
  return processes.map(process => ({
    ...process,
    pqcTaskOptions: process.pqcTaskOptions.filter(task => task.inspectionGroupNo === groupNo)
  }))
}
