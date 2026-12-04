import type { FrontlinePqcProcessVO } from '@/api/mes/pro/feedback'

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
