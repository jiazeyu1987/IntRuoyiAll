import type { ControlledFileCategoryVO } from '@/api/dcc/controlledFile/fileCategories'
import { parsePositiveRouteQueryId } from '@/utils/routeQueryId'

export const DCC_BROWSER_STATE_CACHE_SCHEMA_VERSION = 1
export const DCC_BROWSER_STATE_STORAGE_PREFIX = 'dcc.controlledFile.browser.state'
export const DCC_BROWSER_METADATA_STORAGE_PREFIX = 'dcc.controlledFile.browser.metadata'

export type BrowserSearchScopeValue = 'current' | 'global'

export interface DccBrowserRememberedState {
  scope?: BrowserSearchScopeValue
  directoryId?: number
  lastOpenedDirectoryId?: number
  pageNo?: number
  pageSize?: number
  categoryId?: number
  status?: string
  keyword?: string
  recognitionStatus?: string
  batchRecognitionTaskId?: number
}

export interface DccBrowserMetadataDirectoryNode {
  id?: number
  parentId?: number | null
  code: string
  name: string
  active: boolean
  sort: number
  hasChildren?: boolean
  directoryPath?: string
  remark?: string
  createTime?: number
}

export interface DccBrowserMetadataCache {
  categories?: ControlledFileCategoryVO[]
  directoryChildrenByParentKey?: Record<string, DccBrowserMetadataDirectoryNode[]>
  expandedDirectoryIds?: number[]
}

export interface DccBrowserCacheContext {
  tenantId: string
  visitTenantId: string
  userId: string
  schemaVersion: number
}

const normalizeCachePart = (value: unknown) => {
  const normalized = String(value ?? '').trim()
  return normalized || 'none'
}

const normalizePositiveNumber = (value: unknown, fieldName: string) => {
  if (value === undefined || value === null || value === '') {
    return undefined
  }
  const parsed = Number(value)
  if (!Number.isFinite(parsed) || parsed <= 0) {
    throw new Error(`受控文件浏览缓存字段 ${fieldName} 必须为正数`)
  }
  return parsed
}

const normalizePositiveIdText = (value: unknown, fieldName: string) => {
  if (value === undefined || value === null || value === '') {
    return undefined
  }
  const normalized = parsePositiveRouteQueryId(value)
  if (!normalized) {
    throw new Error(`受控文件浏览缓存字段 ${fieldName} 必须为正整数编号`)
  }
  return Number(normalized)
}

const normalizePositiveIdTextList = (value: unknown, fieldName: string) => {
  if (value === undefined || value === null) {
    return undefined
  }
  if (!Array.isArray(value)) {
    throw new Error(`受控文件浏览缓存字段 ${fieldName} 必须为列表`)
  }
  const normalizedValues = new Set<string>()
  value.forEach((item) => {
    const normalized = parsePositiveRouteQueryId(item)
    if (!normalized) {
      throw new Error(`受控文件浏览缓存字段 ${fieldName} 只能包含正整数编号`)
    }
    normalizedValues.add(normalized)
  })
  return Array.from(normalizedValues).map((item) => Number(item))
}

const normalizeOptionalString = (value: unknown, fieldName: string) => {
  if (value === undefined || value === null) {
    return undefined
  }
  if (typeof value !== 'string') {
    throw new Error(`受控文件浏览缓存字段 ${fieldName} 必须为文本`)
  }
  const normalized = value.trim()
  return normalized || undefined
}

const normalizeScope = (value: unknown) => {
  if (value === undefined || value === null || value === '') {
    return undefined
  }
  if (value === 'current' || value === 'global') {
    return value
  }
  throw new Error('受控文件浏览缓存的搜索范围必须为当前目录或全部目录')
}

const normalizeRememberedState = (value: unknown): DccBrowserRememberedState | undefined => {
  if (value === undefined || value === null) {
    return undefined
  }
  if (typeof value !== 'object' || Array.isArray(value)) {
    throw new Error('受控文件浏览的记忆状态格式错误')
  }
  const source = value as Record<string, unknown>
  return {
    scope: normalizeScope(source.scope),
    directoryId: normalizePositiveIdText(source.directoryId, 'directoryId'),
    lastOpenedDirectoryId: normalizePositiveIdText(
      source.lastOpenedDirectoryId,
      'lastOpenedDirectoryId'
    ),
    pageNo: normalizePositiveNumber(source.pageNo, 'pageNo'),
    pageSize: normalizePositiveNumber(source.pageSize, 'pageSize'),
    categoryId: normalizePositiveIdText(source.categoryId, 'categoryId'),
    status: normalizeOptionalString(source.status, 'status'),
    keyword: normalizeOptionalString(source.keyword, 'keyword'),
    recognitionStatus: normalizeOptionalString(source.recognitionStatus, 'recognitionStatus'),
    batchRecognitionTaskId: normalizePositiveIdText(
      source.batchRecognitionTaskId,
      'batchRecognitionTaskId'
    )
  }
}

