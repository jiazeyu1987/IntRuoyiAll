import axios from 'axios'
import { localizeRequestError } from '@/utils/errorMessage'
import request from '@/config/axios'
import { config as axiosConfig } from '@/config/axios/config'
import { generateUUID } from '@/utils'
import {
  CONTROLLED_FILE_PREVIEW_WATERMARK_HEADER,
  DCC_ACCESS_EVENT_CODE_HEADER,
  DCC_VIEWER_TOKEN_HEADER,
  DCC_VIEWER_TOKEN_ID_HEADER,
  DCC_VIEWER_TOKEN_NONCE_HEADER,
  DCC_WATERMARK_TRACE_CODE_HEADER,
  DCC_REQUEST_ID_HEADER,
  buildControlledFileBinaryHeaders,
  decodePreviewWatermark,
  getAxiosHeader,
  getControlledFilePreviewMetadata,
  parseControlledFilePreviewMetadata,
  previewControlledFileWithWatermark,
  type ControlledFilePreviewMetadataVO,
  type ControlledFilePreviewWithWatermark
} from '@/api/dcc/controlledFile/workflow'
import { buildDccBodyReadQuery, buildDccBodyReadHeaders, normalizeDccBodyReadContext, type DccBodyReadContext } from '@/api/dcc/controlledFile/bodyReadContext'

export type OnlineFilePreviewSource =
  | {
      type: 'DCC_CONTROLLED_FILE'
      controlledFileId: number | string
      distribution?: import('@/utils/dccDistributionNavigation').DccDistributionReadIdentity
      bodyReadContext?: DccBodyReadContext
    }
  | {
      type: 'DCC_CONTROLLED_FILE_ATTACHMENT'
      controlledFileId: number | string
      attachmentId: number | string
      bodyReadContext?: DccBodyReadContext
    }
  | {
      type: 'EDHR_SPECIAL_NODE_ATTACHMENT'
      fileId: number | string
    }
  | {
      type: 'MES_ACTIVE_ORDER_DOSSIER_FILE'
      reviewId?: number | string
      fileId: number | string
    }
  | {
      type: 'MES_EDHR_NONCONFORMANCE_REVIEW_MATERIAL'
      fileId: number | string
    }
  | {
      type: 'DCC_REGISTRATION_CERTIFICATE'
      businessFileId: number | string
    }
  | {
      type: 'DCC_REGISTRATION_CERTIFICATE_APPROVAL'
      businessFileId: number | string
      requestId: number | string
      processInstanceId: string
    }

export const buildDccControlledFilePreviewSource = (
  controlledFileId: number | string,
  bodyReadContext?: DccBodyReadContext
): OnlineFilePreviewSource => ({
  type: 'DCC_CONTROLLED_FILE',
  controlledFileId,
  bodyReadContext: normalizeDccBodyReadContext(controlledFileId, bodyReadContext)
})

export const buildDccControlledFileAttachmentPreviewSource = (
  controlledFileId: number | string,
  attachmentId: number | string,
  bodyReadContext?: DccBodyReadContext
): OnlineFilePreviewSource => ({
  type: 'DCC_CONTROLLED_FILE_ATTACHMENT',
  controlledFileId,
  attachmentId,
  bodyReadContext: normalizeDccBodyReadContext(controlledFileId, bodyReadContext)
})

export const buildEdhrSpecialNodeAttachmentPreviewSource = (
  fileId: number | string
): OnlineFilePreviewSource => ({
  type: 'EDHR_SPECIAL_NODE_ATTACHMENT',
  fileId
})

export const buildMesActiveOrderDossierFilePreviewSource = (
  fileId: number | string
): OnlineFilePreviewSource => ({
  type: 'MES_ACTIVE_ORDER_DOSSIER_FILE',
  fileId
})

export const buildMesEdhrNonconformanceReviewMaterialPreviewSource = (
  fileId: number | string
): OnlineFilePreviewSource => ({
  type: 'MES_EDHR_NONCONFORMANCE_REVIEW_MATERIAL',
  fileId
})

export const buildDccRegistrationCertificatePreviewSource = (
  businessFileId: number | string
): OnlineFilePreviewSource => ({
  type: 'DCC_REGISTRATION_CERTIFICATE',
  businessFileId
})

export const buildDccRegistrationCertificateApprovalPreviewSource = (
  businessFileId: number | string,
  requestId: number | string,
  processInstanceId: string
): OnlineFilePreviewSource => ({ type: 'DCC_REGISTRATION_CERTIFICATE_APPROVAL', businessFileId, requestId, processInstanceId })

const approvalPreviewBase = (source: Extract<OnlineFilePreviewSource, { type: 'DCC_REGISTRATION_CERTIFICATE_APPROVAL' }>) =>
  `/dcc/registration-certificates/approval-materials/${encodeURIComponent(String(source.requestId))}/${encodeURIComponent(source.processInstanceId)}/${encodeURIComponent(String(source.businessFileId))}`

