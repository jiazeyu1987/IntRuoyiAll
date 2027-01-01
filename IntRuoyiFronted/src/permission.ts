import { sessionExit, safeReturnPath } from '@/utils/sessionExit'
import { useTagsViewStore } from '@/store/modules/tagsView'
import { useLockStore } from '@/store/modules/lock'
import { ElMessage } from 'element-plus'
import router from './router'
import { loadOperationPreferences } from '@/hooks/web/useOperationPreferences'
import { isServiceUnavailable, showServiceUnavailable } from '@/utils/serviceAvailability'
import { operationLogDestination } from '@/utils/operationLogNavigation'
import type { RouteRecordRaw } from 'vue-router'
import { isRelogin } from '@/config/axios/service'
import { getAccessToken } from '@/utils/auth'
import { useTitle } from '@/hooks/web/useTitle'
import { useNProgress } from '@/hooks/web/useNProgress'
import { usePageLoading } from '@/hooks/web/usePageLoading'
import { useDictStoreWithOut } from '@/store/modules/dict'
import { useUserStoreWithOut } from '@/store/modules/user'
import { usePermissionStoreWithOut } from '@/store/modules/permission'
import { canAccessOperationLogs, isOperationLogPath } from '@/utils/operationLogAccess'

const { start, done } = useNProgress()

const { loadStart, loadDone } = usePageLoading()

// 路由不重定向白名单
const whiteList = [
  '/login',
  '/social-login',
  '/auth-redirect',
  '/bind',
  '/register',
  '/oauthLogin/gitee'
]

// These existing management entries are removed from the dynamic menu when unauthorized.
// Report an explicit access denial instead of letting the catch-all render a missing page.
const managementEntryPermissions: Record<string, string> = {
  '/dcc/controlled-file/admin': 'dcc:controlled-file:category:manage',
  '/system/user': 'system:user:query',
  '/system/role/organization-role': 'system:post:query'
}

const removeDynamicRoutes: Array<() => void> = []
let initializingPath = ''
sessionExit.finish = async (reason) => {
  const redirect = safeReturnPath(initializingPath || router.currentRoute.value.fullPath)
  if (reason !== 'manual') window.dispatchEvent(new Event('session-interrupted'))
  useUserStoreWithOut().clearSession()
  useTagsViewStore().delAllViews()
  useLockStore().resetLockInfo()
  await router.replace({ path: '/login', query: { redirect } })
  removeDynamicRoutes.splice(0).forEach(remove => remove())
  sessionExit.pending = false
  if (reason === 'idle') ElMessage.warning({ message: '长时间未操作，已退出登录', duration: 8000 })
}

