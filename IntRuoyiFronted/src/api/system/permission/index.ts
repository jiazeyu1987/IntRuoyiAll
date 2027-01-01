import request from '@/config/axios'

export interface PermissionAssignUserRoleReqVO {
  userId: number
  roleIds: number[]
  registrationTypes?: string[]
  reason: string
  idempotencyKey: string
}

export interface PermissionAssignRoleMenuReqVO {
  roleId: number
  menuIds: number[]
  reason: string
  idempotencyKey: string
}

export interface PermissionAssignRoleDataScopeReqVO {
  roleId: number
  dataScope: number
  dataScopeDeptIds: number[]
  reason: string
  idempotencyKey: string
}

// 查询角色拥有的菜单权限
export const getRoleMenuList = async (roleId: number) => {
  return await request.get({ url: '/system/permission/list-role-menus?roleId=' + roleId })
}

// 赋予角色菜单权限
export const assignRoleMenu = async (data: PermissionAssignRoleMenuReqVO) => {
  return await request.post({ url: '/system/permission/assign-role-menu', data })
}

// 赋予角色数据权限
export const assignRoleDataScope = async (data: PermissionAssignRoleDataScopeReqVO) => {
  return await request.post({ url: '/system/permission/assign-role-data-scope', data })
}

// 查询用户拥有的角色数组
export const getUserRoleList = async (userId: number) => {
  return await request.get({ url: '/system/permission/list-user-roles?userId=' + userId })
}

// 赋予用户角色
export const assignUserRole = async (data: PermissionAssignUserRoleReqVO) => {
  return await request.post({ url: '/system/permission/assign-user-role', data })
}

interface CommonMenuOption {
  id: number
  parentId: number
  name: string
  type: number
}
export interface TenantCommonMenus {
  tenantId: number
  choices: CommonMenuOption[]
  menuIds: number[]
}

export const getTenantCommonMenus = (): Promise<TenantCommonMenus> =>
  request.get({ url: '/system/permission/tenant-common-menus' })

export const saveTenantCommonMenus = (
  data: Omit<PermissionAssignRoleMenuReqVO, 'roleId'> & { tenantId: number }
) => request.post({ url: '/system/permission/tenant-common-menus', data })

export const registrationManagerCode = 'dcc_registration_certificate_approver'
export const getRegistrationScopes = (): Promise<Record<string, string[]>> =>
  request.get({ url: '/system/permission/registration-scopes' })

export interface RoleTargets {
  deptIds: number[]
  excludedUserIds: number[]
  userIds: number[]
  allowDepartments: boolean
}

export const getRoleTargets = (roleId: number): Promise<RoleTargets> =>
  request.get({ url: '/system/permission/role-targets', params: { roleId } })

export const assignRoleDepartments = (data: {
  roleId: number
  expectedDeptIds: number[]
  deptIds: number[]
  expectedExcludedUserIds: number[]
  excludedUserIds: number[]
  reason: string
  idempotencyKey: string
}) => request.post({ url: '/system/permission/assign-role-departments', data })
