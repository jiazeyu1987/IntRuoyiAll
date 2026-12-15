import request from '@/config/axios'
import { loadDccSelectorPage } from './applicationRead'
import type { SelectorQuery } from '@/views/dcc/controlled-file/relations/selector-state'
import {
  validateReferenceUsagePage,
  validateReferenceUsageSummary
} from '@/views/dcc/controlled-file/relations/reference-usage'
import type {
  ReferenceUsageContext,
  ReferenceUsagePage
} from '@/views/dcc/controlled-file/relations/reference-usage'
import { referenceIdentity } from '@/views/dcc/controlled-file/relations/project-reference-contract'
// D independent wrappers. Shared workflow types and pages remain owned by management.
export const loadSelectorBrowserPage = async (tenantId: string, query: SelectorQuery) => {
  return loadDccSelectorPage(tenantId, query)
}
export const listProjectReferences = (projectId: string, folderId: string) =>
  request.get({ url: '/dcc/project-file-references', params: { projectId, folderId } })
export const getProjectReferenceUsage = async (selectedFileId: string) => {
  const id = referenceIdentity(selectedFileId)
  const result = await request.get({
    url: '/dcc/project-file-references/usage',
    params: { selectedFileId: id },
    ignoreErrorMessage: true
  })
  return validateReferenceUsageSummary(result, id)
}
/** One bounded request per visible page; every result must match the requested exact version. */
export const getProjectReferenceUsageBatch = async (selectedFileIds: string[]) => {
  const ids = selectedFileIds.map(referenceIdentity)
  if (!ids.length || ids.length > 200 || new Set(ids).size !== ids.length)
    throw new Error('引用计数批量查询身份无效')
  const result = await request.post({ url: '/dcc/project-file-references/usage-batch',
    data: { selectedFileIds: ids }, ignoreErrorMessage: true })
  if (!Array.isArray(result) || result.length !== ids.length) throw new Error('引用计数批量响应不完整')
  return result.map((row, index) => validateReferenceUsageSummary(row, ids[index]))
}
export const getProjectReferenceUsagePage = async (
  context: ReferenceUsageContext,
  pageNo: number,
  pageSize: number
): Promise<ReferenceUsagePage> => {
  const selectedFileId = referenceIdentity(context.sourceControlledFileId)
  referenceIdentity(context.tenantId)
  referenceIdentity(context.masterId)
  if (
    !Number.isSafeInteger(pageNo) ||
    pageNo < 1 ||
    !Number.isSafeInteger(pageSize) ||
    pageSize < 1 ||
    pageSize > 200
  )
    throw new Error('引用使用明细分页无效')
  const response = await request.get({
    url: '/dcc/project-file-references/usage-page',
    params: { selectedFileId, pageNo, pageSize },
    ignoreErrorMessage: true
  })
  return validateReferenceUsagePage(response, context, pageNo, pageSize)
}
export const createProjectReference = (
  projectId: string,
  folderId: string,
  selectedFileId: string,
  reason: string
) =>
  request.post({
    url: '/dcc/project-file-references',
    data: { projectId, folderId, selectedFileId, reason },
    ignoreErrorMessage: true
  })
export const createProjectReferences = (
  projectId: string,
  folderId: string,
  selectedFileIds: string[],
  reason: string
) =>
  request.post({
    url: '/dcc/project-file-references/batch',
    data: { projectId, folderId, selectedFileIds, reason },
    ignoreErrorMessage: true
  })
export const cancelProjectReference = (
  projectId: string,
  folderId: string,
  masterId: string,
  referenceId: string,
  reason: string
) =>
  request.post({
    url: '/dcc/project-file-references/cancel',
    data: { projectId, folderId, masterId, referenceId, confirmed: true, reason },
    ignoreErrorMessage: true
  })
export const listCurrentRelations = (sourceFileId: string) =>
  request.get({ url: `/dcc/file-relations/${sourceFileId}/current` })
export const listHistoricalRelations = (sourceFileId: string, obsoleteTask?: { processInstanceId: string; taskId: string }) =>
  request.get({ url: `/dcc/file-relations/${sourceFileId}/history`,
    ...(obsoleteTask ? { params: { processInstanceId: obsoleteTask.processInstanceId, taskId: obsoleteTask.taskId } } : {}) })
export const replaceCurrentRelations = (
  sourceFileId: string,
  selectedFileIds: string[],
  expectedMasterIds: string[],
  expectedVersion: string,
  idempotencyKey: string,
  reason: string
) =>
  request.put<{ sourceControlledFileId: string; rowVersion: string; relatedMasterIds: string[] }>({
    url: `/dcc/file-relations/${sourceFileId}`,
    data: { selectedFileIds, expectedMasterIds, expectedVersion, idempotencyKey, reason },
    ignoreErrorMessage: true
  })
export const requestRelationNotificationRetry = (eventId: string, reason: string) =>
  request.post({
    url: `/dcc/relation-remediation/events/${eventId}/retry-notifications`,
    data: { reason },
    ignoreErrorMessage: true
  })
export const listRelationNotificationStatus = (eventId: string) =>
  request.get({ url: `/dcc/relation-remediation/events/${eventId}/notifications` })
export const listRelationArrangements = (sourceFileId: string, applicationRound: string) =>
  request.get<{ relatedMasterId: string; assigneeUserId: string; dueAt: string }[]>({
    url: '/dcc/relation-remediation/arrangements',
    params: { sourceFileId, applicationRound }
  })

export const listSelectedProjectReferences = (projectId: string, folderId: string, referenceIds: string[]) => {
  if (!referenceIds.length || referenceIds.length > 200 || new Set(referenceIds).size !== referenceIds.length)
    throw new Error('固定引用查询必须包含200个以内的不重复身份')
  return request.post<unknown[]>({ url: '/dcc/project-file-references/selected', data: { projectId, folderId, referenceIds }, ignoreErrorMessage: true })
}
