import { defineStore } from 'pinia'
import { filterTestModeMenus, useTestModeStore } from './testMode'
import { store } from '@/store'
import { cloneDeep } from 'lodash-es'
import remainingRouter from '@/router/modules/remaining'
import showroomRoutes from '@/router/modules/showroom'
import { flatMultiLevelRoutes, generateRoute } from '@/utils/routerHelper'
import { CACHE_KEY, useCache } from '@/hooks/web/useCache'
import { isUrl } from '@/utils/is'
import { filterSignatureMenus } from '@/utils/signatureAccess'
import { filterOperationLogMenus } from '@/utils/operationLogAccess'
import { useUserStore } from './user'

const { wsCache } = useCache()
const permissionControlledStaticRoutes = showroomRoutes
const ALWAYS_AVAILABLE_HIDDEN_SHELL_NAMES = new Set(['DccCenterHidden'])
// 仅隐藏指定导航入口，保留已授权路由供业务页面跳转。
const HIDDEN_MODULE_MENU_PATHS = new Set([
  '/mes',
  '/infra',
  '/mdm/form-center/template',
  '/mdm/form-center/parser',
  '/mdm/form-center/inspection-parser',
  '/mes/pro/edhr-config',
  '/mes/pro/edhr-form',
  '/mes/pro/batch-record-form-list',
  '/mes/pro/feedback/edhr-batch-test',
  '/mes/pro/feedback/edhr-form-trace',
  '/mes/md/item-type',
  '/mes/md/unit-measure',
  '/mes/md/item',
  '/mes/pro/mes-process',
  '/system/dept',
  '/system/dict',
  '/system/messages',
  '/system/oauth2',
  '/system/social',
  '/system/area',
  '/system/config-package',
  '/system/codex-test-management',
  '/system/codex-test-record',
  '/system/backup-plan',
  '/system/temporary-role-grant',
  '/system/user/temporary-role-grant'
])
// Skip retired pages before cached server menus are registered as routes.
const removeRetiredMenuPages = (routes: AppCustomRouteRecordRaw[]): AppCustomRouteRecordRaw[] =>
  routes.filter((route) => route.path !== '/mes/pro/feedback/edhr-work-task'
    && route.component !== 'mes/pro/edhr-work-task/WorkTaskBoardPage'
    && route.componentName !== 'SignatureGovernanceMySignature'
    && route.path !== '/signature-governance/my-signature'
    && !(route.path === 'my-signature' && route.component === 'signature-governance/index'))
    .map((route) => ({ ...route, ...(route.children ? { children: removeRetiredMenuPages(route.children) } : {}) }))
    .filter((route) => route.path !== '/signature-governance' || !!route.children?.length)
const ROOT_MENU_ORDER = [
  '/user',
  '/approval-center',
  '/mdm',
  '/showroom',
  '/dcc',
  '/mes/smart-scheduling',
  '/mes/edhr-batch-processing',
  '/system'
]
const orderMenus = (routes: AppRouteRecordRaw[]) => {
  const rank = (route: AppRouteRecordRaw) => {
    const index = ROOT_MENU_ORDER.indexOf(`/${route.path.replace(/^\/+|\/+$/g, '')}`)
    return index === -1 ? ROOT_MENU_ORDER.length : index
  }
  return [...routes].sort((left, right) => rank(left) - rank(right)).map((route) => {
    if (route.path !== '/system' || !route.children) return route
    const signatureRank = (child: AppRouteRecordRaw) =>
      child.path === '/signature-governance' ? 0 : 1
    return {
      ...route,
      children: [...route.children].sort((left, right) => signatureRank(left) - signatureRank(right))
    }
  })
}
const moveProjectCodeToMasterData = (routes: AppRouteRecordRaw[]) => {
  const projectPath = '/mes/md/dcc-project-code'
  const findParent = (items: AppRouteRecordRaw[]): AppRouteRecordRaw | undefined => {
    for (const item of items) {
      if (item.children?.some((child) => child.path === projectPath)) return item
      const parent = item.children && findParent(item.children)
      if (parent) return parent
    }
  }
  const source = findParent(routes)
  if (!source) return
  const target = routes.find((route) => route.path === '/mdm')
  if (!target) throw new Error('DCC项目代码菜单迁移缺少基础数据目录授权，请执行菜单迁移')
  if (source === target) return
  const index = source.children!.findIndex((child) => child.path === projectPath)
  const [projectCode] = source.children!.splice(index, 1)
  target.children = [...(target.children || []), projectCode]
}
const MANAGEMENT_REPRESENTATIVE_HIDDEN_MENU_PATHS = new Set([
  '/mes/pro/feedback/edhr-batch-production-fill',
  '/mes/pro/feedback/edhr-batch-pqc-fill',
  '/mes/pro/production-release/pqc'
])
const filterHiddenModuleMenus = (
  routes: AppRouteRecordRaw[],
  roles: string[],
  currentTenantName = '',
  parentPath = ''
): AppRouteRecordRaw[] =>
  routes.flatMap((route) => {
    const path = route.path.startsWith('/') ? route.path : `${parentPath}/${route.path}`
    const normalizedPath = `/${path.replace(/^\/+|\/+$/g, '')}`
    // 数据同步的子菜单来自后端授权树；同一页面在其他目录仍遵守原隐藏规则。
    const isDataSyncPage = parentPath === '/mes/edhr-data-sync'
    if (!isDataSyncPage && (normalizedPath === '/erp' || normalizedPath.startsWith('/erp/'))) {
      if (!['/erp', '/erp/finance', '/erp/finance/fenbeitong-voucher', '/erp/finance/invoice-voucher-print'].includes(normalizedPath)) {
        return []
      }
      const children = route.children
        ? filterHiddenModuleMenus(route.children, roles, currentTenantName, normalizedPath)
        : undefined
      if (!['/erp/finance/fenbeitong-voucher', '/erp/finance/invoice-voucher-print'].includes(normalizedPath) &&
          !children?.some((child) => !child.meta?.hidden)) {
        return []
      }
      return [{ ...route, ...(children ? { children } : {}) }]
    }
    if (
      HIDDEN_MODULE_MENU_PATHS.has(normalizedPath) ||
      (normalizedPath === '/report' && currentTenantName !== '12月测试') ||
      (!isDataSyncPage && normalizedPath === '/mes/md/erp-stock') ||
      (roles.includes('MES_MANAGEMENT_REPRESENTATIVE') &&
        MANAGEMENT_REPRESENTATIVE_HIDDEN_MENU_PATHS.has(normalizedPath)) ||
      route.meta?.title === '配置中心'
    ) {
      return []
    }
    return [{
      ...route,
      ...(route.children
        ? { children: filterHiddenModuleMenus(route.children, roles, currentTenantName, normalizedPath) }
        : {})
    }]
  })
