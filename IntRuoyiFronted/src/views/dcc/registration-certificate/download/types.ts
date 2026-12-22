import type { Id } from '@/api/dcc/registrationCertificate/archive'

export interface DownloadFile {
  id: Id
  fileKind: string
  originalName: string
  materialLabel: string
  source: string
  date: string
  historical: boolean
  groupId: string
  groupName: string
  materialStatus: string
  status: 'AVAILABLE' | 'AUTHORIZED' | 'PENDING' | 'REJECTED' | 'WITHDRAWN' | 'BLOCKED'
  reason?: string
  rejectReason?: string
  currentFdaTrio?: boolean
}

export interface DownloadSubmission {
  businessFileIds: Id[]
  purpose: string
}

export interface DownloadReceipt {
  requestId: Id
  status: string
}

export interface RequestPicker {
  checked: Set<string>
  states: Map<string, string>
  open: (id: Id) => void
}
