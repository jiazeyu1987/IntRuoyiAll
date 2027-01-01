import errorCode from '../config/axios/errorCode'

const statusMessages: Record<string, string> = errorCode
const networkMessage = '网络连接异常，未收到服务响应，请检查网络或联系管理员'
const timeoutMessage = '请求超时，未收到处理结果，请刷新核对后再操作'

// 只转换系统自动生成的默认值。表单保留原值，用户编辑时才写入新值。
export const businessCategoryName = (value: string): string => {
  if (value === 'Kingdee Imported Stock Product') return '库存产品'
  if (value === 'Kingdee Imported Product' || value === '金蝶同步产品') return '产品'
  return value
}

export const businessCategoryCode = (value: string): string => {
  if (value === 'KINGDEE_STOCK_PRODUCT') return 'STOCK_PRODUCT'
  if (value === 'KINGDEE_PRODUCT') return 'PRODUCT'
  return value
}

export const businessRecordRemark = (value: string): string => {
  if (!value) return value
  if (value === 'ERP imported item' || value === 'Kingdee imported item') return '导入物料'
  if (value === 'ERP imported unit' || value === 'Kingdee imported unit') return '导入单位'
  if (value === 'Kingdee nightly sync detected work order snapshot drift')
    return '夜间更新发现工单快照发生变化'
  if (value === 'LOCAL_TEST_RUN：本地虚拟上游已确认输入；不代表ERP同步、ERP审核、生产或检验完成')
    return 'LOCAL_TEST_RUN：本地虚拟上游已确认输入；不代表数据更新、审核、生产或检验完成'
  return value
    .replace(/^Kingdee K3Cloud production order: (\S+)$/, '生产订单：$1')
    .replace(/^Kingdee warehouse (\S+)$/, '仓库 $1')
}

const hasSourceName = /金蝶|kingdee|K3Cloud|(?<![a-z0-9_-])ERP(?![a-z0-9_-])/i

/** 只处理系统生成的提示。订单号、物料编码、配置值和原始回执不做替换。 */
export const businessDisplayText = (value: string): string => {
  if (!value) return value
  return value
    .replace(/请在确保ERP里存在然后在系统里进行同步/g, '请确认原领料单存在后重新获取')
    .replace(/本地 ERP /g, '本系统')
    .replace(/(?:金蝶\s*|Kingdee\s*)?(?:K3Cloud|云星空)|金蝶\s*ERP(?![a-z0-9_-])|金蝶|Kingdee/gi, '外部系统')
    .replace(/(?<![a-z0-9_-])ERP\s*(?=当前|源单|生产|领料|物料|库存|订单|正式|BOM\b|已审核|同步|来源)/gi, '')
    .replace(/外部\s*ERP(?![a-z0-9_-])|(?<![a-z0-9_-])ERP(?![a-z0-9_-])/gi, '外部系统')
    .replace(/同步更新|同步/g, '更新')
}