// 在所有导航过滤完成后向上收敛；原始树用于区分叶子页与子项被全部过滤的目录。
const hideEmptyMenuParents = (
  routes: AppRouteRecordRaw[],
  originalRoutes: AppRouteRecordRaw[]
): AppRouteRecordRaw[] =>
  routes.map((route) => {
    const original = originalRoutes.find(
      (item) => item.path === route.path && item.name === route.name
    )!
    const children = route.children
      ? hideEmptyMenuParents(route.children, original.children || [])
      : undefined
    const hasNoVisibleChildren =
      !!original.children?.length && !children?.some((child) => !child.meta?.hidden)
    return {
      ...route,
      ...(children ? { children } : {}),
      ...(hasNoVisibleChildren ? { meta: { ...route.meta, hidden: true } } : {})
    }
  })
const SIGNATURE_GOVERNANCE_ROUTE_PATH = '/signature-governance'
const SIGNATURE_GOVERNANCE_ROUTE_NAME = 'SignatureGovernance'
const SIGNATURE_RECORDS_ROUTE_PATH = 'signature-records'
const SIGNATURE_RECORDS_ROUTE_NAME = 'SignatureGovernanceSignatureRecords'
const SIGNATURE_RECORDS_ROUTE_TITLE = '签名记录'
const LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_CHILD_PATH = 'overview'
const LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_ROUTE_NAME = 'SignatureGovernanceOverview'
const LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_TITLE = '总览'
const APPROVAL_CENTER_ROUTE_PATH = '/approval-center'
const APPROVAL_CENTER_ROUTE_NAME = 'ApprovalCenter'
const APPROVAL_CENTER_WORKFLOW_MANAGEMENT_ROUTE_NAME = 'ApprovalCenterWorkflowManagement'
const APPROVAL_CENTER_BPM_MODEL_ROUTE_NAME = 'ApprovalCenterBpmModel'
const APPROVAL_CENTER_CC_ROUTE_NAME = 'ApprovalCenterCc'
const PERSONAL_APPROVAL_ROUTE_NAMES = new Set([
  'ApprovalCenterTodo', 'ApprovalCenterDone', 'ApprovalCenterMyInitiated', 'ApprovalCenterCc'
])
const APPROVAL_CENTER_OA_EXAMPLE_ROUTE_NAME = 'ApprovalCenterOaExample'
const APPROVAL_CENTER_WORKFLOW_MANAGEMENT_ROUTE_PATH = 'manager'
const APPROVAL_CENTER_BPM_MODEL_ROUTE_PATH = 'model'
const APPROVAL_CENTER_BPM_MODEL_MENU_PATH = 'manager/model'
const APPROVAL_CENTER_BPM_MODEL_TITLE = '流程模型'
const APPROVAL_CENTER_CC_TITLE = '抄送我的'
const APPROVAL_CENTER_OA_EXAMPLE_TITLE = 'OA 示例'

const normalizeTopLevelRoutePath = (path: string) => {
  if (!path || isUrl(path) || path.startsWith('/')) {
    return path
  }
  return `/${path}`
}

