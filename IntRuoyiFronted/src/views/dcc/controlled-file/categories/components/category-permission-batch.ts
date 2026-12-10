import type { ControlledFileCategoryPermissionRuleVO } from '@/api/dcc/controlledFile/fileCategories'

export const buildCategoryPermissionBatch = (
  action: 'EDIT' | 'VIEW' | undefined,
  departmentId: number | undefined,
  scope: 'DEPT' | 'USER',
  userIds: Array<number | string>,
  departmentUsers: Array<{ id: number }>
): ControlledFileCategoryPermissionRuleVO[] => {
  if (action !== 'EDIT' && action !== 'VIEW') throw new Error('请先选择编辑或浏览权限')
  if (!Number.isSafeInteger(departmentId) || !departmentId || departmentId < 1) throw new Error('请选择授权部门')
  if (scope !== 'DEPT' && scope !== 'USER') throw new Error('请选择授权范围')
  const subjects = scope === 'DEPT' ? [departmentId] : [...new Set(userIds.map(String))].map(id => {
    const user = departmentUsers.find(user => String(user.id) === id)
    if (!user) throw new Error('已选人员不在当前部门范围内，请重新选择')
    return user.id
  })
  if (!subjects.length) throw new Error('请选择部门内需要授权的人员')
  return subjects.map(subjectId => ({ actionType: action, subjectType: scope, subjectId,
    scopeType: 'GLOBAL', active: true }))
}
