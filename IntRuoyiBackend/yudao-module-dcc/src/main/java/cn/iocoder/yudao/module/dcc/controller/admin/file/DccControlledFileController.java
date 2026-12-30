package cn.iocoder.yudao.module.dcc.controller.admin.file;

import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccProjectProductRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccSubmissionValidationGroup;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkingApplicationSaveReqVO;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.bpm.controller.admin.formcenter.vo.FormInstanceRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccApprovalPrintHtmlRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileAccessExplanationRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledPreviewWatermarkRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileApproveTaskReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileBatchRecognitionCreateReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileBatchRecognitionTaskRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileCurrentVersionRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileCheckoutReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileCheckinReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileCancelCheckoutReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileMetadataUpdateReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileMessageJobReplayReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileMetadataImportPreviewRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileLocalFolderImportBatchReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileLocalFolderImportChunkReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileLocalFolderImportChunkRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileLocalFolderImportReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileLocalFolderImportSessionCreateReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileLocalFolderImportUploadStateRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileNasTransferReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileNasTransferRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileObsoleteReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePrintCreateReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePrintHtmlRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePrintRecordRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileProjectCodeRecognitionRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePublishReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRecognitionMigrationImportPreviewRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRejectTaskReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRoutePreviewReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRouteReadinessRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSignatureExportSummaryRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSignatureReissueReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceMigrationReadinessRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceMigrationResultRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceGovernanceBatchRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceGovernanceBlockerRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceGovernanceConfirmReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceGovernanceExecuteReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceGovernancePostflightRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceGovernancePrepareReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSourceGovernancePrepareRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSubmitReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSubmitIterationReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileTaskReadinessReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileTaskReadinessRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadDirectoryTreeRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadNameOptionRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadPreviewReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadTemporaryCleanupReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadTemporaryStatusRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadTemporaryTicketCleanupReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileWithdrawReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccBrowserExtensionBlacklistRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccBrowserExtensionBlacklistSaveReqVO;
import cn.iocoder.yudao.module.dcc.service.audit.DccAccessBoundaryLogCreateCommand;
import cn.iocoder.yudao.module.dcc.service.audit.DccControlledFileAccessAuditService;
import cn.iocoder.yudao.module.dcc.service.file.DccApprovalPrintRenderedWord;
import cn.iocoder.yudao.module.dcc.service.file.DccApprovalPrintTemplateService;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccSignatureActionRespVO;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileFinalizationService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileMetadataUpdateService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileObsoleteService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileQueryService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileRevisionOptions;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileApplicationEvidence;
import cn.iocoder.yudao.module.dcc.service.file.DccWorkingApplicationAttributes;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileSourceMigrationService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileSourceGovernanceBatchService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileSourceGovernancePostflightService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileSourceGovernancePreparationService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBrowserSettingsService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileMessageReplayService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileMetadataImportExportService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBatchRecognitionService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileNasTransferService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileProjectCodeRecognitionService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFilePublishService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFilePrintService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileUploadService;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileWorkflowService;
import cn.iocoder.yudao.module.dcc.service.file.DccDmrSheetExportService;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureManagementService;
import cn.iocoder.yudao.module.dcc.service.file.DccSignatureEvidenceExportArtifact;
import cn.iocoder.yudao.module.dcc.service.file.DccTrainingAssignmentAckService;
import cn.iocoder.yudao.module.dcc.service.upload.DccUploadTemporaryFileStatus;
import cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ContentDisposition;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import cn.iocoder.yudao.module.dcc.service.file.DccApprovalMatrixChangeException;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_DOWNLOAD_REQUEST_ID_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_PERSONAL_PAGE_DISABLED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SOURCE_GOVERNANCE_LEGACY_ENTRY_DISABLED;

@Tag(name = "Admin - DCC Controlled Files")
@RestController
@RequestMapping("/dcc/controlled-files")
@Validated
public class DccControlledFileController {

    /** Preserve actionable organizational configuration failures at the existing HTTP boundary. */
    @org.springframework.web.bind.annotation.ExceptionHandler(
            cn.iocoder.yudao.module.dcc.service.file.DccUserManagementDirectSupervisorSource.RelationUnavailableException.class)
    public CommonResult<?> handleDirectSupervisorUnavailable(
            cn.iocoder.yudao.module.dcc.service.file.DccUserManagementDirectSupervisorSource.RelationUnavailableException failure) {
        var business = failure.toServiceException();
        return CommonResult.error(business.getCode(), business.getMessage());
    }
    @Resource
    private cn.iocoder.yudao.module.dcc.service.file.DccTrainingApplicationProgressService trainingApplicationProgress;

    public static final String PREVIEW_WATERMARK_HEADER = "X-DCC-Preview-Watermark";
    public static final String ACCESS_EVENT_CODE_HEADER = "X-DCC-Access-Event-Code";
    public static final String VIEWER_TOKEN_HEADER = "X-DCC-Viewer-Token";
    public static final String VIEWER_TOKEN_ID_HEADER = "X-DCC-Viewer-Token-Id";
    public static final String VIEWER_TOKEN_NONCE_HEADER = "X-DCC-Viewer-Token-Nonce";
    public static final String WATERMARK_TRACE_CODE_HEADER = "X-DCC-Watermark-Trace-Code";
    public static final String DOWNLOAD_REQUEST_ID_HEADER = "X-DCC-Download-Request-Id";
    public static final String DOWNLOAD_PLAIN_SHA256_HEADER = "X-DCC-Plain-SHA256";
    public static final String REQUEST_ID_HEADER = DccRequestAuditContext.REQUEST_ID_HEADER;

    @Resource
    private DccControlledFileWorkflowService workflowService;
    @Resource
    private cn.iocoder.yudao.module.dcc.service.file.DccPublicUploadPlacementService publicUploadPlacementService;
    @Resource
    private DccElectronicSignatureManagementService signatureManagementService;
    @Resource
    private DccControlledFileFinalizationService finalizationService;
    @Resource
    private DccControlledFileQueryService queryService;
    @Resource
    private cn.iocoder.yudao.module.dcc.service.file.DccSelectedDetailReadService selectedDetailReader;
    @Resource
    private DccControlledFileSourceMigrationService sourceMigrationService;
    @Resource
    private DccControlledFileSourceGovernanceBatchService sourceGovernanceBatchService;
    @Resource
    private DccControlledFileSourceGovernancePostflightService sourceGovernancePostflightService;
    @Resource
    private DccControlledFileSourceGovernancePreparationService sourceGovernancePreparationService;
    @Resource
    private DccControlledFileBrowserSettingsService browserSettingsService;
    @Resource
    private DccControlledFileMetadataUpdateService metadataUpdateService;
    @Resource
    private cn.iocoder.yudao.module.dcc.service.file.DccWorkingApplicationTypeChangeService workingTypeChanges;
    @Resource
    private DccControlledFileMetadataImportExportService metadataImportExportService;
    @Resource
    private DccDmrSheetExportService dmrSheetExportService;
    @Resource
    private DccControlledFileProjectCodeRecognitionService projectCodeRecognitionService;
    @Resource
    private DccControlledFileBatchRecognitionService batchRecognitionService;
    @Resource
    private DccControlledFileObsoleteService obsoleteService;
    @Resource
    private DccControlledFilePublishService publishService;
    @Resource
    private DccControlledFileMessageReplayService messageReplayService;
    @Resource
    private DccTrainingAssignmentAckService trainingAssignmentAckService;
    @Resource
    private DccControlledFileUploadService uploadService;
    @Resource
    private DccControlledFileNasTransferService nasTransferService;
    @Resource
    private DccApprovalPrintTemplateService approvalPrintTemplateService;
    @Resource
    private DccControlledFilePrintService controlledFilePrintService;
    @Resource
    private DccUploadTicketService uploadTicketService;
    @Resource
    private DccControlledFileAccessAuditService accessAuditService;

    @PostMapping("/upload-preview")
    @Operation(summary = "Upload one controlled file before submit")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') or ((#reqVO.purpose == 'APPROVAL_PDF' or #reqVO.purpose == 'TRAINING_RECORD') and @ss.hasPermission('dcc:controlled-file:approve'))")
    public CommonResult<DccControlledFileUploadRespVO> uploadPreviewFile(@Valid DccControlledFileUploadPreviewReqVO reqVO,
                                                                         HttpServletRequest request)
            throws Exception {
        return success(uploadService.uploadPreviewFile(getLoginUserId(), reqVO,
                DccRequestAuditContext.from(request, null)));
    }

