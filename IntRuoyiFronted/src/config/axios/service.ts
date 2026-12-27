import { isServiceUnavailable } from '@/utils/serviceAvailability'
import { localizeRequestError, toChineseErrorMessage } from '@/utils/errorMessage'
import axios, { AxiosError, AxiosInstance, AxiosResponse, InternalAxiosRequestConfig } from 'axios'

import { ElMessage, ElNotification } from 'element-plus'
import qs from 'qs'
import { config } from '@/config/axios/config'
import {
  authContextRevision,
  getAccessToken,
  getRefreshToken,
  getTenantId,
  getVisitTenantId,
  removeToken,
  setRefreshedToken
} from '@/utils/auth'
import errorCode from './errorCode'

import { deleteUserCache } from '@/hooks/web/useCache'
import { ApiEncrypt } from '@/utils/encrypt'

const tenantEnable = import.meta.env.VITE_APP_TENANT_ENABLE
const { result_code, base_url, request_timeout } = config

// 需要忽略的提示。忽略后，自动 Promise.reject('error')
const ignoreMsgs = [
  '无效的刷新令牌', // 刷新令牌被删除时，不用提示
  '刷新令牌已过期' // 使用刷新令牌，刷新获取新的访问令牌时，结果因为过期失败，此时需要忽略。否则，会导致继续 401，无法跳转到登出界面
]
// 路由初始化期间的认证处理标记
export const isRelogin = { show: false }
// 同一登录和租户下共享刷新结果。页面是否仍有效由每个请求独立判断。
let activeRefresh: {
  isCurrent: () => boolean
  requests: RequestCustomConfig[]
  result: Promise<void>
} | undefined
// 请求白名单，无须 token 的接口
const whiteList: string[] = ['/login', '/refresh-token']

type RequestCustomHeaders = InternalAxiosRequestConfig['headers'] & {
  isToken?: boolean
  isEncrypt?: boolean
  isEncrypted?: boolean
}

type RequestCustomConfig = InternalAxiosRequestConfig & {
  ignoreErrorMessage?: boolean
  isRequestContextCurrent?: () => boolean
  isSuccessReceiptContextCurrent?: () => boolean
  returnOriginalResponse?: boolean
  skipAuthRefreshReplay?: boolean
  authRevision?: number
}

const assertRequestContextCurrent = (config?: RequestCustomConfig) => {
  if (config?.isRequestContextCurrent && !config.isRequestContextCurrent()) {
    const error = new Error('请求上下文已变更，请在当前页面重新读取') as ApiError & { config?: RequestCustomConfig }
    error.code = 'REQUEST_CONTEXT_EXPIRED'
    error.config = config
    throw error
  }
}

const isBinaryAttachmentResponse = (response: AxiosResponse<any>) => {
  const headers = response.headers || {}
  const contentDisposition = String(headers['content-disposition'] || '').toLowerCase()
  const contentType = String(headers['content-type'] || '').toLowerCase()
  return contentDisposition.includes('attachment') && contentType.includes('application/json')
}

type ApiError = Error & {
  code?: number | string
  details?: unknown
  backendErrorCode?: unknown
}

const createApiError = (message: string, code: number | string, data: any): ApiError => {
  const error = new Error(toChineseErrorMessage(message, code)) as ApiError & { originalMessage: string }
  error.originalMessage = message
  const details = data?.data ?? data?.details ?? null
  error.code = code
  error.details = details
  error.backendErrorCode =
    details && typeof details === 'object' && !Array.isArray(details)
      ? (details as Record<string, unknown>).backendErrorCode
      : undefined
  return error
}

const isModuleDisabledReminder = (message: string) => {
  return message.includes('已禁用') && message.includes('参考') && message.includes('开启')
}

// 创建axios实例
const service: AxiosInstance = axios.create({
  baseURL: base_url, // api 的 base_url
  timeout: request_timeout, // 请求超时时间
  withCredentials: false, // 禁用 Cookie 等信息
  // 自定义参数序列化函数
  paramsSerializer: (params) => {
    return qs.stringify(params, { allowDots: true })
  }
})