/** 只转换错误的展示文案，调用方仍须拒绝请求并保留原始错误和状态码。 */
export const toChineseErrorMessage = (message: string | number, code?: number | string): string => {
  const text = String(message).trim()
  // 已打开的页面可能仍引用发布前的脚本或样式，刷新待办列表不会重新加载这些文件。
  if (/^(?:Unable to preload CSS for |Failed to fetch dynamically imported module: )/.test(text))
    return '页面文件加载失败，请按 Ctrl+F5 刷新整个页面后重试。若仍失败，请联系管理员。'
  if (text === 'DCC upload size policy is missing or invalid')
    return '当前文件类型没有生效的上传大小策略。请联系管理员在「文控权限 → 类别列表 → 上传策略」中检查对应的源文件或附件策略。单独上传的文件变更单按附件处理。'
  // 转换服务的已知错误必须给出原因，不能被通用提示遮住。
  if (text.includes('yudao.dcc.conversion.text-font is missing or unreadable'))
    return 'TXT 正文转 PDF 失败：中文字体未配置或无法读取，请联系管理员检查 yudao.dcc.conversion.text-font 配置及字体文件权限'
  if (text.includes('yudao.dcc.conversion.text-font cannot be loaded as an embeddable TrueType font'))
    return 'TXT 正文转 PDF 失败：配置的字体无法加载，请联系管理员配置可嵌入的 TrueType 中文字体'
  const missingGlyph = text.match(/yudao\.dcc\.conversion\.text-font has no glyph for (U\+[0-9A-F]+)/i)
  if (missingGlyph)
    return `TXT 正文转 PDF 失败：字体不支持字符 ${missingGlyph[1]}，请联系管理员检查中文字体`
  if (/NoRouteToHostException(?::\s*No route to host)?/i.test(text))
    return '服务器访问目标服务或文件地址时网络不可达，请联系管理员检查服务地址、网络路由和防火墙'
  // 已有中文前缀时也转换常见英文异常，同时保留业务条件、编号和周围文字。
  if (/[\u3400-\u9fff]/.test(text)) {
    const display = hasSourceName.test(text) ? businessDisplayText(String(message)) : String(message)
    return display.replace(
      /(?<![A-Za-z0-9_-])(?:Network Error|Failed to fetch|Load failed|Request failed with status code\s*\d{3}|HTTP\s+\d{3}|timeout of \d+ms exceeded|Internal Server Error|Bad Gateway|Service Unavailable|Gateway Timeout|Invalid URL|URI malformed)(?![A-Za-z0-9_-])/gi,
      (fragment) => toChineseErrorMessage(fragment)
    )
  }
  if (
    /^(?:Error:\s*)?(?:Network Error|Failed to fetch|Load failed|NetworkError.*)$/i.test(text) ||
    /^(?:ERR_NETWORK|ECONNREFUSED|ECONNRESET)$/.test(text)
  )
    return networkMessage
  if (/^(?:timeout(?: of \d+ms exceeded)?|.*timed out|ECONNABORTED|ETIMEDOUT)$/i.test(text))
    return timeoutMessage
  const status = text.match(
    /^(?:Error:\s*)?(?:Request failed with status code\s*|HTTP\s*)?(\d{3})$/i
  )?.[1]
  if (status) return statusMessages[status] || `请求失败（错误编号：${status}），请联系管理员`
  const titles: Record<string, string> = {
    'bad request': '400',
    unauthorized: '401',
    forbidden: '403',
    'not found': '404',
    'method not allowed': '405',
    'request timeout': '408',
    conflict: '409',
    'payload too large': '413',
    'unsupported media type': '415',
    'unprocessable entity': '422',
    'too many requests': '429',
    'internal server error': '500',
    'not implemented': '501',
    'bad gateway': '502',
    'service unavailable': '503',
    'gateway timeout': '504',
    'http version not supported': '505'
  }
  const titleCode = Object.hasOwn(titles, text.toLowerCase())
    ? titles[text.toLowerCase()]
    : undefined
  if (titleCode) return statusMessages[titleCode]
  if (/^Invalid PDF structure\.?$/i.test(text)) return 'PDF 文件结构损坏或格式无效，请检查文件'
  if (/^Incorrect Password$/i.test(text)) return '文件密码错误，请核对密码'
  if (/^(?:Failed to construct 'URL': )?Invalid URL$/i.test(text))
    return '地址格式无效，请联系管理员检查配置'
  if (/^URI malformed$/i.test(text)) return '文件名或地址编码无效，请联系管理员检查'
  if (code === 'ECONNABORTED' || code === 'ETIMEDOUT') return timeoutMessage
  if (code === 'ERR_NETWORK' || code === 'ECONNREFUSED' || code === 'ECONNRESET')
    return networkMessage
  if (code === 'ERR_CANCELED' || /^(?:canceled|cancelled|AbortError)$/i.test(text))
    return '请求已取消'
  if (code !== undefined && Object.hasOwn(statusMessages, String(code)))
    return statusMessages[String(code)]
  if (/^\d+$/.test(text)) return `操作失败（错误编号：${text}），请联系管理员`
  return '操作失败，错误信息无法直接识别，请联系管理员查看详情'
}

/** 组件通过浏览器直接上传时，错误内容可能是整段 JSON，不能原样作为界面提示。 */
export const toChineseUploadErrorMessage = (error: Error & { status?: number }): string => {
  if (!error.message.trim().startsWith('{'))
    return toChineseErrorMessage(error.message, error.status)
  let body: unknown
  try {
    body = JSON.parse(error.message)
  } catch {
    return toChineseErrorMessage('服务返回的上传错误信息格式无效，请联系管理员检查', error.status)
  }
  if (body && typeof body === 'object' && !Array.isArray(body)) {
    const response = body as { msg?: unknown; message?: unknown; code?: unknown }
    const message = response.msg ?? response.message
    if (typeof message === 'string' || typeof message === 'number')
      return toChineseErrorMessage(message, error.status)
    if (typeof response.code === 'number' || typeof response.code === 'string')
      return toChineseErrorMessage(response.code, error.status)
  }
  return toChineseErrorMessage('服务未返回可识别的上传失败原因，请联系管理员检查', error.status)
}

/** 保持同一个错误对象，保留诊断数据和取消、超时等用于业务判断的标识。 */
export const localizeRequestError = <
  T extends Error & {
    code?: string | number
    response?: { status?: number; data?: unknown }
    originalMessage?: string
    originalResponseData?: unknown
  }
>(
  error: T
): T => {
  error.originalMessage ??= error.message
  const data = error.response?.data as { msg?: unknown; message?: unknown } | undefined
  const backendMessage =
    typeof data?.msg === 'string' && data.msg.trim()
      ? data.msg
      : typeof data?.message === 'string' && data.message.trim()
        ? data.message
        : undefined
  error.message = toChineseErrorMessage(
    backendMessage ?? error.message,
    error.response?.status ?? error.code
  )
  // 部分页面优先读取响应中的提示；展示副本同样中文化，原始响应另存供排查。
  if (
    error.response &&
    data &&
    typeof data === 'object' &&
    !Array.isArray(data) &&
    (typeof data.msg === 'string' || typeof data.message === 'string')
  ) {
    error.originalResponseData ??= data
    error.response.data = {
      ...data,
      ...(typeof data.msg === 'string'
        ? { msg: toChineseErrorMessage(data.msg, error.response.status) }
        : {}),
      ...(typeof data.message === 'string'
        ? { message: toChineseErrorMessage(data.message, error.response.status) }
        : {})
    }
  }
  return error
}