    @GetMapping("/archive-projects")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:archive:query') or @ss.hasAnyRoles('super_admin','tenant_admin')")
    public CommonResult<java.util.List<java.util.Map<String,Object>>> archiveProjects() {
        return success(queryService.getArchiveProjects(getLoginUserId()));
    }

    @GetMapping("/archive-page")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:archive:query') or @ss.hasAnyRoles('super_admin','tenant_admin')")
    public CommonResult<PageResult<DccControlledFileRespVO>> getArchivePage(@Valid DccControlledFilePageReqVO request) {
        return success(queryService.getArchivePage(getLoginUserId(), request));
    }

    @GetMapping("/project-product")
    @Operation(summary = "解析上传项目的正式产品编号")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<DccProjectProductRespVO> previewProjectProduct(
            @RequestParam("projectCodeId") Long projectCodeId) {
        return success(workflowService.previewProjectProduct(getLoginUserId(), projectCodeId));
    }

    @GetMapping("/upload-temporary/status")
    @Operation(summary = "Get current user temporary upload status by request id")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit','dcc:controlled-file:approve')")
    public CommonResult<DccControlledFileUploadTemporaryStatusRespVO> getUploadTemporaryStatus(
            @RequestParam("requestId") String requestId) {
        return success(toTemporaryStatusRespVO(
                uploadTicketService.getTemporaryFileStatusByRequestId(getLoginUserId(), requestId), null));
    }

    @PostMapping("/upload-temporary/session-cleanup")
    @Operation(summary = "Clean current user's unbound temporary uploads for one upload session")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit','dcc:controlled-file:approve')")
    public CommonResult<DccControlledFileUploadTemporaryStatusRespVO> cleanupUploadTemporarySession(
            @Valid @RequestBody DccControlledFileUploadTemporaryCleanupReqVO reqVO,
            HttpServletRequest request) throws Exception {
        DccRequestAuditContext auditContext = DccRequestAuditContext.from(request, null);
        LocalDateTime cleanupTime = LocalDateTime.now();
        accessAuditService.recordBoundaryLog(new DccAccessBoundaryLogCreateCommand(getLoginUserId(), "TEMP_FILE",
                "UPLOAD_TEMPORARY_FILE", "REQUESTED", null, "USER_DISCARDED sessionId=" + reqVO.getSessionId(),
                auditContext.sourceIp(), auditContext.requireRequestId("upload temporary cleanup"),
                auditContext.userAgent()));
        int cleanedCount = uploadTicketService.cleanupSessionTemporaryFiles(getLoginUserId(), reqVO.getSessionId(),
                cleanupTime, "USER_DISCARDED");
        DccControlledFileUploadTemporaryStatusRespVO respVO = new DccControlledFileUploadTemporaryStatusRespVO();
        respVO.setRequestId(auditContext.requestId());
        respVO.setTemporaryFileCount(0);
        respVO.setBindable(false);
        respVO.setSessionId(reqVO.getSessionId());
        respVO.setCleanupStatus("CLEANED");
        respVO.setCleanupReason("USER_DISCARDED");
        respVO.setCleanupTime(cleanupTime);
        respVO.setCleanedCount(cleanedCount);
        return success(respVO);
    }

    @PostMapping("/upload-temporary/ticket-cleanup")
    @Operation(summary = "Clean one current-user unbound temporary upload ticket")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit','dcc:controlled-file:approve')")
    public CommonResult<DccControlledFileUploadTemporaryStatusRespVO> cleanupUploadTemporaryTicket(
            @Valid @RequestBody DccControlledFileUploadTemporaryTicketCleanupReqVO reqVO,
            HttpServletRequest request) throws Exception {
        DccRequestAuditContext auditContext = DccRequestAuditContext.from(request, null);
        LocalDateTime cleanupTime = LocalDateTime.now();
        accessAuditService.recordBoundaryLog(new DccAccessBoundaryLogCreateCommand(getLoginUserId(), "TEMP_FILE",
                "UPLOAD_TEMPORARY_FILE", "REQUESTED", null, "USER_DISCARDED uploadTicket=" + reqVO.getUploadTicket(),
                auditContext.sourceIp(), auditContext.requireRequestId("upload temporary ticket cleanup"),
                auditContext.userAgent()));
        int cleanedCount = uploadTicketService.cleanupTemporaryFileByTicket(getLoginUserId(), reqVO.getSessionId(),
                reqVO.getUploadTicket(), cleanupTime, "USER_DISCARDED");
        DccControlledFileUploadTemporaryStatusRespVO respVO = new DccControlledFileUploadTemporaryStatusRespVO();
        respVO.setRequestId(auditContext.requestId());
        respVO.setTemporaryFileCount(0);
        respVO.setBindable(false);
        respVO.setSessionId(reqVO.getSessionId());
        respVO.setCleanupStatus("CLEANED");
        respVO.setCleanupReason("USER_DISCARDED");
        respVO.setCleanupTime(cleanupTime);
        respVO.setCleanedCount(cleanedCount);
        return success(respVO);
    }

    @GetMapping("/upload-preview/{fileId}/onlyoffice-file")
    @TenantIgnore
    @PermitAll
    @Operation(summary = "Read one temporary upload preview file for OnlyOffice")
    public ResponseEntity<byte[]> getUploadPreviewOnlyOfficeFile(@PathVariable("fileId") Long fileId,
                                                                 @RequestParam("token") String token) throws Exception {
        var binary = uploadService.readUploadPreviewOnlyOfficeFile(fileId, token);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(binary.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        contentDispositionInline(binary.fileName()))
                .body(binary.bytes());
    }

    @ExceptionHandler(DccApprovalMatrixChangeException.class)
    public CommonResult<DccApprovalMatrixExceptionAdvice.Comparison> approvalMatrixChanged(DccApprovalMatrixChangeException change) {
        return new DccApprovalMatrixExceptionAdvice().changed(change);
    }

    @PostMapping("/route-preview")
    @Operation(summary = "Preview the resolved submit route")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<DccControlledFileRouteReadinessRespVO> previewRoute(
            @Valid @RequestBody DccControlledFileRoutePreviewReqVO reqVO) {
        return success(workflowService.previewRoute(getLoginUserId(), reqVO));
    }

    @GetMapping("/upload-name-options")
    @Operation(summary = "List historical upload names for one DCC project and file type taxonomy")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<List<DccControlledFileUploadNameOptionRespVO>> getUploadNameOptions(
            @RequestParam("dccProjectCodeId") Long dccProjectCodeId,
            @RequestParam("fileTypeTaxonomyId") Long fileTypeTaxonomyId) {
        return success(queryService.listUploadNameOptions(dccProjectCodeId, fileTypeTaxonomyId));
    }

    @PostMapping("/submit")
    @Operation(summary = "Submit one new controlled file and start approval")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public CommonResult<Long> submitControlledFile(@Validated(DccSubmissionValidationGroup.class) @RequestBody DccControlledFileSubmitReqVO reqVO) {
        Long actorId = getLoginUserId();
        return success(publicUploadPlacementService.create(actorId, reqVO,
                storage -> workflowService.submitNewWithDerivedStorage(actorId,reqVO,storage)));
    }

    @GetMapping("/current-version")
    @Operation(summary = "Get current active controlled file version by file number")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<DccControlledFileCurrentVersionRespVO> getCurrentVersion(
            @RequestParam("fileNumber") String fileNumber,
            @RequestParam(value = "dccProjectCodeId", required = false) Long dccProjectCodeId,
            @RequestParam(value = "fileTypeTaxonomyId", required = false) Long fileTypeTaxonomyId) {
        if (dccProjectCodeId != null || fileTypeTaxonomyId != null) {
            return success(workflowService.getCurrentVersionByFileNumber(getLoginUserId(), fileNumber,
                    dccProjectCodeId, fileTypeTaxonomyId));
        }
        return success(workflowService.getCurrentVersionByFileNumber(getLoginUserId(), fileNumber));
    }

    @GetMapping("/upload-directory-tree")
    @Operation(summary = "Get upload directory tree for one controlled file category")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<DccControlledFileUploadDirectoryTreeRespVO> getUploadDirectoryTree(Long categoryId) {
        return success(queryService.getUploadDirectoryTree(categoryId));
    }

    @PostMapping("/working")
    @Operation(summary = "Create a WORKING controlled file iteration without starting approval")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public CommonResult<Long> createWorkingControlledFile(@Valid @RequestBody DccControlledFileSubmitReqVO reqVO) {
        Long actorId = getLoginUserId();
        return success(publicUploadPlacementService.create(actorId, reqVO,
                storage -> workflowService.createWorkingWithDerivedStorage(actorId,reqVO,storage)));
    }