const mergeStaticShowroomRoute = (
  staticRoute: AppRouteRecordRaw,
  dynamicRoute: AppRouteRecordRaw
): AppRouteRecordRaw => {
  const mergedRoute = cloneDeep(staticRoute)
  const dynamicChildren = dynamicRoute.children || []
  const dynamicChildNames = new Set(dynamicChildren.map((child) => String(child.name || '')))
  const dynamicChildPaths = new Set(dynamicChildren.map((child) => String(child.path || '')))

  mergedRoute.children = (mergedRoute.children || []).filter((child) => {
    if (child.meta?.hidden) {
      return true
    }
    return (
      dynamicChildNames.has(String(child.name || '')) ||
      dynamicChildPaths.has(String(child.path || ''))
    )
  })

  mergedRoute.meta = {
    ...mergedRoute.meta,
    icon: dynamicRoute.meta?.icon ?? mergedRoute.meta?.icon,
    title: dynamicRoute.meta?.title ?? mergedRoute.meta?.title,
    alwaysShow: dynamicRoute.meta?.alwaysShow ?? mergedRoute.meta?.alwaysShow,
    hidden: dynamicRoute.meta?.hidden ?? mergedRoute.meta?.hidden
  }
  mergedRoute.redirect = dynamicRoute.redirect ?? mergedRoute.redirect

  return mergedRoute
}

const getRouteName = (route: AppRouteRecordRaw) => String(route.name || '')

const getRoutePath = (route: AppRouteRecordRaw) => String(route.path || '')

const normalizeComparableRoutePath = (path: string) =>
  String(path || '')
    .split('?')[0]
    .replace(/\\/g, '/')
    .replace(/\/+/g, '/')
    .replace(/^\/+/, '')
    .replace(/\/+$/, '')

const isSignatureGovernanceShellRoute = (route: AppRouteRecordRaw) =>
  normalizeTopLevelRoutePath(getRoutePath(route)).replace(/\/+$/, '') ===
    SIGNATURE_GOVERNANCE_ROUTE_PATH || getRouteName(route) === SIGNATURE_GOVERNANCE_ROUTE_NAME

const isLegacySignatureGovernanceOverviewChild = (route: AppRouteRecordRaw) => {
  const routePath = normalizeComparableRoutePath(getRoutePath(route))
  const fullOverviewPath = normalizeComparableRoutePath(
    `${SIGNATURE_GOVERNANCE_ROUTE_PATH}/${LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_CHILD_PATH}`
  )

  return (
    routePath === LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_CHILD_PATH ||
    routePath === fullOverviewPath ||
    getRouteName(route) === LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_ROUTE_NAME ||
    String(route.meta?.title || '') === LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_TITLE
  )
}

const isSignatureRecordsRoute = (route: AppRouteRecordRaw) => {
  const routePath = normalizeComparableRoutePath(getRoutePath(route))
  const fullSignatureRecordsPath = normalizeComparableRoutePath(
    `${SIGNATURE_GOVERNANCE_ROUTE_PATH}/${SIGNATURE_RECORDS_ROUTE_PATH}`
  )

  return (
    routePath === SIGNATURE_RECORDS_ROUTE_PATH ||
    routePath === fullSignatureRecordsPath ||
    getRouteName(route) === SIGNATURE_RECORDS_ROUTE_NAME ||
    String(route.meta?.title || '') === SIGNATURE_RECORDS_ROUTE_TITLE
  )
}

const normalizeSignatureGovernanceLeafChildren = (
  staticRoute: AppRouteRecordRaw,
  dynamicChildren: AppRouteRecordRaw[]
) => {
  if (!isSignatureGovernanceShellRoute(staticRoute)) {
    return dynamicChildren
  }

  return dynamicChildren.map((dynamicChild) => {
    if (!isSignatureRecordsRoute(dynamicChild)) {
      return dynamicChild
    }

    return {
      ...cloneDeep(dynamicChild),
      children: undefined,
      meta: {
        ...dynamicChild.meta,
        alwaysShow: false
      }
    }
  })
}

const filterSignatureGovernanceDynamicChildren = (
  staticRoute: AppRouteRecordRaw,
  dynamicChildren: AppRouteRecordRaw[]
) => {
  if (!isSignatureGovernanceShellRoute(staticRoute)) {
    return dynamicChildren
  }

  return normalizeSignatureGovernanceLeafChildren(
    staticRoute,
    dynamicChildren.filter((dynamicChild) => !isLegacySignatureGovernanceOverviewChild(dynamicChild))
  )
}

const isLegacySignatureGovernanceStandaloneOverviewRoute = (route: AppRouteRecordRaw) => {
  const routePath = normalizeComparableRoutePath(getRoutePath(route))
  const fullOverviewPath = normalizeComparableRoutePath(
    `${SIGNATURE_GOVERNANCE_ROUTE_PATH}/${LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_CHILD_PATH}`
  )

  return (
    routePath === fullOverviewPath ||
    getRouteName(route) === LEGACY_SIGNATURE_GOVERNANCE_OVERVIEW_ROUTE_NAME
  )
}

const resolveSignatureGovernanceChildRedirect = (route: AppRouteRecordRaw) => {
  const routePath = normalizeComparableRoutePath(getRoutePath(route))
  if (!routePath) {
    return ''
  }
  if (routePath.startsWith(`${normalizeComparableRoutePath(SIGNATURE_GOVERNANCE_ROUTE_PATH)}/`)) {
    return `/${routePath}`
  }
  return `${SIGNATURE_GOVERNANCE_ROUTE_PATH}/${routePath}`
}

const resolveSignatureGovernanceRedirect = (
  dynamicChildren: AppRouteRecordRaw[],
  currentRedirect: AppRouteRecordRaw['redirect']
) => {
  const firstAuthorizedChildRedirect = dynamicChildren
    .map((dynamicChild) => resolveSignatureGovernanceChildRedirect(dynamicChild))
    .find((routePath) => !!routePath)

  return firstAuthorizedChildRedirect || currentRedirect
}

