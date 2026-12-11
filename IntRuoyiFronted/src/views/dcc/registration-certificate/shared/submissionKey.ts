import { createSecureUuid } from '@/utils/uuid'

/** A dialog owns one submission until success or explicit dismissal. */
export const createSubmissionKey = (prefix: string) => {
  let key: string | undefined
  return {
    get: () => (key ??= `${prefix}-${createSecureUuid()}`),
    clear: () => { key = undefined }
  }
}