    @PostMapping("/{id:\\d+}/submit")
    @Operation(summary = "Submit the latest WORKING controlled file iteration for approval")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<Long> submitWorkingIteration(@PathVariable("id") Long id,
                                                      @Valid @RequestBody DccControlledFileSubmitIterationReqVO reqVO) {
        return success(workflowService.submitWorkingIteration(getLoginUserId(), id, reqVO));
    }

    @PostMapping("/nas-transfer")
    @Operation(summary = "Transfer selected NAS directories into DCC controlled directories/files")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') and @ss.hasPermission('dcc:controlled-file:directory:manage') and @ss.hasPermission('dcc:controlled-file:category:manage')")
    public CommonResult<DccControlledFileNasTransferRespVO> transferNasDirectories(
            @Valid @RequestBody DccControlledFileNasTransferReqVO reqVO) {
        return success(nasTransferService.transfer(getLoginUserId(), reqVO));
    }

    @PostMapping("/local-folder-import")
    @Operation(summary = "Import one local browser-selected folder into DCC controlled directories/files")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') and @ss.hasPermission('dcc:controlled-file:directory:manage') and @ss.hasPermission('dcc:controlled-file:category:manage')")
    public CommonResult<DccControlledFileNasTransferRespVO> importLocalFolder(
            @Valid DccControlledFileLocalFolderImportReqVO reqVO) {
        return success(nasTransferService.importLocalFolder(getLoginUserId(), reqVO));
    }

    @PostMapping("/local-folder-import/sessions")
    @Operation(summary = "Create one local folder import upload session")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') and @ss.hasPermission('dcc:controlled-file:directory:manage') and @ss.hasPermission('dcc:controlled-file:category:manage')")
    public CommonResult<DccControlledFileNasTransferRespVO> createLocalFolderImportSession(
            @Valid @RequestBody DccControlledFileLocalFolderImportSessionCreateReqVO reqVO) {
        return success(nasTransferService.createLocalFolderImportSession(getLoginUserId(), reqVO));
    }

    @PostMapping("/local-folder-import/sessions/{taskId}/batches")
    @Operation(summary = "Upload one local folder import batch")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') and @ss.hasPermission('dcc:controlled-file:directory:manage') and @ss.hasPermission('dcc:controlled-file:category:manage')")
    public CommonResult<DccControlledFileNasTransferRespVO> uploadLocalFolderImportBatch(
            @PathVariable("taskId") Long taskId,
            @Valid DccControlledFileLocalFolderImportBatchReqVO reqVO) {
        return success(nasTransferService.uploadLocalFolderImportBatch(getLoginUserId(), taskId, reqVO));
    }

    @GetMapping("/local-folder-import/sessions/{taskId}/upload-state")
    @Operation(summary = "Get one local folder import resumable upload state")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') and @ss.hasPermission('dcc:controlled-file:directory:manage') and @ss.hasPermission('dcc:controlled-file:category:manage')")
    public CommonResult<DccControlledFileLocalFolderImportUploadStateRespVO> getLocalFolderImportUploadState(
            @PathVariable("taskId") Long taskId) {
        return success(nasTransferService.getLocalFolderImportUploadState(getLoginUserId(), taskId));
    }

    @PostMapping("/local-folder-import/sessions/{taskId}/chunks")
    @Operation(summary = "Upload one local folder import chunk")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') and @ss.hasPermission('dcc:controlled-file:directory:manage') and @ss.hasPermission('dcc:controlled-file:category:manage')")
    public CommonResult<DccControlledFileLocalFolderImportChunkRespVO> uploadLocalFolderImportChunk(
            @PathVariable("taskId") Long taskId,
            @Valid DccControlledFileLocalFolderImportChunkReqVO reqVO) {
        return success(nasTransferService.uploadLocalFolderImportChunk(getLoginUserId(), taskId, reqVO));
    }

    @PostMapping("/local-folder-import/sessions/{taskId}/complete")
    @Operation(summary = "Complete one local folder import upload session")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') and @ss.hasPermission('dcc:controlled-file:directory:manage') and @ss.hasPermission('dcc:controlled-file:category:manage')")
    public CommonResult<DccControlledFileNasTransferRespVO> completeLocalFolderImportSession(
            @PathVariable("taskId") Long taskId) {
        return success(nasTransferService.completeLocalFolderImportSession(getLoginUserId(), taskId));
    }

    @GetMapping("/nas-transfer/tasks/{taskId}")
    @Operation(summary = "Get one NAS transfer task state")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit') and @ss.hasPermission('dcc:controlled-file:directory:manage') and @ss.hasPermission('dcc:controlled-file:category:manage')")
    public CommonResult<DccControlledFileNasTransferRespVO> getNasTransferTask(
            @PathVariable("taskId") Long taskId) {
        return success(nasTransferService.getTask(getLoginUserId(), taskId));
    }

    @GetMapping("/page")
    @Operation(summary = "Get controlled file page")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<PageResult<DccControlledFileRespVO>> getControlledFilePage(@Valid DccControlledFilePageReqVO reqVO) {
        throw exception(CONTROLLED_FILE_PERSONAL_PAGE_DISABLED);
    }

    @GetMapping("/browser-page")
    @Operation(summary = "Get controlled file browser summary page")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<PageResult<DccControlledFileRespVO>> getControlledFileBrowserPage(
            @Valid DccControlledFilePageReqVO reqVO) {
        return success(queryService.getControlledFileBrowserPage(getLoginUserId(), reqVO));
    }

    @GetMapping("/working-browser-page")
    @Operation(summary = "Get exact working file operation page")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<PageResult<DccControlledFileRespVO>> getControlledFileWorkingBrowserPage(
            @Valid DccControlledFilePageReqVO reqVO) {
        return success(queryService.getControlledFileWorkingBrowserPage(getLoginUserId(), reqVO));
    }

    @GetMapping("/browser-extension-blacklist")
    @Operation(summary = "Get controlled file browser extension blacklist")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccBrowserExtensionBlacklistRespVO> getBrowserExtensionBlacklist() {
        return success(browserSettingsService.getExtensionBlacklist());
    }

    @PutMapping("/browser-extension-blacklist")
    @Operation(summary = "Save controlled file browser extension blacklist")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<Boolean> saveBrowserExtensionBlacklist(
            @Valid @RequestBody DccBrowserExtensionBlacklistSaveReqVO reqVO) {
        browserSettingsService.saveExtensionBlacklist(reqVO);
        return success(true);
    }

    @GetMapping("/{id:\\d+}")
    @Operation(summary = "Get controlled file detail")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFileRespVO> readControlledFileDetail(@PathVariable("id") Long id, HttpServletRequest request) {
        if (request.getParameterValues("bodyReadContext") != null) {
            if (request.getParameterValues("processInstanceId") != null || request.getParameterValues("taskId") != null
                    || request.getParameterValues("applicationType") != null)
                throw new IllegalArgumentException("详情申请身份与正文上下文不能混用");
            return success(selectedDetailReader.read(getLoginUserId(),id,bodyReadRequest(id,request,false)));
        }
        if (request.getHeader(cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBodyReadContext.HEADER)!=null)
            throw new IllegalArgumentException("详情上下文必须使用唯一正式查询参数");
        String bpm=detailParameter(request,"processInstanceId"),task=detailParameter(request,"taskId"),type=detailParameter(request,"applicationType");
        if (bpm!=null || task!=null || type!=null)
            return success(selectedDetailReader.readApplication(getLoginUserId(),id,bpm,task,type));
        return getControlledFile(id);
    }

    private String detailParameter(HttpServletRequest request,String name) {
        var values=request.getParameterValues(name);
        if (values==null) return null;
        if (values.length!=1 || values[0]==null || values[0].isBlank() || !values[0].equals(values[0].strip()))
            throw new IllegalArgumentException("详情来源必须指定唯一精确申请或任务身份");
        return values[0];
    }

    public CommonResult<DccControlledFileRespVO> getControlledFile(@PathVariable("id") Long id) {
        return success(queryService.getControlledFile(getLoginUserId(), id));
    }

    @GetMapping("/{id:\\d+}/revision-options")
    @Operation(summary = "Read formal revision preparation for the selected controlled baseline")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<DccControlledFileRevisionOptions> getRevisionOptions(@PathVariable("id") Long id) {
        return success(queryService.getRevisionOptions(getLoginUserId(), id));
    }

    @GetMapping("/application-restart-context")
    @Operation(summary = "Read the original applicant's terminated application restart entry")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<java.util.Map<String, Object>> getApplicationRestartContext(@RequestParam("processInstanceId") String processInstanceId) {
        return success(queryService.getApplicationRestartContext(getLoginUserId(), processInstanceId));
    }