const diagnosticRequestStartedAt = new WeakMap<InternalAxiosRequestConfig, number>()

const diagnosticRequestPath = (requestConfig?: InternalAxiosRequestConfig) => {
  const requestUrl = requestConfig?.url || ''
  try {
    return new URL(requestUrl, requestConfig?.baseURL || window.location.origin).pathname
  } catch {
    return requestUrl.split('?')[0]
  }
}

const logTransportFailure = (error: AxiosError) => {
  const requestConfig = error.config
  const status = error.response?.status
  if (!requestConfig || (error.response && (status == null || status < 500))) return
  const traceId = error.response?.headers?.['trace-id']
  console.error('[eDHR-DIAG] api_transport_failure', {
    timestamp: new Date().toISOString(),
    method: requestConfig.method?.toUpperCase(),
    path: diagnosticRequestPath(requestConfig),
    status: status ?? null,
    code: error.code ?? null,
    elapsedMs: Math.max(0, Date.now() - (diagnosticRequestStartedAt.get(requestConfig) ?? Date.now())),
    traceId: typeof traceId === 'string' ? traceId : null
  })
}

// request拦截器
service.interceptors.request.use(
  (config: RequestCustomConfig) => {
    assertRequestContextCurrent(config)
    // 首次发送时记录登录和租户的版本，重发前仍须属于原会话。
    if (config.authRevision === undefined) config.authRevision = authContextRevision.value
    else assertAuthRevision(config)
    diagnosticRequestStartedAt.set(config, Date.now())
    const headers = config.headers as RequestCustomHeaders
    // 是否需要设置 token；命中白名单的接口（如 /login）不带 token
    let isToken = headers?.isToken !== false
    if (isToken && whiteList.some((v) => config.url?.includes(v))) {
      isToken = false
    }
    if (getAccessToken() && isToken) {
      headers.Authorization = 'Bearer ' + getAccessToken() // 让每个请求携带自定义 token
    }
    // 设置租户
    if (tenantEnable && tenantEnable === 'true') {
      const tenantId = getTenantId()
      if (tenantId) headers['tenant-id'] = tenantId
      // 只有登录时，才设置 visit-tenant-id 访问租户
      const visitTenantId = getVisitTenantId()
      if (headers.Authorization && visitTenantId) {
        headers['visit-tenant-id'] = visitTenantId
      }
    }
    const method = config.method?.toUpperCase()
    // 防止 GET 请求缓存
    if (method === 'GET') {
      headers['Cache-Control'] = 'no-cache'
      headers['Pragma'] = 'no-cache'
    }
    // 自定义参数序列化函数
    else if (method === 'POST') {
      const contentType = headers['Content-Type'] || headers['content-type']
      if (contentType === 'application/x-www-form-urlencoded') {
        if (config.data && typeof config.data !== 'string') {
          config.data = qs.stringify(config.data)
        }
      }
    }
    // 是否 API 加密
    if (headers?.isEncrypt && !headers?.isEncrypted) {
      try {
        // 加密请求数据
        if (config.data) {
          config.data = ApiEncrypt.encryptRequest(config.data)
          // 设置加密标识头
          headers[ApiEncrypt.getEncryptHeader()] = 'true'
        }
      } catch (error) {
        console.error('请求数据加密失败:', error)
        throw error
      }
    }
    return config
  },
  (error: AxiosError) => {
    // Do something with request error
    if ((error.config as RequestCustomConfig | undefined)?.skipAuthRefreshReplay) {
      console.error('工作台请求发送失败', 'WORKBENCH_REQUEST_FAILED')
    } else {
      console.log(error) // for debug
    }
    return Promise.reject(error)
  }
)

