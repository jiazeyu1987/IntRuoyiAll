import type { SignatureFields } from '@/components/SignatureCredentialInput/signatureTime'
import { service } from './service'

import { config } from './config'

const { default_headers } = config

// Only the signed request carries this declaration. Business DTOs keep their original fields.
const signatureRequest = (data: unknown, fields?: SignatureFields) => {
  let time: unknown = fields?.signatureBusinessOccurredAt
  if (data && typeof data === 'object' && 'signatureBusinessOccurredAt' in data) {
    if (time !== undefined) throw new Error('实际完成时间重复指定')
    const { signatureBusinessOccurredAt, ...body } = data
    time = signatureBusinessOccurredAt
    data = body
  }
  if (time === undefined) return { data }
  if (typeof time !== 'string' || !time) throw new Error('实际完成时间无效')
  return { data, headers: { 'X-Signature-Business-Time': time } }
}

const request = (option: any) => {
  const { headersType, headers, signatureFields, ...otherOption } = option
  const signed = signatureRequest(option.data, signatureFields)
  return service({
    ...otherOption,
    data: signed.data,
    headers: {
      'Content-Type': headersType || default_headers,
      ...headers,
      ...signed.headers
    }
  })
}
export default {
  get: async <T = any>(option: any) => {
    const res = await request({ method: 'GET', ...option })
    return res.data as unknown as T
  },
  post: async <T = any>(option: any) => {
    const res = await request({ method: 'POST', ...option })
    return res.data as unknown as T
  },
  postOriginal: async (option: any) => {
    const res = await request({ method: 'POST', ...option })
    return res
  },
  delete: async <T = any>(option: any) => {
    const res = await request({ method: 'DELETE', ...option })
    return res.data as unknown as T
  },
  put: async <T = any>(option: any) => {
    const res = await request({ method: 'PUT', ...option })
    return res.data as unknown as T
  },
  download: async <T = any>(option: any) => {
    const res = await request({ method: 'GET', responseType: 'blob', ...option })
    return res as unknown as Promise<T>
  },
  downloadOriginal: async <T = any>(option: any) => {
    return await service({
      method: 'GET',
      responseType: 'blob',
      returnOriginalResponse: true,
      ...option,
      headers: {
        'Content-Type': option?.headersType || default_headers,
        ...(option?.headers || {})
      }
    }) as unknown as Promise<T>
  },
  upload: async <T = any>(option: any) => {
    option.headersType = 'multipart/form-data'
    const res = await request({ method: 'POST', ...option })
    return res as unknown as Promise<T>
  }
}