const resolveHiddenShellRedirect = (
  staticRoute: AppRouteRecordRaw,
  dynamicRoute: AppRouteRecordRaw,
  currentRedirect: AppRouteRecordRaw['redirect'],
  dynamicChildren: AppRouteRecordRaw[] = dynamicRoute.children || []
) => {
  if (isSignatureGovernanceShellRoute(staticRoute)) {
    return resolveSignatureGovernanceRedirect(dynamicChildren, currentRedirect)
  }

  return dynamicRoute.redirect ?? currentRedirect
}

const getHiddenStaticChildKey = (route: AppRouteRecordRaw) =>
  `${getRouteName(route)}::${getRoutePath(route)}`

const isSameRouteIdentity = (
  staticChild: AppRouteRecordRaw,
  dynamicChild: AppRouteRecordRaw
) => {
  const staticName = getRouteName(staticChild)
  const dynamicName = getRouteName(dynamicChild)
  if (staticName && dynamicName && staticName === dynamicName) {
    return true
  }

  const staticPath = getRoutePath(staticChild)
  const dynamicPath = getRoutePath(dynamicChild)
  return !!staticPath && !!dynamicPath && staticPath === dynamicPath
}

const isApprovalCenterShellRoute = (route: AppRouteRecordRaw) =>
  normalizeTopLevelRoutePath(getRoutePath(route)).replace(/\/+$/, '') === APPROVAL_CENTER_ROUTE_PATH ||
  getRouteName(route) === APPROVAL_CENTER_ROUTE_NAME

const isApprovalCenterWorkflowManagementRoute = (route: AppRouteRecordRaw) =>
  getRouteName(route) === APPROVAL_CENTER_WORKFLOW_MANAGEMENT_ROUTE_NAME ||
  normalizeComparableRoutePath(getRoutePath(route)) === APPROVAL_CENTER_WORKFLOW_MANAGEMENT_ROUTE_PATH

const isApprovalCenterBpmModelRoute = (route: AppRouteRecordRaw) => {
  const routePath = normalizeComparableRoutePath(getRoutePath(route))
  return (
    getRouteName(route) === APPROVAL_CENTER_BPM_MODEL_ROUTE_NAME ||
    routePath === APPROVAL_CENTER_BPM_MODEL_ROUTE_PATH ||
    routePath === APPROVAL_CENTER_BPM_MODEL_MENU_PATH ||
    String(route.meta?.title || '') === APPROVAL_CENTER_BPM_MODEL_TITLE
  )
}

const isApprovalCenterCcRoute = (route: AppRouteRecordRaw) =>
  getRouteName(route) === APPROVAL_CENTER_CC_ROUTE_NAME ||
  normalizeComparableRoutePath(getRoutePath(route)) === 'cc' ||
  String(route.meta?.title || '') === APPROVAL_CENTER_CC_TITLE

const isApprovalCenterOaExampleRoute = (route: AppRouteRecordRaw) =>
  getRouteName(route) === APPROVAL_CENTER_OA_EXAMPLE_ROUTE_NAME ||
  normalizeComparableRoutePath(getRoutePath(route)) === 'oa' ||
  String(route.meta?.title || '') === APPROVAL_CENTER_OA_EXAMPLE_TITLE

const resolveApprovalCenterMenuChildPath = (
  parentPath: string,
  childPath: string
) => {
  const normalizedParentPath = normalizeComparableRoutePath(parentPath)
  const normalizedChildPath = normalizeComparableRoutePath(childPath)
  const approvalCenterPath = normalizeComparableRoutePath(APPROVAL_CENTER_ROUTE_PATH)
  if (!normalizedChildPath || !normalizedParentPath) {
    return normalizedChildPath || normalizedParentPath
  }
  if (normalizedChildPath.startsWith(`${approvalCenterPath}/`)) {
    return normalizedChildPath.slice(approvalCenterPath.length + 1)
  }
  if (
    normalizedChildPath === normalizedParentPath ||
    normalizedChildPath.startsWith(`${normalizedParentPath}/`)
  ) {
    return normalizedChildPath
  }
  return `${normalizedParentPath}/${normalizedChildPath}`.replace(/\/+/g, '/')
}

const hideApprovalCenterMenuRoute = (route: AppRouteRecordRaw): AppRouteRecordRaw => {
  const hiddenRoute = cloneDeep(route)
  hiddenRoute.meta = {
    ...hiddenRoute.meta,
    hidden: true,
    alwaysShow: false
  }
  if (hiddenRoute.children?.length) {
    hiddenRoute.children = hiddenRoute.children.map(hideApprovalCenterMenuRoute)
  }
  return hiddenRoute
}

const createPromotedApprovalCenterModelMenuRoute = (
  workflowManagementRoute: AppRouteRecordRaw,
  modelRoute: AppRouteRecordRaw
): AppRouteRecordRaw => {
  const promotedRoute = cloneDeep(modelRoute)
  promotedRoute.path = resolveApprovalCenterMenuChildPath(
    getRoutePath(workflowManagementRoute),
    getRoutePath(modelRoute)
  )
  promotedRoute.meta = {
    ...promotedRoute.meta,
    hidden: false,
    activeMenu: `${APPROVAL_CENTER_ROUTE_PATH}/${APPROVAL_CENTER_BPM_MODEL_MENU_PATH}`
  }
  return promotedRoute
}