// response 拦截器
service.interceptors.response.use(
  async (response: AxiosResponse<any>) => {
    let { data } = response
    const config = response.config as RequestCustomConfig
    // Formal write receipts belong to their original session even after its UI is deactivated.
    // Decode first, then guard every failure/auth branch with the visible request context.
    const ignoreErrorMessage = config.ignoreErrorMessage === true
    if (!data) {
      // 返回“[HTTP]请求没有返回值”;
      throw new Error('服务器未返回响应内容，请联系管理员')
    }

    // 检查是否需要解密响应数据
    const encryptHeader = ApiEncrypt.getEncryptHeader()
    const isEncryptResponse =
      response.headers[encryptHeader] === 'true' ||
      response.headers[encryptHeader.toLowerCase()] === 'true'
    if (isEncryptResponse && typeof data === 'string') {
      try {
        // 解密响应数据
        data = ApiEncrypt.decryptResponse(data)
      } catch (error) {
        console.error('响应数据解密失败:', error)
        throw new Error('响应数据解密失败，请联系管理员检查加密配置')
      }
    }

    const { t } = useI18n()
    // 未设置状态码则默认成功状态
    // 二进制数据则直接返回，例如说 Excel 导出
    const responseType = response.config.responseType || response.request?.responseType
    if (responseType === 'blob' || responseType === 'arraybuffer') {
      assertRequestContextCurrent(config)
      // 注意：如果导出的响应为 json，说明可能失败了，不直接返回进行下载
      if (response.data.type !== 'application/json' || isBinaryAttachmentResponse(response)) {
        if (config.returnOriginalResponse) {
          return response
        }
        return response.data
      }
      try {
        data = await new Response(response.data).json()
      } catch (cause) {
        assertRequestContextCurrent(config)
        throw Object.assign(new Error('服务返回的下载错误信息格式无效，请联系管理员检查'), {
          cause,
          response
        })
      }
      assertRequestContextCurrent(config)
    }
    const code = data.code ?? result_code
    if ((data.code === 0 || data.code === 200) && config.isSuccessReceiptContextCurrent) {
      assertRequestContextCurrent({ ...config, isRequestContextCurrent: config.isSuccessReceiptContextCurrent })
    } else {
      assertRequestContextCurrent(config)
    }
    // 获取错误信息
    const rawMsg = data.msg || data.message || errorCode[code] || errorCode['default']
    const msg = toChineseErrorMessage(String(rawMsg), code)
    if (ignoreMsgs.indexOf(msg) !== -1) {
      // 如果是忽略的错误码，直接返回 msg 异常
      return Promise.reject(msg)
    } else if (code === 401) {
      if (config.skipAuthRefreshReplay) {
        return Promise.reject(createApiError(String(rawMsg), code, data))
      }
      await refreshForRequest(config)
      assertRequestContextCurrent(config)
      const headers = config.headers as RequestCustomHeaders
      headers.Authorization = 'Bearer ' + getAccessToken()
      if (headers.isEncrypt) headers.isEncrypted = true
      return service(config)
    } else if (code === 500) {
      if (!ignoreErrorMessage) {
        if (isModuleDisabledReminder(msg)) {
          ElMessage.warning(msg)
        } else {
          ElMessage.error(msg || t('sys.api.errMsg500'))
        }
      }
      return Promise.reject(createApiError(String(rawMsg), code, data))
    } else if (code === 901) {
      if (!ignoreErrorMessage) ElMessage.error('当前为演示环境，不能保存、修改或删除资料。请联系管理员确认可操作的环境。')
      return Promise.reject(createApiError(String(rawMsg), code, data))
    } else if (code !== 0 && code !== 200) {
      if (msg === '无效的刷新令牌') {
        // hard coding：忽略这个提示，直接登出
        console.log(msg)
        return handleAuthorized(config)
      } else {
        if (!ignoreErrorMessage) {
          if (isModuleDisabledReminder(msg)) {
            ElMessage.warning(msg)
          } else {
            ElNotification.error({ title: msg })
          }
        }
      }
      return Promise.reject(createApiError(String(rawMsg), code, data))
    } else {
      return data
    }
  },
  (error: AxiosError) => {
    assertRequestContextCurrent(error.config as RequestCustomConfig | undefined)
    logTransportFailure(error)
    if ((error.config as RequestCustomConfig | undefined)?.skipAuthRefreshReplay) {
      console.error('工作台请求响应失败', 'WORKBENCH_REQUEST_FAILED')
    } else {
      console.log('err' + error) // for debug
    }
    const ignoreErrorMessage = (error.config as RequestCustomConfig | undefined)?.ignoreErrorMessage === true
    localizeRequestError(error)
    const { message } = error
    if (!ignoreErrorMessage) {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  }
)

const assertAuthRevision = (config: RequestCustomConfig) => {
  if (config.authRevision !== authContextRevision.value) {
    throw createApiError('登录信息已变化，请在当前页面重新操作', 'REQUEST_CONTEXT_EXPIRED', null)
  }
}

const refreshForRequest = (config: RequestCustomConfig) => {
  assertAuthRevision(config)
  const credential = getRefreshToken()
  if (!credential) return handleAuthorized(config)
  if (activeRefresh?.isCurrent()) {
    activeRefresh.requests.push(config)
    return activeRefresh.result
  }
  const revision = config.authRevision
  const tenant = getTenantId()
  const visitTenant = getVisitTenantId()
  const requests = [config]
  const isCurrent = () =>
    authContextRevision.value === revision &&
    getRefreshToken() === credential &&
    getTenantId() === tenant &&
    getVisitTenantId() === visitTenant
  const getLiveRequest = () => {
    const live = requests.find((request) => !request.isRequestContextCurrent || request.isRequestContextCurrent())
    if (!isCurrent() || !live) {
      throw createApiError('登录信息或页面已变化，请在当前页面重新操作', 'REQUEST_CONTEXT_EXPIRED', null)
    }
    return live
  }
  const result = renewSession(getLiveRequest).finally(() => {
    if (activeRefresh?.requests === requests) activeRefresh = undefined
  })
  activeRefresh = { isCurrent, requests, result }
  // 只由发起方处理一次提示或退出。其余等待者收到刷新错误原有的业务码。
  return result.catch((error) => {
    const live = getLiveRequest()
    if (isServiceUnavailable(error)) {
      if (!live.ignoreErrorMessage) ElMessage.error('服务暂时不可用，登录信息已保留，请稍后重试。')
      throw error
    }
    return handleAuthorized(live)
  })
}

const renewSession = async (assertCurrent: () => void) => {
  const { t } = useI18n()
  const refreshTokenRes = await refreshToken()
  assertCurrent()
  const refreshTokenPayload = refreshTokenRes.data
  const refreshCode = refreshTokenPayload?.code ?? result_code
  if (refreshCode !== 0 && refreshCode !== 200) {
    throw createApiError(
      refreshTokenPayload?.msg || refreshTokenPayload?.message || t('sys.api.timeoutMessage'),
      refreshCode,
      refreshTokenPayload
    )
  }
  if (!refreshTokenPayload?.data?.accessToken || !refreshTokenPayload?.data?.refreshToken) {
    throw createApiError(t('sys.api.timeoutMessage'), refreshCode, refreshTokenPayload)
  }
  setRefreshedToken(refreshTokenPayload.data)
}

const refreshToken = () =>
  axios.post(base_url + '/system/auth/refresh-token?refreshToken=' + getRefreshToken(), null, {
    headers: { 'tenant-id': getTenantId() },
    timeout: request_timeout
  })

const handleAuthorized = (config?: RequestCustomConfig) => {
  assertRequestContextCurrent(config)
  const { t } = useI18n()
  // 认证失效直接回到登录页，避免退出后的在途请求留下重新登录弹框。
  deleteUserCache()
  removeToken()
  if (window.location.pathname !== '/login') {
    window.location.href = '/login?redirect=' + encodeURIComponent(window.location.pathname + window.location.search)
  }
  return Promise.reject(t('sys.api.timeoutMessage'))
}
export { service }
