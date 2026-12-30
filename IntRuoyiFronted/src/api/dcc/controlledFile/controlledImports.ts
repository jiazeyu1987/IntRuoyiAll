import request from '@/config/axios'
import type { SignatureFields } from '@/components/SignatureCredentialInput/signatureTime'
import type { ProjectFolder } from './projectAttributes'

export interface ControlledImportProject {
  id: number | string
  projectName: string
  projectCode: string
}

export interface ControlledImportOptions {
  qmsFolders: ProjectFolder[]
  projects: ControlledImportProject[]
  folders: Array<{ id: number | string; parentId: number | string; name: string }>
  fileTypes: Array<{ categoryId: number | string; fileTypeTaxonomyId: number | string; label: string; uploadBlocker?: string | null }>
  departments: Array<{ id: number | string; name: string }>
}

export interface ControlledImportResult {
  id: number | string
  importSource: 'CONTROLLED_IMPORT'
  importedBy: number | string
  importedTime: string
  controlledTime: string
  effectiveTime: string
  fileName: string
  versionNo: string
  status: string
}

export const getControlledImportOptions = async (
  dccProjectCodeId?: number | string
): Promise<ControlledImportOptions> => {
  const value = await request.get<ControlledImportOptions>({
    url: '/dcc/controlled-file-imports/options',
    params: dccProjectCodeId == null ? undefined : { dccProjectCodeId }
  })
  if (!value || !Array.isArray(value.projects) || !Array.isArray(value.folders) ||
      !Array.isArray(value.fileTypes) || !Array.isArray(value.departments)) {
    throw new Error('已受控文件上传候选响应格式无效')
  }
  return value
}

export const importControlledFile = async (data: FormData, signatureFields?: SignatureFields): Promise<ControlledImportResult> => {
  const result = await request.upload<{ data: ControlledImportResult }>({
    // Synchronous OnlyOffice conversion and PDF download each have a five-minute server bound.
    url: data.has('predecessorId') ? '/dcc/controlled-file-imports/offline-revision' : '/dcc/controlled-file-imports',
    data, signatureFields, timeout: 2 * 300_000
  })
  if (!result?.data?.id || result.data.importSource !== 'CONTROLLED_IMPORT') {
    throw new Error('已受控文件上传结果缺少正式文件身份或上传来源，请核对原提交记录')
  }
  return result.data
}

export const getControlledImportLibrary = async (scope: 'QMS' | 'GENERAL'): Promise<ControlledImportProject> => {
  const value = await request.get({ url: '/dcc/project-codes/library', params: { scope } })
  if (!value?.id || value.libraryScope !== scope || !value.canEdit || value.status !== 'ENABLE') {
    throw new Error('当前文件库不可上传或没有编辑授权')
  }
  return value
}

export interface RevisionSource {
  id: number | string
  fileName: string
  fileNumber: string
  versionNo: string
  categoryId: number | string
}

export const getRevisionSources = (dccProjectCodeId: string, folderId: string) =>
  request.get<RevisionSource[]>({
    url: '/dcc/controlled-file-imports/revision-sources',
    params: { dccProjectCodeId, folderId }
  })

export const getRevisionArchiveFolders = async (predecessorId: string | number) => {
  const rows = await request.get<ControlledImportOptions['folders']>({
    url: '/dcc/controlled-file-imports/archive-folders',
    params: { predecessorId }
  })
  if (!Array.isArray(rows) || rows.some(row => !/^[1-9]\d*$/.test(String(row?.id)) ||
      !/^(0|[1-9]\d*)$/.test(String(row.parentId)) || !row.name?.trim())) {
    throw new Error('作废文件夹目录数据无效')
  }
  return rows
}

export interface RevisionMatch {
  source: RevisionSource
  projectId: number | string
  libraryScope: 'PROJECT' | 'QMS' | 'GENERAL'
  projectName: string
  projectCode: string
  folderId: number | string
  folderName: string
}

export const searchRevisionSources = (keyword: string) =>
  request.get<RevisionMatch[]>({
    url: '/dcc/controlled-file-imports/revision-sources/search',
    params: { keyword }
  })