const insertApprovalCenterModelMenuAfterCc = (
  approvalCenterChildren: AppRouteRecordRaw[],
  promotedModelRoute: AppRouteRecordRaw
) => {
  const children: AppRouteRecordRaw[] = []
  let inserted = false

  for (const child of approvalCenterChildren) {
    if (!inserted && isApprovalCenterOaExampleRoute(child)) {
      children.push(promotedModelRoute)
      inserted = true
    }
    children.push(child)
    if (!inserted && isApprovalCenterCcRoute(child)) {
      children.push(promotedModelRoute)
      inserted = true
    }
  }

  if (!inserted) {
    children.push(promotedModelRoute)
  }

  return children
}

const normalizeApprovalCenterWorkflowManagementMenu = (
  approvalCenterRoute: AppRouteRecordRaw
): AppRouteRecordRaw => {
  const normalizedRoute = cloneDeep(approvalCenterRoute)
  const approvalCenterChildren = normalizedRoute.children || []
  const workflowManagementRoute = approvalCenterChildren.find(isApprovalCenterWorkflowManagementRoute)
  if (!workflowManagementRoute) {
    return normalizedRoute
  }

  const modelRoute = (workflowManagementRoute.children || []).find(isApprovalCenterBpmModelRoute)
  const oaExampleRoute = approvalCenterChildren.find(isApprovalCenterOaExampleRoute)
  const hiddenApprovalCenterOaExampleRoute = oaExampleRoute
    ? hideApprovalCenterMenuRoute(oaExampleRoute)
    : undefined
  // 已授权业务审批策略时保留流程管理目录，避免默认管理员菜单被统一隐藏。
  const policyRoute = (workflowManagementRoute.children || []).find(
    (child) => getRouteName(child) === 'ApprovalCenterBpmBusinessApprovalPolicy'
      && !child.meta?.hidden
  )
  if (policyRoute) {
    const visibleWorkflowManagementRoute = cloneDeep(workflowManagementRoute)
    visibleWorkflowManagementRoute.meta = {
      ...visibleWorkflowManagementRoute.meta,
      hidden: false,
      alwaysShow: true
    }
    visibleWorkflowManagementRoute.children = (visibleWorkflowManagementRoute.children || []).map(
      (child) => isApprovalCenterBpmModelRoute(child)
        || getRouteName(child) === 'ApprovalCenterBpmBusinessApprovalPolicy'
        ? child : hideApprovalCenterMenuRoute(child)
    )
    visibleWorkflowManagementRoute.redirect = modelRoute && !modelRoute.meta?.hidden
      ? `${APPROVAL_CENTER_ROUTE_PATH}/${APPROVAL_CENTER_BPM_MODEL_MENU_PATH}`
      : `${APPROVAL_CENTER_ROUTE_PATH}/manager/business-approval-policy`
    normalizedRoute.children = [
      ...insertApprovalCenterModelMenuAfterCc(
        approvalCenterChildren.filter((child) =>
          !isApprovalCenterWorkflowManagementRoute(child)
          && !isApprovalCenterBpmModelRoute(child)
          && !isApprovalCenterOaExampleRoute(child)),
        visibleWorkflowManagementRoute
      ),
      ...(hiddenApprovalCenterOaExampleRoute ? [hiddenApprovalCenterOaExampleRoute] : [])
    ]
    return normalizedRoute
  }
  const hiddenWorkflowManagementRoute = hideApprovalCenterMenuRoute({
    ...workflowManagementRoute,
    children: (workflowManagementRoute.children || []).filter(
      (child) => !isApprovalCenterBpmModelRoute(child)
    )
  })
  const visibleApprovalCenterChildren = approvalCenterChildren.filter(
    (child) =>
      !isApprovalCenterWorkflowManagementRoute(child) &&
      !isApprovalCenterBpmModelRoute(child) &&
      !isApprovalCenterOaExampleRoute(child)
  )

  normalizedRoute.children =
    modelRoute && !modelRoute.meta?.hidden
      ? [
          ...insertApprovalCenterModelMenuAfterCc(
            visibleApprovalCenterChildren,
            createPromotedApprovalCenterModelMenuRoute(workflowManagementRoute, modelRoute)
          ),
          hiddenWorkflowManagementRoute,
          ...(hiddenApprovalCenterOaExampleRoute ? [hiddenApprovalCenterOaExampleRoute] : [])
        ]
      : [
          ...visibleApprovalCenterChildren,
          hiddenWorkflowManagementRoute,
          ...(hiddenApprovalCenterOaExampleRoute ? [hiddenApprovalCenterOaExampleRoute] : [])
        ]

  return normalizedRoute
}

const findMatchingDynamicRoute = (
  staticRoute: AppRouteRecordRaw,
  dynamicRoutes: AppRouteRecordRaw[]
) => {
  return dynamicRoutes.find((dynamicRoute) => isSameRouteIdentity(staticRoute, dynamicRoute))
}