const normalizeMetadataCache = (value: unknown): DccBrowserMetadataCache | undefined => {
  if (value === undefined || value === null) {
    return undefined
  }
  if (typeof value !== 'object' || Array.isArray(value)) {
    throw new Error('受控文件浏览的基础数据缓存格式错误')
  }
  const source = value as DccBrowserMetadataCache
  if (source.categories !== undefined && !Array.isArray(source.categories)) {
    throw new Error('受控文件浏览的类别缓存必须为列表')
  }
  if (
    source.directoryChildrenByParentKey !== undefined &&
    (typeof source.directoryChildrenByParentKey !== 'object' ||
      Array.isArray(source.directoryChildrenByParentKey))
  ) {
    throw new Error('受控文件浏览的子目录缓存格式错误')
  }
  return {
    categories: source.categories,
    directoryChildrenByParentKey: source.directoryChildrenByParentKey,
    expandedDirectoryIds: normalizePositiveIdTextList(
      source.expandedDirectoryIds,
      'expandedDirectoryIds'
    )
  }
}

export const buildDccBrowserCacheContext = (context: {
  tenantId?: unknown
  visitTenantId?: unknown
  userId?: unknown
  schemaVersion?: number
}): DccBrowserCacheContext => ({
  tenantId: normalizeCachePart(context.tenantId),
  visitTenantId: normalizeCachePart(context.visitTenantId),
  userId: normalizeCachePart(context.userId),
  schemaVersion: context.schemaVersion ?? DCC_BROWSER_STATE_CACHE_SCHEMA_VERSION
})

const buildStorageKey = (prefix: string, context: DccBrowserCacheContext) =>
  [
    prefix,
    `schema-${context.schemaVersion}`,
    `tenant-${context.tenantId}`,
    `visit-${context.visitTenantId}`,
    `user-${context.userId}`
  ].join(':')

const getLocalStorage = () => {
  if (typeof window === 'undefined' || !window.localStorage) {
    throw new Error('浏览器本地存储不可用，请检查浏览器权限')
  }
  return window.localStorage
}

const readStorageJson = <T>(storageKey: string): T | undefined => {
  const raw = getLocalStorage().getItem(storageKey)
  if (!raw) {
    return undefined
  }
  return JSON.parse(raw) as T
}

const writeStorageJson = (storageKey: string, value: unknown) => {
  getLocalStorage().setItem(storageKey, JSON.stringify(value))
}

export const readDccBrowserRememberedState = (
  context: DccBrowserCacheContext
): DccBrowserRememberedState | undefined => {
  const value = readStorageJson<unknown>(buildStorageKey(DCC_BROWSER_STATE_STORAGE_PREFIX, context))
  return normalizeRememberedState(value)
}

export const writeDccBrowserRememberedState = (
  context: DccBrowserCacheContext,
  state: DccBrowserRememberedState
) => {
  writeStorageJson(
    buildStorageKey(DCC_BROWSER_STATE_STORAGE_PREFIX, context),
    normalizeRememberedState(state)
  )
}

export const clearDccBrowserRememberedState = (context: DccBrowserCacheContext) => {
  getLocalStorage().removeItem(buildStorageKey(DCC_BROWSER_STATE_STORAGE_PREFIX, context))
}

export const readDccBrowserMetadataCache = (
  context: DccBrowserCacheContext
): DccBrowserMetadataCache | undefined => {
  const value = readStorageJson<unknown>(buildStorageKey(DCC_BROWSER_METADATA_STORAGE_PREFIX, context))
  return normalizeMetadataCache(value)
}

export const writeDccBrowserMetadataCache = (
  context: DccBrowserCacheContext,
  metadata: DccBrowserMetadataCache
) => {
  writeStorageJson(
    buildStorageKey(DCC_BROWSER_METADATA_STORAGE_PREFIX, context),
    normalizeMetadataCache(metadata)
  )
}