    @PostMapping("/{id:\\d+}/restart-application")
    @Operation(summary = "Prepare a working draft preserving the rejected or withdrawn application's inputs")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<String> prepareApplicationRestart(@PathVariable("id") Long id) {
        return success(queryService.prepareApplicationRestart(getLoginUserId(), id).toString());
    }

    @GetMapping("/{id:\\d+}/application-evidence")
    @Operation(summary = "Read immutable application attributes and signatures for one formal BPM round")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFileApplicationEvidence> getApplicationEvidence(
            @PathVariable("id") Long id, @RequestParam("applicationType") String applicationType,
            @RequestParam("bpmRound") String bpmRound, HttpServletRequest request) {
        var context = request.getParameterValues("bodyReadContext") == null
                && request.getHeader(cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBodyReadContext.HEADER) == null
                ? null : bodyReadRequest(id, request, false);
        return success(queryService.getApplicationEvidence(getLoginUserId(), id, applicationType, bpmRound, context));
    }

    @GetMapping("/{id:\\d+}/application-rounds")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<List<cn.iocoder.yudao.module.dcc.service.file.DccApplicationRoundSummary>> listApplicationRounds(
            @PathVariable("id") Long id, HttpServletRequest request) {
        var context = request.getParameterValues("bodyReadContext") == null
                && request.getHeader(cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBodyReadContext.HEADER) == null
                ? null : bodyReadRequest(id, request, false);
        return success(queryService.listApplicationRounds(getLoginUserId(), id, context));
    }

    @GetMapping("/{id:\\d+}/training-application-progress")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<cn.iocoder.yudao.module.dcc.service.file.DccTrainingApplicationProgressService.Progress> getTrainingApplicationProgress(
            @PathVariable("id") Long id, @RequestParam("bpmRound") String bpmRound) {
        return success(trainingApplicationProgress.read(getLoginUserId(),id,bpmRound));
    }

    @GetMapping("/{id:\\d+}/relation-permissions")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:query','dcc:controlled-file:review','dcc:controlled-file:approve')")
    public CommonResult<cn.iocoder.yudao.module.dcc.service.file.DccFileRelationPermissions> getRelationPermissions(
            @PathVariable("id") Long id) {
        return success(queryService.getRelationPermissions(getLoginUserId(), id));
    }

    @PostMapping("/{id:\\d+}/working-type-change/preview")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkingApplicationTypeChangePreviewVO> previewWorkingTypeChange(
            @PathVariable("id") Long id,@Valid @RequestBody cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkingApplicationTypeChangeReqVO request) {
        return success(workingTypeChanges.preview(getLoginUserId(),id,request));
    }

    @PostMapping("/{id:\\d+}/working-type-change")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkingApplicationTypeChangePreviewVO> confirmWorkingTypeChange(
            @PathVariable("id") Long id,@Valid @RequestBody cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkingApplicationTypeChangeReqVO request) {
        return success(workingTypeChanges.confirm(getLoginUserId(),id,request));
    }

    @GetMapping("/{id:\\d+}/working-type-storage-recovery/preview")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkingApplicationStorageRecoveryPreviewVO> previewWorkingTypeStorageRecovery(
            @PathVariable("id") Long id) {
        return success(workingTypeChanges.previewStorageRecovery(getLoginUserId(),id));
    }

    @PostMapping("/{id:\\d+}/working-type-storage-recovery")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkingApplicationStorageRecoveryPreviewVO> confirmWorkingTypeStorageRecovery(
            @PathVariable("id") Long id,@Valid @RequestBody cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkingApplicationStorageRecoveryReqVO request) {
        return success(workingTypeChanges.confirmStorageRecovery(getLoginUserId(),id,request));
    }

    @GetMapping("/{id:\\d+}/working-attributes")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<DccWorkingApplicationAttributes> readWorkingApplicationAttributes(@PathVariable("id") Long id) {
        return success(workflowService.readWorkingApplicationAttributes(getLoginUserId(),id));
    }
    @GetMapping("/{id:\\d+}/replacement-attributes")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<DccWorkingApplicationAttributes> readReplacementApplicationAttributes(
            @PathVariable("id") Long selectedIterationId,@org.springframework.web.bind.annotation.RequestParam("controlledBaselineId") Long controlledBaselineId) {
        return success(workflowService.readReplacementApplicationAttributes(getLoginUserId(),selectedIterationId,controlledBaselineId));
    }

    @PostMapping("/{id:\\d+}/working-attributes/restore")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<Boolean> restoreWorkingApplicationAttributes(@PathVariable("id") Long id) {
        workflowService.restoreWorkingApplicationAttributes(getLoginUserId(),id);
        return success(true);
    }

    @PostMapping("/{id:\\d+}/working-attributes")
    @Operation(summary = "Save actual attributes of an authorized existing working application")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<Boolean> saveWorkingApplicationAttributes(
            @PathVariable("id") Long id,
            @Valid @RequestBody DccWorkingApplicationSaveReqVO request) {
        workflowService.saveWorkingApplication(getLoginUserId(), id, request);
        return success(true);
    }

    @PostMapping("/{id:\\d+}/checkout")
    @Operation(summary = "Check out one controlled file")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<DccControlledFileRespVO> checkoutControlledFile(@PathVariable("id") Long id,
                                                                         @Valid @RequestBody DccControlledFileCheckoutReqVO reqVO) {
        return success(queryService.checkoutControlledFile(getLoginUserId(), id, reqVO));
    }

    @PostMapping("/{id:\\d+}/checkin")
    @Operation(summary = "Check in one controlled file")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<DccControlledFileRespVO> checkinControlledFile(@PathVariable("id") Long id,
                                                                        @Valid @RequestBody DccControlledFileCheckinReqVO reqVO) {
        return success(queryService.checkinControlledFile(getLoginUserId(), id, reqVO));
    }

    @PostMapping("/{id:\\d+}/checkout/cancel")
    @Operation(summary = "Cancel checkout without creating a new iteration")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<DccControlledFileRespVO> cancelCheckoutControlledFile(
            @PathVariable("id") Long id,
            @Valid @RequestBody DccControlledFileCancelCheckoutReqVO reqVO) {
        return success(queryService.cancelCheckoutControlledFile(getLoginUserId(), id, reqVO));
    }

    @GetMapping("/{id:\\d+}/access-explanation")
    @Operation(summary = "Explain why current user can or cannot access one controlled file")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<DccControlledFileAccessExplanationRespVO> explainControlledFileAccess(
            @PathVariable("id") Long id) {
        return success(queryService.explainControlledFileAccess(getLoginUserId(), id));
    }

    @PostMapping("/batch-recognition/tasks")
    @Operation(summary = "Create one controlled file batch recognition task")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileBatchRecognitionTaskRespVO> createBatchRecognitionTask(
            @Valid @RequestBody DccControlledFileBatchRecognitionCreateReqVO reqVO) {
        return success(batchRecognitionService.createTask(getLoginUserId(), reqVO));
    }

    @GetMapping("/batch-recognition/tasks/latest")
    @Operation(summary = "Get latest controlled file batch recognition task by type")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileBatchRecognitionTaskRespVO> getLatestBatchRecognitionTask(
            @RequestParam("recognitionType") String recognitionType) {
        return success(batchRecognitionService.getLatestTask(getLoginUserId(), recognitionType));
    }

    @GetMapping("/batch-recognition/tasks/{taskId}")
    @Operation(summary = "Get one controlled file batch recognition task")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileBatchRecognitionTaskRespVO> getBatchRecognitionTask(
            @PathVariable("taskId") Long taskId) {
        return success(batchRecognitionService.getTask(getLoginUserId(), taskId));
    }

    @PostMapping("/batch-recognition/tasks/{taskId}/stop")
    @Operation(summary = "Stop one controlled file batch recognition task")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileBatchRecognitionTaskRespVO> stopBatchRecognitionTask(
            @PathVariable("taskId") Long taskId) {
        return success(batchRecognitionService.stopTask(getLoginUserId(), taskId));
    }

    @PutMapping("/{id:\\d+}/metadata")
    @Operation(summary = "Update controlled file metadata")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:edit')")
    public CommonResult<Boolean> updateMetadata(@PathVariable("id") Long id,
                                                @Valid @RequestBody DccControlledFileMetadataUpdateReqVO reqVO) {
        metadataUpdateService.updateMetadata(getLoginUserId(), id, reqVO);
        return success(true);
    }

