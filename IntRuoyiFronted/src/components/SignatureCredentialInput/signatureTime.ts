export type SignatureFields = { signatureBusinessOccurredAt?: string }

export const beijingNow = () => new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 19)

export const signatureTimeFields = (input: HTMLInputElement, now: string): SignatureFields => {
  const value = input.value
  if (input.validity.badInput) throw new Error('请选择完整的日期和时间')
  if (!value) return {}
  const time = value.length === 16 ? value + ':00' : value
  if (time > now) throw new Error('实际完成时间不能晚于当前北京时间')
  if (!input.validity.valid) throw new Error('请选择有效的日期和时间')
  return { signatureBusinessOccurredAt: time }
}

// Each popup owns a separate handle. Capture once before an asynchronous or batch submission.
export const createSignature = () => {
  let reader: (() => SignatureFields) | undefined
  return Object.freeze({
    bind(read: () => SignatureFields) {
      if (reader) throw new Error('同一次签名不能关联多个输入框')
      reader = read
      return () => { reader = undefined }
    },
    capture(): SignatureFields {
      if (!reader) throw new Error('电子签名弹框未打开，请重新签名')
      return Object.freeze({ ...reader() })
    }
  })
}
export type SignatureSession = ReturnType<typeof createSignature>

export const signatureFieldsOf = (value: SignatureFields): SignatureFields =>
  value.signatureBusinessOccurredAt === undefined ? {} : { signatureBusinessOccurredAt: value.signatureBusinessOccurredAt }
