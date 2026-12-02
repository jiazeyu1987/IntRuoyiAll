export interface SupervisorHandoverContext {
  assigneeUserId: number | string
  assigneeName: string
  applicantUserId?: string
  suggestedAssigneeUserId?: string
  lifecycleDocumentType?: string
  lifecycleDocumentNo?: string
  reason: string
  notice: string
}
