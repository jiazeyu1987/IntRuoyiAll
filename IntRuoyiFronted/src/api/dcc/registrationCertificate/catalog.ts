import request from '@/config/axios'
import qs from 'qs'
import type { DccRegistrationCertificatePageItemVO, DccRegistrationCertificatePageReqVO } from './index'

export interface CatalogNode {
  id: number
  parentId: number
  depth: number
  name: string
  productSequence?: string
}
export interface CatalogDirectory {
  nodes: CatalogNode[]
  details: { id: number; nodeId: number; productCode?: string }[]
}
export interface CatalogMove {
  originalPath: string
  targetPath: string
  details: number
  certificates: number
  crossSource: boolean
}
export interface CatalogEdit {
  parentId: number
  depth: number
  name: string
  productSequence?: string
  confirmedMove?: CatalogMove
}
export interface CatalogPage {
  directory: CatalogDirectory
  directoryId: number
  counts: Record<number, number>
  certificateTotal: number
  versionTotal: number
  total: number
  pageNo: number
  hasCertificates: boolean
  list: DccRegistrationCertificatePageItemVO[]
}

export const getRegistrationCatalogPage = (params: DccRegistrationCertificatePageReqVO) =>
  request.get<CatalogPage>({
    url: '/dcc/registration-certificates/catalog-page',
    params,
    paramsSerializer: (query) => qs.stringify(query, { allowDots: false })
  })

const directory = '/dcc/product-catalog/directory'
export const createNode = (data: CatalogEdit) => request.post<number>({ url: directory, data })
export const previewMove = (id: number, data: CatalogEdit) =>
  request.post<CatalogMove>({ url: directory + '/' + id + '/impact', data })
export const editNode = (id: number, data: CatalogEdit) =>
  request.put<boolean>({ url: directory + '/' + id, data })
export const orderNode = (id: number, direction: -1 | 1) =>
  request.put<boolean>({ url: directory + '/' + id + '/order', params: { direction } })
export const deleteNode = (id: number) => request.delete<boolean>({ url: directory + '/' + id })
