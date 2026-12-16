import { isServiceUnavailable } from '@/utils/serviceAvailability'
import { localizeRequestError, toChineseErrorMessage } from '@/utils/errorMessage'
import axios, { AxiosError, AxiosInstance, AxiosResponse, InternalAxiosRequestConfig } from 'axios'

import { ElMessage, ElNotification } from 'element-plus'
import qs from 'qs'
import { config } from '@/config/axios/config'
import {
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
// Axios 无感知刷新令牌，参考 https://www.dashingdog.cn/article/11 与 https://segmentfault.com/a/1190000020210980 实现
// 请求队列
let requestList: Array<{ replay: () => void; reject: (error: unknown) => void }> = []
// 是否正在刷新中
let isRefreshToken = false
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
  (config: InternalAxiosRequestConfig) => {
    assertRequestContextCurrent(config as RequestCustomConfig)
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
      // 如果未认证，并且未进行刷新令牌，说明可能是访问令牌过期了
      if (!isRefreshToken) {
        // 1. 如果获取不到刷新令牌，则只能执行登出操作
        if (!getRefreshToken()) {
          return handleAuthorized(config)
        }
        isRefreshToken = true
        const refreshCredential = getRefreshToken()
        const refreshTenant = getTenantId()
        const assertRefreshContextCurrent = () => {
          assertRequestContextCurrent(config)
          if (getRefreshToken() !== refreshCredential || getTenantId() !== refreshTenant) {
            throw createApiError('登录信息已变化，请在当前页面重新操作', 'REQUEST_CONTEXT_EXPIRED', null)
          }
        }
        // 2. 进行刷新访问令牌
        try {
          const refreshTokenRes = await refreshToken()
          assertRefreshContextCurrent()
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
          // 2.1 刷新成功，则回放队列的请求 + 当前请求
          setRefreshedToken(refreshTokenPayload.data)
          ;(config.headers as RequestCustomHeaders).Authorization = 'Bearer ' + getAccessToken()
          requestList.forEach((request) => request.replay())
          requestList = []
          assertRequestContextCurrent(config)
          if ((config.headers as RequestCustomHeaders)?.isEncrypt) {
            ;(config.headers as RequestCustomHeaders).isEncrypted = true
          }
          return service(config)
        } catch (e) {
          // 刷新失败时所有等待请求都明确失败，不再回放旧凭证。
          const queued = requestList
          requestList = []
          queued.forEach((request) => request.reject(e))
          assertRefreshContextCurrent()
          if (isServiceUnavailable(e)) {
            if (!ignoreErrorMessage) ElMessage.error('服务暂时不可用，登录信息已保留，请稍后重试。')
            return Promise.reject(e)
          }
          return handleAuthorized(config)
        } finally {
          requestList = []
          isRefreshToken = false
        }
      } else {
        // 添加到队列，等待刷新获取到新的令牌
        return new Promise((resolve, reject) => {
          requestList.push({ reject, replay: () => {
            try {
              assertRequestContextCurrent(config)
            } catch (error) {
              reject(error)
              return
            }
            ;(config.headers as RequestCustomHeaders).Authorization = 'Bearer ' + getAccessToken() // 让每个请求携带自定义token 请根据实际情况自行修改
            resolve(service(config))
          } })
        })
      }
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

const refreshToken = async () => {
  axios.defaults.headers.common['tenant-id'] = getTenantId()
  return await axios.post(base_url + '/system/auth/refresh-token?refreshToken=' + getRefreshToken(), null, { timeout: request_timeout })
}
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