// 路由加载前
router.beforeEach(async (to, from, next) => {
  start()
  loadStart()
  if (getAccessToken()) {
    if (to.path === '/login') {
      next({ path: '/' })
    } else {
      const dictStore = useDictStoreWithOut()
      const userStore = useUserStoreWithOut()
      const permissionStore = usePermissionStoreWithOut()
      // 异步加载字典
      // 另外，间接 issue：https://gitee.com/yudaocode/yudao-ui-admin-vue3/issues/ID9FLI
      if (!dictStore.getIsSetDict) {
        dictStore.setDictMap().catch((error) => console.error('字典加载失败', error))
      }
      if (!userStore.getIsSetUser) {
        permissionStore.initializationError = ''
        initializingPath = to.fullPath
        isRelogin.show = true
        try {
          await userStore.setUserInfoAction()
          // 菜单生成失败必须回到登录页，不能保留已完成用户初始化的状态。
          await permissionStore.generateRoutes()
        } catch (error) {
          permissionStore.initializationError = error instanceof Error
            ? error.message
            : '系统菜单初始化失败，请联系管理员后重新登录。'
          console.error('系统初始化失败', error)
          if (isServiceUnavailable(error)) {
            userStore.resetState()
            done()
            loadDone()
            showServiceUnavailable(to.fullPath)
            next(false)
            return
          }
          if (sessionExit.pending || !getAccessToken()) {
            done()
            loadDone()
            next(false)
            return
          }
          userStore.clearSession()
          next({ path: '/login', query: { redirect: safeReturnPath(to.fullPath) }, replace: true })
          return
        } finally {
          isRelogin.show = false
        }
        // 移除已由业务菜单接管的静态外壳，避免相同地址仍匹配空白布局。
        permissionStore.staticRouteNamesToRemove.forEach((name) => router.removeRoute(name))
        permissionStore.getAddRouters.forEach((route) => {
          removeDynamicRoutes.push(router.addRoute(route as unknown as RouteRecordRaw)) // 动态添加可访问路由表
        })
        const redirectPath =
          to.path === '/user/profile' && to.query.tab === 'resetPwd'
            ? to.fullPath
            : safeReturnPath(from.query.redirect || to.fullPath)
        // 由路由器解析完整地址，避免二次解码破坏参数中的 #、& 和重复键。
        initializingPath = ''
        const target = router.resolve(redirectPath)
        if (from.path === '/login' && (!target.matched.length ||
          target.matched.some(record => record.path.includes('(.*)') || record.name === '404Page'))) {
          next({ path: '/user/profile', replace: true })
          return
        }
        const { path: basePath, query, hash } = target
        // 登录回到默认入口时统一进入个人中心，保留业务页面的登录回跳。
        const path = basePath === '/' || basePath === '/index' ? '/user/profile' : basePath
        const nextData = to.path === path ? { path, query, hash, replace: true } : { path, query, hash }
        next(nextData)
      } else {
        // 从原菜单链接进入已授权的业务数据页时，保留同一页面的查询条件和锚点。
        const dataPage = to.matched.find(record => record.aliasOf?.path.startsWith('/mes/business-data/'))
        if (dataPage && to.name) {
          next({ name: to.name, params: to.params, query: to.query, hash: to.hash, replace: true })
          return
        }
        const logDestination = operationLogDestination(to.path, to.query, to.hash)
        if (logDestination) {
          next(logDestination)
          return
        }
        if (isOperationLogPath(to.path) && !canAccessOperationLogs(userStore.getRoles)) {
          next(from.path === '/login' ? '/user/profile' : { path: '/403', query: { redirect: to.fullPath }, replace: true })
          return
        }
        // 静态管理页可直接输入地址，路径大小写不同时也按匹配到的路由校验。
        const matchedPath = to.matched[to.matched.length - 1]?.path
        const requiredPermission = managementEntryPermissions[to.path] || managementEntryPermissions[matchedPath]
        if (
          requiredPermission &&
          // A granted organization-role page permits reading; action buttons keep their own permissions.
          !(
            to.path === '/system/role/organization-role' &&
            router.getRoutes().some((route) => route.path === to.path)
          ) &&
          !userStore.getPermissions.has('*:*:*') &&
          !userStore.getPermissions.has(requiredPermission)
        ) {
          next(from.path === '/login' ? '/user/profile' : { path: '/403', query: { redirect: to.fullPath }, replace: true })
        } else {
          next()
        }
      }
    }
  } else {
    if (whiteList.indexOf(to.path) !== -1) {
      next()
    } else {
      next({ path: '/login', query: { redirect: safeReturnPath(to.fullPath) } }) // 否则全部重定向到登录页
    }
  }
})

router.beforeResolve(async () => {
  if (getAccessToken() && useUserStoreWithOut().getIsSetUser) await loadOperationPreferences()
})

router.afterEach((to) => {
  useTitle(to?.meta?.title as string)
  done() // 结束Progress
  loadDone()
})

// 路由组件等其他加载错误也必须结束全局加载状态；错误仍由路由及调用方处理。
router.onError(() => {
  done()
  loadDone()
})