export const getOnlineFilePreviewMetadata = async (
  source: OnlineFilePreviewSource
): Promise<ControlledFilePreviewMetadataVO> => {
  if (source.type === 'DCC_CONTROLLED_FILE') {
    if (source.distribution && source.bodyReadContext !== undefined) throw new Error('下发义务与正文业务上下文不能混用')
    if (source.distribution) return getControlledFilePreviewMetadata(source.controlledFileId, source.distribution)
    return getControlledFilePreviewMetadata(source.controlledFileId, undefined,
      normalizeDccBodyReadContext(source.controlledFileId, source.bodyReadContext))
  }
  if (source.type === 'DCC_CONTROLLED_FILE_ATTACHMENT') {
    return parseControlledFilePreviewMetadata(
      await request.get({
        url: `/dcc/controlled-files/${source.controlledFileId}/attachments/${source.attachmentId}/preview-metadata`,
        params: buildDccBodyReadQuery(source.controlledFileId, source.bodyReadContext),
        headers: {
          [DCC_REQUEST_ID_HEADER]: `DCC-CONTROLLED-ATTACHMENT-PREVIEW-META-${generateUUID()}`
        }
      })
    )
  }
  if (source.type === 'DCC_REGISTRATION_CERTIFICATE_APPROVAL') {
    return parseControlledFilePreviewMetadata(await request.get({ url: `${approvalPreviewBase(source)}/preview-metadata`,
      headers: { [DCC_REQUEST_ID_HEADER]: `DCC-REG-APPROVAL-PREVIEW-META-${generateUUID()}` } }))
  }
  if (source.type === 'DCC_REGISTRATION_CERTIFICATE') {
    return parseControlledFilePreviewMetadata(
      await request.get({
        url: `/dcc/registration-certificates/files/${source.businessFileId}/preview-metadata`,
        headers: {
          [DCC_REQUEST_ID_HEADER]: `DCC-REG-CERT-PREVIEW-META-${generateUUID()}`
        }
      })
    )
  }
  return parseControlledFilePreviewMetadata(
    await request.get({ url: source.type === 'MES_ACTIVE_ORDER_DOSSIER_FILE' && source.reviewId ? `/dcc/file-preview/ncr-reviews/${source.reviewId}/files/${source.fileId}/preview-metadata` : `/dcc/file-preview/files/${source.fileId}/preview-metadata` })
  )
}

export const previewOnlineFileWithWatermark = async (
  source: OnlineFilePreviewSource,
  metadata?: ControlledFilePreviewMetadataVO
): Promise<ControlledFilePreviewWithWatermark> => {
  if (source.type === 'DCC_CONTROLLED_FILE') {
    if (source.distribution && source.bodyReadContext !== undefined) throw new Error('下发义务与正文业务上下文不能混用')
    if (source.distribution) return previewControlledFileWithWatermark(source.controlledFileId, metadata, source.distribution)
    return previewControlledFileWithWatermark(source.controlledFileId, metadata, undefined,
      normalizeDccBodyReadContext(source.controlledFileId, source.bodyReadContext))
  }
  const resolvedMetadata = metadata || (await getOnlineFilePreviewMetadata(source))
  const previewUrl = source.type === 'DCC_REGISTRATION_CERTIFICATE_APPROVAL'
    ? `${approvalPreviewBase(source)}/preview`
    : source.type === 'DCC_REGISTRATION_CERTIFICATE'
    ? `/dcc/registration-certificates/files/${source.businessFileId}/preview`
    : source.type === 'DCC_CONTROLLED_FILE_ATTACHMENT'
      ? `/dcc/controlled-files/${source.controlledFileId}/attachments/${source.attachmentId}/preview`
      : source.type === 'MES_ACTIVE_ORDER_DOSSIER_FILE' && source.reviewId ? `/dcc/file-preview/ncr-reviews/${source.reviewId}/files/${source.fileId}/preview` : `/dcc/file-preview/files/${source.fileId}/preview`
  const response = await axios.get<Blob>(
    `${axiosConfig.base_url}${previewUrl}`,
    {
      headers: buildControlledFileBinaryHeaders({
        ...(source.type === 'DCC_REGISTRATION_CERTIFICATE' || source.type === 'DCC_REGISTRATION_CERTIFICATE_APPROVAL'
          ? { [DCC_REQUEST_ID_HEADER]: `DCC-REG-CERT-PREVIEW-BINARY-${generateUUID()}` }
          : source.type === 'DCC_CONTROLLED_FILE_ATTACHMENT'
            ? { ...buildDccBodyReadHeaders(source.controlledFileId, source.bodyReadContext),
                [DCC_REQUEST_ID_HEADER]: `DCC-CONTROLLED-ATTACHMENT-PREVIEW-BINARY-${generateUUID()}` }
            : {}),
        [DCC_VIEWER_TOKEN_HEADER]: resolvedMetadata.viewerToken,
        [DCC_VIEWER_TOKEN_ID_HEADER]: resolvedMetadata.viewerTokenId,
        [DCC_VIEWER_TOKEN_NONCE_HEADER]: resolvedMetadata.viewerTokenNonce,
        [DCC_ACCESS_EVENT_CODE_HEADER]: resolvedMetadata.accessEventCode,
        [DCC_WATERMARK_TRACE_CODE_HEADER]: resolvedMetadata.watermarkTraceCode
      }),
      timeout: axiosConfig.request_timeout,
      responseType: 'blob'
    }
  ).catch((error) => { throw localizeRequestError(error) })
  const watermark = decodePreviewWatermark(
    getAxiosHeader(response.headers, CONTROLLED_FILE_PREVIEW_WATERMARK_HEADER)
  )
  return {
    blob: response.data,
    watermark: {
      ...watermark,
      traceCode: resolvedMetadata.watermarkTraceCode
    }
  }
}