    @GetMapping("/metadata/export-excel")
    @Operation(summary = "Export controlled file recognized file-name and file-number metadata")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public ResponseEntity<byte[]> exportMetadataExcel(@Valid DccControlledFilePageReqVO reqVO) {
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename("受控文件基础信息.xlsx", StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(metadataImportExportService.buildExportExcel(getLoginUserId(), reqVO));
    }

    @GetMapping("/recognition-records/export-excel")
    @Operation(summary = "Export controlled file product recognition records")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public ResponseEntity<byte[]> exportRecognitionRecordsExcel(@Valid DccControlledFilePageReqVO reqVO) {
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename("受控文件识别记录.xlsx", StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(metadataImportExportService.buildRecognitionRecordExportExcel(getLoginUserId(), reqVO));
    }

    @GetMapping("/recognition-records/migration-export-excel")
    @Operation(summary = "Export controlled file recognition migration package")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public ResponseEntity<byte[]> exportRecognitionMigrationExcel(@Valid DccControlledFilePageReqVO reqVO) {
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename("受控文件识别结果迁移包.xlsx", StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(metadataImportExportService.buildRecognitionMigrationExportExcel(getLoginUserId(), reqVO));
    }

    @GetMapping("/metadata/import-template")
    @Operation(summary = "Download controlled file metadata import template")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public ResponseEntity<byte[]> downloadMetadataImportTemplate() {
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename("受控文件基础信息导入模板.xlsx", StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(metadataImportExportService.buildImportTemplate());
    }

    @GetMapping("/dmr-sheet/export")
    @Operation(summary = "Export NAS DMR category workbook")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public ResponseEntity<byte[]> exportDmrSheetWorkbook() {
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename("DMR-sheet.xlsx", StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(dmrSheetExportService.exportWorkbook());
    }

    @PostMapping("/metadata/import-preview")
    @Operation(summary = "Preview controlled file metadata import")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileMetadataImportPreviewRespVO> previewMetadataImport(
            @RequestParam("file") MultipartFile file) {
        return success(metadataImportExportService.previewImport(getLoginUserId(), file));
    }

    @PostMapping("/metadata/import-confirm")
    @Operation(summary = "Confirm controlled file metadata import")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileMetadataImportPreviewRespVO> confirmMetadataImport(
            @RequestParam("file") MultipartFile file) {
        return success(metadataImportExportService.confirmImport(getLoginUserId(), file));
    }

    @PostMapping("/recognition-records/migration-import-preview")
    @Operation(summary = "Preview controlled file recognition migration import")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileRecognitionMigrationImportPreviewRespVO> previewRecognitionMigrationImport(
            @RequestParam("file") MultipartFile file) {
        return success(metadataImportExportService.previewRecognitionMigrationImport(getLoginUserId(), file));
    }

    @PostMapping("/recognition-records/migration-import-confirm")
    @Operation(summary = "Confirm controlled file recognition migration import")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileRecognitionMigrationImportPreviewRespVO> confirmRecognitionMigrationImport(
            @RequestParam("file") MultipartFile file) {
        return success(metadataImportExportService.confirmRecognitionMigrationImport(getLoginUserId(), file));
    }

    @PostMapping("/{id:\\d+}/recognize-project-code")
    @Operation(summary = "Recognize controlled file DCC basic data with Codex CLI")
    @PreAuthorize("@ss.hasRole('doc_control')")
    public CommonResult<DccControlledFileProjectCodeRecognitionRespVO> recognizeProjectCode(
            @PathVariable("id") Long id) {
        return success(projectCodeRecognitionService.recognizeProjectCode(getLoginUserId(), id));
    }

    @PostMapping("/{id:\\d+}/withdraw")
    @Operation(summary = "Withdraw a pending controlled file revision")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<Boolean> withdrawControlledFile(@PathVariable("id") Long id,
                                                        @Valid @RequestBody DccControlledFileWithdrawReqVO reqVO) {
        workflowService.withdrawControlledFile(getLoginUserId(), id, reqVO);
        return success(true);
    }

    @DeleteMapping("/{id:\\d+}/withdrawn-flow")
    @Operation(summary = "Delete one withdrawn controlled file workflow from business lists")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<Boolean> deleteWithdrawnControlledFile(@PathVariable("id") Long id) {
        workflowService.deleteWithdrawnControlledFile(getLoginUserId(), id);
        return success(true);
    }

    @DeleteMapping("/{id:\\d+}/browser-entry")
    @Operation(summary = "Delete a controlled file and all its versions from folders")
    @PreAuthorize("@ss.hasAnyRoles('super_admin', 'tenant_admin', 'doc_control')")
    public CommonResult<Boolean> deleteControlledFileFromBrowser(@PathVariable("id") Long id) {
        workflowService.deleteControlledFileFromBrowser(id);
        return success(true);
    }

    @PostMapping("/{id:\\d+}/resubmit")
    @Operation(summary = "Prepare withdrawn native application for review and confirmation")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:submit')")
    public CommonResult<Long> resubmitWithdrawnControlledFile(@PathVariable("id") Long id) {
        return success(workflowService.resubmitWithdrawnControlledFile(getLoginUserId(), id));
    }

    @PostMapping("/{id:\\d+}/task-action-readiness")
    @Operation(summary = "Check whether one DCC workflow task action is ready")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFileTaskReadinessRespVO> getTaskActionReadiness(
            @PathVariable("id") Long id,
            @Valid @RequestBody DccControlledFileTaskReadinessReqVO reqVO) {
        return success(workflowService.getTaskActionReadiness(getLoginUserId(), id, reqVO));
    }

    @PostMapping("/{id:\\d+}/approve-task")
    @Operation(summary = "Approve one DCC workflow task with password signature")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccSignatureActionRespVO> approveTask(@PathVariable("id") Long id,
                                                              @Valid @RequestBody DccControlledFileApproveTaskReqVO reqVO) {
        return success(workflowService.approveTask(getLoginUserId(), id, reqVO));
    }

    @PostMapping("/{id:\\d+}/reject-task")
    @Operation(summary = "Reject one DCC workflow task with password signature")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccSignatureActionRespVO> rejectTask(@PathVariable("id") Long id,
                                                             @Valid @RequestBody DccControlledFileRejectTaskReqVO reqVO) {
        return success(workflowService.rejectTask(getLoginUserId(), id, reqVO));
    }

    @GetMapping("/{id:\\d+}/signature-export-summary")
    @Operation(summary = "Get controlled file signature evidence export summary")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:query','dcc:controlled-file:download')")
    public CommonResult<DccControlledFileSignatureExportSummaryRespVO> getSignatureExportSummary(
            @PathVariable("id") Long id) {
        queryService.getControlledFile(getLoginUserId(), id);
        return success(signatureManagementService.getSignatureExportSummary(id));
    }

    @PostMapping("/{id:\\d+}/signature-binding-migration")
    @Operation(summary = "Migrate historical signatures to the final controlled copy")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:signature:manage')")
    public CommonResult<DccControlledFileSignatureExportSummaryRespVO> migrateSignatureBinding(
            @PathVariable("id") Long id, HttpServletRequest request) {
        return success(signatureManagementService.migratePublishedCopyBindings(id, getLoginUserId(),
                auditContext(request, null).requireRequestId("signature binding migration")));
    }

    @PostMapping("/{id:\\d+}/signature-evidence-reissue")
    @Operation(summary = "Reissue historical signature evidence after business approval")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:signature:manage')")
    public CommonResult<DccControlledFileSignatureExportSummaryRespVO> reissueSignatureEvidence(
            @PathVariable("id") Long id,
            @Valid @RequestBody DccControlledFileSignatureReissueReqVO reqVO,
            HttpServletRequest request) {
        return success(signatureManagementService.reissuePublishedSignatureEvidence(id, getLoginUserId(),
                auditContext(request, null).requireRequestId("signature evidence reissue"), reqVO.getReason()));
    }

    @GetMapping("/{id:\\d+}/signature-evidence-export")
    @Operation(summary = "Download controlled file signature evidence artifact")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:query','dcc:controlled-file:download')")
    public ResponseEntity<byte[]> downloadSignatureEvidenceExport(@PathVariable("id") Long id) {
        queryService.getControlledFile(getLoginUserId(), id);
        DccSignatureEvidenceExportArtifact artifact = signatureManagementService.exportSignatureEvidence(id);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(artifact.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename(artifact.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .header(org.springframework.http.HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        org.springframework.http.HttpHeaders.CONTENT_DISPOSITION)
                .body(artifact.bytes());
    }

    @PostMapping("/{id:\\d+}/stamp-retry")
    @Operation(summary = "Retry controlled file finalization")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:stamp:retry')")
    public CommonResult<Boolean> retryControlledFileStamp(@PathVariable("id") Long id) {
        finalizationService.retryStamp(getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/message-jobs/replay")
    @Operation(summary = "Replay historical DCC message jobs")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:stamp:retry')")
    public CommonResult<Integer> replayMessageJobs(@Valid @RequestBody DccControlledFileMessageJobReplayReqVO reqVO) {
        return success(messageReplayService.replayMessageJobs(reqVO));
    }

    @PostMapping("/{id:\\d+}/manual-release")
    @Operation(summary = "Manually release one training-gated controlled file distribution")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<Boolean> releaseManualDistribution(@PathVariable("id") Long id) {
        finalizationService.releaseManualDistribution(getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/{id:\\d+}/controlled-print")
    @Operation(summary = "Create one controlled print record")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:print')")
    public CommonResult<DccControlledFilePrintRecordRespVO> createControlledPrint(
            @PathVariable("id") Long id,
            @Valid @RequestBody DccControlledFilePrintCreateReqVO reqVO, HttpServletRequest request) {
        return success(controlledFilePrintService.createPrintRecord(getLoginUserId(), id, reqVO, auditContext(request, null)));
    }

    @GetMapping("/{id:\\d+}/controlled-print/records")
    @Operation(summary = "List controlled print records")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:print')")
    public CommonResult<List<DccControlledFilePrintRecordRespVO>> getControlledPrintRecords(
            @PathVariable("id") Long id, HttpServletRequest request) {
        return success(controlledFilePrintService.getPrintRecords(getLoginUserId(), id, auditContext(request, null)));
    }

    @GetMapping("/{id:\\d+}/controlled-print/print-html")
    @Operation(summary = "Build controlled print HTML with traceable metadata")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:print')")
    public CommonResult<DccControlledFilePrintHtmlRespVO> getControlledPrintHtml(
            @PathVariable("id") Long id,
            @RequestParam("printRecordId") Long printRecordId, HttpServletRequest request) {
        return success(controlledFilePrintService.getPrintHtml(getLoginUserId(), id, printRecordId, auditContext(request, null)));
    }

    @GetMapping("/{id:\\d+}/preview")
    @Operation(summary = "Preview controlled file")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> previewControlledFile(@PathVariable("id") Long id,
                                                        @RequestHeader(VIEWER_TOKEN_HEADER) String viewerToken,
                                                        @RequestHeader(ACCESS_EVENT_CODE_HEADER) String accessEventCode,
                                                        @RequestHeader(WATERMARK_TRACE_CODE_HEADER) String watermarkTraceCode,
                                                        @RequestHeader(VIEWER_TOKEN_ID_HEADER) String viewerTokenId,
                                                        @RequestHeader(VIEWER_TOKEN_NONCE_HEADER) String viewerTokenNonce,
                                                        HttpServletRequest request) {
        Long[] task = distributionPreviewTask(request);
        var binary = task == null
                ? queryService.readPreviewFile(getLoginUserId(), id, bodyReadRequest(id, request, true), viewerToken, accessEventCode,
                    watermarkTraceCode, viewerTokenId, viewerTokenNonce, auditContext(request, accessEventCode))
                : queryService.readDistributionPreviewFile(getLoginUserId(), id, task[0], task[1], viewerToken, accessEventCode,
                    watermarkTraceCode, viewerTokenId, viewerTokenNonce, auditContext(request, accessEventCode));
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(binary.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        contentDispositionInline(binary.fileName()))
                .header(org.springframework.http.HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        PREVIEW_WATERMARK_HEADER + "," + ACCESS_EVENT_CODE_HEADER)
                .header(PREVIEW_WATERMARK_HEADER, encodePreviewWatermark(binary.watermark()))
                .header(ACCESS_EVENT_CODE_HEADER, accessEventCode)
                .body(binary.bytes());
    }

    @GetMapping("/{id:\\d+}/preview-metadata")
    @Operation(summary = "Get controlled file preview metadata")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFilePreviewMetadataRespVO> getPreviewMetadata(@PathVariable("id") Long id,
                                                                                  HttpServletRequest request) {
        Long[] task = distributionPreviewTask(request);
        return success(task == null
                ? queryService.getPreviewMetadata(getLoginUserId(), id, bodyReadRequest(id, request, false), auditContext(request, null))
                : queryService.getDistributionPreviewMetadata(getLoginUserId(), id, task[0], task[1], auditContext(request, null)));
    }

    private cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBodyReadContext bodyReadRequest(
            Long id, HttpServletRequest request, boolean binary) {
        var params = request.getParameterValues("bodyReadContext");
        var headers = java.util.Collections.list(request.getHeaders(
                cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBodyReadContext.HEADER));
        if (binary && params != null || !binary && !headers.isEmpty()
                || params != null && params.length != 1 || headers.size() > 1)
            throw new IllegalArgumentException("正文上下文必须使用唯一正式参数或请求头");
        String wire = binary ? headers.isEmpty() ? null : headers.get(0) : params == null ? null : params[0];
        return wire == null ? cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBodyReadContext.daily(id)
                : cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBodyReadContext.fromWire(id, wire);
    }

    private Long[] distributionPreviewTask(HttpServletRequest request) {
        String[] distribution = request.getParameterValues("distributionId");
        String[] recipient = request.getParameterValues("recipientId");
        if (distribution == null && recipient == null) return null;
        if (request.getParameterValues("bodyReadContext") != null
                || request.getHeader(cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBodyReadContext.HEADER) != null)
            throw new IllegalArgumentException("下发义务与正文业务上下文不能混用");
        if (distribution == null || recipient == null || distribution.length != 1 || recipient.length != 1)
            throw new IllegalArgumentException("下发查阅必须同时提供唯一的分发及接收义务身份");
        try {
            if (!distribution[0].matches("[1-9][0-9]*") || !recipient[0].matches("[1-9][0-9]*"))
                throw new IllegalArgumentException("下发查阅身份必须为精确正整数");
            return new Long[]{Long.valueOf(distribution[0]), Long.valueOf(recipient[0])};
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("下发查阅身份超过正式Long范围", invalid);
        }
    }

    @PostMapping("/{id:\\d+}/distributions/{distributionId:\\d+}/recipients/{recipientId:\\d+}/office-body-opened")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<Boolean> confirmDistributionOfficeOpened(@PathVariable Long id,
            @PathVariable Long distributionId,@PathVariable Long recipientId,
            @Valid @RequestBody cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccDistributionOfficeOpenedReqVO proof,
            HttpServletRequest request) {
        return success(queryService.confirmDistributionOfficeBodyOpened(getLoginUserId(),id,distributionId,recipientId,
                proof.getViewerToken(),proof.getAccessEventCode(),proof.getWatermarkTraceCode(),proof.getViewerTokenId(),
                proof.getViewerTokenNonce(),auditContext(request,proof.getAccessEventCode())));
    }

    @GetMapping("/{id:\\d+}/attachments/{attachmentId:\\d+}/preview")
    @Operation(summary = "Preview controlled file attachment")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> previewControlledFileAttachment(
            @PathVariable("id") Long id,
            @PathVariable("attachmentId") Long attachmentId,
            @RequestHeader(VIEWER_TOKEN_HEADER) String viewerToken,
            @RequestHeader(ACCESS_EVENT_CODE_HEADER) String accessEventCode,
            @RequestHeader(WATERMARK_TRACE_CODE_HEADER) String watermarkTraceCode,
            @RequestHeader(VIEWER_TOKEN_ID_HEADER) String viewerTokenId,
            @RequestHeader(VIEWER_TOKEN_NONCE_HEADER) String viewerTokenNonce,
            HttpServletRequest request) {
        var binary = queryService.readAttachmentPreviewFile(getLoginUserId(), id, attachmentId,
                bodyReadRequest(id, request, true), viewerToken,
                accessEventCode, watermarkTraceCode, viewerTokenId, viewerTokenNonce,
                auditContext(request, accessEventCode));
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(binary.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        contentDispositionInline(binary.fileName()))
                .header(org.springframework.http.HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        PREVIEW_WATERMARK_HEADER + "," + ACCESS_EVENT_CODE_HEADER)
                .header(PREVIEW_WATERMARK_HEADER, encodePreviewWatermark(binary.watermark()))
                .header(ACCESS_EVENT_CODE_HEADER, accessEventCode)
                .body(binary.bytes());
    }

    @GetMapping("/{id:\\d+}/attachments/{attachmentId:\\d+}/preview-metadata")
    @Operation(summary = "Get controlled file attachment preview metadata")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFilePreviewMetadataRespVO> getAttachmentPreviewMetadata(
            @PathVariable("id") Long id,
            @PathVariable("attachmentId") Long attachmentId,
            HttpServletRequest request) {
        return success(queryService.getAttachmentPreviewMetadata(getLoginUserId(), id, attachmentId,
                bodyReadRequest(id, request, false), auditContext(request, null)));
    }

    @GetMapping("/{id:\\d+}/onlyoffice-file")
    @TenantIgnore
    @PermitAll
    @Operation(summary = "Read one controlled file for OnlyOffice")
    public ResponseEntity<byte[]> getOnlyOfficePreviewFile(@PathVariable("id") Long id,
                                                           @RequestParam("token") String token,
                                                           HttpServletRequest request) throws Exception {
        var binary = queryService.readOnlyOfficePreviewFile(id, token, auditContext(request, null));
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(binary.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        contentDispositionInline(binary.fileName()))
                .body(binary.bytes());
    }

    @GetMapping("/{id:\\d+}/download")
    @Operation(summary = "Download controlled file")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:download-read-only')")
    public ResponseEntity<byte[]> downloadControlledFile(@PathVariable("id") Long id,
                                                          @RequestParam("nonControlledWarningConfirmed")
                                                          Boolean nonControlledWarningConfirmed,
                                                          @RequestParam("downloadRequestId")
                                                          String downloadRequestId,
                                                          HttpServletRequest request) {
        if (StrUtil.isBlank(downloadRequestId)) {
            throw exception(DCC_DOWNLOAD_REQUEST_ID_REQUIRED);
        }
        var binary = queryService.readReadOnlyDownloadFile(getLoginUserId(), id, nonControlledWarningConfirmed,
                StrUtil.trim(downloadRequestId), auditContext(request, StrUtil.trim(downloadRequestId)));
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(binary.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename(binary.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .header(org.springframework.http.HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        org.springframework.http.HttpHeaders.CONTENT_DISPOSITION + ","
                                + ACCESS_EVENT_CODE_HEADER + "," + DOWNLOAD_REQUEST_ID_HEADER + ","
                                + DOWNLOAD_PLAIN_SHA256_HEADER)
                .header(ACCESS_EVENT_CODE_HEADER, binary.accessEventCode())
                .header(DOWNLOAD_REQUEST_ID_HEADER, binary.downloadRequestId())
                .header(DOWNLOAD_PLAIN_SHA256_HEADER, binary.plainSha256())
                .body(binary.bytes());
    }

    @GetMapping("/{id:\\d+}/download/read-only")
    @Operation(summary = "Download the non-editable controlled file version")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:download-read-only')")
    public ResponseEntity<byte[]> downloadReadOnlyControlledFile(@PathVariable("id") Long id,
                                                                  @RequestParam("nonControlledWarningConfirmed") Boolean confirmed,
                                                                  @RequestParam("downloadRequestId") String requestId,
                                                                  HttpServletRequest request) {
        return downloadVariant(id, confirmed, requestId, request, false);
    }

    @GetMapping("/{id:\\d+}/download/archive")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> downloadArchivedFile(@PathVariable("id") Long id,
            @RequestParam("nonControlledWarningConfirmed") Boolean confirmed,
            @RequestParam("downloadRequestId") String requestId, HttpServletRequest request) {
        if (!queryService.isArchivedFile(id)) throw exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED);
        return downloadVariant(id, confirmed, requestId, request, false);
    }

    @GetMapping("/{id:\\d+}/download/original")
    @Operation(summary = "下载 QMS 或通用文件当前生效版本的实际保存原件")
    @PreAuthorize("@dccControlledFileQueryServiceImpl.canDownloadLibraryOriginal(#id)")
    public ResponseEntity<byte[]> downloadOriginalControlledFile(@PathVariable("id") Long id,
            @RequestParam("nonControlledWarningConfirmed") Boolean confirmed,
            @RequestParam("downloadRequestId") String requestId, HttpServletRequest request) {
        if (StrUtil.isBlank(requestId)) throw exception(DCC_DOWNLOAD_REQUEST_ID_REQUIRED);
        String normalized = StrUtil.trim(requestId);
        return downloadResponse(queryService.readOriginalDownloadFile(getLoginUserId(), id, confirmed,
                normalized, auditContext(request, normalized)));
    }

    @GetMapping("/{id:\\d+}/download/editable")
    @Operation(summary = "Download the editable controlled file version")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:download-editable') or @dccControlledFileQueryServiceImpl.canDownloadLibraryEditable(#id)")
    public ResponseEntity<byte[]> downloadEditableControlledFile(@PathVariable("id") Long id,
                                                                  @RequestParam("nonControlledWarningConfirmed") Boolean confirmed,
                                                                  @RequestParam("downloadRequestId") String requestId,
                                                                  HttpServletRequest request) {
        return downloadVariant(id, confirmed, requestId, request, true);
    }

    private ResponseEntity<byte[]> downloadVariant(Long id, Boolean confirmed, String requestId,
                                                   HttpServletRequest request, boolean editable) {
        if (StrUtil.isBlank(requestId)) {
            throw exception(DCC_DOWNLOAD_REQUEST_ID_REQUIRED);
        }
        String normalizedRequestId = StrUtil.trim(requestId);
        var binary = editable
                ? queryService.readEditableDownloadFile(getLoginUserId(), id, confirmed, normalizedRequestId,
                auditContext(request, normalizedRequestId))
                : queryService.readReadOnlyDownloadFile(getLoginUserId(), id, confirmed, normalizedRequestId,
                auditContext(request, normalizedRequestId));
        return downloadResponse(binary);
    }

    private ResponseEntity<byte[]> downloadResponse(cn.iocoder.yudao.module.dcc.service.download.DccDownloadFileBinary binary) {
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(binary.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename(binary.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .header(org.springframework.http.HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        org.springframework.http.HttpHeaders.CONTENT_DISPOSITION + ","
                                + ACCESS_EVENT_CODE_HEADER + "," + DOWNLOAD_REQUEST_ID_HEADER + ","
                                + DOWNLOAD_PLAIN_SHA256_HEADER)
                .header(ACCESS_EVENT_CODE_HEADER, binary.accessEventCode())
                .header(DOWNLOAD_REQUEST_ID_HEADER, binary.downloadRequestId())
                .header(DOWNLOAD_PLAIN_SHA256_HEADER, binary.plainSha256())
                .body(binary.bytes());
    }

    @GetMapping("/{id:\\d+}/checkout/download")
    @Operation(summary = "Download own checked-out Word source or exact version attachment")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> downloadCheckedOutFile(@PathVariable("id") Long id,
            @RequestParam(value = "attachmentId", required = false) Long attachmentId,
            @RequestParam("nonControlledWarningConfirmed") Boolean confirmed,
            @RequestParam("downloadRequestId") String requestId, HttpServletRequest request) {
        var binary = queryService.readCheckoutDownloadFile(getLoginUserId(), id, attachmentId, confirmed,
                requestId, auditContext(request, requestId));
        return ResponseEntity.ok().contentType(org.springframework.http.MediaType.parseMediaType(binary.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(binary.fileName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION + ","
                        + ACCESS_EVENT_CODE_HEADER + "," + DOWNLOAD_REQUEST_ID_HEADER + "," + DOWNLOAD_PLAIN_SHA256_HEADER)
                .header(ACCESS_EVENT_CODE_HEADER, binary.accessEventCode())
                .header(DOWNLOAD_REQUEST_ID_HEADER, binary.downloadRequestId())
                .header(DOWNLOAD_PLAIN_SHA256_HEADER, binary.plainSha256()).body(binary.bytes());
    }

    @GetMapping("/{id:\\d+}/attachments/{attachmentId:\\d+}/download")
    @Operation(summary = "Download version attachment with controlled file download authority")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> downloadControlledFileAttachment(@PathVariable("id") Long id,
            @PathVariable("attachmentId") Long attachmentId,
            @RequestParam("nonControlledWarningConfirmed") Boolean warningConfirmed,
            @RequestParam("downloadRequestId") String downloadRequestId, HttpServletRequest request) {
        var binary = queryService.readAttachmentDownloadFile(getLoginUserId(),id,attachmentId,warningConfirmed,
                downloadRequestId,auditContext(request,downloadRequestId));
        return ResponseEntity.ok().contentType(org.springframework.http.MediaType.parseMediaType(binary.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment().filename(binary.fileName(),StandardCharsets.UTF_8).build().toString())
                .header(org.springframework.http.HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        org.springframework.http.HttpHeaders.CONTENT_DISPOSITION+","+ACCESS_EVENT_CODE_HEADER+","+DOWNLOAD_REQUEST_ID_HEADER+","+DOWNLOAD_PLAIN_SHA256_HEADER)
                .header(ACCESS_EVENT_CODE_HEADER,binary.accessEventCode())
                .header(DOWNLOAD_REQUEST_ID_HEADER,binary.downloadRequestId())
                .header(DOWNLOAD_PLAIN_SHA256_HEADER,binary.plainSha256()).body(binary.bytes());
    }

    @GetMapping("/{id:\\d+}/approval-print/print-html")
    @Operation(summary = "Build DCC approval process print HTML from the active template")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<DccApprovalPrintHtmlRespVO> getApprovalPrintHtml(@PathVariable("id") Long id) {
        return success(approvalPrintTemplateService.getApprovalPrintHtml(getLoginUserId(), id));
    }

    @GetMapping("/{id:\\d+}/approval-print/export-word")
    @Operation(summary = "Export DCC approval process Word from the active template")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public ResponseEntity<byte[]> exportApprovalWord(@PathVariable("id") Long id) {
        DccApprovalPrintRenderedWord word = approvalPrintTemplateService.exportApprovalWord(getLoginUserId(), id);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(word.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename(word.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(word.bytes());
    }

    @GetMapping("/source-ownership-migration/readiness")
    @Operation(summary = "Inspect tenant-scoped DCC formal source ownership migration readiness")
    @PreAuthorize("@ss.hasRole('doc_control') and @ss.hasPermission('dcc:controlled-file:update')")
    public CommonResult<DccControlledFileSourceMigrationReadinessRespVO> getSourceOwnershipMigrationReadiness() {
        return success(DccControlledFileSourceMigrationReadinessRespVO.from(sourceMigrationService.getReadiness()));
    }

    @PostMapping("/source-ownership-migration/run")
    @Operation(summary = "Migrate one bounded batch of tenant-scoped DCC formal source ownership records")
    @PreAuthorize("@ss.hasRole('doc_control') and @ss.hasPermission('dcc:controlled-file:update')")
    public CommonResult<DccControlledFileSourceMigrationResultRespVO> migrateSourceOwnershipBatch(
            @RequestParam(value = "batchSize", defaultValue = "100") @Min(1) @Max(200) int batchSize) {
        throw exception(CONTROLLED_FILE_SOURCE_GOVERNANCE_LEGACY_ENTRY_DISABLED);
    }

    @PostMapping("/source-governance/batches/{taskKey}/confirm")
    @Operation(summary = "Confirm a DCC source governance manifest")
    @PreAuthorize("@ss.hasRole('doc_control') and @ss.hasPermission('dcc:controlled-file:update')")
    public CommonResult<DccControlledFileSourceGovernanceBatchRespVO> confirmSourceGovernanceBatch(
            @PathVariable String taskKey,
            @Valid @RequestBody DccControlledFileSourceGovernanceConfirmReqVO reqVO) {
        return success(DccControlledFileSourceGovernanceBatchRespVO.from(
                sourceGovernanceBatchService.confirmBatch(taskKey, getLoginUserId(),
                        reqVO.getManifestSha256(), reqVO.getRequestSha256())));
    }

    @PostMapping("/source-governance/batches/prepare")
    @Operation(summary = "Prepare a frozen DCC source governance manifest")
    @PreAuthorize("@ss.hasRole('doc_control') and @ss.hasPermission('dcc:controlled-file:update')")
    public CommonResult<DccControlledFileSourceGovernancePrepareRespVO> prepareSourceGovernanceBatch(
            @Valid @RequestBody DccControlledFileSourceGovernancePrepareReqVO reqVO) {
        return success(DccControlledFileSourceGovernancePrepareRespVO.from(
                sourceGovernancePreparationService.prepareBatch(reqVO.getTaskKey(), reqVO.getBatchSize(),
                        reqVO.getStartAfterControlledFileId())));
    }

    @PostMapping("/source-governance/batches/{taskKey}/execute")
    @Operation(summary = "Execute a confirmed DCC source governance batch")
    @PreAuthorize("@ss.hasRole('doc_control') and @ss.hasPermission('dcc:controlled-file:update')")
    public CommonResult<DccControlledFileSourceGovernanceBatchRespVO> executeSourceGovernanceBatch(
            @PathVariable String taskKey,
            @Valid @RequestBody DccControlledFileSourceGovernanceExecuteReqVO reqVO) {
        return success(DccControlledFileSourceGovernanceBatchRespVO.from(
                sourceGovernanceBatchService.executeConfirmedBatch(taskKey, reqVO.getBatchSize(),
                        reqVO.getManifestSha256(), reqVO.getRequestSha256(), getLoginUserId())));
    }

    @GetMapping("/source-governance/batches/{taskKey}/blockers")
    @Operation(summary = "List blockers from a DCC source governance batch")
    @PreAuthorize("@ss.hasRole('doc_control') and @ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<List<DccControlledFileSourceGovernanceBlockerRespVO>> getSourceGovernanceBlockers(
            @PathVariable String taskKey) {
        return success(sourceGovernanceBatchService.getBlockers(taskKey).stream()
                .map(DccControlledFileSourceGovernanceBlockerRespVO::from)
                .toList());
    }

    @GetMapping("/source-governance/batches/{taskKey}/postflight")
    @Operation(summary = "Run read-only postflight checks for a DCC source governance batch")
    @PreAuthorize("@ss.hasRole('doc_control') and @ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<DccControlledFileSourceGovernancePostflightRespVO> getSourceGovernancePostflight(
            @PathVariable String taskKey) {
        return success(DccControlledFileSourceGovernancePostflightRespVO.from(
                sourceGovernancePostflightService.inspectCompletedItems(taskKey)));
    }

    private String encodePreviewWatermark(DccControlledPreviewWatermarkRespVO watermark) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(JsonUtils.toJsonString(watermark).getBytes(StandardCharsets.UTF_8));
    }

    private String contentDispositionInline(String fileName) {
        return org.springframework.http.ContentDisposition.inline()
                .filename(fileName, StandardCharsets.UTF_8)
                .build()
                .toString();
    }

    private DccRequestAuditContext auditContext(HttpServletRequest request, String explicitRequestId) {
        return DccRequestAuditContext.from(request, explicitRequestId);
    }

    private DccControlledFileUploadTemporaryStatusRespVO toTemporaryStatusRespVO(
            DccUploadTemporaryFileStatus status, Integer cleanedCount) {
        DccControlledFileUploadTemporaryStatusRespVO respVO = new DccControlledFileUploadTemporaryStatusRespVO();
        respVO.setRequestId(status.requestId());
        respVO.setTemporaryFileCount(status.temporaryFileCount());
        respVO.setBindable(status.bindable());
        respVO.setSessionId(status.sessionId());
        respVO.setPurpose(status.purpose());
        respVO.setStatus(status.status());
        respVO.setExpireTime(status.expireTime());
        respVO.setCleanupStatus(status.cleanupStatus());
        respVO.setCleanupReason(status.cleanupReason());
        respVO.setCleanupTime(status.cleanupTime());
        respVO.setCleanedCount(cleanedCount);
        return respVO;
    }

    @GetMapping("/{id:\\d+}/obsolete-application-draft")
    @Operation(summary = "Read the current applicant's exact obsolete form draft")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileObsoleteApplicationRespVO>
            getObsoleteApplicationDraft(@PathVariable("id") Long id,
                @Valid cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileObsoleteReworkSourceReqVO source) {
        return success(source.hasSource() ? obsoleteService.getObsoleteReworkSource(getLoginUserId(),id,source)
                : obsoleteService.getObsoleteApplicationDraft(getLoginUserId(),id));
    }

    @PostMapping("/{id:\\d+}/obsolete-withdraw")
    @Operation(summary = "Withdraw the applicant's exact obsolete application")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<Boolean> withdrawObsoleteApplication(@PathVariable("id") Long id,
            @Valid @RequestBody DccControlledFileWithdrawReqVO reqVO) {
        obsoleteService.withdrawObsoleteApplication(getLoginUserId(), id, reqVO);
        return success(true);
    }

    @PostMapping("/{id:\\d+}/obsolete")
    @Operation(summary = "Obsolete an active controlled file")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<FormInstanceRespVO> obsoleteControlledFile(@PathVariable("id") Long id,
                                                        @Valid @RequestBody DccControlledFileObsoleteReqVO reqVO) {
        return success(obsoleteService.obsoleteControlledFile(getLoginUserId(), id, reqVO));
    }

    @PostMapping("/{id:\\d+}/publish")
    @Operation(summary = "Publish an approved revision candidate")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:edit')")
    public CommonResult<FormInstanceRespVO> publishControlledFile(@PathVariable("id") Long id,
                                                                  @Valid @RequestBody DccControlledFilePublishReqVO reqVO) {
        return success(publishService.publishControlledFile(getLoginUserId(), id, reqVO));
    }

    @PostMapping("/{id:\\d+}/training-acknowledge")
    @Operation(summary = "Acknowledge controlled file training")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:controlled-file:edit','dcc:controlled-file:query')")
    public CommonResult<Boolean> acknowledgeTraining(@PathVariable("id") Long id) {
        trainingAssignmentAckService.acknowledgeTraining(getLoginUserId(), id);
        return success(true);
    }
}