const mergeAuthorizedApprovalCenterChildren = (
  staticChildren: AppRouteRecordRaw[] = [],
  dynamicChildren: AppRouteRecordRaw[] = []
): AppRouteRecordRaw[] => {
  return staticChildren.reduce<AppRouteRecordRaw[]>((authorizedChildren, staticChild) => {
    const dynamicChild = findMatchingDynamicRoute(staticChild, dynamicChildren)
    if (!dynamicChild && !staticChild.meta?.hidden && !PERSONAL_APPROVAL_ROUTE_NAMES.has(getRouteName(staticChild))) {
      return authorizedChildren
    }

    const mergedChild = cloneDeep(staticChild)
    if (dynamicChild) {
      mergedChild.redirect = dynamicChild.redirect ?? mergedChild.redirect
      mergedChild.meta = {
        ...mergedChild.meta,
        title: dynamicChild.meta?.title ?? mergedChild.meta?.title,
        icon: dynamicChild.meta?.icon ?? mergedChild.meta?.icon,
        hidden: dynamicChild.meta?.hidden ?? mergedChild.meta?.hidden,
        alwaysShow: dynamicChild.meta?.alwaysShow ?? mergedChild.meta?.alwaysShow
      }
      if (mergedChild.children?.length) {
        mergedChild.children = mergeAuthorizedApprovalCenterChildren(
          mergedChild.children,
          dynamicChild.children || []
        )
      } else if (dynamicChild.children?.length) {
        mergedChild.children = cloneDeep(dynamicChild.children)
      }
    }

    authorizedChildren.push(mergedChild)
    return authorizedChildren
  }, [])
}

const mergeApprovalCenterRoute = (
  staticRoute: AppRouteRecordRaw,
  dynamicRoute: AppRouteRecordRaw
): AppRouteRecordRaw => {
  const mergedRoute = cloneDeep(staticRoute)
  mergedRoute.children = mergeAuthorizedApprovalCenterChildren(
    staticRoute.children || [],
    dynamicRoute.children || []
  )
  mergedRoute.meta = {
    ...mergedRoute.meta,
    title: dynamicRoute.meta?.title ?? mergedRoute.meta?.title,
    icon: dynamicRoute.meta?.icon ?? mergedRoute.meta?.icon,
    hidden: dynamicRoute.meta?.hidden ?? mergedRoute.meta?.hidden,
    alwaysShow: dynamicRoute.meta?.alwaysShow ?? mergedRoute.meta?.alwaysShow
  }
  mergedRoute.redirect = dynamicRoute.redirect ?? mergedRoute.redirect
  return normalizeApprovalCenterWorkflowManagementMenu(mergedRoute)
}

const mergeHiddenStaticChildWithDynamicChild = (
  staticChild: AppRouteRecordRaw,
  dynamicChild: AppRouteRecordRaw
): AppRouteRecordRaw => {
  const dynamicMeta = dynamicChild.meta || {}
  const staticMeta = staticChild.meta || {}
  const mergedChild = {
    ...cloneDeep(dynamicChild),
    ...cloneDeep(staticChild),
    component: staticChild.component,
    meta: {
      ...dynamicMeta,
      ...staticMeta,
      hidden: dynamicChild.meta?.hidden ?? staticChild.meta?.hidden,
      alwaysShow: dynamicChild.meta?.alwaysShow ?? staticChild.meta?.alwaysShow
    }
  }

  return mergedChild
}

