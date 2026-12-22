import type { CertificateFacts } from '../shared/facts'
import type { DccRegistrationCertificateDetailVO } from '@/api/dcc/registrationCertificate'

export interface FdaChangeDraft {
  facts: CertificateFacts
  productName: string
  other: string
  retainedIds: string[]
  letter: File[]
  summary: File[]
  indications: File[]
  otherFiles: File[]
}

export function draftKey(
  tenant: number | string, visitTenant: number | string, user: number,
  detail: DccRegistrationCertificateDetailVO, requestId?: number | string
) {
  const scope = [tenant, visitTenant, user, detail.certificateId, detail.versionId, detail.snapshotId]
  if (scope.some(id => !id) || detail.rowVersion == null) throw new Error('草稿缺少账号或版本信息，请刷新后重试')
  return [...scope, detail.rowVersion, requestId ?? 'new'].map(String)
}

// IndexedDB clones the selected Files without converting them to text. Resolve a
// write only after its transaction commits, including the browser quota check.
export async function withDraftStore<T>(
  mode: IDBTransactionMode, action: (store: IDBObjectStore) => IDBRequest<T>
): Promise<T> {
  const db = await new Promise<IDBDatabase>((resolve, reject) => {
    const open = indexedDB.open('dcc-registration-fda-change', 1)
    open.onupgradeneeded = () => open.result.createObjectStore('drafts')
    open.onerror = () => reject(open.error)
    open.onsuccess = () => resolve(open.result)
  })
  try {
    return await new Promise<T>((resolve, reject) => {
      const tx = db.transaction('drafts', mode)
      tx.onabort = () => reject(tx.error ?? new Error('草稿事务未完成'))
      const request = action(tx.objectStore('drafts'))
      tx.oncomplete = () => resolve(request.result)
    })
  } finally {
    db.close()
  }
}
