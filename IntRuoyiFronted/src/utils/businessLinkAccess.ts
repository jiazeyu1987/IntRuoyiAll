import type { Router, RouteLocationRaw } from 'vue-router'
import { checkPermi } from '@/utils/permission'

/** A business link needs both the query grant and an installed destination page. */
export function canOpenBusinessLink(router: Router, to: RouteLocationRaw, permission: string | string[]): boolean {
  const permissions = Array.isArray(permission) ? permission : [permission]
  if (!permissions.length || !checkPermi(permissions)) return false
  return canResolveBusinessLink(router, to)
}

/** Use only when the server already returned the exact row's read capability. */
export function canResolveBusinessLink(router: Router, to: RouteLocationRaw): boolean {
  if (typeof to === 'object' && 'name' in to && to.name != null && !router.hasRoute(to.name)) return false
  const route = router.resolve(to)
  if (!route.matched.length) return false
  return route.matched.every(record =>
    !/:\w+\(\.\*\)/.test(record.path) &&
    !['404Page', 'NoFound', 'NoAccess', 'Error'].includes(String(record.name)) &&
    !/^\/(403|404|500|redirect)(\/|$)/.test(record.path) &&
    (record !== route.matched[route.matched.length - 1] || !record.redirect)
  )
}