const mergeHiddenStaticShellRoute = (
  staticRoute: AppRouteRecordRaw,
  dynamicRoute: AppRouteRecordRaw
): AppRouteRecordRaw => {
  const mergedRoute = cloneDeep(staticRoute)
  const dynamicChildren = filterSignatureGovernanceDynamicChildren(
    staticRoute,
    dynamicRoute.children || []
  )
  const dynamicChildNames = new Set<string>()
  const dynamicChildPaths = new Set<string>()
  const collectDynamicDescendants = (routes: AppRouteRecordRaw[], parentPath = '') => {
    for (const route of routes) {
      const routeName = String(route.name || '')
      if (routeName) {
        dynamicChildNames.add(routeName)
      }
      const routePath = String(route.path || '')
      const normalizedPath = routePath
        ? `${parentPath}/${routePath}`.replace(/\/+/g, '/').replace(/^\//, '')
        : parentPath
      if (normalizedPath) {
        dynamicChildPaths.add(normalizedPath)
      }
      if (route.children?.length) {
        collectDynamicDescendants(route.children, normalizedPath)
      }
    }
  }
  collectDynamicDescendants(dynamicChildren)
  const hiddenStaticChildren = (staticRoute.children || []).filter((child) => child.meta?.hidden)
  const appendUncoveredHiddenStaticChildren = !isSignatureGovernanceShellRoute(staticRoute)
  const mergedStaticChildKeys = new Set<string>()

  const isHiddenStaticChildCovered = (child: AppRouteRecordRaw) => {
    if (mergedStaticChildKeys.has(getHiddenStaticChildKey(child))) {
      return true
    }

    return (
      dynamicChildNames.has(getRouteName(child)) ||
      dynamicChildPaths.has(getRoutePath(child))
    )
  }

  mergedRoute.children = [
    ...dynamicChildren.map((dynamicChild) => {
      const staticChild = hiddenStaticChildren.find((child) =>
        isSameRouteIdentity(child, dynamicChild)
      )
      if (!staticChild) {
        return cloneDeep(dynamicChild)
      }

      mergedStaticChildKeys.add(getHiddenStaticChildKey(staticChild))
      return mergeHiddenStaticChildWithDynamicChild(staticChild, dynamicChild)
    }),
    ...(appendUncoveredHiddenStaticChildren
      ? hiddenStaticChildren
        .filter((child) => !isHiddenStaticChildCovered(child))
        .map((child) => cloneDeep(child))
      : [])
  ]

  mergedRoute.meta = {
    ...mergedRoute.meta,
    ...dynamicRoute.meta,
    hidden: dynamicRoute.meta?.hidden ?? false
  }
  mergedRoute.redirect = resolveHiddenShellRedirect(
    staticRoute,
    dynamicRoute,
    mergedRoute.redirect,
    dynamicChildren
  )

  return mergedRoute
}

const mergeStaticRoutesWithDynamicRoutes = (
  staticRoutes: AppRouteRecordRaw[],
  dynamicRoutes: AppRouteRecordRaw[],
  permissionControlledRoutes: AppRouteRecordRaw[] = []
) => {
  const mergedStaticRoutes = cloneDeep(staticRoutes)
  const staticRouteNamesToRemove: string[] = []
  const mergedRoutesToReplace: AppRouteRecordRaw[] = []
  // A published module menu owns its config leaf. Do not leave a second static
  // shell with the same named leaf, or merge a dynamic leaf into its own parent.
  const configNames = new Set(['MesEdhrGlobalConfig', 'ErpTableAutoSyncConfig', 'DccRegistrationCertificateConfig', 'InfraBasicConfig'])
  const publishedConfigNames = new Set<string>()
  const collectConfigNames = (routes: AppRouteRecordRaw[]) => {
    for (const route of routes) {
      if (configNames.has(String(route.name))) publishedConfigNames.add(String(route.name))
      if (route.children?.length) collectConfigNames(route.children)
    }
  }
  collectConfigNames(dynamicRoutes)
  for (let index = mergedStaticRoutes.length - 1; index >= 0; index--) {
    const route = mergedStaticRoutes[index]
    // 本人任务随登录开放；无管理菜单授权时替换完整静态外壳，只保留本人列表。
    if (isApprovalCenterShellRoute(route) && !dynamicRoutes.some(isApprovalCenterShellRoute)) {
      const personalRoute = {
        ...route,
        children: (route.children || []).filter(child => PERSONAL_APPROVAL_ROUTE_NAMES.has(getRouteName(child)))
      }
      mergedStaticRoutes[index] = personalRoute
      mergedRoutesToReplace.push(personalRoute)
      continue
    }
    if (route.children?.some(child => publishedConfigNames.has(String(child.name))) &&
        String(route.name).endsWith('ConfigRoot')) {
      staticRouteNamesToRemove.push(String(route.name))
      mergedStaticRoutes.splice(index, 1)
    }
  }
  const controlledStaticRoutes = cloneDeep(permissionControlledRoutes)
  const authorizedStaticRoutes: AppRouteRecordRaw[] = []
  const dynamicRoutesToAdd: AppRouteRecordRaw[] = []

  for (const dynamicRoute of dynamicRoutes) {
    const normalizedDynamicPath = normalizeTopLevelRoutePath(String(dynamicRoute.path || ''))
    if (
      isLegacySignatureGovernanceStandaloneOverviewRoute({
        ...dynamicRoute,
        path: normalizedDynamicPath || dynamicRoute.path
      })
    ) {
      continue
    }
    const findDuplicateStaticRouteIndex = (routes: AppRouteRecordRaw[]) =>
      routes.findIndex((staticRoute) => {
        const normalizedStaticPath = normalizeTopLevelRoutePath(String(staticRoute.path || ''))
        return (
          normalizedStaticPath === normalizedDynamicPath ||
          String(staticRoute.name || '') === String(dynamicRoute.name || '')
        )
      })
    const duplicateStaticRouteIndex = findDuplicateStaticRouteIndex(mergedStaticRoutes)
    const duplicateControlledStaticRouteIndex =
      duplicateStaticRouteIndex === -1 ? findDuplicateStaticRouteIndex(controlledStaticRoutes) : -1

    if (duplicateStaticRouteIndex === -1 && duplicateControlledStaticRouteIndex === -1) {
      dynamicRoutesToAdd.push({
        ...dynamicRoute,
        path: normalizedDynamicPath || dynamicRoute.path
      })
      continue
    }

    const duplicateStaticRoute =
      duplicateStaticRouteIndex !== -1
        ? mergedStaticRoutes[duplicateStaticRouteIndex]
        : controlledStaticRoutes[duplicateControlledStaticRouteIndex]
    if (String(duplicateStaticRoute.name || '') === 'Showroom') {
      const mergedRoute = mergeStaticShowroomRoute(
        duplicateStaticRoute,
        dynamicRoute
      )
      if (duplicateStaticRouteIndex !== -1) {
        mergedStaticRoutes[duplicateStaticRouteIndex] = mergedRoute
      } else {
        authorizedStaticRoutes.push(mergedRoute)
      }
      mergedRoutesToReplace.push(mergedRoute)
      continue
    }

    if (isApprovalCenterShellRoute(duplicateStaticRoute)) {
      const mergedRoute = mergeApprovalCenterRoute(
        duplicateStaticRoute,
        {
          ...dynamicRoute,
          path: normalizedDynamicPath || dynamicRoute.path
        }
      )
      if (duplicateStaticRouteIndex !== -1) {
        mergedStaticRoutes[duplicateStaticRouteIndex] = mergedRoute
      } else {
        authorizedStaticRoutes.push(mergedRoute)
      }
      mergedRoutesToReplace.push(mergedRoute)
      continue
    }

    if (duplicateStaticRoute.meta?.hidden) {
      const mergedRoute = mergeHiddenStaticShellRoute(
        duplicateStaticRoute,
        {
          ...dynamicRoute,
          path: normalizedDynamicPath || dynamicRoute.path
        }
      )
      mergedStaticRoutes[duplicateStaticRouteIndex] = mergedRoute
      mergedRoutesToReplace.push(mergedRoute)
    }
  }

  const registeredRouteNames = new Set(
    [...authorizedStaticRoutes, ...mergedRoutesToReplace]
      .map((route) => String(route.name || ''))
      .filter(Boolean)
  )
  for (const staticRoute of mergedStaticRoutes) {
    const routeName = String(staticRoute.name || '')
    if (
      ALWAYS_AVAILABLE_HIDDEN_SHELL_NAMES.has(routeName) &&
      !registeredRouteNames.has(routeName)
    ) {
      authorizedStaticRoutes.push(staticRoute)
      registeredRouteNames.add(routeName)
    }
  }

  return {
    staticRouteNamesToRemove,
    authorizedStaticRoutes,
    mergedStaticRoutes,
    dynamicRoutesToAdd,
    mergedRoutesToReplace
  }
}

export interface PermissionState {
  currentTenantName: string
  initializationError: string
  staticRouteNamesToRemove: string[]
  routers: AppRouteRecordRaw[]
  addRouters: AppRouteRecordRaw[]
  menuTabRouters: AppRouteRecordRaw[]
}

export const usePermissionStore = defineStore('permission', {
  state: (): PermissionState => ({
    currentTenantName: '',
    initializationError: '',
    staticRouteNamesToRemove: [],
    routers: [],
    addRouters: [],
    menuTabRouters: []
  }),
  getters: {
    getRouters(): AppRouteRecordRaw[] {
      const user = useUserStore()
      const routes = orderMenus(filterSignatureMenus(
        filterOperationLogMenus(filterHiddenModuleMenus(this.routers, user.getRoles, this.currentTenantName), user.getRoles), user.getRoles, user.getPermissions
      ))
      return hideEmptyMenuParents(
        useTestModeStore().enabled === true ? routes : filterTestModeMenus(routes),
        this.routers
      )
    },
    getAddRouters(): AppRouteRecordRaw[] {
      return flatMultiLevelRoutes(cloneDeep(this.addRouters))
    },
    getMenuTabRouters(): AppRouteRecordRaw[] {
      const user = useUserStore()
      const routes = orderMenus(filterSignatureMenus(
        filterOperationLogMenus(filterHiddenModuleMenus(this.menuTabRouters, user.getRoles, this.currentTenantName), user.getRoles), user.getRoles, user.getPermissions
      ))
      return hideEmptyMenuParents(
        useTestModeStore().enabled === true ? routes : filterTestModeMenus(routes),
        this.menuTabRouters
      )
    }
  },
  actions: {
    async generateRoutes(): Promise<void> {
      // 获得菜单列表，它在登录的时候，setUserInfoAction 方法中已经进行获取
      let res: AppCustomRouteRecordRaw[] = []
      const roleRouters = wsCache.get(CACHE_KEY.ROLE_ROUTERS)
      if (roleRouters) {
        res = cloneDeep(roleRouters as AppCustomRouteRecordRaw[])
      }
      // 菜单归属由后端授权树和菜单迁移决定，登录时不搬移业务菜单。
      const routerMap: AppRouteRecordRaw[] = generateRoute(removeRetiredMenuPages(res))
      moveProjectCodeToMasterData(routerMap)
      const {
        staticRouteNamesToRemove,
        authorizedStaticRoutes,
        mergedStaticRoutes,
        dynamicRoutesToAdd,
        mergedRoutesToReplace
      } = mergeStaticRoutesWithDynamicRoutes(
        remainingRouter,
        routerMap,
        permissionControlledStaticRoutes
      )
      this.staticRouteNamesToRemove = staticRouteNamesToRemove
      // 动态路由，404一定要放到最后面
      // preschooler：vue-router@4以后已支持静态404路由，此处可不再追加
      this.addRouters = mergedRoutesToReplace.concat(dynamicRoutesToAdd, [
        {
          path: '/:path(.*)*',
          // redirect: '/404',
          component: () => import('@/views/Error/404.vue'),
          name: '404Page',
          meta: {
            hidden: true,
            breadcrumb: false
          }
        }
      ])
      // 渲染菜单的所有路由
      this.routers = authorizedStaticRoutes.concat(mergedStaticRoutes, dynamicRoutesToAdd)
    },
    setMenuTabRouters(routers: AppRouteRecordRaw[]): void {
      this.menuTabRouters = routers
    }
  },
  persist: false
})

export const usePermissionStoreWithOut = () => {
  return usePermissionStore(store)
}
