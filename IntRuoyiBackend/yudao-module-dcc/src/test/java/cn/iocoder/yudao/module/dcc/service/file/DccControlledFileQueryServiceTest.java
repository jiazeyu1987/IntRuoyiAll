package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileActionProjectionRespVO;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKIN_NOT_ALLOWED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKIN_REQUEST_INVALID;
import static org.mockito.ArgumentMatchers.anyBoolean;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledPreviewWatermarkOverlayRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledPreviewWatermarkRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileCheckoutReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileCheckinReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileCancelCheckoutReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRouteSnapshotRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadDirectoryTreeRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileUploadRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileVersionHistoryRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccExternalFileReviewRespVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccCategoryDirectoryBindingDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.directory.DccFileDirectoryDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileAccessLogDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileCheckoutDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSourceOwnershipDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDistributionDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDistributionRecipientDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileRouteSnapshotDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileTaskAssigneeSnapshotDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSignatureDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileTrainingAssignmentDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileTrainingProgressDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileTrainingDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccExternalFileReviewDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileAccessEventDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileDownloadRecordDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileWatermarkTraceDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccCategoryDirectoryBindingMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.directory.DccFileDirectoryMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileAccessLogMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileDistributionMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileDistributionRecipientMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileCheckoutMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMasterMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSourceOwnershipMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileRouteSnapshotMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTaskAssigneeSnapshotMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTrainingAssignmentMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTrainingProgressMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTrainingMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccExternalFileReviewMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.protection.DccControlledFileAccessEventMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.protection.DccControlledFileDownloadRecordMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.protection.DccControlledFileWatermarkTraceMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeAssignmentFileMapper;
import cn.iocoder.yudao.module.dcc.enums.DccAccessTypeEnum;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileProcessTypeEnum;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileStatusEnum;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileTrainingStatusEnum;
import cn.iocoder.yudao.module.dcc.enums.DccDistributionMediumEnum;
import cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum;
import cn.iocoder.yudao.module.dcc.service.directory.DccDirectoryAccessPermissionService;
import cn.iocoder.yudao.module.dcc.service.audit.DccControlledFileAccessAuditService;
import cn.iocoder.yudao.module.dcc.service.download.DccDownloadFileBinary;
import cn.iocoder.yudao.module.dcc.service.download.DccDownloadPolicyService;
import cn.iocoder.yudao.module.dcc.service.category.DccFileTypeTaxonomyAdminService;
import cn.iocoder.yudao.module.dcc.service.preview.DccControlledPreviewAccessService;
import cn.iocoder.yudao.module.dcc.service.preview.DccPreviewAccessRequest;
import cn.iocoder.yudao.module.dcc.service.preview.DccPreviewAccessResult;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.service.token.DccViewerTokenExpectedContext;
import cn.iocoder.yudao.module.dcc.service.token.DccPreviewSourceIdentity;
import cn.iocoder.yudao.module.dcc.service.token.DccViewerTokenPayload;
import cn.iocoder.yudao.module.dcc.service.token.DccViewerTokenService;
import cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketBoundFile;
import cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketMarkBoundCommand;
import cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketResolveCommand;
import cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.access.BusinessFileAccessDeniedException;
import cn.iocoder.yudao.module.infra.service.file.access.BusinessFileAccessOperation;
import cn.iocoder.yudao.module.infra.service.file.access.BusinessFileAccessReference;
import cn.iocoder.yudao.module.infra.service.file.access.BusinessFileAccessRequest;
import cn.iocoder.yudao.module.infra.service.file.access.BusinessFileAccessService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ALREADY_CHECKED_OUT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_DOWNLOAD_WARNING_UNCONFIRMED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_NOT_CHECKED_OUT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_REFERENCES_MUST_BE_CANCELLED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_WORKFLOW_IN_PROGRESS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_DOWNLOAD_AUDIT_RECORD_FAILED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_DOWNLOAD_REQUEST_ID_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_DOWNLOAD_REQUEST_ID_REUSED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_PROJECT_ACCESS_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.FILE_CATEGORY_DIRECTORY_BINDING_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings(strictness = Strictness.LENIENT)
class DccControlledFileQueryServiceTest extends BaseMockitoUnitTest {

    private static final byte[] METADATA_ONLY_PREVIEW_BYTES = "declared metadata-only preview fixture".getBytes(StandardCharsets.UTF_8);

    @org.junit.jupiter.api.BeforeEach void g25DeclaredSourceProjectionPort() {
        org.mockito.Mockito.lenient().when(nameClaimService.requireSourceName(org.mockito.ArgumentMatchers.any(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO.class)))
            .thenAnswer(call -> call.<cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO>getArgument(0).getSourceOriginalFileName());
    }

    @Mock private DccApprovalFileOwnerSelectionService fileOwnerSelection;
    @Mock private DccApplicationHistoryGuard applicationHistoryGuard;
    @Mock private DccApplicantCancellationGuard applicantCancellationGuard;
    @Mock private cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationStageSnapshotService relationStageSnapshotService;

    private static final String VIEWER_TOKEN = "viewer-token";
    private static final String VIEWER_TOKEN_ID = "VT-20260528-0001";
    private static final String VIEWER_TOKEN_NONCE = "VN-20260528-0001";
    private static final String ACCESS_EVENT_CODE = "AE-20260528-0001";
    private static final String WATERMARK_TRACE_CODE = "WM-20260528-0001";
    private static final String DOWNLOAD_REQUEST_ID = "DR-20260528-0001";
    private static final String SOURCE_IP = "10.8.0.31";
    private static final String USER_AGENT = "Playwright-DCC-Audit/1.0";
    private static final String PREVIEW_REQUEST_ID = "REQ-PREVIEW-20260528-0001";

    private static final Set<String> ORDINARY_RESPONSE_FORBIDDEN_CAPABILITY_FIELDS = Set.of(
            "originalFileId", "sourceFileId", "drawingPdfFileId", "publishedFileId", "stampedFileId",
            "trainingRecordFileId", "outputFileId", "fileUrl", "configId", "path");

    @Mock
    private DccFileCategoryMapper categoryMapper;
    @Mock
    private DccCategoryDirectoryBindingMapper categoryDirectoryBindingMapper;
    @Mock
    private DccFileDirectoryMapper directoryMapper;
    @Mock
    private DccControlledFileMapper controlledFileMapper;
    @Mock private cn.iocoder.yudao.module.dcc.dal.mysql.file.DccStorageBrowserMapper storageBrowserMapper;
    @Mock private DccBrowserSqlAuthorization browserSqlAuthorization;
    private com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> browserPermission;
    private com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> browserHistoryPermission;
    @Mock
    private DccControlledFileCheckoutMapper checkoutMapper;
    @Mock
    private DccControlledFileMasterMapper controlledFileMasterMapper;
    @Mock
    private DccControlledFileSourceOwnershipMapper sourceOwnershipMapper;
    @Mock
    private DccControlledFileSourceOwnershipService sourceOwnershipService;
    @Mock private DccPublicUploadPlacementService publicUploadPlacementService;
    @Mock
    private DccUploadTicketService uploadTicketService;
    @Mock
    private DccControlledFileRouteSnapshotMapper routeSnapshotMapper;
    @Mock
    private DccControlledFileTaskAssigneeSnapshotMapper taskAssigneeSnapshotMapper;
    @Mock
    private DccControlledFileDistributionMapper distributionMapper;
    @Mock
    private DccControlledFileDistributionRecipientMapper distributionRecipientMapper;
    @Mock
    private DccControlledFileTrainingMapper trainingMapper;
    @Mock
    private DccControlledFileTrainingAssignmentMapper trainingAssignmentMapper;
    @Mock
    private DccControlledFileTrainingProgressMapper trainingProgressMapper;
    @Mock
    private DccControlledFileSignatureMapper signatureMapper;
    @Mock
    private DccControlledFileSignatureBindingService signatureBindingService;
    @Mock
    private DccControlledFileRelatedFileService relatedFileService;
    @Mock private DccControlledFileNameClaimService nameClaimService;
    @Mock
    private DccControlledFileAttachmentService attachmentService;
    @Mock private cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileAttachmentMapper checkinAttachmentMapper;
    @Mock private cn.iocoder.yudao.module.dcc.dal.mysql.protection.DccControlledFileTemporaryFileMapper checkinTemporaryFileMapper;
    @BeforeEach void a21ExplicitEmptyManifestProjection() {
        lenient().when(attachmentService.readOrdinaryAttachmentManifest(anyLong(),anyLong())).thenAnswer(call -> {
            Long selected=call.getArgument(1);
            var facts=java.util.List.<DccControlledFileAttachmentService.OrdinaryAttachmentFact>of();
            String canonical=cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                    "DCC_ORDINARY_ATTACHMENT_MANIFEST_V1",31L,selected,facts));
            return new DccControlledFileAttachmentService.OrdinaryAttachmentManifest(facts,cn.hutool.crypto.digest.DigestUtil.sha256Hex(canonical));
        });
    }
    @Mock
    private DccExternalFileReviewMapper externalReviewMapper;
    @Mock
    private DccControlledFileAccessLogMapper accessLogMapper;
    @Mock
    private DccControlledFileCategoryPermissionSupport permissionSupport;
    @Mock
    private DccProjectAccessService projectAccessService;
    @Mock
    private DccControlledFileFormActionPendingService formActionPendingService;
    @Mock
    private DccControlledFileViewMatrixAccessService viewMatrixAccessService;
    @Mock
    private DccDirectoryAccessPermissionService directoryAccessPermissionService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private FileService fileService;
    @Mock
    private DccControlledPreviewWatermarkService watermarkService;
    @Mock
    private DccOnlyOfficePreviewTokenService onlyOfficePreviewTokenService;
    @Mock
    private DccControlledPreviewAccessService previewAccessService;
    @Mock
    private DccViewerTokenService viewerTokenService;
    @Mock
    private DccControlledFileAccessEventMapper accessEventMapper;
    @Mock
    private DccControlledFileDownloadRecordMapper downloadRecordMapper;
    @Mock
    private DccControlledFileWatermarkTraceMapper watermarkTraceMapper;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private DccControlledFileBrowserSettingsService browserSettingsService;
    @Mock
    private DccProjectCodeAssignmentFileMapper projectCodeAssignmentFileMapper;
    @Mock
    private DccFileTypeTaxonomyAdminService fileTypeTaxonomyAdminService;
    @Mock
    private DccControlledFileAccessAuditService lifecycleAuditService;
    @Mock
    private cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper projectCodeMapper;
    @Mock
    private cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectFilePlacementMapper projectFilePlacementMapper;
    @Mock
    private cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectFolderMapper projectFolderMapper;
    @Mock
    private cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectFolderStorageMappingMapper projectStorageMappingMapper;
    @Mock
    private DccWorkingApplicationDraftInitializer workingApplicationDraftInitializer;
    @Mock
    private PermissionApi permissionApi;
    @Mock
    private DccOfflineTrainingRecordService offlineTraining;
    @Mock
    private DeptApi deptApi;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private BusinessFileAccessService businessFileAccessService;
    @Mock
    private BpmTaskService bpmTaskService;
    @Spy
    private DccDownloadPolicyService downloadPolicyService = new DccDownloadPolicyService();

    @Mock private cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileApplicationEvidenceMapper applicationEvidenceMapper;

    @InjectMocks
    private DccControlledFileQueryServiceImpl queryService;
    @Mock private DccArchiveAccessService archiveAccess;
    private DccW08PreparedUnitFixture preparedFixture;

    /** SQL owns authorization/selection/count. Fixtures declare its exact result page, with no Java filtering. */
    private void stubStorageBrowserPage(List<DccControlledFileDO> selected) {
        when(storageBrowserMapper.count(eq(31L), any(), any(), same(browserPermission), same(browserHistoryPermission),
                any(), anyBoolean(), anyBoolean())).thenReturn((long) selected.size());
        when(storageBrowserMapper.page(eq(31L), any(), any(), same(browserPermission), same(browserHistoryPermission),
                any(), anyBoolean(), anyBoolean(), org.mockito.ArgumentMatchers.anyInt(), anyLong())).thenReturn(selected);
    }

    @Test
    void storageBrowserUsesIdenticalBoundScopesAndFiltersForCountAndDeepPage() {
        DccControlledFilePageReqVO request = new DccControlledFilePageReqVO();
        request.setPageNo(3); request.setPageSize(2); request.setDirectoryId(20L);
        request.setListFilters("[{\"key\":\"fileName\",\"operator\":\"contains\",\"value\":\"验证' OR 1=1 --\"}]");
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(storageBrowserMapper.count(eq(31L), same(request), any(), same(browserPermission),
                same(browserHistoryPermission), any(), eq(true), eq(false))).thenReturn(7L);
        when(storageBrowserMapper.page(eq(31L), same(request), any(), same(browserPermission),
                same(browserHistoryPermission), any(), eq(true), eq(false), eq(2), eq(4L))).thenReturn(List.of());
        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, request);
        assertEquals(7L, result.getTotal()); assertTrue(result.getList().isEmpty());
        @SuppressWarnings({"rawtypes", "unchecked"})
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DccControlledFileDO>> candidates =
                ArgumentCaptor.forClass((Class) com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class);
        @SuppressWarnings({"rawtypes", "unchecked"})
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object>> filters =
                ArgumentCaptor.forClass((Class) com.baomidou.mybatisplus.core.conditions.query.QueryWrapper.class);
        verify(storageBrowserMapper).count(eq(31L), same(request), candidates.capture(), same(browserPermission),
                same(browserHistoryPermission), filters.capture(), eq(true), eq(false));
        verify(storageBrowserMapper).page(eq(31L), same(request), same(candidates.getValue()), same(browserPermission),
                same(browserHistoryPermission), same(filters.getValue()), eq(true), eq(false), eq(2), eq(4L));
        String filterSql = filters.getValue().getSqlSegment();
        assertTrue(filterSql.contains("f.filter_file_name")); assertFalse(filterSql.contains("OR 1=1"));
        assertTrue(filters.getValue().getParamNameValuePairs().containsValue("%验证' or 1=1 --%"));
        assertTrue(candidates.getValue().getSqlSegment().contains("directory_id"));
        assertTrue(candidates.getValue().getParamNameValuePairs().containsValue(20L));
        verify(controlledFileMapper, never()).selectBrowserSummaryList(any(DccControlledFilePageReqVO.class));
        verify(controlledFileMapper, never()).selectListByMasterId(anyLong());
    }

    @Test
    void storageBrowserRejectsSqlRowsOutsideTenantDeletedOrFormalAuthorization() {
        DccControlledFilePageReqVO request = new DccControlledFilePageReqVO();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class))).thenReturn(false);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY)).thenReturn(Set.of());
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        DccControlledFileDO denied = DccControlledFileDO.builder().id(98001L).tenantId(32L).masterId(98000L)
                .categoryId(10L).directoryId(22L).requesterId(11L).dccProjectCodeId(300L)
                .status("ACTIVE").controlledTime(LocalDateTime.of(2026,10,1,10,0))
                .activatedTime(LocalDateTime.of(2026,10,1,10,1)).build();
        stubStorageBrowserPage(List.of(denied));
        assertThrows(IllegalStateException.class, () -> queryService.getControlledFileBrowserPage(99L, request));
        denied.setTenantId(31L); denied.setDeleted(true);
        assertThrows(IllegalStateException.class, () -> queryService.getControlledFileBrowserPage(99L, request));
        denied.setDeleted(false);
        assertThrows(IllegalStateException.class, () -> queryService.getControlledFileBrowserPage(99L, request));
        verify(controlledFileMapper, never()).selectListByMasterId(anyLong());
    }

    @BeforeEach
    void setUpDirectoryAccessDefaults() {
        lenient().when(applicantCancellationGuard.hasEnteredDocControl(anyString())).thenReturn(false);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                DccControlledFileDO.class);
        lenient().when(controlledFileMapper.buildBrowserSummaryQuery(any())).thenCallRealMethod();
        browserPermission = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        browserPermission.eq("f.tenant_id", 31L).setParamAlias("permission");
        browserHistoryPermission = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        browserHistoryPermission.eq("f.tenant_id", 31L).setParamAlias("historyPermission");
        lenient().when(browserSqlAuthorization.scope(eq(99L), anyBoolean(), any(), eq(false), anyBoolean(), any()))
                .thenReturn(browserPermission);
        lenient().when(browserSqlAuthorization.historyScope(eq(99L), anyBoolean(), any(), any()))
                .thenReturn(browserHistoryPermission);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        preparedFixture=new DccW08PreparedUnitFixture(controlledFileMapper,controlledFileMapper::selectById,
                controlledFileMasterMapper,projectAccessService,permissionSupport);
        ReflectionTestUtils.setField(queryService,"applicationRoundService",preparedFixture.rounds);
        ReflectionTestUtils.setField(queryService,"executionContracts",preparedFixture.contracts);
        lenient().when(controlledFileMapper.update(isNull(),any())).thenReturn(1); // Declared target facts persistence port.
        var formalMaster = DccControlledFileMasterDO.builder().id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        lenient().when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(formalMaster);
        lenient().when(controlledFileMasterMapper.selectById(700L)).thenReturn(formalMaster);
        lenient().when(projectAccessService.listReadableProjectIds(99L)).thenReturn(List.of(300L));
        lenient().doAnswer(invocation -> controlledFileMapper.selectListByMasterId(invocation.getArgument(0)))
                .when(controlledFileMapper).selectListByMasterIdForUpdate(anyLong());
        TenantContextHolder.setTenantId(31L);
        lenient().when(projectCodeMapper.selectByIdForUpdate(anyLong())).thenAnswer(call -> {
            var project=cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.builder()
                    .id(call.getArgument(0)).status("ENABLE").build();
            project.setTenantId(TenantContextHolder.getRequiredTenantId());return project;
        });
        var detailProject = cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.builder()
                .id(300L).projectName("正式测试项目").projectCode("P-300").status("ENABLE").build();
        detailProject.setTenantId(31L);
        lenient().when(projectCodeMapper.selectById(300L)).thenReturn(detailProject);
        lenient().when(checkoutMapper.selectActiveByMasterIdForRead(anyLong(), anyLong())).thenAnswer(i -> {
            var lock=checkoutMapper.selectActiveByMasterId(i.getArgument(0),i.getArgument(1));
            if (lock != null && lock.getCreateTime()==null) lock.setCreateTime(LocalDateTime.of(2026,10,1,10,12,30));
            return lock != null && "ACTIVE".equals(lock.getStatus()) ? lock : null;
        });
        DccControlledFileAssignmentScopeService assignmentScopeService =
                new DccControlledFileAssignmentScopeService();
        ReflectionTestUtils.setField(assignmentScopeService, "permissionApi", permissionApi);
        ReflectionTestUtils.setField(assignmentScopeService, "assignmentFileMapper", projectCodeAssignmentFileMapper);
        ReflectionTestUtils.setField(assignmentScopeService, "distributionRecipientMapper", distributionRecipientMapper);
        ReflectionTestUtils.setField(queryService, "assignmentScopeService", assignmentScopeService);
        DccControlledFileDetailAuthorizationGuard detailAuthorizationGuard =
                new DccControlledFileDetailAuthorizationGuard();
        ReflectionTestUtils.setField(detailAuthorizationGuard, "projectReferenceReadAccess", org.mockito.Mockito.mock(DccProjectReferenceReadAccess.class));
        ReflectionTestUtils.setField(detailAuthorizationGuard, "assignmentScopeService", assignmentScopeService);
        ReflectionTestUtils.setField(detailAuthorizationGuard, "directoryAccessPermissionService",
                directoryAccessPermissionService);
        ReflectionTestUtils.setField(detailAuthorizationGuard, "permissionSupport", permissionSupport);
        ReflectionTestUtils.setField(detailAuthorizationGuard,"archiveAccess",archiveAccess);
        lenient().when(archiveAccess.includes(any())).thenAnswer(call -> DccArchiveAccessService.isArchived(call.getArgument(0)));
        lenient().when(archiveAccess.canRead(eq(99L),any())).thenReturn(true);
        ReflectionTestUtils.setField(detailAuthorizationGuard, "viewMatrixAccessService", viewMatrixAccessService);
        ReflectionTestUtils.setField(detailAuthorizationGuard, "distributionRecipientMapper",
                distributionRecipientMapper);
        ReflectionTestUtils.setField(detailAuthorizationGuard, "routeSnapshotMapper", routeSnapshotMapper);
        ReflectionTestUtils.setField(detailAuthorizationGuard, "bpmTaskService", bpmTaskService);
        ReflectionTestUtils.setField(detailAuthorizationGuard, "offlineTraining", offlineTraining);
        ReflectionTestUtils.setField(queryService, "detailAuthorizationGuard", detailAuthorizationGuard);
        lenient().when(distributionRecipientMapper.selectActiveElectronicControlledFileIdsByUserId(anyLong(), anyLong()))
                .thenReturn(List.of());
        lenient().when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY))
                .thenReturn(Set.of(20L));
        lenient().when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of(20L));
        lenient().when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.DOWNLOAD))
                .thenReturn(Set.of(20L));
        lenient().when(browserSettingsService.getBlacklistedExtensionPatterns()).thenReturn(List.of());
        lenient().when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(true);
        lenient().when(permissionSupport.hasCategoryPermission(10L, 99L,
                DccFileCategoryPermissionActionEnum.UPLOAD)).thenReturn(true);
        lenient().when(controlledFileMapper.selectByIdAndTenantForUpdate(anyLong(), anyLong()))
                .thenAnswer(invocation -> controlledFileMapper.selectById(invocation.<Long>getArgument(1)));
        lenient().when(previewAccessService.prepareAccess(any(DccPreviewAccessRequest.class)))
                .thenReturn(previewAccessResult());
        lenient().when(previewAccessService.prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class)))
                .thenReturn(previewAccessResult());
        lenient().when(accessEventMapper.selectOne(any())).thenAnswer(invocation -> accessEvent(900L, "1.0"));
        lenient().when(watermarkTraceMapper.selectOne(any())).thenAnswer(invocation -> watermarkTrace(900L, "1.0"));
        lenient().when(downloadRecordMapper.updateById(any(DccControlledFileDownloadRecordDO.class))).thenReturn(1);
        lenient().when(downloadRecordMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        lenient().when(accessLogMapper.insert(any(DccControlledFileAccessLogDO.class))).thenReturn(1);
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        lenient().when(businessFileAccessService.assertAllowed(any(BusinessFileAccessRequest.class)))
                .thenReturn(java.util.Optional.of(new BusinessFileAccessReference(
                        "dcc", "DCC_CONTROLLED_FILE", 900L, "1.0", 31L, null)));
        lenient().when(bpmTaskService.getRunningTaskListByProcessInstanceId(anyString(), isNull(), isNull()))
                .thenReturn(List.of());
        lenient().when(routeSnapshotMapper.selectListByControlledFileId(anyLong())).thenReturn(List.of());
        lenient().when(attachmentService.listAttachments(anyLong())).thenReturn(List.of());
        lenient().when(attachmentService.listControlledFileIdsByStorageFileId(anyLong())).thenReturn(List.of());
        lenient().when(viewerTokenService.verify(eq(VIEWER_TOKEN), any(DccViewerTokenExpectedContext.class)))
                .thenReturn(DccViewerTokenPayload.builder()
                        .tokenId(VIEWER_TOKEN_ID)
                        .nonce(VIEWER_TOKEN_NONCE)
                        .tenantId(31L)
                        .userId(99L)
                        .fileId(900L)
                        .versionId("1.0")
                        .accessEventId(88001L)
                        .purpose("CONTROLLED_PREVIEW")
                        .ttlSeconds(900L)
                        .issuedAtEpochSecond(1L)
                        .expiresAtEpochSecond(901L)
                        .build());
        lenient().when(viewerTokenService.verifySourceBound(eq(VIEWER_TOKEN), any(DccViewerTokenExpectedContext.class), any(DccPreviewSourceIdentity.class)))
                .thenReturn(DccViewerTokenPayload.builder()
                        .tokenId(VIEWER_TOKEN_ID)
                        .nonce(VIEWER_TOKEN_NONCE)
                        .tenantId(31L)
                        .userId(99L)
                        .fileId(900L)
                        .versionId("1.0")
                        .accessEventId(88001L)
                        .purpose("CONTROLLED_PREVIEW")
                        .ttlSeconds(900L)
                        .issuedAtEpochSecond(1L)
                        .expiresAtEpochSecond(901L)
                        .build());
    }

    @Test
    void nameOnlyDirectoryUserCanFindFileButCannotReadItsDetailOrContent() {
        var file = DccControlledFileDO.builder().id(990L).masterId(991L).categoryId(10L).directoryId(20L)
                .requesterId(88L).status("ACTIVE").publishedFileId(992L).build();
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, file)).thenReturn(false);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of());
        var query = new DccControlledFilePageReqVO();
        Boolean canFind = ReflectionTestUtils.invokeMethod(queryService, "canAccessQuery", 99L, file, query, false);
        Boolean canRead = ReflectionTestUtils.invokeMethod(queryService, "canReadBinary", 99L, file, DccAccessTypeEnum.PREVIEW, false);
        assertTrue(canFind);
        assertFalse(canRead);
        when(controlledFileMapper.selectById(990L)).thenReturn(file);
        assertServiceException(() -> queryService.getControlledFile(99L, 990L), CONTROLLED_FILE_ACCESS_DENIED);
    }

    @AfterEach
    void clearTenantContext() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        TransactionSynchronizationManager.clear();
        TenantContextHolder.clear();
    }

    @Test
    void directoryContentGrantDoesNotReplaceTypeViewOrLiveApprovalTask() {
        for (String status : List.of("ACTIVE", "PENDING_MATRIX_REVIEW")) {
            DccControlledFileDO file = lifecycleFile(901L, "A/2", status);
            file.setRequesterId(88L);
            file.setPublishedFileId(100L);
            lenient().when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, file)).thenReturn(false);
            assertEquals(true, ReflectionTestUtils.invokeMethod(queryService, "canAccessDetail", 99L, file, false, null));
            assertEquals(false, ReflectionTestUtils.invokeMethod(queryService, "canReadBinary", 99L, file, DccAccessTypeEnum.PREVIEW, false));
            assertEquals(false, ReflectionTestUtils.invokeMethod(queryService, "canReadBinary", 99L, file, DccAccessTypeEnum.DOWNLOAD, false));
        }
    }

    @Test
    void nameOnlyBrowserProjectionIncludesPermittedVersionNamesWithoutContent() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", "ACTIVE");
        DccControlledFileDO pending = lifecycleFile(901L, "A/2", "PENDING_MATRIX_REVIEW");
        active.setRequesterId(88L);
        pending.setRequesterId(88L);
        pending.setSourceSha256("secret");
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, active)).thenReturn(false);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active, pending));
        DccControlledFileRespVO response = ReflectionTestUtils.invokeMethod(queryService, "toBrowserRespVO", 99L, active, false);
        assertEquals(List.of(901L, 900L), response.getVersionHistory().stream().map(DccControlledFileVersionHistoryRespVO::getId).toList());
        assertTrue(response.getVersionHistory().stream().allMatch(row -> row.getSourceSha256() == null && !row.getCanPreview()));
    }

    @Test
    void nameVisibleBrowserAndHistoryExposeActualCheckoutIdentityWithoutBodyOrReason() {
        var active = lifecycleFile(900L, "A/1", "ACTIVE"); active.setRequesterId(77L);
        var pending = lifecycleFile(901L, "A/2", "PENDING_MATRIX_REVIEW"); pending.setRequesterId(77L);
        active.setCheckedOutBy(66L); active.setCheckedOutTime(LocalDateTime.of(2000, 1, 1, 0, 0));
        active.setSourceSha256("private-source-hash"); active.setChangeDescription("private change");
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, active)).thenReturn(false);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active, pending));
        var checkout = DccControlledFileCheckoutDO.builder().id(1001L).masterId(700L)
                .baseIterationId(901L).actorId(88L).status("ACTIVE").reason("private checkout reason").build();
        var time = LocalDateTime.of(2026, 10, 1, 12, 0); checkout.setCreateTime(time); checkout.setTenantId(31L);
        lenient().when(checkoutMapper.selectActiveByMasterIdForRead(31L, 700L)).thenReturn(checkout);
        var actor = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        actor.setId(88L); actor.setNickname("actual actor");
        lenient().when(adminUserApi.getUser(88L)).thenReturn(actor);
        DccControlledFileRespVO response = ReflectionTestUtils.invokeMethod(queryService, "toBrowserRespVO", 99L, active, false);
        assertTrue(Boolean.TRUE.equals(response.getCheckedOut()));
        assertNull(response.getCheckedOutBy()); assertNull(response.getCheckedOutTime());
        assertNull(response.getCheckedOutByName());
        assertNull(response.getCheckedOutReason()); assertNull(response.getSourceSha256());
        assertNull(response.getChangeDescription()); assertFalse(Boolean.TRUE.equals(response.getCanPreview()));
        assertTrue(response.getActionProjection().getAllowedActions().isEmpty());
        assertEquals(2, response.getVersionHistory().size());
        for (var history : response.getVersionHistory()) {
            assertTrue(Boolean.TRUE.equals(history.getCheckedOut()));
            if (history.getId().equals(901L)) {
                assertEquals(88L, history.getCheckedOutBy()); assertEquals(time, history.getCheckedOutTime());
                assertEquals("actual actor", history.getCheckedOutByName());
            } else {
                assertEquals(900L, history.getId());
                assertNull(history.getCheckedOutBy()); assertNull(history.getCheckedOutTime());
                assertNull(history.getCheckedOutByName());
            }
            assertNull(history.getCheckedOutReason()); assertNull(history.getSourceSha256());
            assertNull(history.getChangeDescription()); assertFalse(Boolean.TRUE.equals(history.getCanPreview()));
            assertTrue(history.getActionProjection().getAllowedActions().isEmpty());
        }
        verify(relatedFileService, never()).listRelatedFiles(anyLong());
    }

    @Test
    void parentRequesterCannotDiscoverAnUnrelatedPrivateVersion() {
        DccControlledFileDO parent = lifecycleFile(900L, "A/1", "ACTIVE");
        DccControlledFileDO privateVersion = lifecycleFile(901L, "A/2", "PENDING_MATRIX_REVIEW");
        privateVersion.setRequesterId(88L);
        privateVersion.setDirectoryId(30L);
        List<DccControlledFileVersionHistoryRespVO> response = ReflectionTestUtils.invokeMethod(queryService,
                "buildVersionHistory", 99L, parent, List.of(privateVersion), false);
        assertTrue(response.isEmpty());
    }

    @Test
    void pendingVersionProjectionPreservesAuthorizedReadWhileLockingMutations() {
        DccControlledFileDO file = lifecycleFile(901L, "A/2", "PENDING_MATRIX_REVIEW");
        file.setProcessInstanceId("process-901");
        DccControlledFileActionProjectionRespVO actions = ReflectionTestUtils.invokeMethod(queryService,
                "buildActionProjection", 99L, file, true, false, false, false, false, false, false);
        assertTrue(actions.getActionLocked());
        assertTrue(actions.getAllowedActions().contains("PREVIEW"));
        assertFalse(actions.getAllowedActions().contains("DOWNLOAD"));
        assertFalse(actions.getAllowedActions().contains("MAJOR_REVISION"));
    }

    @Test
    void finalizationFailedCurrentDocControlAssigneeCanPreviewForRecovery() {
        DccControlledFileDO file = lifecycleFile(901L, "B/1",
                DccControlledFileStatusEnum.FINALIZATION_FAILED.getStatus());
        file.setRequesterId(88L);
        file.setProcessInstanceId("process-finalization-failed");
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, file)).thenReturn(false);
        Task task = mock(Task.class);
        when(task.getTaskDefinitionKey()).thenReturn("DOC_CONTROL_REVIEW");
        when(task.getAssignee()).thenReturn("99");
        when(bpmTaskService.getRunningTaskListByProcessInstanceId(
                "process-finalization-failed", null, null)).thenReturn(List.of(task));

        Boolean canPreview = ReflectionTestUtils.invokeMethod(queryService, "canReadBinary",
                99L, file, DccAccessTypeEnum.PREVIEW, false);

        assertTrue(canPreview);
    }

    @Test
    void finalizationFailedNonAssigneeCannotPreviewWithoutNormalAccess() {
        DccControlledFileDO file = lifecycleFile(901L, "B/1",
                DccControlledFileStatusEnum.FINALIZATION_FAILED.getStatus());
        file.setRequesterId(88L);
        file.setProcessInstanceId("process-finalization-failed");
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, file)).thenReturn(false);
        Task task = mock(Task.class);
        when(task.getTaskDefinitionKey()).thenReturn("DOC_CONTROL_REVIEW");
        when(task.getAssignee()).thenReturn("100");
        when(bpmTaskService.getRunningTaskListByProcessInstanceId(
                "process-finalization-failed", null, null)).thenReturn(List.of(task));

        Boolean canPreview = ReflectionTestUtils.invokeMethod(queryService, "canReadBinary",
                99L, file, DccAccessTypeEnum.PREVIEW, false);

        assertFalse(canPreview);
    }

    @Test
    void historyNameOnlyVersionCannotLeakHashesAndHasExplicitDeniedActions() {
        DccControlledFileDO parent = lifecycleFile(900L, "A/1", "ACTIVE");
        DccControlledFileDO history = lifecycleFile(901L, "A/2", "PENDING_MATRIX_REVIEW");
        history.setRequesterId(88L);
        history.setSourceSha256("confidential-hash");
        history.setChangeDescription("confidential-change");
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of());
        List<DccControlledFileVersionHistoryRespVO> rows = ReflectionTestUtils.invokeMethod(queryService,
                "buildVersionHistory", 99L, parent, List.of(history), false);
        assertEquals(1, rows.size());
        assertNull(rows.get(0).getSourceSha256());
        assertNull(rows.get(0).getChangeDescription());
        Object actions = ReflectionTestUtils.getField(rows.get(0), "actionProjection");
        assertNotNull(actions);
        assertEquals(List.of(), ReflectionTestUtils.getField(actions, "allowedActions"));
    }

    @Test
    void historyContentVersionCarriesItsOwnActionProjection() {
        DccControlledFileDO parent = lifecycleFile(900L, "A/1", "ACTIVE");
        DccControlledFileDO history = lifecycleFile(901L, "A/2", "WORKING");
        List<DccControlledFileVersionHistoryRespVO> rows = ReflectionTestUtils.invokeMethod(queryService,
                "buildVersionHistory", 99L, parent, List.of(history), false);
        Object actions = ReflectionTestUtils.getField(rows.get(0), "actionProjection");
        assertNotNull(actions);
        assertEquals(901L, rows.get(0).getId());
        assertEquals(List.of("VIEW"), ReflectionTestUtils.getField(actions, "allowedActions"));
    }

    @Test
    void historicalBrowserPreviewProjectionFollowsAuthorizationAndArtifactAvailability() {
        var response = new DccControlledFileRespVO();
        var actions = new DccControlledFileActionProjectionRespVO();
        actions.setAllowedActions(new java.util.ArrayList<>(List.of("DETAIL", "PREVIEW")));
        response.setActionProjection(actions);

        DccControlledFileQueryServiceImpl.projectHistoricalBrowserPreview(response, true);

        assertEquals(Boolean.TRUE, response.getCanPreview());
        assertTrue(response.getActionProjection().getAllowedActions().contains("PREVIEW"));

        DccControlledFileQueryServiceImpl.projectHistoricalBrowserPreview(response, false);

        assertEquals(Boolean.FALSE, response.getCanPreview());
        assertFalse(response.getActionProjection().getAllowedActions().contains("PREVIEW"));
        assertTrue(response.getActionProjection().getAllowedActions().contains("DETAIL"));
    }
    @Test void checkoutReferencedSourceIsRejectedBeforeCreatingLock() {
        var active = lifecycleFile(900L, "A/1", "ACTIVE");
        grantFixtureEditor(active, 99L);
        var master = DccControlledFileMasterDO.builder().id(700L).tenantId(31L)
                .dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001")
                .currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(controlledFileMapper.selectListByMasterIdForUpdate(700L)).thenReturn(List.of(active));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectProjectReferenceIdsForUpdate(31L, 700L)).thenReturn(List.of(71L));
        var request = new DccControlledFileCheckoutReqVO(); request.setReason("修改源文件正文");
        assertServiceException(() -> queryService.checkoutControlledFile(99L, 900L, request),
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_REFERENCES_MUST_BE_CANCELLED);
        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"PARTIAL", "REPLACEMENT"})
    void withdrawnFormalRevisionIsAbsentFromVersionHistoryWhileItsWorkingBodyRemains(String intent) {
        var parent=lifecycleFile(900L,"A/1","ACTIVE");
        var withdrawn=lifecycleFile(901L,"A/2","WITHDRAWN");
        withdrawn.setChangeType("REVISION");withdrawn.setRevisionChangeType(intent);withdrawn.setControlledTime(null);
        var body=lifecycleFile(902L,"A/1-1","WORKING");
        body.setPredecessorControlledFileId(901L);
        var completedCheckin=DccControlledFileCheckoutDO.builder().masterId(700L).baseIterationId(901L)
                .checkinIterationId(902L).status("CHECKED_IN").build();
        completedCheckin.setTenantId(31L);
        when(checkoutMapper.selectListByBaseIterationId(901L)).thenReturn(List.of(completedCheckin));
        when(controlledFileMapper.selectListByMasterId(parent.getMasterId())).thenReturn(List.of(withdrawn,body));
        DccControlledFileRespVO response=ReflectionTestUtils.invokeMethod(queryService,"toBrowserRespVO",99L,parent,false,List.of());
        var rows=response.getVersionHistory();
        assertEquals(List.of(902L),rows.stream().map(DccControlledFileVersionHistoryRespVO::getId).toList());
        List<DccControlledFileVersionHistoryRespVO> audit=ReflectionTestUtils.invokeMethod(queryService,
                "buildVersionHistory",99L,parent,List.of(withdrawn),false);
        assertEquals(List.of(901L),audit.stream().map(DccControlledFileVersionHistoryRespVO::getId).toList());
        assertEquals("WITHDRAWN",withdrawn.getStatus());
    }

    @Test void historyUnsentIterationExposesItsRealCreationTimeWithoutInventingSubmission() {
        var parent=lifecycleFile(900L,"A/1","ACTIVE");var history=lifecycleFile(901L,"A/1-1","WORKING");
        var created=LocalDateTime.of(2026,10,14,3,18,43);history.setCreateTime(created);history.setSubmittedTime(null);
        List<DccControlledFileVersionHistoryRespVO> rows=ReflectionTestUtils.invokeMethod(queryService,"buildVersionHistory",99L,parent,List.of(history),false);
        assertEquals(created,ReflectionTestUtils.getField(rows.get(0),"createTime"));assertNull(rows.get(0).getSubmittedTime());
    }
    @Test void historyNameOnlyReaderDoesNotReceiveRealCreationMetadata() {
        var parent=lifecycleFile(900L,"A/1","ACTIVE");var history=lifecycleFile(901L,"A/2","PENDING_MATRIX_REVIEW");
        history.setRequesterId(88L);history.setCreateTime(LocalDateTime.of(2026,10,14,3,18,43));
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        List<DccControlledFileVersionHistoryRespVO> rows=ReflectionTestUtils.invokeMethod(queryService,"buildVersionHistory",99L,parent,List.of(history),false);
        assertNull(ReflectionTestUtils.getField(rows.get(0),"createTime"));
    }
    @Test void sameNumberHistoryAttemptsExposeTheirOwnRealBpmIdentityOnlyWithDetailPermission() {
        var parent=lifecycleFile(900L,"A/1","ACTIVE");var first=lifecycleFile(901L,"A/2","REJECTED");var second=lifecycleFile(902L,"A/2","PENDING_MATRIX_REVIEW");
        first.setProcessInstanceId("actual-failed-a2");second.setProcessInstanceId("actual-next-a2");
        List<DccControlledFileVersionHistoryRespVO> rows=ReflectionTestUtils.invokeMethod(queryService,"buildVersionHistory",99L,parent,List.of(first,second),false);
        assertEquals("actual-next-a2",ReflectionTestUtils.getField(rows.get(0),"processInstanceId"));
        assertEquals("actual-failed-a2",ReflectionTestUtils.getField(rows.get(1),"processInstanceId"));
        second.setRequesterId(88L);when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        rows=ReflectionTestUtils.invokeMethod(queryService,"buildVersionHistory",99L,parent,List.of(second),false);
        assertNull(ReflectionTestUtils.getField(rows.get(0),"processInstanceId"));
    }

    @Test
    void ordinaryResponseVoTypes_doNotExposeUnderlyingFileCapabilities() throws Exception {
        assertNoForbiddenProperties(DccControlledFileRespVO.class);
        assertNoForbiddenProperties(DccControlledFileVersionHistoryRespVO.class);
        assertNoForbiddenProperties(DccExternalFileReviewRespVO.class);
        assertNoForbiddenProperties(DccControlledFilePreviewMetadataRespVO.class);
        assertNoForbiddenProperties(DccControlledFileUploadRespVO.class);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"NONE", "A/1-1", "A/1-2"})
    void checkoutCurrentActiveVersionCreatesLockWithoutCreatingIterationOrChangingFormalPointer(String retainedVersion) {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(active, 99L);
        DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        var retained = lifecycleFile(901L, "NONE".equals(retainedVersion) ? "A/1-1" : retainedVersion, "WORKING");
        retained.setRevisionBaseActiveControlledFileId(900L);
        when(controlledFileMapper.selectListByMasterIdForUpdate(700L))
                .thenReturn("NONE".equals(retainedVersion) ? List.of(active) : List.of(active, retained));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(sourceOwnershipMapper.selectByControlledFileId(31L, 900L)).thenReturn(
                DccControlledFileSourceOwnershipDO.builder().sourceSha256("old-sha").build());
        when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(invocation -> {
            DccControlledFileCheckoutDO checkout = invocation.getArgument(0);
            checkout.setId(1001L);
            checkout.setCreateTime(LocalDateTime.of(2026,10,1,10,12,30));
            lenient().when(checkoutMapper.selectActiveByMasterIdForRead(31L,700L)).thenReturn(checkout);
            return 1;
        });
        when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(31L, 900L, 99L, "更新操作说明"))
                .thenReturn(1);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("更新操作说明");

        DccControlledFileRespVO result = queryService.checkoutControlledFile(99L, 900L, request);

        assertEquals("A/1", result.getVersionNo());
        assertEquals(99L, result.getCheckedOutBy());
        assertEquals("更新操作说明", result.getCheckedOutReason());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(controlledFileMasterMapper, never()).updateById(any(DccControlledFileMasterDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"FORMAL", "APPROVAL", "FROZEN", "OTHER_BASELINE", "OTHER_IDENTITY", "OTHER_VERSION"})
    void checkoutActiveVersion_whenMasterHasUnfinishedIteration_isRejectedBeforeCreatingLock(String blocker) {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(active,99L);
        DccControlledFileDO working = lifecycleFile(901L, "FORMAL".equals(blocker) ? "A/2" : "A/1-1", "WORKING");
        working.setRevisionBaseActiveControlledFileId(900L);
        if ("APPROVAL".equals(blocker)) working.setProcessInstanceId("actual-running-process");
        if ("FROZEN".equals(blocker)) working.setRevisionChangeType("PARTIAL");
        if ("OTHER_BASELINE".equals(blocker)) working.setRevisionBaseActiveControlledFileId(899L);
        if ("OTHER_IDENTITY".equals(blocker)) working.setSourceOriginalFileName("other.docx");
        if ("OTHER_VERSION".equals(blocker)) working.setVersionNo("B/1-1");
        DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(controlledFileMapper.selectListByMasterIdForUpdate(700L)).thenReturn(List.of(active, working));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("再次检出旧正式版");

        assertServiceException(() -> queryService.checkoutControlledFile(99L, 900L, request),
                CONTROLLED_FILE_WORKFLOW_IN_PROGRESS);

        verify(sourceOwnershipMapper, never()).selectByControlledFileId(anyLong(), anyLong());
        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
        verify(controlledFileMapper, never()).checkoutByIdAndTenantWhenAvailable(anyLong(), anyLong(),
                anyLong(), anyString());
    }

    @Test
    void checkoutLatestWorkingVersion_allowsItsEarlierWorkingPredecessor() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        DccControlledFileDO priorWorking = lifecycleFile(901L, "A/2", DccControlledFileStatusEnum.WORKING.getStatus());
        priorWorking.setPredecessorControlledFileId(900L);
        DccControlledFileDO latestWorking = lifecycleFile(902L, "A/3", DccControlledFileStatusEnum.WORKING.getStatus());
        latestWorking.setPredecessorControlledFileId(901L);
        grantFixtureEditor(latestWorking,99L);
        DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        when(controlledFileMapper.selectById(902L)).thenReturn(latestWorking);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(controlledFileMapper.selectListByMasterIdForUpdate(700L))
                .thenReturn(List.of(active, priorWorking, latestWorking));
        when(sourceOwnershipMapper.selectByControlledFileId(31L, 902L))
                .thenReturn(DccControlledFileSourceOwnershipDO.builder().sourceSha256("a3-sha").build());
        when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(invocation -> {
            var inserted=invocation.<DccControlledFileCheckoutDO>getArgument(0);
            inserted.setId(1003L); inserted.setCreateTime(LocalDateTime.of(2026,10,1,10,12,30));
            lenient().when(checkoutMapper.selectActiveByMasterIdForRead(31L,700L)).thenReturn(inserted);
            return 1;
        });
        when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(31L, 902L, 99L, "继续修改 A/3"))
                .thenReturn(1);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active, priorWorking, latestWorking));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("继续修改 A/3");

        DccControlledFileRespVO result = queryService.checkoutControlledFile(99L, 902L, request);

        assertEquals(902L, result.getId());
        assertEquals(99L, result.getCheckedOutBy());
        verify(checkoutMapper).insert(any(DccControlledFileCheckoutDO.class));
    }

    @Test
    void checkoutWorkingVersion_allowsPendingApplicantReworkPredecessor() {
        DccControlledFileDO rework = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.PENDING_APPLICANT_REWORK.getStatus());
        rework.setProcessInstanceId("process-900");
        DccControlledFileDO working = lifecycleFile(901L, "A/2", DccControlledFileStatusEnum.WORKING.getStatus());
        working.setProcessInstanceId("process-901");
        working.setPredecessorControlledFileId(900L);
        grantFixtureEditor(working,99L);
        DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        when(controlledFileMapper.selectById(901L)).thenReturn(working);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(controlledFileMapper.selectListByMasterIdForUpdate(700L)).thenReturn(List.of(rework, working));
        when(sourceOwnershipMapper.selectByControlledFileId(31L, 901L))
                .thenReturn(DccControlledFileSourceOwnershipDO.builder().sourceSha256("a2-sha").build());
        when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(invocation -> {
            invocation.<DccControlledFileCheckoutDO>getArgument(0).setId(1004L);
            return 1;
        });
        when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(31L, 901L, 99L, "继续返工"))
                .thenReturn(1);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(rework, working));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("继续返工");

        DccControlledFileRespVO result = queryService.checkoutControlledFile(99L, 901L, request);

        assertEquals(901L, result.getId());
        verify(checkoutMapper).insert(any(DccControlledFileCheckoutDO.class));
    }

    @Test
    void checkoutLatestWorkingVersion_stillRejectsUnrelatedWorkingCandidate() {
        DccControlledFileDO current = lifecycleFile(902L, "A/3", DccControlledFileStatusEnum.WORKING.getStatus());
        grantFixtureEditor(current,99L);
        current.setPredecessorControlledFileId(901L);
        DccControlledFileDO priorWorking = lifecycleFile(901L, "A/2", DccControlledFileStatusEnum.WORKING.getStatus());
        priorWorking.setPredecessorControlledFileId(900L);
        DccControlledFileDO unrelated = lifecycleFile(903L, "B/1", DccControlledFileStatusEnum.WORKING.getStatus());
        unrelated.setPredecessorControlledFileId(800L);
        DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        when(controlledFileMapper.selectById(902L)).thenReturn(current);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(controlledFileMapper.selectListByMasterIdForUpdate(700L))
                .thenReturn(List.of(priorWorking, current, unrelated));
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("检查分支冲突");

        assertServiceException(() -> queryService.checkoutControlledFile(99L, 902L, request),
                CONTROLLED_FILE_WORKFLOW_IN_PROGRESS);
        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
    }

    @Test
    void checkoutActiveVersion_projectOwnerDifferentFromRequesterCanCreateMajorRevisionLock() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(active, 1074L);
        active.setRequesterId(99L);
        DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(controlledFileMapper.selectListByMasterIdForUpdate(700L)).thenReturn(List.of(active));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(1074L)).thenReturn(true);
        when(projectAccessService.hasProjectEditorOrOwner(1074L, 300L)).thenReturn(true);
        stubFilePermission(10L, 1074L, DccFileCategoryPermissionActionEnum.UPLOAD, true, 900L);
        when(sourceOwnershipMapper.selectByControlledFileId(31L, 900L)).thenReturn(
                DccControlledFileSourceOwnershipDO.builder().sourceSha256("old-sha").build());
        when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(invocation -> {
            DccControlledFileCheckoutDO checkout = invocation.getArgument(0);
            checkout.setId(1002L); checkout.setCreateTime(LocalDateTime.of(2026,10,1,10,12,30));
            lenient().when(checkoutMapper.selectActiveByMasterIdForRead(31L,700L)).thenReturn(checkout);
            return 1;
        });
        when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(31L, 900L, 1074L, "项目负责人升大版"))
                .thenReturn(1);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("项目负责人升大版");

        DccControlledFileRespVO result = queryService.checkoutControlledFile(1074L, 900L, request);

        assertEquals(1074L, result.getCheckedOutBy());
        verify(projectAccessService, atLeastOnce()).hasProjectEditorOrOwner(1074L, 300L);
        verify(permissionSupport).hasFilePermission(permissionFile(10L, 900L), eq(1074L), eq(DccFileCategoryPermissionActionEnum.UPLOAD));
        verify(checkoutMapper).insert(any(DccControlledFileCheckoutDO.class));
    }

    @Test
    void checkoutRechecksCurrentStatusAfterWaitingForSubmissionLock() {
        DccControlledFileDO beforeSubmission = lifecycleFile(900L, "A/1", "WORKING");
        grantFixtureEditor(beforeSubmission,99L);
        DccControlledFileDO afterSubmission = lifecycleFile(900L, "A/1", "PENDING_DOC_CONTROL_REVIEW");
        afterSubmission.setProcessInstanceId("submitted-process");
        when(controlledFileMapper.selectById(900L)).thenReturn(beforeSubmission);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenAnswer(invocation -> {
            when(controlledFileMapper.selectByIdAndTenantForUpdate(31L, 900L)).thenReturn(afterSubmission);
            return DccControlledFileMasterDO.builder().id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").latestControlledFileId(900L).build();
        });
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(sourceOwnershipMapper.selectByControlledFileId(31L, 900L))
                .thenReturn(DccControlledFileSourceOwnershipDO.builder().sourceSha256("old-sha").build());
        when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(invocation -> {
            var inserted=invocation.<DccControlledFileCheckoutDO>getArgument(0);
            inserted.setId(1001L); inserted.setCreateTime(LocalDateTime.of(2026,10,1,10,12,30));
            lenient().when(checkoutMapper.selectActiveByMasterIdForRead(31L,700L)).thenReturn(inserted);
            return 1;
        });
        when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(31L, 900L, 99L, "修改内容")).thenReturn(1);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(beforeSubmission));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("修改内容");

        assertServiceException(() -> queryService.checkoutControlledFile(99L, 900L, request),
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKOUT_NOT_ALLOWED);

        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
        verify(controlledFileMapper, never()).checkoutByIdAndTenantWhenAvailable(anyLong(), anyLong(), anyLong(), anyString());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"WORKING", "PENDING_DOC_CONTROL_REVIEW", "PENDING_MATRIX_REVIEW", "PENDING_MATRIX_APPROVAL", "PENDING_DOC_CONTROL_APPROVAL"})
    void currentDrawingPreviewUsesCompanionPdf(String status) {
        DccControlledFileDO drawing = lifecycleFile(1041L, "A/1", status);
        drawing.setSourceFileId(7041L);
        drawing.setDrawingPdfFileId(8041L);
        drawing.setProcessInstanceId("drawing-review");
        when(controlledFileMapper.selectById(1041L)).thenReturn(drawing);
        when(fileMapper.selectById(7041L)).thenReturn(FileDO.builder()
                .id(7041L).configId(1L).path("dcc/source/current-drawing.dwg").name("current-drawing.dwg").type("application/acad").size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(fileMapper.selectById(8041L)).thenReturn(FileDO.builder()
                .id(8041L).configId(1L).path("dcc/drawing/current-drawing.pdf").name("current-drawing.pdf").type("application/pdf").size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(watermarkService.build(99L, "preview", "current-drawing.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        DccControlledFilePreviewMetadataRespVO preview =
                queryService.getPreviewMetadata(99L, 1041L, g07DeclaredContextFor(1041L), auditContext(PREVIEW_REQUEST_ID));

        assertEquals("PDF", preview.getPreviewKind());
        assertEquals("current-drawing.pdf", preview.getFileName());
        assertNotNull(preview.getViewerToken());
    }

    @Test
    void checkoutWorkingVersion_byNonRequesterWithCategoryUploadPermission_isDenied() {
        DccControlledFileDO working = lifecycleFile(901L, "A/2", DccControlledFileStatusEnum.WORKING.getStatus());
        when(controlledFileMapper.selectById(901L)).thenReturn(working);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(88L)).thenReturn(true);
        stubFilePermission(10L, 88L, DccFileCategoryPermissionActionEnum.UPLOAD, true, 901L);
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("尝试编辑他人工作版本");

        assertServiceException(() -> queryService.checkoutControlledFile(88L, 901L, request),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(controlledFileMasterMapper, never()).selectByIdForUpdate(any());
        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"A/1", "A/1-1", "A/1-2"})
    void checkoutWorkingVersion_anotherEditorCanCheckoutEveryDraft(String version) {
        var working = lifecycleFile(901L, version, "WORKING");
        working.setRequesterId(88L);
        grantFixtureEditor(working, 99L);
        var master = DccControlledFileMasterDO.builder().id(700L).tenantId(31L)
                .dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").build();
        when(controlledFileMapper.selectById(901L)).thenReturn(working);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(controlledFileMapper.selectListByMasterIdForUpdate(700L)).thenReturn(List.of(working));
        when(sourceOwnershipMapper.selectByControlledFileId(31L, 901L))
                .thenReturn(DccControlledFileSourceOwnershipDO.builder().sourceSha256("draft-sha").build());
        when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(invocation -> {
            var checkout=invocation.<DccControlledFileCheckoutDO>getArgument(0);
            checkout.setId(1005L); checkout.setCreateTime(LocalDateTime.of(2026,10,1,10,12,30));
            lenient().when(checkoutMapper.selectActiveByMasterIdForRead(31L,700L)).thenReturn(checkout);
            return 1;
        });
        when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(31L, 901L, 99L, "编辑授权工作稿")).thenReturn(1);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(working));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var request = new DccControlledFileCheckoutReqVO(); request.setReason("编辑授权工作稿");

        var response = queryService.checkoutControlledFile(99L, 901L, request);

        assertEquals(99L, response.getCheckedOutBy());
        assertEquals(88L, working.getRequesterId());
        verify(checkoutMapper).insert(any(DccControlledFileCheckoutDO.class));
    }

    @Test
    void checkoutSameActorDifferentBaseIterationDoesNotReportRequestedVersionCheckedOut() {
        DccControlledFileDO activeA2 = lifecycleFile(901L, "A/2", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(activeA2, 99L);
        DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(901L).latestControlledFileId(901L).build();
        DccControlledFileCheckoutDO activeCheckout = DccControlledFileCheckoutDO.builder()
                .id(1001L)
                .masterId(700L)
                .baseIterationId(900L)
                .actorId(99L)
                .reason("A/1 编辑中")
                .status("ACTIVE")
                .build();
        when(controlledFileMapper.selectById(901L)).thenReturn(activeA2);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.UPLOAD, true, 901L);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(activeCheckout);
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("尝试切换到 A/2");

        assertServiceException(() -> queryService.checkoutControlledFile(99L, 901L, request),
                CONTROLLED_FILE_ALREADY_CHECKED_OUT, 99L);

        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
        verify(controlledFileMapper, never()).checkoutByIdAndTenantWhenAvailable(anyLong(), anyLong(),
                anyLong(), anyString());
    }

    @Test
    void checkoutQueryAccessibleFile_withoutProjectEditorOrOwner_isDeniedBeforeCreatingLock() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        stubFilePermission(10L,99L,DccFileCategoryPermissionActionEnum.EDIT,true,900L);
        stubFilePermission(10L,99L,DccFileCategoryPermissionActionEnum.UPLOAD,true,900L);
        DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").currentActiveControlledFileId(900L).latestControlledFileId(900L).build();
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(master);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        doThrow(exception(DCC_PROJECT_ACCESS_DENIED))
                .when(projectAccessService).assertProjectEditorOrOwner(99L, 300L);
        DccControlledFileCheckoutReqVO request = new DccControlledFileCheckoutReqVO();
        request.setReason("查询人员尝试检出");

        assertServiceException(() -> queryService.checkoutControlledFile(99L, 900L, request),
                DCC_PROJECT_ACCESS_DENIED);

        verify(projectAccessService).assertProjectEditorOrOwner(99L, 300L);
        verify(permissionSupport, never()).hasFilePermission(permissionFile(10L, 900L), eq(99L),
                eq(DccFileCategoryPermissionActionEnum.UPLOAD));
        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
        verify(controlledFileMapper, never()).checkoutByIdAndTenantWhenAvailable(anyLong(), anyLong(),
                anyLong(), anyString());
    }

    @Test
    void checkinRejectsReferenceCreatedAfterCheckoutBeforeWritingAnyWorkingBody() {
        var active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(active, 99L);
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(controlledFileMapper.selectProjectReferenceIdsForUpdate(31L, 700L)).thenReturn(List.of(5501L));
        var request = a21ExplicitCheckinRequest();
        request.setChangeDescription("检出后新建引用必须先解除");
        request.setRemark("取消引用之前不得写入工作正文");
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                CONTROLLED_FILE_REFERENCES_MUST_BE_CANCELLED);
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(sourceOwnershipService, never()).prepareSubmissionSource(anyLong(), anyBoolean());
        verify(uploadTicketService, never()).resolveForBinding(any());
    }

    @Test
    void checkinRealSourceCreatesWorkingA2AndLeavesA1FormalPointerUnchanged() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        active.setDccProjectCodeId(40L);
        grantFixtureEditor(active, 99L);
        controlledFileMasterMapper.selectByIdForUpdate(700L).setDccProjectCodeId(40L);
        active.setNeedTraining(Boolean.FALSE);
        active.setSourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        DccControlledFileCheckoutDO checkout = DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(900L).actorId(99L)
                .baseSourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha")).status("ACTIVE").build();
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(checkout);
        when(uploadTicketService.resolveForBinding(new DccUploadTicketResolveCommand(
                "UT-CHECKIN", 99L, 10L, checkinSession("session-checkin"), "SOURCE")))
                .thenReturn(new DccUploadTicketBoundFile("UT-CHECKIN", 101L, "updated.docx",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document", 10L));
        when(sourceOwnershipService.prepareSubmissionSource(101L, false)).thenReturn(
                new DccControlledFilePreparedSource(101L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"), false));
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active));
        when(controlledFileMapper.insert(any(DccControlledFileDO.class))).thenAnswer(invocation -> {
            DccControlledFileDO inserted = invocation.getArgument(0);
            inserted.setId(901L);
            return 1;
        });

        when(controlledFileMapper.checkinByIdAndTenantWhenOwner(31L, 900L, 99L)).thenReturn(1);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setUploadTicket("UT-CHECKIN");
        request.setSessionId(checkinSession("session-checkin"));
        request.setChangeDescription("更新第 3 步");
        request.setNeedTraining(Boolean.TRUE);

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        org.mockito.Mockito.doReturn(true).when(permissionSupport).hasFilePermission(permissionFileInProject(40L,10L,901L),eq(99L),
                eq(DccFileCategoryPermissionActionEnum.UPLOAD));
        org.mockito.Mockito.doReturn(true).when(permissionSupport).hasFilePermission(permissionFileInProject(40L,10L,901L),eq(99L),
                eq(DccFileCategoryPermissionActionEnum.EDIT));
        DccControlledFileRespVO result = queryService.checkinControlledFile(99L, 900L, request);

        assertEquals("A/1-1", result.getVersionNo());
        assertEquals(DccControlledFileStatusEnum.WORKING.getStatus(), result.getStatus());
        assertEquals("REVISION",result.getChangeType());
        var sourceHistory=result.getVersionHistory().stream().filter(row->row.getId().equals(900L)).findFirst().orElseThrow();
        assertEquals("NEW",sourceHistory.getChangeType());assertEquals(active.getControlledTime(),sourceHistory.getControlledTime());
        ArgumentCaptor<DccControlledFileDO> inserted = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).insert(inserted.capture());
        assertEquals(900L, inserted.getValue().getPredecessorControlledFileId());
        verify(fileOwnerSelection).initializeCompiler(same(inserted.getValue()));
        assertEquals(99L, inserted.getValue().getRequesterId());
        assertEquals("REVISION", inserted.getValue().getChangeType());
        assertEquals(900L, inserted.getValue().getRevisionBaseActiveControlledFileId());
        assertEquals(Boolean.TRUE, inserted.getValue().getNeedTraining());
        assertEquals(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), inserted.getValue().getPreviousSourceSha256());
        assertEquals(cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"), inserted.getValue().getSourceSha256());
        assertEquals(DccControlledFileStatusEnum.ACTIVE.getStatus(), active.getStatus());
        verify(relatedFileService).inheritRelatedFiles(900L, 901L);
        verify(controlledFileMasterMapper, never()).updateById(any(DccControlledFileMasterDO.class));
        verify(uploadTicketService).markBound(new DccUploadTicketMarkBoundCommand(
                "UT-CHECKIN", 99L, 10L, checkinSession("session-checkin"), "SOURCE", 901L));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"REJECTED", "PENDING_APPLICANT_REWORK"})
    void rejectedOrReturnedCheckinRequiresAFreshSourceTicket(String status) {
        DccControlledFileDO base = lifecycleFile(900L, "A/1", status);
        if ("REJECTED".equals(status)) {
            base.setChangeType("REVISION");
            preparedFixture.bindDeclaredProcess(base);
        }
        grantFixtureEditor(base, 99L);
        when(controlledFileMapper.selectById(900L)).thenReturn(base);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(900L).actorId(99L).status("ACTIVE").build());
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setChangeDescription("按驳回意见重新上传");
        request.setRemark("只改备注不可继续");
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                CONTROLLED_FILE_CHECKIN_REQUEST_INVALID);
        verify(uploadTicketService, never()).resolveForBinding(any());
        verify(sourceOwnershipService, never()).prepareSubmissionSource(any(), anyBoolean());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @Test
    void majorCheckinCannotUseMetadataOnlyContent() {
        DccControlledFileDO base = lifecycleFile(900L, "A/1", "ACTIVE");
        grantFixtureEditor(base, 99L);
        when(controlledFileMapper.selectById(900L)).thenReturn(base);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(900L).actorId(99L).status("ACTIVE").build());
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setVersionChangeType("MAJOR");
        request.setChangeDescription("大版本变更");
        request.setRemark("没有新正文");
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                CONTROLLED_FILE_CHECKIN_REQUEST_INVALID);
        verify(uploadTicketService, never()).resolveForBinding(any());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ACTIVE", "WORKING"})
    void checkinDrawingSourceWithoutExtraPdfCreatesVersionWithoutCopyingOldPdf(String status) {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        controlledFileMapper.selectById(900L).setStatus(status);
        if ("ACTIVE".equals(status)) {
            var active = controlledFileMapper.selectById(900L);
            active.setControlledTime(LocalDateTime.of(2026, 10, 1, 10, 0));
            active.setActivatedTime(LocalDateTime.of(2026, 10, 1, 10, 1));
            preparedFixture.bindDeclaredProcess(active);
        }
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));

        DccControlledFileRespVO result = queryService.checkinControlledFile(99L, 900L, request);

        assertEquals(901L, result.getId());
        ArgumentCaptor<DccControlledFileDO> inserted = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).insert(inserted.capture());
        assertEquals(101L, inserted.getValue().getSourceFileId());
        assertNull(inserted.getValue().getDrawingPdfFileId());
        verify(sourceOwnershipService, never()).createVerifiedCopy(700L);
        verify(uploadTicketService).markBound(new DccUploadTicketMarkBoundCommand(
                "UT-DRAWING", 99L, 10L, checkinSession("drawing-checkin"), "SOURCE", 901L));
        verify(uploadTicketService, never()).resolveForBinding(argThat(command ->
                "DRAWING_PDF".equals(command.purpose())));
    }

    @Test
    void checkinByCheckoutActor_withoutCategoryUploadPermission_isDeniedBeforeNewIteration() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.UPLOAD, false, 900L);
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setUploadTicket("UT-CHECKIN");
        request.setSessionId(checkinSession("session-checkin"));
        request.setChangeDescription("查询权限不能检入");

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                DCC_PROJECT_ACCESS_DENIED);

        verify(projectAccessService).assertProjectEditorOrOwner(99L, 300L);
        verify(checkoutMapper, never()).selectActiveByMasterId(anyLong(), anyLong());
        verify(uploadTicketService, never()).resolveForBinding(any(DccUploadTicketResolveCommand.class));
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(controlledFileMapper, never()).checkinByIdAndTenantWhenOwner(anyLong(), anyLong(), anyLong());
    }

    @Test
    void checkinMustUseLockedCurrentStatusBeforePreparingNewContent() {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        DccControlledFileDO current = lifecycleFile(900L, "A/1", "PENDING_MATRIX_REVIEW");
        when(controlledFileMasterMapper.selectByIdForUpdate(700L))
                .thenReturn(DccControlledFileMasterDO.builder().id(700L).tenantId(31L).build());
        org.mockito.Mockito.doReturn(current).when(controlledFileMapper).selectByIdAndTenantForUpdate(31L, 900L);
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request), CONTROLLED_FILE_CHECKIN_NOT_ALLOWED);
        verify(controlledFileMapper).selectByIdAndTenantForUpdate(31L, 900L);
        verify(uploadTicketService, never()).resolveForBinding(any());
        verify(sourceOwnershipService, never()).prepareSubmissionSource(any(), anyBoolean());
    }

    private DccControlledFileCheckinReqVO prepareDrawingCheckin() {
        DccControlledFileDO base = lifecycleFile(900L, "A/1", "WORKING");
        base.setSourceFileId(100L);
        grantFixtureEditor(base, 99L);
        base.setSourceOriginalFileName("current-drawing.dwg");
        base.setDrawingPdfFileId(700L);
        base.setSourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        when(controlledFileMapper.selectById(900L)).thenReturn(base);
        when(fileMapper.selectById(100L)).thenReturn(FileDO.builder()
                .id(100L).name("current-drawing.dwg").type("application/acad").build());
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(900L).actorId(99L)
                .status("ACTIVE").baseSourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha")).build());
        when(uploadTicketService.resolveForBinding(new DccUploadTicketResolveCommand(
                "UT-DRAWING", 99L, 10L, checkinSession("drawing-checkin"), "SOURCE")))
                .thenReturn(new DccUploadTicketBoundFile("UT-DRAWING", 101L, "current-drawing.dwg", "application/acad", 10L));
        when(sourceOwnershipService.prepareSubmissionSource(101L, false))
                .thenReturn(new DccControlledFilePreparedSource(101L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"), false));
        when(fileMapper.selectById(101L)).thenReturn(FileDO.builder()
                .id(101L).name("current-drawing.dwg").type("application/acad").build());
        lenient().when(sourceOwnershipService.inspectSource(700L))
                .thenReturn(new DccControlledFilePreparedSource(700L, 700L, "old-pdf-sha", false));
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(base));
        when(controlledFileMapper.insert(any(DccControlledFileDO.class))).thenAnswer(invocation -> {
            invocation.<DccControlledFileDO>getArgument(0).setId(901L);
            return 1;
        });

        when(controlledFileMapper.checkinByIdAndTenantWhenOwner(31L, 900L, 99L)).thenReturn(1);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setUploadTicket("UT-DRAWING");
        request.setSessionId(checkinSession("drawing-checkin"));
        request.setChangeDescription("修改CAD正文");
        request.setNeedTraining(false);
        return request;
    }

    @Test
    void checkinDrawingReplacesAndBindsCompanionPdf() throws Exception {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setDrawingPdfUploadTicket("UT-DRAWING-PDF");
        stubDrawingCheckinPdf("%PDF-1.7 corrected drawing".getBytes(StandardCharsets.US_ASCII));

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        DccControlledFileRespVO result = queryService.checkinControlledFile(99L, 900L, request);

        assertEquals("A/1-1", result.getVersionNo());
        ArgumentCaptor<DccControlledFileDO> inserted = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).insert(inserted.capture());
        assertEquals(201L, inserted.getValue().getDrawingPdfFileId());
        assertEquals(101L, inserted.getValue().getSourceFileId());
        verify(uploadTicketService).markBound(new DccUploadTicketMarkBoundCommand(
                "UT-DRAWING-PDF", 99L, 10L, checkinSession("drawing-checkin"), "DRAWING_PDF", 901L));
    }

    @Test
    void checkinChangedDrawingPdfCreatesVersionWhenCadIsUnchanged() throws Exception {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setDrawingPdfUploadTicket("UT-DRAWING-PDF");
        stubDrawingCheckinPdf("%PDF-1.7 changed companion".getBytes(StandardCharsets.US_ASCII));
        when(sourceOwnershipService.prepareSubmissionSource(101L, false))
                .thenReturn(new DccControlledFilePreparedSource(101L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), false));


        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        DccControlledFileRespVO result = queryService.checkinControlledFile(99L, 900L, request);

        assertEquals(901L, result.getId());
        verify(controlledFileMapper).insert(any(DccControlledFileDO.class));
    }

    @Test
    void checkinDrawingAllowsUnchangedContentWithRequiredDescriptionAndRemark() throws Exception {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        controlledFileMapper.selectById(900L).setRemark(request.getRemark());
        request.setDrawingPdfUploadTicket("UT-DRAWING-PDF");
        stubDrawingCheckinPdf("%PDF-1.7 unchanged companion".getBytes(StandardCharsets.US_ASCII));
        when(sourceOwnershipService.prepareSubmissionSource(101L, false))
                .thenReturn(new DccControlledFilePreparedSource(101L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), false));
        when(sourceOwnershipService.inspectSource(201L))
                .thenReturn(new DccControlledFilePreparedSource(201L, 201L, "old-pdf-sha", false));

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        assertEquals(901L, queryService.checkinControlledFile(99L, 900L, request).getId());
        verify(controlledFileMapper).insert(any(DccControlledFileDO.class));
    }

    @Test
    void checkinDrawingRejectsInvalidPdfBeforeCreatingVersion() throws Exception {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setDrawingPdfUploadTicket("UT-DRAWING-PDF");
        stubDrawingCheckinPdf("not a PDF".getBytes(StandardCharsets.US_ASCII));
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_DRAWING_PDF_FILE_INVALID);
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(uploadTicketService, never()).markBound(any());
    }

    private void stubDrawingCheckinPdf(byte[] content) throws Exception {
        when(uploadTicketService.resolveForBinding(new DccUploadTicketResolveCommand(
                "UT-DRAWING-PDF", 99L, 10L, checkinSession("drawing-checkin"), "DRAWING_PDF")))
                .thenReturn(new DccUploadTicketBoundFile("UT-DRAWING-PDF", 201L, "corrected.pdf", "application/pdf",
                        (long) content.length));
        when(fileMapper.selectById(201L)).thenReturn(FileDO.builder().id(201L).configId(1L)
                .name("corrected.pdf").type("application/pdf").path("dcc/corrected.pdf").build());
        when(fileService.getFileContent(1L, "dcc/corrected.pdf")).thenReturn(content);
        when(sourceOwnershipService.inspectSource(201L))
                .thenReturn(new DccControlledFilePreparedSource(201L, 201L, "new-pdf-sha", false));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void metadataOnlyDrawingCheckinCopiesCompanionToKeepPreviewOwnershipUnambiguous(boolean sameRemark) {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setUploadTicket(null);
        request.setRemark("修正图纸备注");
        if (sameRemark) controlledFileMapper.selectById(900L).setRemark(request.getRemark());
        when(sourceOwnershipService.prepareSubmissionSource(100L, false))
                .thenReturn(new DccControlledFilePreparedSource(101L, 100L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), true));
        when(sourceOwnershipService.createVerifiedCopy(700L))
                .thenReturn(new DccControlledFilePreparedSource(201L, 700L, "pdf-sha", true));
        when(fileMapper.selectById(201L)).thenReturn(FileDO.builder()
                .id(201L).name("same-content.pdf").type("application/pdf").build());


        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        assertEquals(901L, queryService.checkinControlledFile(99L, 900L, request).getId());

        ArgumentCaptor<DccControlledFileDO> inserted = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).insert(inserted.capture());
        assertEquals(201L, inserted.getValue().getDrawingPdfFileId());
        assertEquals(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), inserted.getValue().getSourceSha256());
        assertEquals("NEW", inserted.getValue().getChangeType());
        verify(sourceOwnershipService).createVerifiedCopy(700L);
    }

    @Test
    void metadataOnlyDrawingCopyFailureCleansPreparedSourceAndKeepsCheckout() {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setUploadTicket(null);
        request.setRemark("修正图纸备注");
        DccControlledFilePreparedSource prepared = new DccControlledFilePreparedSource(101L, 100L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), true);
        when(sourceOwnershipService.prepareSubmissionSource(100L, false)).thenReturn(prepared);
        IllegalStateException failure = new IllegalStateException("PDF copy failed");
        when(sourceOwnershipService.createVerifiedCopy(700L)).thenThrow(failure);

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertEquals(failure, assertThrows(IllegalStateException.class,
                () -> queryService.checkinControlledFile(99L, 900L, request)));
        verify(sourceOwnershipService).cleanupPreparedSource(prepared);
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(checkoutMapper, never()).markCheckedIn(anyLong(), anyLong(), anyLong(), any(),
                anyLong(), anyLong(), anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void majorDrawingIntentIsRejectedAtCheckinBeforeSource() {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setVersionChangeType("MAJOR");
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request), CONTROLLED_FILE_CHECKIN_REQUEST_INVALID);
        verify(sourceOwnershipService, never()).prepareSubmissionSource(anyLong(), anyBoolean());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @Test
    void projectOwnerCannotBypassSeparateFormalRevisionIntent() {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setVersionChangeType("MAJOR");
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request), CONTROLLED_FILE_CHECKIN_REQUEST_INVALID);
        verify(sourceOwnershipService, never()).prepareSubmissionSource(anyLong(), anyBoolean());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings = {"  "})
    void blankDescriptionCannotCheckinWithRemark(String description) {
        var request = prepareDrawingCheckin();
        request.setChangeDescription(description);
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                CONTROLLED_FILE_CHECKIN_REQUEST_INVALID);
        verify(sourceOwnershipService, never()).prepareSubmissionSource(anyLong(), anyBoolean());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    private static String checkinSession(String rawSession) {
        return DccSourceUploadSession.scope(DccSourceUploadSession.checkinPrefix(900L), rawSession);
    }

    @Test
    void majorCheckinIsInvalidBeforeReadingOrCopyingNewContent() {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        ReflectionTestUtils.setField(request, "versionChangeType", "MAJOR");
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request), CONTROLLED_FILE_CHECKIN_REQUEST_INVALID);
        verify(projectAccessService).assertProjectEditorOrOwner(99L, 300L);
        verify(uploadTicketService, never()).resolveForBinding(any());
        verify(sourceOwnershipService, never()).prepareSubmissionSource(any(), anyBoolean());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"same-pdf", "different-pdf"})
    void metadataOnlyDrawingReplayVerifiesIsolatedCompanionContent(String copiedHash) {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setUploadTicket(null);
        request.setRemark("updated remark");
        DccControlledFileDO existing = lifecycleFile(901L, "A/1-1", "WORKING");
        existing.setPredecessorControlledFileId(900L);
        existing.setPreviousSourceSha256(controlledFileMapper.selectById(900L).getSourceSha256());
        existing.setSourceFileId(101L);
        existing.setDrawingPdfFileId(201L);
        existing.setChangeDescription(request.getChangeDescription());
        existing.setRemark(request.getRemark());
        when(controlledFileMapper.selectById(901L)).thenReturn(existing);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(null);
        when(checkoutMapper.selectLatestByBaseIterationId(31L, 900L)).thenReturn(DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(900L).actorId(99L).status("CHECKED_IN")
                .checkinIterationId(901L).build());
        when(sourceOwnershipService.inspectSource(700L)).thenReturn(new DccControlledFilePreparedSource(700L, 700L, "same-pdf", false));
        when(sourceOwnershipService.inspectSource(201L)).thenReturn(new DccControlledFilePreparedSource(201L, 201L, copiedHash, false));
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        if ("same-pdf".equals(copiedHash)) {
            assertEquals(901L, queryService.checkinControlledFile(99L, 900L, request).getId());
        } else {
            assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request), CONTROLLED_FILE_NOT_CHECKED_OUT);
        }
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(uploadTicketService, never()).markBound(any());
        verify(sourceOwnershipService, never()).createVerifiedCopy(any());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs = {201L, 202L})
    void drawingCheckinReplayRequiresTheSameBoundCompanion(long boundPdfId) {
        DccControlledFileCheckinReqVO request = prepareDrawingCheckin();
        request.setDrawingPdfUploadTicket("UT-DRAWING-PDF");
        DccControlledFileDO existing = lifecycleFile(901L, "A/1-1", "WORKING");
        existing.setPredecessorControlledFileId(900L);
        existing.setPreviousSourceSha256(controlledFileMapper.selectById(900L).getSourceSha256());
        existing.setSourceFileId(101L);
        existing.setDrawingPdfFileId(201L);
        existing.setChangeDescription("修改CAD正文");
        existing.setRemark(request.getRemark());
        when(controlledFileMapper.selectById(901L)).thenReturn(existing);
        when(fileMapper.selectById(201L)).thenReturn(FileDO.builder()
                .id(201L).name("corrected.pdf").type("application/pdf").build());
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(null);
        when(checkoutMapper.selectLatestByBaseIterationId(31L, 900L)).thenReturn(DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(900L).actorId(99L).status("CHECKED_IN")
                .checkinUploadTicket("UT-DRAWING").checkinIterationId(901L).build());
        when(uploadTicketService.resolveBoundFile(new DccUploadTicketResolveCommand(
                "UT-DRAWING-PDF", 99L, 10L, checkinSession("drawing-checkin"), "DRAWING_PDF"), 901L))
                .thenReturn(new DccUploadTicketBoundFile("UT-DRAWING-PDF", boundPdfId, "corrected.pdf", "application/pdf", 20L));
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        if (boundPdfId == 201L) {
            assertEquals(901L, queryService.checkinControlledFile(99L, 900L, request).getId());
        } else {
            assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                    CONTROLLED_FILE_NOT_CHECKED_OUT);
        }
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(uploadTicketService, never()).markBound(any());
    }

    @Test
    void checkinReplayRequiresSameBaseIterationBeforeReturningExistingResult() {
        DccControlledFileDO requestedBase = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(requestedBase, 99L);
        requestedBase.setRemark("原备注");
        DccControlledFileDO existing = lifecycleFile(901L, "A/1-1", DccControlledFileStatusEnum.WORKING.getStatus());
        existing.setPredecessorControlledFileId(899L);
        existing.setChangeDescription("更新原因");
        existing.setRemark("新备注");
        DccControlledFileCheckoutDO latest = DccControlledFileCheckoutDO.builder()
                .id(1001L)
                .masterId(700L)
                .baseIterationId(899L)
                .actorId(99L)
                .status("CHECKED_IN")
                .checkinUploadTicket(null)
                .checkinIterationId(901L)
                .build();
        when(controlledFileMapper.selectById(900L)).thenReturn(requestedBase);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(null);
        when(checkoutMapper.selectLatestByBaseIterationId(31L, 900L)).thenReturn(latest);
        when(controlledFileMapper.selectById(901L)).thenReturn(existing);
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setChangeDescription(" 更新原因 ");
        request.setRemark(" 新备注 ");

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                CONTROLLED_FILE_NOT_CHECKED_OUT);

        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @Test
    void checkinReplayReturnsExistingOnlyForSameActorBaseTicketAndNormalizedPayload() {
        DccControlledFileDO requestedBase = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(requestedBase, 99L);
        requestedBase.setRemark("原备注");
        DccControlledFileDO existing = lifecycleFile(901L, "A/1-1", DccControlledFileStatusEnum.WORKING.getStatus());
        existing.setPredecessorControlledFileId(900L);
        existing.setChangeDescription("更新原因");
        existing.setPreviousSourceSha256(requestedBase.getSourceSha256());
        existing.setChangeType("REVISION");existing.setRevisionBaseActiveControlledFileId(requestedBase.getId());
        existing.setPreparedProcessDefinitionId(preparedFixture.definitionId(existing));
        existing.setPreparedDefinitionDigest(preparedFixture.definitionDigest(existing));
        existing.setRemark("新备注");
        DccControlledFileCheckoutDO latest = DccControlledFileCheckoutDO.builder()
                .id(1001L)
                .masterId(700L)
                .baseIterationId(900L)
                .actorId(99L)
                .status("CHECKED_IN")
                .checkinUploadTicket("UT-CHECKIN")
                .checkinIterationId(901L)
                .build();
        when(controlledFileMapper.selectById(900L)).thenReturn(requestedBase);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(null);
        when(checkoutMapper.selectLatestByBaseIterationId(31L, 900L)).thenReturn(latest);
        when(controlledFileMapper.selectById(901L)).thenReturn(existing);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setUploadTicket(" UT-CHECKIN ");
        request.setNeedTraining(false);
        request.setChangeDescription(" 更新原因 ");
        request.setRemark(" 新备注 ");

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        DccControlledFileRespVO result = queryService.checkinControlledFile(99L, 900L, request);

        assertEquals(901L, result.getId());
        assertEquals("A/1-1", result.getVersionNo());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @Test
    void checkinReplayRejectsDifferentNeedTrainingValue() {
        DccControlledFileDO requestedBase = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(requestedBase, 99L);
        requestedBase.setRemark("原备注");
        requestedBase.setNeedTraining(Boolean.FALSE);
        DccControlledFileDO existing = lifecycleFile(901L, "A/1-1", DccControlledFileStatusEnum.WORKING.getStatus());
        existing.setPredecessorControlledFileId(900L);
        existing.setChangeDescription("更新原因");
        existing.setRemark("新备注");
        existing.setNeedTraining(Boolean.FALSE);
        DccControlledFileCheckoutDO latest = DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(900L).actorId(99L)
                .status("CHECKED_IN").checkinUploadTicket("UT-CHECKIN").checkinIterationId(901L).build();
        when(controlledFileMapper.selectById(900L)).thenReturn(requestedBase);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(null);
        when(checkoutMapper.selectLatestByBaseIterationId(31L, 900L)).thenReturn(latest);
        when(controlledFileMapper.selectById(901L)).thenReturn(existing);
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setUploadTicket("UT-CHECKIN");
        request.setChangeDescription(" 更新原因 ");
        request.setRemark(" 新备注 ");
        request.setNeedTraining(Boolean.TRUE);

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                CONTROLLED_FILE_NOT_CHECKED_OUT);
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @Test
    void checkinReplayRejectsDifferentActorEvenWhenUploadTicketIsEmpty() {
        DccControlledFileDO requestedBase = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(requestedBase, 99L);
        requestedBase.setRequesterId(88L);
        DccControlledFileCheckoutDO latest = DccControlledFileCheckoutDO.builder()
                .id(1001L)
                .masterId(700L)
                .baseIterationId(900L)
                .actorId(99L)
                .status("CHECKED_IN")
                .checkinUploadTicket(null)
                .checkinIterationId(901L)
                .build();
        when(controlledFileMapper.selectById(900L)).thenReturn(requestedBase);
        stubFilePermission(10L, 88L, DccFileCategoryPermissionActionEnum.UPLOAD, true, 900L);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(null);
        when(checkoutMapper.selectLatestByBaseIterationId(31L, 900L)).thenReturn(latest);
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setChangeDescription("更新原因");
        request.setRemark("新备注");

        assertServiceException(() -> queryService.checkinControlledFile(88L, 900L, request),
                CONTROLLED_FILE_NOT_CHECKED_OUT);

        verify(controlledFileMapper, never()).selectById(901L);
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @Test
    void checkinReplayRejectsDifferentNormalizedPayloadWhenUploadTicketIsEmpty() {
        DccControlledFileDO requestedBase = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(requestedBase, 99L);
        requestedBase.setRemark("原备注");
        DccControlledFileDO existing = lifecycleFile(901L, "A/1-1", DccControlledFileStatusEnum.WORKING.getStatus());
        existing.setPredecessorControlledFileId(900L);
        existing.setChangeDescription("更新原因");
        existing.setRemark("原备注");
        DccControlledFileCheckoutDO latest = DccControlledFileCheckoutDO.builder()
                .id(1001L)
                .masterId(700L)
                .baseIterationId(900L)
                .actorId(99L)
                .status("CHECKED_IN")
                .checkinUploadTicket(null)
                .checkinIterationId(901L)
                .build();
        when(controlledFileMapper.selectById(900L)).thenReturn(requestedBase);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(null);
        when(checkoutMapper.selectLatestByBaseIterationId(31L, 900L)).thenReturn(latest);
        when(controlledFileMapper.selectById(901L)).thenReturn(existing);
        DccControlledFileCheckinReqVO request = a21ExplicitCheckinRequest();
        request.setChangeDescription("不同更新原因");
        request.setRemark("新备注");

        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request),
                CONTROLLED_FILE_NOT_CHECKED_OUT);

        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
    }

    @Test
    void cancelCheckoutByOwnerRecordsReasonReleasesLockAndDoesNotCreateIteration() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(active, 99L);
        active.setCheckedOutBy(99L);
        DccControlledFileCheckoutDO checkout = DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(900L).actorId(99L).status("ACTIVE").build();
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(checkout);
        when(checkoutMapper.markCancelled(31L, 1001L, 99L, "不再修改")).thenAnswer(i -> {
            checkoutMapper.selectActiveByMasterId(31L,700L).setStatus("CANCELLED"); return 1;
        });
        when(controlledFileMapper.cancelCheckoutByIdAndTenantWhenOwner(31L, 900L, 99L)).thenReturn(1);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        DccControlledFileCancelCheckoutReqVO request = new DccControlledFileCancelCheckoutReqVO();
        request.setReason("不再修改");

        DccControlledFileRespVO result = queryService.cancelCheckoutControlledFile(99L, 900L, request);

        assertFalse(Boolean.TRUE.equals(result.getCheckedOut()));
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(checkoutMapper).markCancelled(31L, 1001L, 99L, "不再修改");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"PARTIAL,A/2,A/1", "PARTIAL,B/1,A/9", "REPLACEMENT,B/1,A/3"})
    void detailAndHistoryProjectActualRevisionFacts(String intent, String target, String source) {
        var file = lifecycleFile(900L, target, "ACTIVE");
        file.setRevisionChangeType(intent); file.setRevisionSourceControlledFileId(899L);
        file.setRevisionSourceVersionNo(source); file.setSelectedIterationControlledFileId(898L);
        file.setSelectedIterationVersionNo(source+"-1"); file.setChangeDescription("actual intention");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var response = queryService.getControlledFile(99L,900L);
        assertEquals(intent,response.getRevisionChangeType()); assertEquals(source,response.getRevisionSourceVersionNo());
        var history=response.getVersionHistory().get(0);
        assertEquals(intent,history.getRevisionChangeType()); assertEquals(source,history.getRevisionSourceVersionNo());
        assertEquals(source+"-1",history.getSelectedIterationVersionNo());
    }
    @Test void detailAndHistoryDisplayRealCheckoutActor() {
        var file=lifecycleFile(900L,"A/1","ACTIVE"); file.setCheckedOutBy(88L);
        file.setCheckedOutReason("甲编辑正文"); file.setCheckedOutTime(LocalDateTime.of(2026,9,30,12,0));
        var actor=new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO(); actor.setId(88L); actor.setNickname("甲");
        when(adminUserApi.getUser(88L)).thenReturn(actor);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var lock=DccControlledFileCheckoutDO.builder().id(1001L).masterId(700L).baseIterationId(900L).actorId(88L).status("ACTIVE").reason(file.getCheckedOutReason()).build();
        lock.setCreateTime(file.getCheckedOutTime()); lock.setTenantId(31L);
        when(checkoutMapper.selectActiveByMasterIdForRead(31L,700L)).thenReturn(lock);
        var response=queryService.getControlledFile(99L,900L);
        assertEquals(88L,response.getCheckedOutBy()); assertEquals("甲",response.getCheckedOutByName());
        assertEquals("甲",response.getVersionHistory().get(0).getCheckedOutByName());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"CHECKOUT", "CHECKIN", "CANCEL"})
    void lifecycleWritesCannotBypassAssignedScopeForRequesterOrDirectoryManager(String action) {
        var file = lifecycleFile(900L, "A/1", "ACTIVE");
        var checkout = DccControlledFileCheckoutDO.builder().id(1001L).masterId(700L)
                .baseIterationId(900L).actorId(99L).status("ACTIVE").baseSourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha")).build();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(permissionApi.hasAnyPermissions(99L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(eq(99L), any(LocalDateTime.class)))
                .thenReturn(List.of(901L));
        lenient().when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        lenient().when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        lenient().when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        lenient().when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn("CHECKOUT".equals(action) ? null : checkout);
        lenient().when(sourceOwnershipMapper.selectByControlledFileId(31L, 900L))
                .thenReturn(DccControlledFileSourceOwnershipDO.builder().sourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha")).build());
        lenient().when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(i -> {
            var lock = i.<DccControlledFileCheckoutDO>getArgument(0);
            lock.setId(1002L); lock.setCreateTime(LocalDateTime.of(2026, 10, 1, 12, 0));
            lenient().when(checkoutMapper.selectActiveByMasterIdForRead(31L, 700L)).thenReturn(lock);
            return 1;
        });
        lenient().when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(eq(31L), eq(900L), eq(99L), anyString())).thenReturn(1);
        lenient().when(sourceOwnershipService.prepareSubmissionSource(100L, false))
                .thenReturn(new DccControlledFilePreparedSource(101L, 100L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), true));
        lenient().when(controlledFileMapper.insert(any(DccControlledFileDO.class))).thenAnswer(i -> {
            i.<DccControlledFileDO>getArgument(0).setId(902L); return 1;
        });

        lenient().when(controlledFileMapper.checkinByIdAndTenantWhenOwner(31L, 900L, 99L)).thenReturn(1);
        lenient().when(checkoutMapper.markCancelled(31L, 1001L, 99L, "cancel outside scope")).thenAnswer(i -> {
            checkout.setStatus("CANCELLED"); return 1;
        });
        lenient().when(controlledFileMapper.cancelCheckoutByIdAndTenantWhenOwner(31L, 900L, 99L)).thenReturn(1);
        if ("CHECKOUT".equals(action)) {
            var request = new DccControlledFileCheckoutReqVO(); request.setReason("outside scope");
            assertServiceException(() -> queryService.checkoutControlledFile(99L, 900L, request), CONTROLLED_FILE_ACCESS_DENIED);
        } else if ("CHECKIN".equals(action)) {
            var request = a21ExplicitCheckinRequest(); request.setRemark("actual metadata edit");
            request.setChangeDescription("outside scope");
            assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request), CONTROLLED_FILE_ACCESS_DENIED);
        } else {
            var request = new DccControlledFileCancelCheckoutReqVO(); request.setReason("cancel outside scope");
            assertServiceException(() -> queryService.cancelCheckoutControlledFile(99L, 900L, request), CONTROLLED_FILE_ACCESS_DENIED);
        }
        org.mockito.Mockito.verify(nameClaimService,never()).claimExistingVersion(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        verify(nameClaimService,never()).claimIdentity(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        verify(sourceOwnershipService, never()).prepareSubmissionSource(anyLong(), anyBoolean());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
        verify(checkoutMapper, never()).markCancelled(anyLong(), anyLong(), anyLong(), anyString());
        verify(checkoutMapper, never()).markCheckedIn(anyLong(), anyLong(), anyLong(), any(), anyLong(), anyLong(), anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test void g07_revisionOptionsRetainExactWorkingCreationFacts() {
        var baseline=prepareRevisionOptions("A/1");
        var first=lifecycleFile(71101L,"A/1-1","WORKING"); first.setRevisionBaseActiveControlledFileId(900L);
        var second=lifecycleFile(71102L,"A/1-2","WORKING"); second.setRevisionBaseActiveControlledFileId(900L);
        var created=LocalDateTime.of(2026,10,15,10,12,13);
        first.setCreateTime(created); first.setChangeDescription("本次修改图纸正文");
        second.setCreateTime(null); second.setChangeDescription(null);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline,first,second));
        var result=queryService.getRevisionOptions(99L,900L);
        assertEquals(List.of(71102L,71101L),result.iterations().stream().map(DccControlledFileRevisionOptions.Iteration::id).toList());
        assertEquals(created,ReflectionTestUtils.invokeMethod(result.iterations().get(1),"createTime"));
        assertEquals("本次修改图纸正文",ReflectionTestUtils.invokeMethod(result.iterations().get(1),"changeDescription"));
        assertNull(ReflectionTestUtils.invokeMethod(result.iterations().get(0),"createTime"));
        assertNull(ReflectionTestUtils.invokeMethod(result.iterations().get(0),"changeDescription"));
        verifyNoRevisionPreparationWrites();
    }

    @Test void revisionOptionsUseLatestSourcePolicyAndActualPerIterationPermissions() {
        var baseline = prepareRevisionOptions("A/9");
        var earlier = lifecycleFile(901L, "A/9-1", "WORKING");
        grantFixtureEditor(baseline, 99L); earlier.setRevisionBaseActiveControlledFileId(900L);
        var otherUser = lifecycleFile(902L, "A/9-10", "WORKING"); otherUser.setRevisionBaseActiveControlledFileId(900L);
        otherUser.setRequesterId(88L);
        var staleOrigin = lifecycleFile(903L, "A/9-2", "WORKING"); staleOrigin.setRevisionBaseActiveControlledFileId(899L);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline, earlier, otherUser, staleOrigin));
        when(projectAccessService.hasProjectEditorOrOwner(99L, 300L)).thenReturn(true);
        var options = queryService.getRevisionOptions(99L, 900L);
        assertEquals(900L, options.controlledBaselineId());
        assertEquals("B/0", options.partialTarget().versionNo()); assertEquals("B/0", options.replacementTarget().versionNo());
        assertEquals(List.of(902L, 901L), options.iterations().stream().map(DccControlledFileRevisionOptions.Iteration::id).toList());
        assertTrue(options.iterations().get(0).canPartial()); assertTrue(options.iterations().get(0).canReplacement());
        assertTrue(options.iterations().get(1).canPartial()); assertTrue(options.iterations().get(1).canReplacement());
        assertFalse(options.iterations().get(0).canPreview());
        verify(controlledFileMapper, never()).selectListByMasterIdForUpdate(anyLong());
        verify(checkoutMapper, never()).selectActiveByMasterId(anyLong(), anyLong());
        verifyNoRevisionPreparationWrites();
    }
    @Test void revisionOptionsNeverFallBackFromLatestToExecutionOrAcrossTenant() {
        var baseline = prepareRevisionOptions("A/1");
        var master = controlledFileMasterMapper.selectById(700L);
        master.setCurrentActiveControlledFileId(900L); master.setLatestControlledFileId(901L);
        assertThrows(IllegalArgumentException.class, () -> queryService.getRevisionOptions(99L, 900L));
        master.setLatestControlledFileId(null);
        assertThrows(IllegalArgumentException.class, () -> queryService.getRevisionOptions(99L, 900L));
        master.setLatestControlledFileId(900L); baseline.setTenantId(32L);
        assertServiceException(() -> queryService.getRevisionOptions(99L, 900L), CONTROLLED_FILE_ACCESS_DENIED);
        verifyNoRevisionPreparationWrites();
    }
    @Test void revisionOptionsKeepCheckoutActorTimeAndBlockBothFormalActions() {
        var baseline = prepareRevisionOptions("A/1");
        var selected = lifecycleFile(901L, "A/1-1", "WORKING"); selected.setRevisionBaseActiveControlledFileId(900L);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline, selected));
        when(projectAccessService.hasProjectEditorOrOwner(99L, 300L)).thenReturn(true);
        var checkout = DccControlledFileCheckoutDO.builder().id(1001L).masterId(700L).baseIterationId(901L)
                .actorId(88L).status("ACTIVE").build(); checkout.setTenantId(31L);
        var time = LocalDateTime.of(2026, 10, 1, 16, 0); checkout.setCreateTime(time);
        when(checkoutMapper.selectActiveByMasterIdForRead(31L, 700L)).thenReturn(checkout);
        var actor = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO(); actor.setId(88L); actor.setNickname("甲");
        when(adminUserApi.getUser(88L)).thenReturn(actor);
        var options = queryService.getRevisionOptions(99L, 900L);
        assertEquals("CHECKED_OUT", options.lockedReason()); assertEquals(88L, options.checkedOutBy());
        assertEquals(time, options.checkedOutTime()); assertEquals("甲", options.checkedOutByName());
        assertFalse(options.iterations().get(0).canPartial()); assertFalse(options.iterations().get(0).canReplacement());
        verifyNoRevisionPreparationWrites();
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"Z/8,Z/9,AA/0", "Z/9,AA/0,AA/0", "AA/8,AA/9,AB/0", "AZ/9,BA/0,BA/0", "ZZ/9,AAA/0,AAA/0"})
    void revisionOptionsExposeConfirmedReplacementAfterZ(String from,String partial,String replacement) {
        var baseline = prepareRevisionOptions(from);
        var selected = lifecycleFile(901L, from+"-2", "WORKING");
        grantFixtureEditor(baseline, 99L); selected.setRevisionBaseActiveControlledFileId(900L);
        var later = lifecycleFile(902L, from+"-10", "WORKING"); later.setRevisionBaseActiveControlledFileId(900L);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline, selected,later));
        when(projectAccessService.hasProjectEditorOrOwner(99L, 300L)).thenReturn(true);
        var options = queryService.getRevisionOptions(99L, 900L);
        assertEquals(partial, options.partialTarget().versionNo()); assertTrue(options.iterations().get(0).canPartial());
        assertEquals(replacement, options.replacementTarget().versionNo()); assertNull(options.replacementTarget().unavailableReason());
        assertTrue(options.iterations().get(0).canReplacement());
        assertEquals(List.of(from+"-10",from+"-2"),options.iterations().stream().map(DccControlledFileRevisionOptions.Iteration::versionNo).toList());
        verifyNoRevisionPreparationWrites();
    }
    @Test void revisionOptionsRequireAllReferencesCancelledAndRecoverWhenLastReferenceIsRemoved() {
        var baseline = prepareRevisionOptions("A/1");
        var selected = lifecycleFile(901L, "A/1-1", "WORKING");
        grantFixtureEditor(baseline, 99L); selected.setRevisionBaseActiveControlledFileId(900L);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline, selected));
        when(projectAccessService.hasProjectEditorOrOwner(99L, 300L)).thenReturn(true);
        when(controlledFileMapper.countProjectReferences(31L, 700L)).thenReturn(2L, 1L, 0L);
        for (int remaining : List.of(2, 1)) {
            var options = queryService.getRevisionOptions(99L, 900L);
            assertEquals("REFERENCES_MUST_BE_CANCELLED", options.lockedReason(), "remaining references: " + remaining);
            assertFalse(options.iterations().get(0).canPartial());
            assertFalse(options.iterations().get(0).canReplacement());
        }
        var options = queryService.getRevisionOptions(99L, 900L);
        assertNull(options.lockedReason());
        assertTrue(options.iterations().get(0).canPartial());
        assertTrue(options.iterations().get(0).canReplacement());
        verifyNoRevisionPreparationWrites();
    }

    @Test void revisionOptionsKeepNameAndBodySeparateWithoutGrantingEditorOrOwner() {
        var baseline = prepareRevisionOptions("A/1");
        var selected = lifecycleFile(901L, "A/1-1", "WORKING"); selected.setRevisionBaseActiveControlledFileId(900L);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline, selected));
        var options = queryService.getRevisionOptions(99L, 900L);
        assertEquals(1, options.iterations().size());
        assertFalse(options.iterations().get(0).canPartial()); assertFalse(options.iterations().get(0).canReplacement());
        verifyNoRevisionPreparationWrites();
    }
    @Test void revisionOptionsUseHardAssignmentScopeBeforeAnyProjectPrivilege() {
        prepareRevisionOptions("A/1");
        when(permissionApi.hasAnyPermissions(99L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(eq(99L), any(LocalDateTime.class)))
                .thenReturn(List.of(901L));
        assertServiceException(() -> queryService.getRevisionOptions(99L, 900L), CONTROLLED_FILE_ACCESS_DENIED);
        org.mockito.Mockito.verifyNoInteractions(projectAccessService);
        verifyNoRevisionPreparationWrites();
    }
    @Test void revisionOptionsKeepOccupiedTargetAndInFlightFormalCandidateUnavailable() {
        var baseline = prepareRevisionOptions("A/1");
        var selected = lifecycleFile(901L, "A/1-1", "WORKING");
        grantFixtureEditor(baseline, 99L); selected.setRevisionBaseActiveControlledFileId(900L);
        var rejected = lifecycleFile(902L, "A/2", "REJECTED"); rejected.setRevisionChangeType("PARTIAL");
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline, selected, rejected));
        when(projectAccessService.hasProjectEditorOrOwner(99L, 300L)).thenReturn(true);
        var options = queryService.getRevisionOptions(99L, 900L);
        assertEquals("TARGET_ALREADY_ALLOCATED", options.partialTarget().unavailableReason());
        assertFalse(options.iterations().get(0).canPartial()); assertTrue(options.iterations().get(0).canReplacement());
        rejected.setStatus("WORKING");
        options = queryService.getRevisionOptions(99L, 900L);
        assertEquals("FORMAL_REVISION_IN_PROGRESS", options.lockedReason());
        assertFalse(options.iterations().get(0).canPartial()); assertFalse(options.iterations().get(0).canReplacement());
        verifyNoRevisionPreparationWrites();
    }
    @Test void revisionOptionsLongJsonUsesDecimalStringsWithoutStorageCapabilities() throws Exception {
        var options = new DccControlledFileRevisionOptions(9007199254740993L, "A/9", 9007199254740995L, "SOP.pdf",
                new DccControlledFileRevisionOptions.Target("B/1", null), new DccControlledFileRevisionOptions.Target("B/1", null),
                null, null, null, null, List.of(new DccControlledFileRevisionOptions.Iteration(9007199254740997L, "A/9-1", true, false, false, null, null)));
        var json = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(options);
        assertTrue(json.contains("\"controlledBaselineId\":\"9007199254740993\""));
        assertTrue(json.contains("\"id\":\"9007199254740997\""));
        assertFalse(json.contains("sourceFileId")); assertFalse(json.contains("sourceSha256"));
        assertFalse(json.contains("url"));
    }
    @Test void revisionOptionsUseEditPermissionForBothIntentsWithoutUploadGrant() {
        var baseline = prepareRevisionOptions("A/1");
        var selected = lifecycleFile(901L, "A/1-1", "WORKING");
        selected.setRevisionBaseActiveControlledFileId(900L); selected.setRequesterId(88L);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline, selected));
        when(projectAccessService.hasProjectEditorOrOwner(99L, 300L)).thenReturn(true);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.UPLOAD, false, 900L);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.EDIT, true, 900L);
        var allowed = queryService.getRevisionOptions(99L, 900L).iterations().get(0);
        assertTrue(allowed.canPartial()); assertTrue(allowed.canReplacement());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.EDIT, false, 900L);
        var denied = queryService.getRevisionOptions(99L, 900L).iterations().get(0);
        assertFalse(denied.canPartial()); assertFalse(denied.canReplacement());
        verifyNoRevisionPreparationWrites();
    }

    private DccControlledFileDO prepareRevisionOptions(String version) {
        var baseline = lifecycleFile(900L, version, "CONTROLLED_PENDING_EFFECTIVE");
        baseline.setControlledTime(LocalDateTime.of(2026, 10, 1, 10, 0));
        lenient().when(controlledFileMapper.selectById(900L)).thenReturn(baseline);
        var master = controlledFileMasterMapper.selectByIdForUpdate(700L);
        lenient().when(controlledFileMasterMapper.selectById(700L)).thenReturn(master);
        lenient().doReturn(null).when(checkoutMapper).selectActiveByMasterIdForRead(31L, 700L);
        return baseline;
    }
    private void verifyNoRevisionPreparationWrites() {
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
        org.mockito.Mockito.verify(nameClaimService,never()).claimExistingVersion(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        verify(nameClaimService,never()).claimIdentity(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());org.mockito.Mockito.verifyNoInteractions(sourceOwnershipService,relatedFileService);
    }

    @Test void authorizedViewReadsFrozenApplicationEvidenceWithoutEditorOrImpersonation() {
        var file=lifecycleFile(900L,"A/2","ACTIVE");file.setChangeType("REVISION");file.setRequesterId(88L);file.setProcessInstanceId("real-bpm");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(applicationEvidenceMapper.selectBoundRounds(31L,300L,"REVISION",900L,"real-bpm")).thenReturn(List.of(3));
        var snapshot=new cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectApplicationAttributesDO();
        snapshot.setTenantId(31L);snapshot.setProjectCodeId(300L);snapshot.setApplicationType("REVISION");snapshot.setApplicationId(900L);snapshot.setApplicationRound(3);snapshot.setSubmitted(true);
        snapshot.setDefaultSourceJson("{\"targetMarkets\":[\"CE\"],\"licenseHolder\":\"Y\",\"actualManufacturer\":\"N\",\"documentTransfer\":\"N\"}");
        snapshot.setActualAttributesJson("{\"targetMarkets\":[\"FDA\"],\"licenseHolder\":\"N\",\"actualManufacturer\":\"Y\",\"documentTransfer\":\"N\"}");
        when(applicationEvidenceMapper.selectSnapshot(31L,300L,"REVISION",900L,3)).thenReturn(snapshot);
        var signed=DccControlledFileSignatureDO.builder().id(401L).controlledFileId(900L).revisionId(900L).versionNo("A/2")
                .taskId("signed-task-401").signedAt(LocalDateTime.of(2026,10,1,10,0))
                .processInstanceId("real-bpm").fileNumberSnapshot("SOP-001").actionType("APPROVE").build();
        var old=DccControlledFileSignatureDO.builder().id(402L).controlledFileId(900L).revisionId(900L).versionNo("A/2")
                .processInstanceId("old-bpm").actionType("APPROVE").build();
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signed,old));
        g07DeclaredSignedTask("real-bpm", "signed-task-401");
        var relations=new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationRoundEvidence(31L,900L,700L,300L,"REVISION",3,
                "real-bpm",false,"本轮无关联节点记录",List.of(),List.of(),List.of(),"a".repeat(64));
        when(relationStageSnapshotService.readRoundEvidence(99L,900L,"REVISION","real-bpm")).thenReturn(relations);
        var result=queryService.getApplicationEvidence(99L,900L,"REVISION","real-bpm");
        assertTrue(result.recorded());assertEquals(3,result.attributeRound());
        assertEquals(List.of("FDA"),result.actualAttributes().targetMarkets());assertEquals(List.of("CE"),result.defaultSource().targetMarkets());
        assertEquals(900L,result.controlledFileId());assertEquals(1,result.signatures().size());
        assertEquals(401L,result.signatures().get(0).getId());assertEquals("real-bpm",result.signatures().get(0).getProcessInstanceId());
        assertSame(relations,result.relationEvidence());
        org.mockito.Mockito.verifyNoInteractions(projectAccessService);
    }
    @Test void actualTaskReadEvidenceDoesNotRequireApplicantOrProjectEditor() {
        var file=lifecycleFile(900L,"A/2","PENDING_MATRIX_REVIEW");file.setRequesterId(88L);file.setProcessInstanceId("task-bpm");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        var task=mock(Task.class);when(task.getTaskDefinitionKey()).thenReturn("MATRIX_REVIEW");when(task.getAssignee()).thenReturn("99");
        when(bpmTaskService.getRunningTaskListByProcessInstanceId("task-bpm",null,null)).thenReturn(List.of(task));
        when(applicationEvidenceMapper.selectBoundRounds(31L,300L,"REVISION",900L,"task-bpm")).thenReturn(List.of(4));
        var snapshot=new cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectApplicationAttributesDO();
        snapshot.setTenantId(31L);snapshot.setProjectCodeId(300L);snapshot.setApplicationId(900L);snapshot.setApplicationType("REVISION");snapshot.setApplicationRound(4);snapshot.setSubmitted(true);
        snapshot.setDefaultSourceJson("{\"targetMarkets\":[\"CE\"],\"licenseHolder\":\"Y\",\"actualManufacturer\":\"N\",\"documentTransfer\":\"N\"}");
        snapshot.setActualAttributesJson("{\"targetMarkets\":[\"FDA\"],\"licenseHolder\":\"N\",\"actualManufacturer\":\"Y\",\"documentTransfer\":\"N\"}");
        when(applicationEvidenceMapper.selectSnapshot(31L,300L,"REVISION",900L,4)).thenReturn(snapshot);
        var signed=DccControlledFileSignatureDO.builder().id(404L).controlledFileId(900L).revisionId(900L).versionNo("A/2")
                .taskId("signed-task-404").signedAt(LocalDateTime.of(2026,10,1,10,0))
                .processInstanceId("task-bpm").fileNumberSnapshot("SOP-001").actionType("APPROVE").build();
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signed));
        g07DeclaredSignedTask("task-bpm", "signed-task-404");
        var relations=new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationRoundEvidence(31L,900L,700L,300L,"REVISION",4,
                "task-bpm",false,"本轮无关联节点记录",List.of(),List.of(),List.of(),"b".repeat(64));
        when(relationStageSnapshotService.readRoundEvidence(99L,900L,"REVISION","task-bpm")).thenReturn(relations);
        var result=queryService.getApplicationEvidence(99L,900L,"REVISION","task-bpm");
        assertTrue(result.recorded());assertEquals(4,result.attributeRound());
        assertEquals(List.of("CE"),result.defaultSource().targetMarkets());assertEquals(List.of("FDA"),result.actualAttributes().targetMarkets());
        assertEquals(1,result.signatures().size());assertEquals("task-bpm",result.signatures().get(0).getProcessInstanceId());
        assertEquals(404L,result.signatures().get(0).getId());
        assertSame(relations,result.relationEvidence());
        org.mockito.Mockito.verifyNoInteractions(projectAccessService);
        verify(controlledFileMapper,never()).insert(any(DccControlledFileDO.class));
    }
    @Test void nameOnlyEvidenceAndWrongTenantAreDeniedBeforeMappingRead() {
        var file=lifecycleFile(900L,"A/2","ACTIVE");file.setRequesterId(88L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L,file)).thenReturn(false);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        assertServiceException(() -> queryService.getApplicationEvidence(99L,900L,"REVISION","round"),CONTROLLED_FILE_ACCESS_DENIED);
        file.setTenantId(32L);
        assertServiceException(() -> queryService.getApplicationEvidence(99L,900L,"REVISION","round"),CONTROLLED_FILE_ACCESS_DENIED);
        org.mockito.Mockito.verifyNoInteractions(applicationEvidenceMapper,projectAccessService);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"tenant","project","file","type","round"})
    void frozenEvidenceRejectsForeignSnapshotFactsInsteadOfReturningAnotherApplication(String invalid) {
        var file=lifecycleFile(900L,"A/2","ACTIVE");when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(applicationEvidenceMapper.selectBoundRounds(31L,300L,"REVISION",900L,"exact-bpm")).thenReturn(List.of(3));
        var snapshot=new cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectApplicationAttributesDO();
        snapshot.setTenantId(31L);snapshot.setProjectCodeId(300L);snapshot.setApplicationId(900L);snapshot.setApplicationType("REVISION");snapshot.setApplicationRound(3);snapshot.setSubmitted(true);
        switch(invalid) {
            case "tenant" -> snapshot.setTenantId(32L);
            case "project" -> snapshot.setProjectCodeId(301L);
            case "file" -> snapshot.setApplicationId(901L);
            case "type" -> snapshot.setApplicationType("UPLOAD");
            case "round" -> snapshot.setApplicationRound(4);
        }
        when(applicationEvidenceMapper.selectSnapshot(31L,300L,"REVISION",900L,3)).thenReturn(snapshot);
        assertThrows(IllegalStateException.class,() -> queryService.getApplicationEvidence(99L,900L,"REVISION","exact-bpm"));
        org.mockito.Mockito.verifyNoInteractions(projectAccessService);
    }
    @Test void missingHistoricalApplicationEvidenceIsExplicitAndNeverUsesTodayDefaults() {
        var file=lifecycleFile(900L,"A/1","ACTIVE");when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(applicationEvidenceMapper.selectBoundRounds(31L,300L,"UPLOAD",900L,"historic-bpm")).thenReturn(List.of());
        var result=queryService.getApplicationEvidence(99L,900L,"UPLOAD","historic-bpm");
        assertFalse(result.recorded());assertEquals("NOT_RECORDED",result.unavailableReason());
        assertNull(result.actualAttributes());assertNull(result.defaultSource());assertNull(result.attributeRound());
        verify(applicationEvidenceMapper,never()).selectSnapshot(anyLong(),anyLong(),anyString(),anyLong(),org.mockito.ArgumentMatchers.anyInt());
        org.mockito.Mockito.verifyNoInteractions(projectAccessService);
    }
    @Test void defaultBrowserUsesEffectiveCurrentInsteadOfFutureControlledOrHigherWorking() {
        var active = lifecycleFile(900L, "A/1", "ACTIVE");
        active.setControlledTime(LocalDateTime.of(2026,10,1,10,0));active.setActivatedTime(LocalDateTime.of(2026,10,1,10,1));
        var future = lifecycleFile(901L, "A/2", "CONTROLLED_PENDING_EFFECTIVE");
        future.setControlledTime(LocalDateTime.of(2026,10,1,10,0));
        var working = lifecycleFile(902L, "B/1-1", "WORKING");
        var master = controlledFileMasterMapper.selectByIdForUpdate(700L); master.setLatestControlledFileId(901L);
        lenient().when(controlledFileMasterMapper.selectById(700L)).thenReturn(master);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L))))
                .thenReturn(List.of(active, future, working));
        var request = new DccControlledFilePageReqVO(); request.setDirectoryId(20L); request.setLatestVersionOnly(true);
        var result = queryService.listControlledFileBrowserCandidates(99L, request);
        assertEquals(List.of(active), result);
        assertEquals(900L, master.getCurrentActiveControlledFileId());
        verify(controlledFileMapper, never()).selectListByMasterIdForUpdate(anyLong());
    }
    @Test void defaultBrowserCannotInventCurrentWhenPointerMissingOrFutureIdentityIsNotEffective() {
        var active = lifecycleFile(900L, "A/1", "ACTIVE"); active.setControlledTime(LocalDateTime.of(2026,10,1,10,0));
        var master = controlledFileMasterMapper.selectByIdForUpdate(700L);
        lenient().when(controlledFileMasterMapper.selectById(700L)).thenReturn(master);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L)))).thenReturn(List.of(active));
        var request = new DccControlledFilePageReqVO(); request.setDirectoryId(20L); request.setLatestVersionOnly(true);
        master.setCurrentActiveControlledFileId(null);
        assertTrue(queryService.listControlledFileBrowserCandidates(99L, request).isEmpty());
        master.setCurrentActiveControlledFileId(901L);
        assertTrue(queryService.listControlledFileBrowserCandidates(99L, request).isEmpty());
    }
    @Test void browserSummaryRequestDoesNotPrefilterOnlyActiveWhenShowingLatestControlled() {
        var future = lifecycleFile(901L, "A/2", "CONTROLLED_PENDING_EFFECTIVE");
        future.setControlledTime(LocalDateTime.of(2026,10,1,10,0));
        var master = controlledFileMasterMapper.selectByIdForUpdate(700L); master.setLatestControlledFileId(901L);
        lenient().when(controlledFileMasterMapper.selectById(700L)).thenReturn(master);
        stubStorageBrowserPage(List.of());
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(future));
        var request = new DccControlledFilePageReqVO(); request.setDirectoryId(20L); request.setLatestVersionOnly(true);
        var result = queryService.getControlledFileBrowserPage(99L, request);
        assertEquals(0L, result.getTotal());assertTrue(result.getList().isEmpty());
        var passed = ArgumentCaptor.forClass(DccControlledFilePageReqVO.class);
        verify(controlledFileMapper).buildBrowserSummaryQuery(passed.capture());
        assertFalse(Boolean.TRUE.equals(passed.getValue().getLatestVersionOnly()));
        assertTrue(request.getLatestVersionOnly());
    }
    @Test void latestBrowserPipelineSearchesActualSourceAfterAuthorizationAndAggregation() {
        var file = lifecycleFile(900L, "A/1", "ACTIVE");
        file.setControlledTime(LocalDateTime.of(2026,10,1,10,0));
        var master = controlledFileMasterMapper.selectByIdForUpdate(700L);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(master);
        file.setTitle("Template"); file.setFileName("Template"); file.setSourceOriginalFileName("SOP-Export.PDF");
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L))))
                .thenReturn(List.of(file));
        var request = new DccControlledFilePageReqVO(); request.setDirectoryId(20L);
        request.setLatestVersionOnly(true); request.setKeyword("export.pdf");
        var result = queryService.listControlledFileBrowserCandidates(99L, request);
        assertEquals(List.of(file), result);
        var passed = ArgumentCaptor.forClass(DccControlledFilePageReqVO.class);
        verify(controlledFileMapper).selectWorkflowList(passed.capture(), eq(Set.of(20L)));
        assertNull(passed.getValue().getKeyword());
        assertEquals("export.pdf", request.getKeyword());
    }
    @Test void recordedOriginalFilenameIsSearchableEvenWhenTemplateTitleHasNoMatch() {
        var file = lifecycleFile(900L, "A/1", "ACTIVE");
        file.setFileName("Template title"); file.setTitle("Template title"); file.setSourceOriginalFileName("SOP-Export.PDF");
        List<DccControlledFileDO> result = ReflectionTestUtils.invokeMethod(queryService, "filterByKeyword", List.of(file), "export.pdf");
        assertEquals(List.of(file), result);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"source.DB,Template.pdf,true", "source.PDF,Template.db,false"})
    void extensionFilterUsesRecordedSourceRatherThanTemplateOrPublishedFilename(String source, String template, boolean blocked) {
        var file = lifecycleFile(900L, "A/1", "ACTIVE"); file.setFileName(template); file.setTitle(template);
        file.setSourceOriginalFileName(source);
        Boolean result = ReflectionTestUtils.invokeMethod(queryService, "isBlacklistedBrowserExtension", file, List.of("*.db"));
        assertEquals(blocked, result);
    }
    @Test void rootRelationAdapterCannotBypassAssignedScopeForRequesterNameOrEdit() {
        var file=lifecycleFile(900L,"A/1","ACTIVE");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(permissionApi.hasAnyPermissions(99L,"dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(eq(99L),any(LocalDateTime.class))).thenReturn(List.of(901L));
        var access=new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationAccessPolicyImpl();
        ReflectionTestUtils.setField(access,"query",queryService);
        assertServiceException(() -> access.assertNameVisible(99L,900L),CONTROLLED_FILE_ACCESS_DENIED);
        assertServiceException(() -> access.assertCanEditRelations(99L,900L),CONTROLLED_FILE_ACCESS_DENIED);
        verify(projectAccessService,never()).assertProjectEditorOrOwner(anyLong(),anyLong());
    }
    @Test void rootRelationAdapterCanReadAssignedNameButDoesNotGrantBodyCapability() {
        var file=lifecycleFile(900L,"A/1","ACTIVE");file.setRequesterId(88L);file.setPublishedFileId(501L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(permissionApi.hasAnyPermissions(99L,"dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(eq(99L),any(LocalDateTime.class))).thenReturn(List.of(900L));
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L,file)).thenReturn(false);
        var access=new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationAccessPolicyImpl();
        ReflectionTestUtils.setField(access,"query",queryService);
        access.assertNameVisible(99L,900L);
        assertServiceException(() -> access.assertContentReadable(99L,900L),CONTROLLED_FILE_ACCESS_DENIED);
        assertTrue(queryService.canViewFileName(99L,file));
    }
    @Test void logicalCheckoutKeepsMasterMutexButOnlyExactVersionShowsCheckoutFacts() {
        var active=lifecycleFile(900L,"A/1","ACTIVE");
        var selected=lifecycleFile(901L,"A/1-1","WORKING");
        var timestamp=LocalDateTime.of(2026,10,1,10,12,30);
        var lock=DccControlledFileCheckoutDO.builder().id(1001L).masterId(700L).baseIterationId(901L)
                .actorId(88L).reason("甲编辑小版").status("ACTIVE").build();
        lock.setTenantId(31L); lock.setCreateTime(timestamp);
        when(checkoutMapper.selectActiveByMasterId(31L,700L)).thenReturn(lock);
        var actor=new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO(); actor.setId(88L); actor.setNickname("甲");
        when(adminUserApi.getUser(88L)).thenReturn(actor);
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active,selected));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var response=queryService.getControlledFile(99L,900L);
        assertTrue(response.getCheckedOut(), "Master edit mutex remains visible across versions");
        assertNull(response.getCheckedOutBy(), "A/1 must not borrow the working version's checkout actor");
        assertNull(response.getCheckedOutByName()); assertNull(response.getCheckedOutTime());
        assertNull(response.getCheckedOutReason());
        assertTrue(response.getVersionHistory().stream().allMatch(h -> Boolean.TRUE.equals(h.getCheckedOut())));
        var old = response.getVersionHistory().stream().filter(h -> h.getId().equals(900L)).findFirst().orElseThrow();
        assertNull(old.getCheckedOutBy()); assertNull(old.getCheckedOutByName());
        assertNull(old.getCheckedOutTime()); assertNull(old.getCheckedOutReason());
        var exact = response.getVersionHistory().stream().filter(h -> h.getId().equals(901L)).findFirst().orElseThrow();
        assertEquals(88L, exact.getCheckedOutBy()); assertEquals("甲", exact.getCheckedOutByName());
        assertEquals(timestamp, exact.getCheckedOutTime()); assertEquals("甲编辑小版", exact.getCheckedOutReason());
        verify(checkoutMapper, never()).markCancelled(anyLong(), anyLong(), anyLong(), anyString());
        verify(checkoutMapper, never()).markCheckedIn(anyLong(), anyLong(), anyLong(), any(), anyLong(), anyLong(), anyString(), anyString());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"EXACT", "OTHER_VERSION", "NO_LOCK"})
    void checkoutProjectionClearsBorrowedFactsAndKeepsExactLongIdentity(String scope) {
        long oldId = 9007199254740993L, exactId = 9007199254740995L;
        var file = lifecycleFile("OTHER_VERSION".equals(scope) ? oldId : exactId, "A/2", "ACTIVE");
        var timestamp = LocalDateTime.of(2026, 10, 19, 12, 39, 25);
        var lock = DccControlledFileCheckoutDO.builder().id(1001L).masterId(700L).baseIterationId(exactId)
                .actorId(88L).reason("仅所选A2版本的检出").status("ACTIVE").build();
        lock.setTenantId(31L); lock.setCreateTime(timestamp);
        when(checkoutMapper.selectActiveByMasterIdForRead(31L, 700L)).thenReturn("NO_LOCK".equals(scope) ? null : lock);
        var actor = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        actor.setId(88L); actor.setNickname("甲"); when(adminUserApi.getUser(88L)).thenReturn(actor);
        var detail = new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileRespVO();
        detail.setId(file.getId()); detail.setCheckedOut(true); detail.setCheckedOutBy(77L);
        detail.setCheckedOutByName("旧残留"); detail.setCheckedOutTime(timestamp.minusDays(1)); detail.setCheckedOutReason("旧原因");
        ReflectionTestUtils.invokeMethod(queryService, "fillCheckoutProjection", detail, file);
        assertEquals(!"NO_LOCK".equals(scope), detail.getCheckedOut());
        if ("EXACT".equals(scope)) {
            assertEquals(88L, detail.getCheckedOutBy()); assertEquals("甲", detail.getCheckedOutByName());
            assertEquals(timestamp, detail.getCheckedOutTime()); assertEquals("仅所选A2版本的检出", detail.getCheckedOutReason());
        } else {
            assertNull(detail.getCheckedOutBy()); assertNull(detail.getCheckedOutByName());
            assertNull(detail.getCheckedOutTime()); assertNull(detail.getCheckedOutReason());
            verify(adminUserApi, never()).getUser(88L);
        }
        var history = new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileVersionHistoryRespVO();
        history.setId(file.getId()); history.setCheckedOut(true); history.setCheckedOutBy(77L);
        history.setCheckedOutByName("旧残留"); history.setCheckedOutTime(timestamp.minusDays(1)); history.setCheckedOutReason("旧原因");
        ReflectionTestUtils.invokeMethod(queryService, "fillCheckoutProjection", history, "NO_LOCK".equals(scope) ? null : lock);
        assertEquals(!"NO_LOCK".equals(scope), history.getCheckedOut());
        if ("EXACT".equals(scope)) {
            assertEquals(88L, history.getCheckedOutBy()); assertEquals("甲", history.getCheckedOutByName());
            assertEquals(timestamp, history.getCheckedOutTime()); assertEquals("仅所选A2版本的检出", history.getCheckedOutReason());
        } else {
            assertNull(history.getCheckedOutBy()); assertNull(history.getCheckedOutByName());
            assertNull(history.getCheckedOutTime()); assertNull(history.getCheckedOutReason());
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"version", "missing", "obsolete", "sourceName", "missingOrigin"})
    void checkinWorkingRevisionRequiresActualMatchingFormalOriginBeforeReservation(String invalid) {
        var baseline = lifecycleFile(900L, "A/1", "ACTIVE");
        var working = lifecycleFile(901L, "A/1-1", "WORKING");
        grantFixtureEditor(working,99L);
        working.setChangeType("REVISION"); working.setRevisionBaseActiveControlledFileId(900L);
        if ("version".equals(invalid)) working.setVersionNo("A/2-1");
        if ("obsolete".equals(invalid)) baseline.setStatus("OBSOLETE");
        if ("sourceName".equals(invalid)) baseline.setSourceOriginalFileName("different.docx");
        if ("missingOrigin".equals(invalid)) working.setRevisionBaseActiveControlledFileId(null);
        when(controlledFileMapper.selectById(901L)).thenReturn(working);
        lenient().when(controlledFileMapper.selectById(900L)).thenReturn(baseline);
        when(controlledFileMapper.selectListByMasterId(700L))
                .thenReturn("missing".equals(invalid) ? List.of(working) : List.of(baseline, working));
        when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn(DccControlledFileCheckoutDO.builder()
                .id(1001L).masterId(700L).baseIterationId(901L).actorId(99L).status("ACTIVE").baseSourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha")).build());
        lenient().when(sourceOwnershipService.prepareSubmissionSource(100L, false))
                .thenReturn(new DccControlledFilePreparedSource(300L, 100L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), true));
        lenient().when(controlledFileMapper.insert(any(DccControlledFileDO.class))).thenAnswer(i -> {
            i.<DccControlledFileDO>getArgument(0).setId(902L); return 1;
        });

        lenient().when(controlledFileMapper.checkinByIdAndTenantWhenOwner(31L, 901L, 99L)).thenReturn(1);
        lenient().when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var request = a21ExplicitCheckinRequest(); request.setRemark("actual metadata edit");
        request.setChangeDescription("actual origin must match");
        a21StubExactCheckoutResult(request, 902L, 300L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L, 901L, request), CONTROLLED_FILE_CHECKIN_NOT_ALLOWED);
        org.mockito.Mockito.verify(nameClaimService,never()).claimExistingVersion(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        verify(nameClaimService,never()).claimIdentity(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        verify(sourceOwnershipService, never()).prepareSubmissionSource(anyLong(), anyBoolean());
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(checkoutMapper, never()).markCheckedIn(anyLong(), anyLong(), anyLong(), any(), anyLong(), anyLong(), anyString(), org.mockito.ArgumentMatchers.anyString());
        verify(controlledFileMapper, never()).checkinByIdAndTenantWhenOwner(anyLong(), anyLong(), anyLong());
    }

    @Test void checkinCreatesSecondHyphenIterationWithoutFormalIntent() {
        var request=prepareDrawingCheckin();
        var base=controlledFileMapper.selectById(900L); base.setVersionNo("A/1-1");
        request.setUploadTicket(null); request.setRemark("metadata changes");
        when(sourceOwnershipService.prepareSubmissionSource(100L,false)).thenReturn(new DccControlledFilePreparedSource(102L,100L,cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"),true));
        when(sourceOwnershipService.createVerifiedCopy(700L)).thenReturn(new DccControlledFilePreparedSource(701L,700L,"old-pdf-sha",true));

        a21StubExactCheckoutResult(request, 901L, 102L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.EDIT, true, 901L);
        var response=queryService.checkinControlledFile(99L,900L,request);
        assertEquals("A/1-2",response.getVersionNo()); assertNull(response.getRevisionChangeType());
        assertTrue(response.getCanEditFile());
        verify(controlledFileMasterMapper,never()).updateById(any(DccControlledFileMasterDO.class));
    }
    @Test void checkinWorkingCopyNeverInheritsControlledActivatedOrDistributedFacts() {
        var request=prepareDrawingCheckin();var base=controlledFileMapper.selectById(900L);
        var success=LocalDateTime.of(2026,10,1,10,0);
        base.setControlledTime(success);base.setActivatedTime(success.plusDays(1));
        base.setDistributedTime(success.plusHours(2));base.setDistributionPayloadHash("old-distribution");
        request.setUploadTicket(null);request.setRemark("new working metadata");
        when(sourceOwnershipService.prepareSubmissionSource(100L,false)).thenReturn(new DccControlledFilePreparedSource(102L,100L,cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"),true));
        when(sourceOwnershipService.createVerifiedCopy(700L)).thenReturn(new DccControlledFilePreparedSource(701L,700L,"old-pdf-sha",true));

        a21StubExactCheckoutResult(request, 901L, 102L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        queryService.checkinControlledFile(99L,900L,request);
        var inserted=ArgumentCaptor.forClass(DccControlledFileDO.class);verify(controlledFileMapper).insert(inserted.capture());
        assertNull(inserted.getValue().getControlledTime());assertNull(inserted.getValue().getActivatedTime());
        assertNull(inserted.getValue().getDistributedTime());assertNull(inserted.getValue().getDistributionPayloadHash());
        assertEquals(success,base.getControlledTime());
        verify(controlledFileMasterMapper,never()).updateById(any(DccControlledFileMasterDO.class));
    }
    @Test void checkinOldExecutionCannotAllocateWorkingCopyAfterNewerControlledSourceExists() {
        var request=prepareDrawingCheckin();var base=controlledFileMapper.selectById(900L);base.setStatus("ACTIVE");
        var master=controlledFileMasterMapper.selectByIdForUpdate(700L);master.setLatestControlledFileId(899L);
        master.setCurrentActiveControlledFileId(900L);
        request.setUploadTicket(null);request.setRemark("old execution metadata");
        when(sourceOwnershipService.prepareSubmissionSource(100L,false)).thenReturn(new DccControlledFilePreparedSource(102L,100L,cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"),true));
        when(sourceOwnershipService.createVerifiedCopy(700L)).thenReturn(new DccControlledFilePreparedSource(701L,700L,"old-pdf-sha",true));

        assertServiceException(() -> queryService.checkinControlledFile(99L,900L,request),CONTROLLED_FILE_CHECKIN_NOT_ALLOWED);
        verify(sourceOwnershipService,never()).prepareSubmissionSource(anyLong(),anyBoolean());
        verify(controlledFileMapper,never()).insert(any(DccControlledFileDO.class));
    }
    @Test void oldExecutionCheckoutDoesNotCreateStaleLockWhenLatestIsFutureControlled() {
        var file=lifecycleFile(900L,"A/1","ACTIVE");
        grantFixtureEditor(file,99L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        var master=controlledFileMasterMapper.selectByIdForUpdate(700L);master.setLatestControlledFileId(901L);
        when(sourceOwnershipMapper.selectByControlledFileId(31L,900L)).thenReturn(DccControlledFileSourceOwnershipDO.builder().sourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha")).build());
        when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(i -> {i.<DccControlledFileCheckoutDO>getArgument(0).setId(1001L);return 1;});
        when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(31L,900L,99L,"attempt old execution edit")).thenReturn(1);
        var request=new DccControlledFileCheckoutReqVO();request.setReason("attempt old execution edit");
        assertServiceException(() -> queryService.checkoutControlledFile(99L,900L,request),cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKOUT_NOT_ALLOWED);
        verify(checkoutMapper,never()).insert(any(DccControlledFileCheckoutDO.class));
    }
    @Test void checkinMustReuseCompleteClaimBeforePreparingReplacementSource() {
        var request=prepareDrawingCheckin(); request.setUploadTicket(null); request.setRemark("metadata change");
        when(controlledFileMasterMapper.selectByIdForUpdate(700L)).thenReturn(DccControlledFileMasterDO.builder()
                .id(700L).tenantId(31L).dccProjectCodeId(300L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").build());
        when(sourceOwnershipService.prepareSubmissionSource(100L,false)).thenReturn(new DccControlledFilePreparedSource(102L,100L,cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"),true));
        when(sourceOwnershipService.createVerifiedCopy(700L)).thenReturn(new DccControlledFilePreparedSource(701L,700L,"old-pdf-sha",true));

        doThrow(new IllegalStateException("reservation failed")).when(nameClaimService)
                .claimExistingVersion(31L,"current-drawing.dwg",300L,66L,"SOP-001",700L,900L);
        assertEquals("reservation failed",assertThrows(IllegalStateException.class,() -> queryService.checkinControlledFile(99L,900L,request)).getMessage());
        verify(sourceOwnershipService,never()).prepareSubmissionSource(anyLong(),anyBoolean());
        verify(controlledFileMapper,never()).insert(any(DccControlledFileDO.class));
        verify(controlledFileMapper,never()).checkinByIdAndTenantWhenOwner(anyLong(),anyLong(),anyLong());
    }
    @Test void checkinOfNewControlledRevisionRecordsItselfAsFormalBaseline() {
        var request=prepareDrawingCheckin(); var base=controlledFileMapper.selectById(900L);
        base.setStatus("ACTIVE"); base.setVersionNo("B/1"); base.setChangeType("REVISION");
        base.setRevisionBaseActiveControlledFileId(800L);
        preparedFixture.bindDeclaredProcess(base);
        request.setUploadTicket(null); request.setRemark("B/1正文备注更新");
        when(sourceOwnershipService.prepareSubmissionSource(100L,false)).thenReturn(new DccControlledFilePreparedSource(102L,100L,cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"),true));
        when(sourceOwnershipService.createVerifiedCopy(700L)).thenReturn(new DccControlledFilePreparedSource(701L,700L,"old-pdf-sha",true));

        a21StubExactCheckoutResult(request,901L,102L,cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        assertEquals("B/1-1",queryService.checkinControlledFile(99L,900L,request).getVersionNo());
        var inserted=ArgumentCaptor.forClass(DccControlledFileDO.class); verify(controlledFileMapper).insert(inserted.capture());
        assertEquals(900L,inserted.getValue().getRevisionBaseActiveControlledFileId());
    }
    @Test void futureControlledSourceCheckinDoesNotSwitchExecutionVersion() {
        var request=prepareDrawingCheckin(); var base=controlledFileMapper.selectById(900L);
        base.setStatus("CONTROLLED_PENDING_EFFECTIVE"); base.setVersionNo("B/1"); base.setChangeType("REVISION");
        preparedFixture.bindDeclaredProcess(base);
        base.setRevisionBaseActiveControlledFileId(800L);
        request.setUploadTicket(null); request.setRemark("待生效版继续编制");
        when(sourceOwnershipService.prepareSubmissionSource(100L,false)).thenReturn(new DccControlledFilePreparedSource(102L,100L,cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"),true));
        when(sourceOwnershipService.createVerifiedCopy(700L)).thenReturn(new DccControlledFilePreparedSource(701L,700L,"old-pdf-sha",true));

        a21StubExactCheckoutResult(request,901L,102L,cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"));
        assertEquals("B/1-1",queryService.checkinControlledFile(99L,900L,request).getVersionNo());
        var inserted=ArgumentCaptor.forClass(DccControlledFileDO.class); verify(controlledFileMapper).insert(inserted.capture());
        assertEquals(900L,inserted.getValue().getRevisionBaseActiveControlledFileId());
        verify(controlledFileMasterMapper,never()).updateById(any(DccControlledFileMasterDO.class));
    }

    @Test void checkinExactOriginalNameRejectsCaseOrExtensionChange() {
        var request=prepareDrawingCheckin();
        controlledFileMapper.selectById(900L).setSourceOriginalFileName("CURRENT-DRAWING.dwg");
        assertServiceException(() -> queryService.checkinControlledFile(99L,900L,request),
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKIN_SOURCE_NAME_MISMATCH,
                "CURRENT-DRAWING.dwg", "current-drawing.dwg");
        verify(sourceOwnershipService,never()).prepareSubmissionSource(anyLong(),anyBoolean());
    }

    @Test void frozenFormalCandidateCannotBeCheckedInAgain() {
        var request=prepareDrawingCheckin(); controlledFileMapper.selectById(900L).setRevisionChangeType("PARTIAL");
        assertServiceException(() -> queryService.checkinControlledFile(99L,900L,request),CONTROLLED_FILE_CHECKIN_NOT_ALLOWED);
        var reason = new DccControlledFileCheckoutReqVO(); reason.setReason("attempt to change frozen body");
        assertServiceException(() -> queryService.checkoutControlledFile(99L,900L,reason),cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKOUT_NOT_ALLOWED);
        verify(sourceOwnershipService,never()).prepareSubmissionSource(anyLong(),anyBoolean());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"CHECKOUT,project", "CHECKOUT,taxonomy", "CHECKOUT,number",
            "CHECKIN,project", "CHECKIN,taxonomy", "CHECKIN,number"})
    void checkoutAndCheckinRequireLockedFormalMasterIdentityBeforeProjectAuthorization(String action, String changed) {
        var file = lifecycleFile(900L, "A/1", "CHECKOUT".equals(action) ? "ACTIVE" : "WORKING");
        switch (changed) {
            case "project" -> file.setDccProjectCodeId(301L);
            case "taxonomy" -> file.setFileTypeTaxonomyId(67L);
            case "number" -> file.setFileNumber("OTHER-001");
        }
        if("CHECKOUT".equals(action))
            org.mockito.Mockito.doReturn(true).when(permissionSupport).hasFilePermission(permissionFileInProject(file.getDccProjectCodeId(),10L,900L),
                    eq(99L),eq(DccFileCategoryPermissionActionEnum.EDIT));
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        lenient().when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        lenient().when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        lenient().when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var checkout = DccControlledFileCheckoutDO.builder().id(1001L).masterId(700L)
                .baseIterationId(900L).actorId(99L).status("ACTIVE").baseSourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha")).build();
        lenient().when(checkoutMapper.selectActiveByMasterId(31L, 700L)).thenReturn("CHECKOUT".equals(action) ? null : checkout);
        lenient().when(sourceOwnershipMapper.selectByControlledFileId(31L, 900L))
                .thenReturn(DccControlledFileSourceOwnershipDO.builder().sourceSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha")).build());
        lenient().when(checkoutMapper.insert(any(DccControlledFileCheckoutDO.class))).thenAnswer(i -> {
            var lock = i.<DccControlledFileCheckoutDO>getArgument(0);
            lock.setId(1002L); lock.setCreateTime(LocalDateTime.of(2026, 10, 1, 12, 0));
            lenient().when(checkoutMapper.selectActiveByMasterIdForRead(31L, 700L)).thenReturn(lock);
            return 1;
        });
        lenient().when(controlledFileMapper.checkoutByIdAndTenantWhenAvailable(eq(31L), eq(900L), eq(99L), anyString())).thenReturn(1);
        lenient().when(sourceOwnershipService.prepareSubmissionSource(100L, false))
                .thenReturn(new DccControlledFilePreparedSource(101L, 100L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("old-sha"), true));
        lenient().when(controlledFileMapper.insert(any(DccControlledFileDO.class))).thenAnswer(i -> {
            i.<DccControlledFileDO>getArgument(0).setId(902L); return 1;
        });

        lenient().when(controlledFileMapper.checkinByIdAndTenantWhenOwner(31L, 900L, 99L)).thenReturn(1);
        if ("CHECKOUT".equals(action)) {
            var request = new DccControlledFileCheckoutReqVO(); request.setReason("mismatched identity");
            assertServiceException(() -> queryService.checkoutControlledFile(99L, 900L, request),
                    cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKOUT_NOT_ALLOWED);
        } else {
            var request = a21ExplicitCheckinRequest(); request.setRemark("actual metadata change");
            request.setChangeDescription("mismatched identity");
            assertServiceException(() -> queryService.checkinControlledFile(99L, 900L, request), CONTROLLED_FILE_CHECKIN_NOT_ALLOWED);
        }
        org.mockito.Mockito.verify(nameClaimService,never()).claimExistingVersion(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        verify(nameClaimService,never()).claimIdentity(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());org.mockito.Mockito.verifyNoInteractions(projectAccessService);
        verify(sourceOwnershipService, never()).prepareSubmissionSource(anyLong(), anyBoolean());
        verify(checkoutMapper, never()).insert(any(DccControlledFileCheckoutDO.class));
        verify(controlledFileMapper, never()).insert(any(DccControlledFileDO.class));
        verify(checkoutMapper, never()).markCheckedIn(anyLong(), anyLong(), anyLong(), any(), anyLong(), anyLong(), anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test void checkinRequiresVerifiedSourceNameAndCurrentTenant() {
        var request=prepareDrawingCheckin(); var base=controlledFileMapper.selectById(900L);
        base.setSourceOriginalFileName(null);
        assertServiceException(() -> queryService.checkinControlledFile(99L,900L,request),CONTROLLED_FILE_CHECKIN_NOT_ALLOWED);
        base.setSourceOriginalFileName("current-drawing.dwg"); base.setTenantId(32L);
        assertServiceException(() -> queryService.checkinControlledFile(99L,900L,request),cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_NOT_EXISTS);
        verify(sourceOwnershipService,never()).prepareSubmissionSource(anyLong(),anyBoolean());
    }

    @Test void checkinSourceFailureRetainsActiveLockAndDoesNotAllocate() {
        var request=prepareDrawingCheckin(); request.setUploadTicket(null); request.setRemark("metadata changes");
        when(sourceOwnershipService.prepareSubmissionSource(100L,false)).thenThrow(new IllegalStateException("source offline"));
        assertEquals("source offline",assertThrows(IllegalStateException.class,() -> queryService.checkinControlledFile(99L,900L,request)).getMessage());
        verify(controlledFileMapper,never()).insert(any(DccControlledFileDO.class));
        verify(checkoutMapper,never()).markCheckedIn(anyLong(),anyLong(),anyLong(),any(),anyLong(),anyLong(),anyString(), org.mockito.ArgumentMatchers.anyString());
        verify(controlledFileMapper,never()).checkinByIdAndTenantWhenOwner(anyLong(),anyLong(),anyLong());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void otherCheckoutActorCannotCheckinOrCancel(boolean projectOwner) {
        var request=prepareDrawingCheckin();
        when(projectAccessService.hasProjectEditorOrOwner(99L,300L)).thenReturn(true);
        checkoutMapper.selectActiveByMasterId(31L,700L).setActorId(88L);
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L,900L,request),cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKIN_NOT_OWNER,88L);
        var cancel=new DccControlledFileCancelCheckoutReqVO(); cancel.setReason("cancel");
        assertServiceException(() -> queryService.cancelCheckoutControlledFile(99L,900L,cancel),cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKIN_NOT_OWNER,88L);
        verify(sourceOwnershipService,never()).prepareSubmissionSource(anyLong(),anyBoolean());
        verify(checkoutMapper,never()).markCancelled(anyLong(),anyLong(),anyLong(),anyString());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"100,changed-sha", "999,old-sha"})
    void remarkOnlyCheckinRejectsBodyOrOriginDrift(Long origin, String hash) {
        var request=prepareDrawingCheckin(); request.setUploadTicket(null); request.setRemark("remark only");
        var prepared=new DccControlledFilePreparedSource(101L,origin,hash,true);
        when(sourceOwnershipService.prepareSubmissionSource(100L,false)).thenReturn(prepared);
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(() -> queryService.checkinControlledFile(99L,900L,request),CONTROLLED_FILE_CHECKIN_NOT_ALLOWED);
        verify(controlledFileMapper,never()).insert(any(DccControlledFileDO.class));
        verify(checkoutMapper,never()).markCheckedIn(anyLong(),anyLong(),anyLong(),any(),anyLong(),anyLong(),anyString(), org.mockito.ArgumentMatchers.anyString());
        verify(sourceOwnershipService).cleanupPreparedSource(prepared);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings={"  "})
    void blankRemarkCannotCheckinEvenWithReplacementSource(String remark) {
        var request=prepareDrawingCheckin();request.setRemark(remark);
        controlledFileMapper.selectById(900L).setRemark(remark==null?"original remark":null);
        a21StubExactCheckoutResult(request, 901L, 101L, cn.hutool.crypto.digest.DigestUtil.sha256Hex("new-sha"));
        assertServiceException(()->queryService.checkinControlledFile(99L,900L,request),CONTROLLED_FILE_CHECKIN_REQUEST_INVALID);
        verify(sourceOwnershipService,never()).prepareSubmissionSource(anyLong(),anyBoolean());
        verify(controlledFileMapper,never()).insert(any(DccControlledFileDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"A/1,A/2", "Z/9,AA/1", "AZ/9,BA/1", "ZZ/9,AAA/1"})
    void versionHistoryOrdersWindchillIterationsAboveFormalA1(String older,String newer) {
        DccControlledFileDO active = lifecycleFile(900L, older, DccControlledFileStatusEnum.ACTIVE.getStatus());
        DccControlledFileDO working = lifecycleFile(901L, newer, DccControlledFileStatusEnum.WORKING.getStatus());
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active, working));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());

        DccControlledFileRespVO result = queryService.getControlledFile(99L, 900L);

        assertEquals(List.of(newer, older), result.getVersionHistory().stream()
                .map(item -> item.getVersionNo()).toList());
        assertTrue(Boolean.TRUE.equals(result.getModifying()));
    }

    @Test
    void getControlledFile_projectOwnerDifferentFromRequesterCanCreateMajorRevisionFromActiveVersion() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        grantFixtureEditor(active, 1074L);
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(1074L)).thenReturn(true);
        when(projectAccessService.hasProjectEditorOrOwner(1074L, 300L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        stubEmptyDetailRelations(900L);

        DccControlledFileRespVO result = queryService.getControlledFile(1074L, 900L);

        assertTrue(result.getActionProjection().getAllowedActions().contains("MAJOR_REVISION"));
    }

    @Test
    void getControlledFile_workingRequesterDoesNotReceiveMisleadingMajorRevisionAction() {
        DccControlledFileDO working = lifecycleFile(901L, "A/2", DccControlledFileStatusEnum.WORKING.getStatus());
        when(controlledFileMapper.selectById(901L)).thenReturn(working);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(projectAccessService.hasProjectEditorOrOwner(99L, 300L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(working));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        stubEmptyDetailRelations(901L);

        DccControlledFileRespVO result = queryService.getControlledFile(99L, 901L);

        assertFalse(result.getActionProjection().getAllowedActions().contains("MAJOR_REVISION"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void workingRevisionActionsAndVersionEditFactsUseEachActualFileGrant(boolean editable) {
        var baseline=lifecycleFile(900L,"A/1","ACTIVE");
        var working=lifecycleFile(901L,"A/1-1","WORKING");
        working.setChangeType("REVISION");working.setRevisionBaseActiveControlledFileId(900L);working.setRequesterId(88L);
        when(controlledFileMapper.selectById(901L)).thenReturn(working);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(baseline,working));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(projectAccessService.hasProjectEditorOrOwner(99L,300L)).thenReturn(true);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());stubEmptyDetailRelations(901L);
        stubFilePermission(10L,99L,DccFileCategoryPermissionActionEnum.EDIT,editable,901L);
        stubFilePermission(10L,99L,DccFileCategoryPermissionActionEnum.EDIT,false,900L);
        var result=queryService.getControlledFile(99L,901L);
        assertEquals(editable,result.getActionProjection().getAllowedActions().contains("MAJOR_REVISION"));
        assertEquals(editable,result.getVersionHistory().stream().filter(v->v.getId().equals(901L)).findFirst().orElseThrow().getCanEditFile());
        assertFalse(result.getVersionHistory().stream().filter(v->v.getId().equals(900L)).findFirst().orElseThrow().getCanEditFile());
    }

    @Test
    void ordinaryViewerOnlyReceivesCurrentActiveVersionAndCannotOpenWorkingDirectly() {
        DccControlledFileDO active = lifecycleFile(900L, "A/1", DccControlledFileStatusEnum.ACTIVE.getStatus());
        DccControlledFileDO working = lifecycleFile(901L, "A/2", DccControlledFileStatusEnum.WORKING.getStatus());
        active.setRequesterId(77L);
        working.setRequesterId(77L);
        when(controlledFileMapper.selectById(900L)).thenReturn(active);
        when(controlledFileMapper.selectById(901L)).thenReturn(working);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(active, working));
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(88L, active)).thenReturn(true);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(88L, working)).thenReturn(true);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(88L)).thenReturn(false);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());

        DccControlledFileRespVO result = queryService.getControlledFile(88L, 900L);

        assertEquals(List.of("A/1"), result.getVersionHistory().stream()
                .map(DccControlledFileVersionHistoryRespVO::getVersionNo).toList());
        assertServiceException(() -> queryService.getControlledFile(88L, 901L), CONTROLLED_FILE_ACCESS_DENIED);
    }

    @Test
    void identifyControlledFileScope_recognizesKnownDccArtifactsWithoutPathPrefix() {
        when(controlledFileMapper.selectList(org.mockito.ArgumentMatchers.<Wrapper<DccControlledFileDO>>any()))
                .thenReturn(List.of(DccControlledFileDO.builder()
                        .id(902L)
                        .tenantId(122L)
                        .sourceFileId(700L)
                        .originalFileId(700L)
                        .drawingPdfFileId(700L)
                        .trainingRecordFileId(700L)
                        .publishedFileId(700L)
                        .stampedFileId(700L)
                        .build()));
        when(externalReviewMapper.selectList(org.mockito.ArgumentMatchers.<Wrapper<DccExternalFileReviewDO>>any()))
                .thenReturn(List.of(DccExternalFileReviewDO.builder()
                        .tenantId(122L)
                        .controlledFileId(902L)
                        .outputFileId(700L)
                        .build()));

        DccControlledFileQueryService serviceContract = queryService;
        DccControlledFileScope scope = serviceContract.identifyControlledFileScope(700L);

        assertTrue(scope.controlled());
        assertEquals(700L, scope.infraFileId());
        assertEquals(Set.of(902L), scope.references().stream()
                .map(DccControlledFileArtifactReference::controlledFileId)
                .collect(Collectors.toSet()));
        assertEquals(Set.of(122L), scope.references().stream()
                .map(DccControlledFileArtifactReference::tenantId)
                .collect(Collectors.toSet()));
        assertEquals(Set.of(
                DccControlledFileArtifactRole.SOURCE,
                DccControlledFileArtifactRole.ORIGINAL,
                DccControlledFileArtifactRole.DRAWING_PDF,
                DccControlledFileArtifactRole.TRAINING_RECORD,
                DccControlledFileArtifactRole.PUBLISHED,
                DccControlledFileArtifactRole.STAMPED,
                DccControlledFileArtifactRole.EXTERNAL_REVIEW_OUTPUT),
                scope.references().stream()
                        .map(DccControlledFileArtifactReference::role)
                        .collect(Collectors.toSet()));
    }

    @Test
    void getUploadDirectoryTree_returnsBindingPathAndSubtree() {
        when(categoryMapper.selectById(10L)).thenReturn(DccFileCategoryDO.builder()
                .id(10L)
                .active(Boolean.TRUE)
                .build());
        when(categoryDirectoryBindingMapper.selectActiveByCategoryId(10L)).thenReturn(
                DccCategoryDirectoryBindingDO.builder().id(1L).categoryId(10L).directoryId(20L).active(Boolean.TRUE).build());
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(1L, null, "3.DMR"),
                directory(20L, 1L, "01.图纸"),
                directory(21L, 20L, "二级目录"),
                directory(22L, 21L, "三级叶子"),
                directory(30L, null, "其他根目录")));

        DccControlledFileUploadDirectoryTreeRespVO result = queryService.getUploadDirectoryTree(10L);

        assertEquals(20L, result.getBindingDirectoryId());
        assertEquals("3.DMR/01.图纸", result.getBindingDirectoryPath());
        assertFalse(Boolean.TRUE.equals(result.getLeafBinding()));
        assertEquals(1, result.getChildren().size());
        assertEquals(21L, result.getChildren().get(0).getId());
        assertEquals(1, result.getChildren().get(0).getChildren().size());
        assertEquals(22L, result.getChildren().get(0).getChildren().get(0).getId());
    }

    @Test
    void getUploadDirectoryTree_categoryWithoutBindingFailsFast() {
        when(categoryMapper.selectById(10L)).thenReturn(DccFileCategoryDO.builder()
                .id(10L)
                .active(Boolean.TRUE)
                .build());
        when(categoryDirectoryBindingMapper.selectActiveByCategoryId(10L)).thenReturn(null);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(900L, 0L, "未分类", "UNCLASSIFIED"),
                directory(30L, null, "其他根目录")));

        assertServiceException(() -> queryService.getUploadDirectoryTree(10L),
                FILE_CATEGORY_DIRECTORY_BINDING_NOT_EXISTS);
    }

    @Test
    void getUploadDirectoryTree_categoryWithoutBindingDoesNotGuessUnclassifiedDirectory() {
        when(categoryMapper.selectById(10L)).thenReturn(DccFileCategoryDO.builder()
                .id(10L)
                .active(Boolean.TRUE)
                .build());
        when(categoryDirectoryBindingMapper.selectActiveByCategoryId(10L)).thenReturn(null);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(directory(30L, null, "其他根目录")));

        assertServiceException(() -> queryService.getUploadDirectoryTree(10L),
                FILE_CATEGORY_DIRECTORY_BINDING_NOT_EXISTS);
    }

    @Test
    void getPreviewMetadata_officeFileReturnsOnlyOfficeLink() {
        DccOnlyOfficePreviewProperties properties = new DccOnlyOfficePreviewProperties();
        properties.setBaseUrl("http://onlyoffice.local");
        properties.setJwtSecret("secret-demo");
        properties.setPublicFileBaseUrl("http://127.0.0.1:48081");
        ReflectionTestUtils.setField(queryService, "onlyOfficePreviewProperties", properties);

        when(controlledFileMapper.selectById(990L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(990L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7001L)
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 990L);
        when(fileMapper.selectById(7001L)).thenReturn(FileDO.builder()
                .id(7001L)
                .configId(1L)
                .path("dcc/original/spec.docx")
                .name("Spec.docx")
                .type("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        DccOnlyOfficePreviewTokenService.PreviewTokenPayload officeTokenPayload =
                new DccOnlyOfficePreviewTokenService.PreviewTokenPayload();
        officeTokenPayload.setTokenId("OT-20260528-0001");
        officeTokenPayload.setNonce("ON-20260528-0001");
        BusinessFileAccessReference officeReference = new BusinessFileAccessReference(
                "dcc", "DCC_CONTROLLED_FILE", 990L, "1.0", 31L, null);
        when(businessFileAccessService.assertAllowed(any(BusinessFileAccessRequest.class)))
                .thenReturn(java.util.Optional.of(officeReference));
        when(onlyOfficePreviewTokenService.issueControlledFile(eq(31L), eq(99L), eq(990L), eq("1.0"),
                eq(88001L), anyString(), eq(900L), eq(7001L), eq(officeReference), any(DccControlledFileBodyReadContext.class)))
                .thenReturn(new DccOnlyOfficePreviewTokenService.IssuedPreviewToken("office-token", officeTokenPayload));
        when(watermarkService.build(99L, "preview", "Spec.docx"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder()
                        .label("受控预览")
                        .text("受控预览 | Spec.docx")
                        .actorName("Quality User")
                        .actorAccount("quality.user")
                        .timestamp("2026-05-22 10:00:00")
                        .purpose("preview")
                        .overlay(DccControlledPreviewWatermarkOverlayRespVO.builder()
                                .textColor("#6b7280")
                                .opacity(0.18D)
                                .rotationDeg(-24)
                                .gapX(260)
                                .gapY(180)
                                .fontSize(18)
                                .build())
                        .build());

        DccControlledFilePreviewMetadataRespVO result = queryService.getPreviewMetadata(99L, 990L, g07DeclaredContextFor(990L),
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("OFFICE", result.getPreviewKind());
        assertEquals("Spec.docx", result.getFileName());
        assertEquals("http://onlyoffice.local", result.getOnlyofficeBaseUrl());
        assertEquals("http://127.0.0.1:48081/admin-api/dcc/controlled-files/990/onlyoffice-file?token=office-token",
                result.getOnlyofficeDocumentUrl());
        assertEquals("preview", result.getWatermark().getPurpose());
    }

    @Test
    void getPreviewMetadata_finalizationFailedOfficeFileUsesSourceArtifact() {
        DccOnlyOfficePreviewProperties properties = new DccOnlyOfficePreviewProperties();
        properties.setBaseUrl("http://onlyoffice.local");
        properties.setJwtSecret("secret-demo");
        properties.setPublicFileBaseUrl("http://127.0.0.1:48081");
        ReflectionTestUtils.setField(queryService, "onlyOfficePreviewProperties", properties);

        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(995L)
                .categoryId(10L)
                .directoryId(20L)
                .sourceFileId(7001L)
                .sourceSha256("declared-b1-source-sha")
                .requesterId(99L)
                .fileNumber("B1-995")
                .requesterId(99L).versionNo("B/1")
                .status(DccControlledFileStatusEnum.FINALIZATION_FAILED.getStatus())
                .build();
        when(controlledFileMapper.selectById(995L)).thenReturn(file);
        FileDO source = FileDO.builder()
                .id(7001L)
                .configId(1L)
                .path("dcc/original/b1-995.docx")
                .name("b1-995.docx")
                .type("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .size((long)METADATA_ONLY_PREVIEW_BYTES.length).build();
        when(fileMapper.selectById(7001L)).thenReturn(source);
        BusinessFileAccessReference reference = new BusinessFileAccessReference(
                "dcc", "DCC_CONTROLLED_FILE", 995L, "B/1", 31L, null);
        when(businessFileAccessService.assertAllowed(any(BusinessFileAccessRequest.class)))
                .thenReturn(java.util.Optional.of(reference));
        when(onlyOfficePreviewTokenService.issueControlledFile(eq(31L), eq(99L), eq(995L), eq("B/1"),
                eq(88001L), anyString(), eq(900L), eq(7001L), eq(reference), any(DccControlledFileBodyReadContext.class)))
                .thenReturn(new DccOnlyOfficePreviewTokenService.IssuedPreviewToken(
                        "office-token-b1", new DccOnlyOfficePreviewTokenService.PreviewTokenPayload()));
        when(watermarkService.build(99L, "preview", "b1-995.docx"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        DccControlledFilePreviewMetadataRespVO result = queryService.getPreviewMetadata(99L, 995L, g07DeclaredContextFor(995L),
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("OFFICE", result.getPreviewKind());
        assertEquals("b1-995.docx", result.getFileName());
        assertEquals("http://onlyoffice.local", result.getOnlyofficeBaseUrl());
        assertTrue(result.getOnlyofficeDocumentUrl().contains("office-token-b1"));
    }

    @Test
    void getPreviewMetadata_passesRequestAuditContextToPreviewAccess() {
        when(controlledFileMapper.selectById(993L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(993L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7003L)
                .fileNumber("SOP-993")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 993L);
        when(fileMapper.selectById(7003L)).thenReturn(FileDO.builder()
                .id(7003L)
                .configId(1L)
                .path("dcc/published/audit.pdf")
                .name("audit.pdf")
                .type("application/pdf")
                .size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(watermarkService.build(99L, "preview", "audit.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        queryService.getPreviewMetadata(99L, 993L, g07DeclaredContextFor(993L), auditContext(PREVIEW_REQUEST_ID));

        ArgumentCaptor<DccPreviewAccessRequest> requestCaptor =
                ArgumentCaptor.forClass(DccPreviewAccessRequest.class);
        verify(previewAccessService).prepareSourceBoundAccess(requestCaptor.capture(),
                eq(new DccPreviewSourceIdentity(7003L,1L,"dcc/published/audit.pdf","audit.pdf","application/pdf",(long)METADATA_ONLY_PREVIEW_BYTES.length)));
        DccPreviewAccessRequest request = requestCaptor.getValue();
        assertEquals(SOURCE_IP, request.sourceIp());
        assertEquals(USER_AGENT, request.userAgent());
        assertEquals(PREVIEW_REQUEST_ID, request.requestId());
    }

    @Test
    void getPreviewMetadata_officeFileWithoutOnlyOfficeConfig_returnsUnavailableReason() {
        ReflectionTestUtils.setField(queryService, "onlyOfficePreviewProperties", new DccOnlyOfficePreviewProperties());

        when(controlledFileMapper.selectById(990L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(990L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7001L)
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 990L);
        when(fileMapper.selectById(7001L)).thenReturn(FileDO.builder()
                .id(7001L)
                .configId(1L)
                .path("dcc/original/spec.docx")
                .name("Spec.docx")
                .type("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(watermarkService.build(99L, "preview", "Spec.docx"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        DccControlledFilePreviewMetadataRespVO result = queryService.getPreviewMetadata(99L, 990L, g07DeclaredContextFor(990L),
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("OFFICE", result.getPreviewKind());
        assertEquals("Spec.docx", result.getFileName());
        assertNull(result.getOnlyofficeBaseUrl());
        assertNull(result.getOnlyofficeDocumentUrl());
        assertEquals("OnlyOffice preview config is missing: yudao.dcc.preview.onlyoffice.base-url is missing",
                result.getPreviewUnavailableReason());
        assertEquals("preview", result.getWatermark().getPurpose());
    }

    @Test
    void getPreviewMetadata_activeOfficeFileWithMissingPublishedArtifactReturnsUnavailableReason() {
        DccOnlyOfficePreviewProperties properties = new DccOnlyOfficePreviewProperties();
        properties.setBaseUrl("http://onlyoffice.local");
        properties.setJwtSecret("secret-demo");
        properties.setPublicFileBaseUrl("http://127.0.0.1:48081");
        ReflectionTestUtils.setField(queryService, "onlyOfficePreviewProperties", properties);

        when(controlledFileMapper.selectById(994L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(994L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7004L)
                .fileName("STM-PM-002（A 0）微粒污染检测操作规程.docx")
                .title("STM-PM-002（A 0）微粒污染检测操作规程.docx")
                .versionNo("V1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 994L);
        when(fileMapper.selectById(7004L)).thenReturn(null);
        when(watermarkService.build(99L, "preview", "STM-PM-002（A 0）微粒污染检测操作规程.docx"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        DccControlledFilePreviewMetadataRespVO result = queryService.getPreviewMetadata(99L, 994L, g07DeclaredContextFor(994L),
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("OFFICE", result.getPreviewKind());
        assertEquals("STM-PM-002（A 0）微粒污染检测操作规程.docx", result.getFileName());
        assertEquals("application/octet-stream", result.getContentType());
        assertEquals("正式预览文件不存在或已被删除",
                result.getPreviewUnavailableReason());
        assertNull(result.getViewerToken());
        assertNull(result.getViewerTokenId());
        assertNull(result.getViewerTokenNonce());
        assertNull(result.getAccessEventCode());
        assertNull(result.getWatermarkTraceCode());
        assertNull(result.getOnlyofficeBaseUrl());
        assertNull(result.getOnlyofficeDocumentUrl());
        verify(previewAccessService, never()).prepareAccess(any(DccPreviewAccessRequest.class));
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
        verify(onlyOfficePreviewTokenService, never()).issueControlledFile(anyLong(), anyLong(), anyLong(),
                anyString(), anyLong(), anyString(), anyLong(), anyLong(), any(BusinessFileAccessReference.class));
    }

    @Test
    void getControlledFile_missingPublishedFileRecordDisablesPreviewProjection() {
        stubReadMaster(730L, 995L, 995L);
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(995L)
                .masterId(730L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7005L)
                .title("Missing published file")
                .fileName("missing-published.pdf")
                .fileNumber("SOP-995")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        when(controlledFileMapper.selectById(995L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(730L)).thenReturn(List.of(file));
        when(fileMapper.selectById(7005L)).thenReturn(null);
        stubEmptyDetailRelations(995L);

        DccControlledFileRespVO result = queryService.getControlledFile(99L, 995L);

        assertFalse(Boolean.TRUE.equals(result.getCanPreview()));
        assertNull(result.getContentType());
        assertNull(result.getPreviewKind());
        assertEquals("正式预览文件不存在或已被删除",
                result.getPreviewUnavailableReason());
        assertFalse(result.getActionProjection().getAllowedActions().contains("PREVIEW"));
        assertEquals(1, result.getVersionHistory().size());
        assertFalse(Boolean.TRUE.equals(result.getVersionHistory().get(0).getCanPreview()));
        assertEquals("正式预览文件不存在或已被删除",
                result.getVersionHistory().get(0).getPreviewUnavailableReason());
    }

    @Test
    void getControlledFile_signatureSummaryMarksPublishedCopyBindingMissingAsInvalid() {
        stubReadMaster(731L, 997L, 997L);
        LocalDateTime signedAt = LocalDateTime.of(2026, 8, 12, 9, 30);
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(997L)
                .masterId(731L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7007L)
                .title("Published with historical signatures")
                .fileName("published-signature.pdf")
                .fileNumber("SOP-997")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        DccControlledFileSignatureDO signature = DccControlledFileSignatureDO.builder()
                .id(8801L)
                .controlledFileId(997L)
                .revisionId(997L)
                .versionNo("1.0")
                .taskId("task-997")
                .actorId(101L)
                .actionType("APPROVE")
                .meaningCode("REVIEW_APPROVE")
                .controlledCopyHashStatus("NOT_APPLICABLE")
                .evidenceStatus("VALID")
                .evidenceHash("abcdef1234567890")
                .actorUsernameSnapshot("approver")
                .actorNicknameSnapshot("Approver")
                .signedAt(signedAt)
                .build();
        when(controlledFileMapper.selectById(997L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(731L)).thenReturn(List.of(file));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 997L);
        when(fileMapper.selectById(7007L)).thenReturn(FileDO.builder()
                .id(7007L)
                .name("published-signature.pdf")
                .type("application/pdf")
                .configId(1L)
                .path("dcc/published-signature.pdf")
                .build());
        stubEmptyDetailRelations(997L);
        when(signatureMapper.selectListByControlledFileId(997L)).thenReturn(List.of(signature));
        when(signatureBindingService.verifyPublishedCopyBinding(signature, file)).thenReturn(
                DccControlledFileSignatureBindingVerification.invalid("CONTROLLED_COPY_BINDING_MISSING"));

        DccControlledFileRespVO result = queryService.getControlledFile(99L, 997L);

        assertEquals(1, result.getSignatureSummaries().size());
        assertEquals("INVALID", result.getSignatureSummaries().get(0).getControlledCopyHashStatus());
        assertEquals("INVALID", result.getSignatureSummaries().get(0).getEvidenceStatus());
    }

    @Test
    void getControlledFilePage_missingPublishedFileRecordDisablesPreviewProjection() {
        DccControlledFileDO file = DccControlledFileDO.builder()
                .id(996L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7006L)
                .title("Missing list file")
                .fileName("missing-list.pdf")
                .fileNumber("SOP-996")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        DccControlledFilePageReqVO reqVO = pageReq();
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(file));
        when(fileMapper.selectById(7006L)).thenReturn(null);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        DccControlledFileRespVO row = result.getList().get(0);
        assertFalse(Boolean.TRUE.equals(row.getCanPreview()));
        assertEquals("正式预览文件不存在或已被删除",
                row.getPreviewUnavailableReason());
        assertFalse(row.getActionProjection().getAllowedActions().contains("PREVIEW"));
    }

    @Test
    void getPreviewMetadata_videoFileReturnsVideoKind() {
        when(controlledFileMapper.selectById(991L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(991L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7002L)
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 991L);
        when(fileMapper.selectById(7002L)).thenReturn(FileDO.builder()
                .id(7002L)
                .configId(1L)
                .path("dcc/original/training.mp4")
                .name("training.mp4")
                .type("video/mp4")
                .size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(watermarkService.build(99L, "preview", "training.mp4"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        DccControlledFilePreviewMetadataRespVO result = queryService.getPreviewMetadata(99L, 991L, g07DeclaredContextFor(991L),
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("VIDEO", result.getPreviewKind());
        assertEquals("training.mp4", result.getFileName());
        assertEquals("video/mp4", result.getContentType());
        assertNull(result.getOnlyofficeBaseUrl());
        assertNull(result.getOnlyofficeDocumentUrl());
    }

    @Test
    void readPreviewFile_activeAndSupersededUseProtectedPublishedBinary() throws Exception {
        var source=new java.io.ByteArrayOutputStream();
        try(var pdf=new org.apache.pdfbox.pdmodel.PDDocument()) {
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.save(source);
        }
        ReflectionTestUtils.setField(queryService,"archiveStamp",new DccPdfStampService());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 991L);
        when(fileMapper.selectById(501L)).thenReturn(FileDO.builder()
                .id(501L)
                .configId(1L)
                .path("dcc/published/sample.pdf")
                .name("sample.pdf")
                .type("application/pdf")
                .size((long)source.size()).build());
        when(fileService.getFileContent(1L, "dcc/published/sample.pdf")).thenReturn(source.toByteArray());
        when(watermarkService.build(99L, "preview", "sample.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder()
                        .label("受控预览")
                        .text("受控预览 | sample.pdf")
                        .actorName("Quality User")
                        .actorAccount("quality.user")
                        .timestamp("2026-05-16 12:00:00")
                        .purpose("preview")
                        .overlay(DccControlledPreviewWatermarkOverlayRespVO.builder()
                                .textColor("#6b7280")
                                .opacity(0.18D)
                                .rotationDeg(-24)
                                .gapX(260)
                                .gapY(180)
                                .fontSize(18)
                                .build())
                        .build());

        for (String status : List.of(DccControlledFileStatusEnum.ACTIVE.getStatus(),
                DccControlledFileStatusEnum.SUPERSEDED.getStatus())) {
            when(controlledFileMapper.selectById(900L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                    .id(900L)
                    .categoryId(10L)
                    .directoryId(20L)
                    .publishedFileId(501L)
                    .versionNo("1.0")
                    .status(status)
                    .build());
            when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(900L, "1.0"));
            when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(900L, "1.0"));

            DccControlledFileBinary binary = queryService.readPreviewFile(99L, 900L, g07DeclaredContextFor(900L),
                    VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                    auditContext(PREVIEW_REQUEST_ID));

            assertEquals("sample.pdf", binary.fileName());
            assertEquals("application/pdf", binary.contentType());
            if ("ACTIVE".equals(status)) assertArrayEquals(source.toByteArray(), binary.bytes());
            else try (var pdf=org.apache.pdfbox.pdmodel.PDDocument.load(binary.bytes())) {
                assertTrue(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf).contains("作废"));
            }
            assertEquals("preview", binary.watermark().getPurpose());
        }
    }
    @Test void futureControlledPreviewUsesPublishedBodyWithCurrentContentPermission() {
        var file=lifecycleFile(900L,"A/2","CONTROLLED_PENDING_EFFECTIVE"); file.setRequesterId(88L);
        file.setPublishedFileId(501L); file.setSourceFileId(502L); file.setOriginalFileId(503L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(fileMapper.selectById(501L)).thenReturn(FileDO.builder().id(501L).configId(1L)
                .path("dcc/controlled/selected-future.pdf").name("selected-future.pdf").type("application/pdf").size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L,file)).thenReturn(true);
        when(watermarkService.build(99L,"preview","selected-future.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        assertServiceException(() -> queryService.getPreviewMetadata(99L,900L,auditContext(PREVIEW_REQUEST_ID)),CONTROLLED_FILE_ACCESS_DENIED);
        verify(previewAccessService,never()).prepareAccess(any());
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
        verify(fileMapper,never()).selectById(502L); verify(fileMapper,never()).selectById(503L);
    }
    @Test void futureControlledMissingBodyDisablesPreviewWithoutFallingBackToSource() {
        var file=lifecycleFile(900L,"A/2","CONTROLLED_PENDING_EFFECTIVE"); file.setPublishedFileId(501L);
        file.setSourceFileId(502L); file.setOriginalFileId(503L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var result=queryService.getControlledFile(99L,900L);
        assertFalse(Boolean.TRUE.equals(result.getCanPreview()));
        assertEquals("正式预览文件不存在或已被删除",result.getPreviewUnavailableReason());
        assertEquals("正式预览文件不存在或已被删除",result.getVersionHistory().get(0).getPreviewUnavailableReason());
        verify(fileMapper,never()).selectById(502L); verify(fileMapper,never()).selectById(503L);
    }
    @Test void futureControlledPreviewDoesNotGrantExecutionPrintOrDownload() {
        var file=lifecycleFile(900L,"A/2","CONTROLLED_PENDING_EFFECTIVE"); file.setPublishedFileId(501L);
        file.setRevisionChangeType("PARTIAL"); file.setRevisionSourceControlledFileId(899L); file.setRevisionSourceVersionNo("A/1");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        when(fileMapper.selectById(501L)).thenReturn(FileDO.builder().id(501L).name("future.pdf").type("application/pdf").build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.PRINT, true, 900L);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 900L);
        var result=queryService.getControlledFile(99L,900L);
        assertFalse(Boolean.TRUE.equals(result.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(result.getCanDownload())); assertFalse(Boolean.TRUE.equals(result.getCanPrint()));
        assertEquals("PARTIAL",result.getRevisionChangeType()); assertEquals("A/1",result.getRevisionSourceVersionNo());
        assertFalse(Boolean.TRUE.equals(result.getVersionHistory().get(0).getCanPreview()));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,false", "true,false", "false,true", "true,true"})
    void approvalHistoryOutputProjectionUsesExactFileGrantsWithoutBodyActiveRequirement(boolean export, boolean print) {
        var file = lifecycleFile(900L, "A/2", "PENDING_MATRIX_APPROVAL");
        preparedFixture.bindDeclaredProcess(file);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, export, 900L);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.PRINT, print, 900L);

        var result = queryService.getControlledFile(99L, 900L);

        assertEquals(export, result.getCanExportApprovalHistory());
        assertEquals(print, result.getCanPrintApprovalHistory());
        assertFalse(Boolean.TRUE.equals(result.getCanDownload()));
        assertFalse(Boolean.TRUE.equals(result.getCanPrint()));
        verify(permissionSupport).hasFilePermission(file, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD);
        verify(permissionSupport).hasFilePermission(file, 99L, DccFileCategoryPermissionActionEnum.PRINT);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void fileEditProjectionUsesExactEditGrantWithoutReplacingExistingStateRestrictions(boolean editable) {
        var file = lifecycleFile(900L, "A/2", "PENDING_MATRIX_APPROVAL");
        preparedFixture.bindDeclaredProcess(file);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.EDIT, editable, 900L);

        var result = queryService.getControlledFile(99L, 900L);

        assertEquals(editable, result.getCanEditFile());
        assertEquals(editable, result.getVersionHistory().get(0).getCanEditFile());
        DccControlledFileRespVO browser = ReflectionTestUtils.invokeMethod(queryService, "toBrowserRespVO", 99L, file, false);
        assertEquals(editable, browser.getCanEditFile());
        assertEquals(editable, browser.getVersionHistory().get(0).getCanEditFile());
        assertEquals("PENDING_MATRIX_APPROVAL", result.getStatus());
        assertFalse(result.getActionProjection().getAllowedActions().contains("MAJOR_REVISION"));
        verify(permissionSupport, atLeastOnce()).hasFilePermission(file, 99L, DccFileCategoryPermissionActionEnum.EDIT);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void browserWorkingIterationRetainsItsOwnEditGrantForBothRevisionEntries(boolean editable) {
        var baseline = lifecycleFile(900L, "A/1", "ACTIVE");
        var working = lifecycleFile(901L, "A/1-1", "WORKING");
        working.setChangeType("REVISION");
        working.setRevisionBaseActiveControlledFileId(900L);
        working.setPredecessorControlledFileId(900L);
        working.setControlledTime(null);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(working, baseline));
        var completedCheckin=DccControlledFileCheckoutDO.builder().masterId(700L).baseIterationId(900L)
                .checkinIterationId(901L).status("CHECKED_IN").build();
        completedCheckin.setTenantId(31L);
        when(checkoutMapper.selectListByBaseIterationId(900L)).thenReturn(List.of(completedCheckin));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.EDIT, editable, 901L);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.EDIT, !editable, 900L);

        DccControlledFileRespVO browser = ReflectionTestUtils.invokeMethod(queryService, "toBrowserRespVO", 99L, working, false);

        assertEquals(editable, browser.getCanEditFile());
        assertEquals(900L, browser.getRevisionBaseActiveControlledFileId());
        assertEquals(editable, browser.getVersionHistory().stream().filter(v -> v.getId().equals(901L)).findFirst().orElseThrow().getCanEditFile());
        assertEquals(!editable, browser.getVersionHistory().stream().filter(v -> v.getId().equals(900L)).findFirst().orElseThrow().getCanEditFile());
    }

    @Test void futureControlledLegacyCategoryViewCannotReplaceContentPermission() throws Exception {
        var file=lifecycleFile(900L,"A/2","CONTROLLED_PENDING_EFFECTIVE"); file.setRequesterId(88L); file.setPublishedFileId(501L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L,file)).thenReturn(false);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 900L);
        assertServiceException(() -> queryService.getPreviewMetadata(99L,900L,auditContext(PREVIEW_REQUEST_ID)),CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService,never()).getFileContent(anyLong(),anyString());
        verify(previewAccessService,never()).prepareAccess(any(DccPreviewAccessRequest.class));
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
    }
    @Test void futureControlledDetailAllowsCurrentMatrixWithoutBorrowingExecutionPointer() {
        stubReadMaster(700L,899L,900L);
        var file=lifecycleFile(900L,"A/2","CONTROLLED_PENDING_EFFECTIVE"); file.setRequesterId(88L); file.setPublishedFileId(501L);
        var execution=lifecycleFile(899L,"A/1","ACTIVE"); execution.setRequesterId(88L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(execution,file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L,file)).thenReturn(true);
        when(fileMapper.selectById(501L)).thenReturn(FileDO.builder().id(501L).name("future.pdf").type("application/pdf").build());
        var result=queryService.getControlledFile(99L,900L);
        assertEquals("A/2",result.getVersionNo()); assertEquals("CONTROLLED_PENDING_EFFECTIVE",result.getStatus());
        assertEquals("A/1",result.getCurrentActiveVersionNo()); assertFalse(Boolean.TRUE.equals(result.getCanPreview()));
        assertNull(result.getAccessExplanation().getPublishedPreviewSource());
        verify(controlledFileMasterMapper,never()).updateById(any(DccControlledFileMasterDO.class));
    }
    @Test void synchronizedLifecycleFactsProjectActualDatesAndDocControlDistributionEligibility() {
        var file=lifecycleFile(900L,"A/2","CONTROLLED_PENDING_EFFECTIVE");file.setNeedTraining(false);
        file.setProcessDefinitionKey(DccControlledFileProcessDefinitionKeys.REVISION);
        var controlled=LocalDateTime.of(2026,10,1,8,0);file.setControlledTime(controlled);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        when(permissionApi.hasAnyRoles(99L,"doc_control")).thenReturn(true);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DISTRIBUTE, true, 900L);
        var response=queryService.getControlledFile(99L,900L);
        assertEquals(controlled,response.getControlledTime());assertNull(response.getActivatedTime());
        assertTrue(Boolean.TRUE.equals(response.getCanManualRelease()));
        assertTrue(response.getActionProjection().getAllowedActions().contains("MANUAL_RELEASE"));
        file.setDistributedTime(controlled.plusHours(1));file.setActivatedTime(controlled.plusDays(1));
        var after=queryService.getControlledFile(99L,900L);
        assertEquals(file.getDistributedTime(),after.getDistributedTime());assertEquals(file.getActivatedTime(),after.getActivatedTime());
        assertTrue(Boolean.TRUE.equals(after.getDistributionCompleted()));
        assertFalse(Boolean.TRUE.equals(after.getCanManualRelease()));
    }
    @Test void obsoleteHistoryReadsItsOwnRetainedBodyAndActualRevisionFacts() {
        var file=lifecycleFile(900L,"B/1","OBSOLETE"); file.setPublishedFileId(501L);
        file.setSourceFileId(502L); file.setRevisionChangeType("PARTIAL"); file.setRevisionSourceVersionNo("A/9");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        when(fileMapper.selectById(501L)).thenReturn(FileDO.builder().id(501L).name("obsolete-history.pdf").type("application/pdf").build());
        var result=queryService.getControlledFile(99L,900L);
        assertTrue(Boolean.TRUE.equals(result.getCanPreview())); assertFalse(Boolean.TRUE.equals(result.getCanPrint()));
        assertFalse(Boolean.TRUE.equals(result.getCanDownload()));
        assertEquals("PARTIAL",result.getRevisionChangeType()); assertEquals("A/9",result.getRevisionSourceVersionNo());
        assertTrue(Boolean.TRUE.equals(result.getVersionHistory().get(0).getCanPreview()));
        verify(fileMapper,never()).selectById(502L);
    }
    @Test void obsoleteBodyRequiresObsoleteVisibilityEvenWithDirectoryContentPermission() {
        var file=lifecycleFile(900L,"B/1","OBSOLETE"); file.setRequesterId(88L); file.setPublishedFileId(501L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        assertServiceException(() -> queryService.getPreviewMetadata(99L,900L,auditContext(PREVIEW_REQUEST_ID)),CONTROLLED_FILE_ACCESS_DENIED);
        verify(previewAccessService,never()).prepareAccess(any(DccPreviewAccessRequest.class));
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
    }
    @Test void obsoleteVisibilityDoesNotReplaceContentPermission() {
        var file=lifecycleFile(900L,"B/1","OBSOLETE"); file.setRequesterId(88L); file.setPublishedFileId(501L);
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.OBSOLETE, true, 900L);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L,file)).thenReturn(false);
        assertServiceException(() -> queryService.getPreviewMetadata(99L,900L,auditContext(PREVIEW_REQUEST_ID)),CONTROLLED_FILE_ACCESS_DENIED);
        verify(previewAccessService,never()).prepareAccess(any(DccPreviewAccessRequest.class));
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
    }

    @Test
    void readPreviewFile_pendingRevisionRequesterReadsOriginalBinary() throws Exception {
        when(fileMapper.selectById(601L)).thenReturn(FileDO.builder()
                .id(601L)
                .configId(1L)
                .path("dcc/original/pending.pdf")
                .name("pending.pdf")
                .type("application/pdf")
                .size((long)"pending".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L, "dcc/original/pending.pdf")).thenReturn("pending".getBytes());
        when(watermarkService.build(99L, "preview", "pending.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder()
                        .label("受控预览")
                        .text("受控预览 | pending.pdf")
                        .actorName("Quality User")
                        .actorAccount("quality.user")
                        .timestamp("2026-05-16 12:10:00")
                        .purpose("preview")
                        .overlay(DccControlledPreviewWatermarkOverlayRespVO.builder()
                                .textColor("#6b7280")
                                .opacity(0.18D)
                                .rotationDeg(-24)
                                .gapX(260)
                                .gapY(180)
                                .fontSize(18)
                                .build())
                        .build());
        when(controlledFileMapper.selectById(905L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(905L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .originalFileId(601L)
                .sourceFileId(601L).sourceSha256("declared-original-source-sha")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.PENDING_DOC_CONTROL_REVIEW.getStatus())
                .build());
        when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(905L, "1.0"));
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(905L, "1.0"));

        DccControlledFileBinary binary = queryService.readPreviewFile(99L, 905L, g07DeclaredContextFor(905L),
                VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("pending.pdf", binary.fileName());
        assertArrayEquals("pending".getBytes(), binary.bytes());
        assertEquals("preview", binary.watermark().getPurpose());
    }

    @Test
    void readPreviewFile_pendingCheckinRevisionReadsSourceBinaryWhenOriginalDiffers() throws Exception {
        byte[] sourceBytes = "checked-in A/2 source".getBytes(StandardCharsets.UTF_8);
        when(fileMapper.selectById(601L)).thenReturn(FileDO.builder()
                .id(601L)
                .configId(1L)
                .path("dcc/original/a1-original.pdf")
                .name("a1-original.pdf")
                .type("application/pdf")
                .size((long)"old A/1 original".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileMapper.selectById(603L)).thenReturn(FileDO.builder()
                .id(603L)
                .configId(1L)
                .path("dcc/source/a2-checked-in.pdf")
                .name("a2-checked-in.pdf")
                .type("application/pdf")
                .size((long)"checked-in A/2 source".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L, "dcc/original/a1-original.pdf"))
                .thenReturn("old A/1 original".getBytes(StandardCharsets.UTF_8));
        when(fileService.getFileContent(1L, "dcc/source/a2-checked-in.pdf")).thenReturn(sourceBytes);
        when(watermarkService.build(99L, "preview", "a2-checked-in.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        when(controlledFileMapper.selectById(907L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(907L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .originalFileId(601L)
                .sourceFileId(603L)
                .sourceSha256("declared-checked-in-source-sha")
                .versionNo("A/2")
                .status(DccControlledFileStatusEnum.PENDING_DOC_CONTROL_REVIEW.getStatus())
                .build());
        when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(907L, "A/2"));
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(907L, "A/2"));

        DccControlledFileBinary binary = queryService.readPreviewFile(99L, 907L, g07DeclaredContextFor(907L),
                VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("a2-checked-in.pdf", binary.fileName());
        assertArrayEquals(sourceBytes, binary.bytes());
        assertEquals("preview", binary.watermark().getPurpose());
        verify(fileService, never()).getFileContent(1L, "dcc/original/a1-original.pdf");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"WORKING", "REJECTED", "READY_TO_PUBLISH"})
    void g07_dailyMetadataMustNotIssueBodyTokenEvenForRequester(String status) {
        g07LoginRequester();
        // No application/task identity: this is the ordinary directory/search endpoint.
        // These fixtures have real source/stamped artifacts and the requester's existing read grants.
        DccControlledFileDO selected = lifecycleFile(71007L, "A/2", status);
        selected.setSourceFileId(72007L);
        selected.setOriginalFileId(72007L);
        selected.setStampedFileId(72007L);
        when(controlledFileMapper.selectById(71007L)).thenReturn(selected);
        when(fileMapper.selectById(72007L)).thenReturn(FileDO.builder()
                .id(72007L).configId(1L).path("g07/selected-body.pdf")
                .name("selected-body.pdf").type("application/pdf").size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(watermarkService.build(99L, "preview", "selected-body.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        assertServiceException(() -> queryService.getPreviewMetadata(99L, 71007L,
                auditContext("G07-DAILY-" + status)), CONTROLLED_FILE_ACCESS_DENIED);
        verify(previewAccessService, never()).prepareAccess(any(DccPreviewAccessRequest.class));
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
        verify(businessFileAccessService, never()).assertAllowed(any(BusinessFileAccessRequest.class));
    }

    @Test
    void g07_dailyBinaryMustNotReadWorkingBodyWithOrdinaryViewerEvidence() throws Exception {
        g07LoginRequester();
        DccControlledFileDO working = lifecycleFile(71008L, "A/2", "WORKING");
        working.setSourceFileId(72008L);
        working.setOriginalFileId(72008L);
        when(controlledFileMapper.selectById(71008L)).thenReturn(working);
        when(fileMapper.selectById(72008L)).thenReturn(FileDO.builder()
                .id(72008L).configId(1L).path("g07/working-body.pdf")
                .name("working-body.pdf").type("application/pdf").size((long)"working-body".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L, "g07/working-body.pdf")).thenReturn("working-body".getBytes());
        when(watermarkService.build(99L, "preview", "working-body.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(71008L, "A/2"));
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(71008L, "A/2"));

        assertServiceException(() -> queryService.readPreviewFile(99L, 71008L,
                VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                auditContext("G07-DAILY-BINARY")), CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService, never()).getFileContent(anyLong(), anyString());
        verify(viewerTokenService, never()).verify(anyString(), any(DccViewerTokenExpectedContext.class));
        verify(viewerTokenService, never()).verifySourceBound(anyString(), any(DccViewerTokenExpectedContext.class), any(DccPreviewSourceIdentity.class));
    }

    private void g07DeclaredSignedTask(String round, String taskId) {
        var task=mock(org.flowable.task.api.history.HistoricTaskInstance.class);
        when(task.getId()).thenReturn(taskId);when(task.getTaskDefinitionKey()).thenReturn("MATRIX_APPROVAL");
        when(task.getProcessInstanceId()).thenReturn(round);when(task.getTenantId()).thenReturn("31");
        when(task.getEndTime()).thenReturn(java.sql.Timestamp.valueOf("2026-10-01 10:00:00"));
        when(bpmTaskService.getTaskListByProcessInstanceId(round,true)).thenReturn(List.of(task));
    }

    private void g07LoginRequester() {
        var login = new cn.iocoder.yudao.framework.security.core.LoginUser();
        login.setId(99L); login.setTenantId(31L); login.setUserType(2);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(login, null, List.of()));
        var account = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        account.setId(99L); account.setTenantId(31L); account.setStatus(0);
        when(adminUserApi.getUser(99L)).thenReturn(account);
        var guard = ReflectionTestUtils.getField(queryService, "detailAuthorizationGuard");
        ReflectionTestUtils.setField(guard, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(guard, "projectAccessService", projectAccessService);
        ReflectionTestUtils.setField(guard, "masterMapper", controlledFileMasterMapper);
    }

    @Test void g07_officeCallbackUsesSignedAuthoringContextAndCurrentReadRightsWithoutImpersonation() throws Exception {
        g07LoginRequester();
        var file=lifecycleFile(71200L,"A/1-2","WORKING");file.setSourceFileId(72200L);file.setOriginalFileId(72200L);
        when(controlledFileMapper.selectById(71200L)).thenReturn(file);
        var context=g07DeclaredContextFor(71200L);
        var properties=new DccOnlyOfficePreviewProperties();properties.setBaseUrl("http://onlyoffice.local");
        properties.setPublicFileBaseUrl("http://preview.local");properties.setJwtSecret("task-owned-secret");
        ReflectionTestUtils.setField(queryService,"onlyOfficePreviewProperties",properties);
        when(fileMapper.selectById(72200L)).thenReturn(FileDO.builder().id(72200L).configId(1L)
                .path("g07/office-exact.docx").name("office-exact.docx").type("application/docx").size((long)"selected-office".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L,"g07/office-exact.docx")).thenReturn("selected-office".getBytes());
        var event=accessEvent(71200L,"A/1-2");event.setTenantId(31L);event.setPurpose(context.purpose());
        when(accessEventMapper.selectById(88001L)).thenReturn(event);
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(71200L,"A/1-2"));
        var token=new DccOnlyOfficePreviewTokenService.PreviewTokenPayload();
        token.setTenantId(31L);token.setUserId(99L);token.setFileId(71200L);token.setVersionId("A/1-2");
        token.setInfraFileId(72200L);token.setPurpose(context.purpose());token.setBodyReadContext(context.wire());
        token.setAccessEventId(88001L);token.setTokenId("signed-office-id");
        token.setProviderId("dcc");token.setBusinessType("DCC_CONTROLLED_FILE");token.setBusinessId(71200L);token.setVersionKey("A/1-2");
        when(onlyOfficePreviewTokenService.verifyControlledFile("signed-office-token",71200L)).thenReturn(token);
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        var binary=queryService.readOnlyOfficePreviewFile(71200L,"signed-office-token",auditContext("G07-OFFICE-CALLBACK"));
        assertArrayEquals("selected-office".getBytes(),binary.bytes());
        assertNull(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUser());
        file.setRequesterId(88L);
        var editorBinary=queryService.readOnlyOfficePreviewFile(71200L,"signed-office-token",auditContext("G07-OFFICE-EDITOR"));
        assertArrayEquals("selected-office".getBytes(),editorBinary.bytes());
        assertNull(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUser());
        org.mockito.Mockito.clearInvocations(fileService);
        stubFilePermission(10L,99L,DccFileCategoryPermissionActionEnum.EDIT,false,71200L);
        assertServiceException(()->queryService.readOnlyOfficePreviewFile(71200L,"signed-office-token",auditContext("G07-OFFICE-REVOKED")),CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService,never()).getFileContent(anyLong(),anyString());
        assertNull(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUser());
        assertNull(((ThreadLocal<?>)ReflectionTestUtils.getField(queryService,"bodyReadContext")).get());
    }

    @Test void g06_actualSignedOfficeTokenRejectsChangedExactSourceBeforeReadingBytes() throws Exception {
        g07LoginRequester();var file=lifecycleFile(71200L,"A/1-2","WORKING");file.setSourceFileId(72200L);file.setOriginalFileId(72200L);
        when(controlledFileMapper.selectById(71200L)).thenReturn(file);var context=g07DeclaredContextFor(71200L);
        var properties=new DccOnlyOfficePreviewProperties();properties.setBaseUrl("http://onlyoffice.local");properties.setPublicFileBaseUrl("http://preview.local");properties.setJwtSecret("g06-real-signed-office-secret");
        ReflectionTestUtils.setField(queryService,"onlyOfficePreviewProperties",properties);
        var actualTokens=new DccOnlyOfficePreviewTokenService();ReflectionTestUtils.setField(actualTokens,"properties",properties);ReflectionTestUtils.setField(queryService,"onlyOfficePreviewTokenService",actualTokens);
        when(fileMapper.selectById(72200L)).thenReturn(FileDO.builder().id(72200L).configId(1L).path("g06/exact-office.docx").name("exact.docx").type("application/docx").build());
        when(fileMapper.selectById(72201L)).thenReturn(FileDO.builder().id(72201L).configId(1L).path("g06/changed-office.docx").name("changed.docx").type("application/docx").build());
        when(fileService.getFileContent(1L,"g06/exact-office.docx")).thenReturn("signed-exact-body".getBytes());
        when(fileService.getFileContent(1L,"g06/changed-office.docx")).thenReturn("wrong-later-body".getBytes());
        var event=accessEvent(71200L,"A/1-2");event.setTenantId(31L);event.setPurpose(context.purpose());when(accessEventMapper.selectById(88001L)).thenReturn(event);
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(71200L,"A/1-2"));
        var issued=actualTokens.issueControlledFile(31L,99L,71200L,"A/1-2",88001L,context.purpose(),300L,72200L,
                new BusinessFileAccessReference("dcc","DCC_CONTROLLED_FILE",71200L,"A/1-2",31L,null),context);
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        assertArrayEquals("signed-exact-body".getBytes(),queryService.readOnlyOfficePreviewFile(71200L,issued.token(),auditContext("G06-OFFICE-EXACT")).bytes());
        org.mockito.Mockito.clearInvocations(fileService);file.setSourceFileId(72201L);
        assertServiceException(()->queryService.readOnlyOfficePreviewFile(71200L,issued.token(),auditContext("G06-OFFICE-SOURCE-CHANGED")),cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_VIEWER_TOKEN_CONTEXT_MISMATCH);
        verify(fileService,never()).getFileContent(anyLong(),anyString());
        assertNull(((ThreadLocal<?>)ReflectionTestUtils.getField(queryService,"bodyReadContext")).get());
    }

    /** Scenario-owned read facts used only by the migrated preview tests; no approval or signature writes. */
    private DccControlledFileBodyReadContext g07DeclaredContextFor(Long id) {
        g07LoginRequester();
        var file=controlledFileMapper.selectById(id);
        if(file==null) throw new IllegalStateException("preview scenario must declare its selected file");
        DccControlledFileBodyReadContext context;
        if("ACTIVE".equals(file.getStatus())) {
            if(file.getActivatedTime()==null) file.setActivatedTime(LocalDateTime.of(2026,10,1,10,1));
            context=DccControlledFileBodyReadContext.daily(id);
        } else {
            if(file.getMasterId()==null) file.setMasterId(700L);
            if(file.getCategoryId()==null) file.setCategoryId(10L);
            if(file.getFileTypeTaxonomyId()==null) file.setFileTypeTaxonomyId(66L);
            if(file.getFileNumber()==null) file.setFileNumber("SOP-001");
            var master=DccControlledFileMasterDO.builder().id(file.getMasterId()).tenantId(file.getTenantId())
                    .dccProjectCodeId(file.getDccProjectCodeId()).categoryId(file.getCategoryId())
                    .fileTypeTaxonomyLeafId(file.getFileTypeTaxonomyId()).normalizedFileNumber(file.getFileNumber()).build();
            when(controlledFileMasterMapper.selectById(file.getMasterId())).thenReturn(master);
            if("SUPERSEDED".equals(file.getStatus())||"OBSOLETE".equals(file.getStatus())) {
                context=new DccControlledFileBodyReadContext(DccControlledFileBodyReadContext.Intent.VERSION_HISTORY,id.toString(),file.getVersionNo(),null,null,null);
            } else {
                when(projectAccessService.hasProjectEditorOrOwner(99L,file.getDccProjectCodeId())).thenReturn(true);
                grantFixtureEditor(file, 99L);
                if("WORKING".equals(file.getStatus())) file.setProcessInstanceId(null);
                if(file.getProcessInstanceId()==null && !"WORKING".equals(file.getStatus())) file.setProcessInstanceId("g07-declared-round-"+id);
                String round=file.getProcessInstanceId();
                String type="REVISION".equals(file.getChangeType())?"REVISION":"UPLOAD";
                context=new DccControlledFileBodyReadContext(DccControlledFileBodyReadContext.Intent.AUTHORING,id.toString(),file.getVersionNo(),
                        round==null?null:type,round,null);
                if(round!=null) {
                    var guard=ReflectionTestUtils.getField(queryService,"detailAuthorizationGuard");
                    var processes=mock(cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService.class);
                    var rounds=mock(DccApplicationRoundService.class);var bound=mock(DccBoundWorkflowContractResolver.class);
                    ReflectionTestUtils.setField(guard,"bpmProcessInstanceService",processes);
                    ReflectionTestUtils.setField(guard,"applicationRoundService",rounds);ReflectionTestUtils.setField(guard,"boundWorkflowContractResolver",bound);
                    var history=mock(org.flowable.engine.history.HistoricProcessInstance.class);
                    when(processes.getHistoricProcessInstance(round)).thenReturn(history);
                    when(history.getId()).thenReturn(round);when(history.getTenantId()).thenReturn(file.getTenantId().toString());
                    when(history.getStartUserId()).thenReturn(file.getRequesterId().toString());when(history.getProcessDefinitionId()).thenReturn("definition-"+round);
                    when(rounds.require(type,id,round)).thenReturn(1);
                    when(bound.resolveRoundFlowContract(eq(file),any(DccApplicationRoundSummary.class))).thenReturn(
                            new DccBoundWorkflowContractResolver.RoundFlowContract(file.getTenantId(),id,type,1,round,
                                "UPLOAD".equals(type)?DccControlledFileProcessDefinitionKeys.UPLOAD:DccControlledFileProcessDefinitionKeys.REVISION,
                                "definition-"+round,"deployment-"+round,"declared-digest","PUBLIC_MATRIX_NATIVE_V1",
                                DccWorkflowDefinitionCatalog.FlowRule.PUBLIC_V5_TRAINING_AFTER_DOCUMENT_CONTROL,false,null,null,
                                DccBoundWorkflowContractResolver.RoundContractStatus.READY,null));
                }
            }
        }
        var event=accessEventMapper.selectOne(new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<DccControlledFileAccessEventDO>());
        if(event!=null) {event.setTenantId(file.getTenantId());event.setPurpose(context.purpose());event.setProcessInstanceId(context.bpmRound());}
        return context;
    }

    @Test
    void g07_sameRequesterCanReadExactWorkingBodyThroughAuthoringAndCannotReplayAsDaily() throws Exception {
        g07LoginRequester();
        var file = lifecycleFile(71009L, "A/1-2", "WORKING");
        grantFixtureEditor(file, 99L);
        file.setSourceFileId(72009L); file.setOriginalFileId(72009L);
        var context = new DccControlledFileBodyReadContext(DccControlledFileBodyReadContext.Intent.AUTHORING,
                "71009", "A/1-2", null, null, null);
        when(projectAccessService.hasProjectEditorOrOwner(99L, 300L)).thenReturn(true);
        var master = DccControlledFileMasterDO.builder().id(700L).tenantId(31L).dccProjectCodeId(300L)
                .categoryId(10L).fileTypeTaxonomyLeafId(66L).normalizedFileNumber("SOP-001").build();
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(master);
        when(controlledFileMapper.selectById(71009L)).thenReturn(file);
        when(fileMapper.selectById(72009L)).thenReturn(FileDO.builder().id(72009L).configId(1L)
                .path("g07/exact-authoring.pdf").name("exact-authoring.pdf").type("application/pdf").size((long)"exact-authoring".getBytes(StandardCharsets.UTF_8).length).build());
        when(watermarkService.build(99L, "preview", "exact-authoring.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        when(fileService.getFileContent(1L, "g07/exact-authoring.pdf")).thenReturn("exact-authoring".getBytes());
        var metadata=queryService.getPreviewMetadata(99L, 71009L, context, auditContext("G07-AUTHORING-META"));
        assertEquals(previewAccessResult().issuedAt().atOffset(java.time.ZoneOffset.UTC).format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME),metadata.getPreviewRegisteredAt());
        verify(previewAccessService).prepareSourceBoundAccess(argThat(request -> context.purpose().equals(request.purpose())
                && request.processInstanceId() == null && "A/1-2".equals(request.versionId())),
                eq(new DccPreviewSourceIdentity(72009L,1L,"g07/exact-authoring.pdf","exact-authoring.pdf","application/pdf",(long)"exact-authoring".getBytes(StandardCharsets.UTF_8).length)));
        var event = accessEvent(71009L, "A/1-2"); event.setTenantId(31L); event.setPurpose(context.purpose());
        when(accessEventMapper.selectOne(any())).thenReturn(event);
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(71009L, "A/1-2"));
        var binary = queryService.readPreviewFile(99L, 71009L, context, VIEWER_TOKEN, ACCESS_EVENT_CODE,
                WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE, auditContext("G07-AUTHORING-BINARY"));
        assertArrayEquals("exact-authoring".getBytes(), binary.bytes());
        verify(fileService).getFileContent(1L, "g07/exact-authoring.pdf");
        org.mockito.Mockito.clearInvocations(fileService);
        assertServiceException(() -> queryService.readPreviewFile(99L, 71009L, VIEWER_TOKEN, ACCESS_EVENT_CODE,
                WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE, auditContext("G07-REPLAY-DAILY")), CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService, never()).getFileContent(anyLong(), anyString());
        assertNull(ReflectionTestUtils.getField(queryService, "bodyReadContext") instanceof ThreadLocal<?> scope ? scope.get() : "missing");
    }

    @Test void g07_taskReaderUsesExactSelectedVersionAndCannotSwapTaskPurposeOnBinary() throws Exception {
        g07LoginRequester();
        var file=lifecycleFile(71201L,"A/2","PENDING_MATRIX_REVIEW");file.setRequesterId(88L);
        file.setSourceFileId(72201L);file.setProcessInstanceId("task-round-exact");
        when(controlledFileMapper.selectById(71201L)).thenReturn(file);
        var context=new DccControlledFileBodyReadContext(DccControlledFileBodyReadContext.Intent.APPROVAL_TASK,
                "71201","A/2","REVISION","task-round-exact","task-exact");
        var guard=ReflectionTestUtils.getField(queryService,"detailAuthorizationGuard");
        var processes=mock(cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService.class);
        var rounds=mock(DccApplicationRoundService.class);var bound=mock(DccBoundWorkflowContractResolver.class);
        ReflectionTestUtils.setField(guard,"bpmProcessInstanceService",processes);ReflectionTestUtils.setField(guard,"applicationRoundService",rounds);
        ReflectionTestUtils.setField(guard,"boundWorkflowContractResolver",bound);
        var history=mock(org.flowable.engine.history.HistoricProcessInstance.class);
        when(processes.getHistoricProcessInstance("task-round-exact")).thenReturn(history);
        when(history.getId()).thenReturn("task-round-exact");when(history.getTenantId()).thenReturn("31");
        when(history.getProcessDefinitionId()).thenReturn("task-definition-exact");when(history.getStartUserId()).thenReturn("88");
        when(history.getBusinessKey()).thenReturn("71201");
        var runtime=mock(org.flowable.engine.runtime.ProcessInstance.class);
        when(processes.getProcessInstance("task-round-exact")).thenReturn(runtime);
        when(runtime.getId()).thenReturn("task-round-exact");when(runtime.getTenantId()).thenReturn("31");
        when(runtime.getProcessDefinitionId()).thenReturn("task-definition-exact");when(runtime.getBusinessKey()).thenReturn("71201");
        when(rounds.require("REVISION",71201L,"task-round-exact")).thenReturn(2);
        when(bound.resolveRoundFlowContract(eq(file),any(DccApplicationRoundSummary.class))).thenReturn(
            new DccBoundWorkflowContractResolver.RoundFlowContract(31L,71201L,"REVISION",2,"task-round-exact",
                DccControlledFileProcessDefinitionKeys.REVISION,"task-definition-exact","deployment","digest","PUBLIC_MATRIX_NATIVE_V1",
                DccWorkflowDefinitionCatalog.FlowRule.PUBLIC_V5_TRAINING_AFTER_DOCUMENT_CONTROL,false,null,null,
                DccBoundWorkflowContractResolver.RoundContractStatus.READY,null));
        var task=mock(Task.class);when(task.getId()).thenReturn("task-exact");when(task.getTenantId()).thenReturn("31");
        when(task.getProcessInstanceId()).thenReturn("task-round-exact");when(task.getProcessDefinitionId()).thenReturn("task-definition-exact");
        when(task.getAssignee()).thenReturn("99");when(bpmTaskService.getTask("task-exact")).thenReturn(task);
        when(fileMapper.selectById(72201L)).thenReturn(FileDO.builder().id(72201L).configId(1L)
                .path("g07/task-exact.pdf").name("task-exact.pdf").type("application/pdf").size((long)"exact-task-version".getBytes(StandardCharsets.UTF_8).length).build());
        when(watermarkService.build(99L,"preview","task-exact.pdf")).thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        queryService.getPreviewMetadata(99L,71201L,context,auditContext("G07-TASK-META"));
        verify(previewAccessService).prepareSourceBoundAccess(argThat(request->context.purpose().equals(request.purpose())
                && "task-round-exact".equals(request.processInstanceId()) && "A/2".equals(request.versionId())),
                eq(new DccPreviewSourceIdentity(72201L,1L,"g07/task-exact.pdf","task-exact.pdf","application/pdf",(long)"exact-task-version".getBytes(StandardCharsets.UTF_8).length)));
        var event=accessEvent(71201L,"A/2");event.setTenantId(31L);event.setProcessInstanceId("task-round-exact");event.setPurpose(context.purpose());
        when(accessEventMapper.selectOne(any())).thenReturn(event);when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(71201L,"A/2"));
        when(fileService.getFileContent(1L,"g07/task-exact.pdf")).thenReturn("exact-task-version".getBytes());
        assertArrayEquals("exact-task-version".getBytes(),queryService.readPreviewFile(99L,71201L,context,VIEWER_TOKEN,
            ACCESS_EVENT_CODE,WATERMARK_TRACE_CODE,VIEWER_TOKEN_ID,VIEWER_TOKEN_NONCE,auditContext("G07-TASK-BINARY")).bytes());
        org.mockito.Mockito.clearInvocations(fileService);
        when(task.getAssignee()).thenReturn("88");
        assertServiceException(()->queryService.readPreviewFile(99L,71201L,context,VIEWER_TOKEN,ACCESS_EVENT_CODE,
                WATERMARK_TRACE_CODE,VIEWER_TOKEN_ID,VIEWER_TOKEN_NONCE,auditContext("G07-TASK-REVOKED")),CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService,never()).getFileContent(anyLong(),anyString());
    }

    @Test void g06_delayedConfirmationTaskReadsExactSourceAndCannotReplayAsDailyOrAnotherRound() throws Exception {
        g07LoginRequester();
        var file=lifecycleFile(71201L,"A/2","PENDING_DELAYED_EFFECTIVE_CONFIRM");file.setRequesterId(88L);
        file.setSourceFileId(72201L);file.setProcessInstanceId("task-round-exact");
        when(controlledFileMapper.selectById(71201L)).thenReturn(file);
        var context=new DccControlledFileBodyReadContext(DccControlledFileBodyReadContext.Intent.APPROVAL_TASK,
                "71201","A/2","REVISION","task-round-exact","task-exact");
        var guard=ReflectionTestUtils.getField(queryService,"detailAuthorizationGuard");
        var processes=mock(cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService.class);
        var rounds=mock(DccApplicationRoundService.class);var bound=mock(DccBoundWorkflowContractResolver.class);
        ReflectionTestUtils.setField(guard,"bpmProcessInstanceService",processes);ReflectionTestUtils.setField(guard,"applicationRoundService",rounds);
        ReflectionTestUtils.setField(guard,"boundWorkflowContractResolver",bound);
        var history=mock(org.flowable.engine.history.HistoricProcessInstance.class);
        when(processes.getHistoricProcessInstance("task-round-exact")).thenReturn(history);
        when(history.getId()).thenReturn("task-round-exact");when(history.getTenantId()).thenReturn("31");
        when(history.getProcessDefinitionId()).thenReturn("task-definition-exact");when(history.getStartUserId()).thenReturn("88");
        when(history.getBusinessKey()).thenReturn("71201");
        var runtime=mock(org.flowable.engine.runtime.ProcessInstance.class);
        when(processes.getProcessInstance("task-round-exact")).thenReturn(runtime);
        when(runtime.getId()).thenReturn("task-round-exact");when(runtime.getTenantId()).thenReturn("31");
        when(runtime.getProcessDefinitionId()).thenReturn("task-definition-exact");when(runtime.getBusinessKey()).thenReturn("71201");
        when(rounds.require("REVISION",71201L,"task-round-exact")).thenReturn(2);
        when(bound.resolveRoundFlowContract(eq(file),any(DccApplicationRoundSummary.class))).thenReturn(
            new DccBoundWorkflowContractResolver.RoundFlowContract(31L,71201L,"REVISION",2,"task-round-exact",
                DccControlledFileProcessDefinitionKeys.REVISION,"task-definition-exact","deployment","digest","PUBLIC_MATRIX_NATIVE_V1",
                DccWorkflowDefinitionCatalog.FlowRule.PUBLIC_V5_TRAINING_AFTER_DOCUMENT_CONTROL,false,null,null,
                DccBoundWorkflowContractResolver.RoundContractStatus.READY,null));
        var task=mock(Task.class);when(task.getId()).thenReturn("task-exact");when(task.getTenantId()).thenReturn("31");
        when(task.getProcessInstanceId()).thenReturn("task-round-exact");when(task.getProcessDefinitionId()).thenReturn("task-definition-exact");
        when(task.getAssignee()).thenReturn("99");when(bpmTaskService.getTask("task-exact")).thenReturn(task);
        when(fileMapper.selectById(72201L)).thenReturn(FileDO.builder().id(72201L).configId(1L)
                .path("g07/task-exact.pdf").name("task-exact.pdf").type("application/pdf").size((long)"exact-task-version".getBytes(StandardCharsets.UTF_8).length).build());
        when(watermarkService.build(99L,"preview","task-exact.pdf")).thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        queryService.getPreviewMetadata(99L,71201L,context,auditContext("G07-TASK-META"));
        verify(previewAccessService).prepareSourceBoundAccess(argThat(request->context.purpose().equals(request.purpose())
                && "task-round-exact".equals(request.processInstanceId()) && "A/2".equals(request.versionId())),
                eq(new DccPreviewSourceIdentity(72201L,1L,"g07/task-exact.pdf","task-exact.pdf","application/pdf",(long)"exact-task-version".getBytes(StandardCharsets.UTF_8).length)));
        var event=accessEvent(71201L,"A/2");event.setTenantId(31L);event.setProcessInstanceId("task-round-exact");event.setPurpose(context.purpose());
        when(accessEventMapper.selectOne(any())).thenReturn(event);when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(71201L,"A/2"));
        when(fileService.getFileContent(1L,"g07/task-exact.pdf")).thenReturn("exact-task-version".getBytes());
        assertArrayEquals("exact-task-version".getBytes(),queryService.readPreviewFile(99L,71201L,context,VIEWER_TOKEN,
            ACCESS_EVENT_CODE,WATERMARK_TRACE_CODE,VIEWER_TOKEN_ID,VIEWER_TOKEN_NONCE,auditContext("G07-TASK-BINARY")).bytes());
        org.mockito.Mockito.clearInvocations(fileService);
        when(task.getAssignee()).thenReturn("88");
        assertServiceException(()->queryService.readPreviewFile(99L,71201L,context,VIEWER_TOKEN,ACCESS_EVENT_CODE,
                WATERMARK_TRACE_CODE,VIEWER_TOKEN_ID,VIEWER_TOKEN_NONCE,auditContext("G07-TASK-REVOKED")),CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService,never()).getFileContent(anyLong(),anyString());
    }


    @Test void g07_nullFormalRegistrationTimeCannotIssueSuccessfulMetadata() {
        g07LoginRequester();
        var file=lifecycleFile(71202L,"A/1","ACTIVE");file.setPublishedFileId(72202L);
        when(controlledFileMapper.selectById(71202L)).thenReturn(file);
        when(fileMapper.selectById(72202L)).thenReturn(FileDO.builder().id(72202L).configId(1L).path("g07/exact.pdf").name("exact.pdf").type("application/pdf").size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(watermarkService.build(99L,"preview","exact.pdf")).thenReturn(DccControlledPreviewWatermarkRespVO.builder().build());
        var normal=previewAccessResult();
        when(previewAccessService.prepareSourceBoundAccess(any(),any(DccPreviewSourceIdentity.class))).thenReturn(new DccPreviewAccessResult(normal.accessEventId(),normal.accessEventCode(),
                normal.watermarkTraceId(),normal.watermarkTraceCode(),normal.viewerToken(),normal.viewerTokenId(),normal.viewerTokenNonce(),
                null,normal.expiresAt(),normal.watermarkPayloadJson()));
        assertServiceException(()->queryService.getPreviewMetadata(99L,71202L,auditContext("G07-NO-FORMAL-REGISTRATION")),
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_VIEWER_TOKEN_INVALID);
    }

    @Test
    void getControlledFile_workingRequesterCanPreviewSourceButCannotDownload() {
        DccControlledFileDO working = lifecycleFile(1040L, "A/2",
                DccControlledFileStatusEnum.WORKING.getStatus());
        working.setSourceFileId(7040L);
        working.setOriginalFileId(6040L);
        when(controlledFileMapper.selectById(1040L)).thenReturn(working);
        when(fileMapper.selectById(7040L)).thenReturn(FileDO.builder()
                .id(7040L)
                .name("working-source.docx")
                .type("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .build());
        stubEmptyDetailRelations(1040L);

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 1040L);

        assertTrue(Boolean.TRUE.equals(respVO.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanDownload()));
        assertNull(respVO.getPreviewUnavailableReason());
        assertTrue(respVO.getActionProjection().getAllowedActions().contains("PREVIEW"));
        assertFalse(respVO.getActionProjection().getAllowedActions().contains("DOWNLOAD"));
    }

    @Test
    void getControlledFile_anotherEditorCanPreviewWorkingSource() {
        var working = lifecycleFile(1040L, "A/1-1", "WORKING");
        working.setRequesterId(88L); working.setSourceFileId(7040L); working.setOriginalFileId(6040L);
        grantFixtureEditor(working,99L);
        when(controlledFileMapper.selectById(1040L)).thenReturn(working);
        when(fileMapper.selectById(7040L)).thenReturn(FileDO.builder().id(7040L).name("working-source.docx")
                .type("application/vnd.openxmlformats-officedocument.wordprocessingml.document").build());
        stubEmptyDetailRelations(1040L);

        var response = queryService.getControlledFile(99L,1040L);

        assertTrue(response.getCanPreview());
        assertTrue(response.getActionProjection().getAllowedActions().contains("PREVIEW"));
        assertFalse(response.getCanDownload());
    }

    @Test
    void readPreviewFile_workingRequesterReadsSourceBinary() throws Exception {
        DccControlledFileDO working = lifecycleFile(1041L, "A/2",
                DccControlledFileStatusEnum.WORKING.getStatus());
        working.setSourceFileId(7041L);
        working.setOriginalFileId(6041L);
        when(controlledFileMapper.selectById(1041L)).thenReturn(working);
        when(fileMapper.selectById(7041L)).thenReturn(FileDO.builder()
                .id(7041L)
                .configId(1L)
                .path("dcc/source/working-source.pdf")
                .name("working-source.pdf")
                .type("application/pdf")
                .size((long)"working-source".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L, "dcc/source/working-source.pdf"))
                .thenReturn("working-source".getBytes());
        when(watermarkService.build(99L, "preview", "working-source.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(1041L, "A/2"));
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(1041L, "A/2"));

        DccControlledFileBinary binary = queryService.readPreviewFile(99L, 1041L, g07DeclaredContextFor(1041L),
                VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("working-source.pdf", binary.fileName());
        assertArrayEquals("working-source".getBytes(), binary.bytes());
        assertEquals("preview", binary.watermark().getPurpose());
    }

    @Test
    void readPreviewFile_workingDrawingRequesterReadsCurrentDrawingPdfBinary() throws Exception {
        byte[] pdfBytes = "%PDF-current-drawing".getBytes(StandardCharsets.UTF_8);
        DccControlledFileDO working = lifecycleFile(1045L, "A/2",
                DccControlledFileStatusEnum.WORKING.getStatus());
        working.setSourceFileId(7045L);
        working.setOriginalFileId(6045L);
        working.setDrawingPdfFileId(8045L);
        when(controlledFileMapper.selectById(1045L)).thenReturn(working);
        when(fileMapper.selectById(7045L)).thenReturn(FileDO.builder()
                .id(7045L)
                .configId(1L)
                .path("dcc/source/a2-drawing.dwg")
                .name("a2-drawing.dwg")
                .type("application/acad")
                .build());
        when(fileMapper.selectById(8045L)).thenReturn(FileDO.builder()
                .id(8045L)
                .configId(1L)
                .path("dcc/drawing/a2-drawing.pdf")
                .name("a2-drawing.pdf")
                .type("application/pdf")
                .size((long)"%PDF-current-drawing".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L, "dcc/drawing/a2-drawing.pdf")).thenReturn(pdfBytes);
        when(watermarkService.build(99L, "preview", "a2-drawing.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(1045L, "A/2"));
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(1045L, "A/2"));

        DccControlledFileBinary binary = queryService.readPreviewFile(99L, 1045L, g07DeclaredContextFor(1045L),
                VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                auditContext(PREVIEW_REQUEST_ID));

        assertEquals("a2-drawing.pdf", binary.fileName());
        assertEquals("application/pdf", binary.contentType());
        assertArrayEquals(pdfBytes, binary.bytes());
        assertEquals("preview", binary.watermark().getPurpose());
        verify(fileService, never()).getFileContent(1L, "dcc/source/a2-drawing.dwg");
        verify(businessFileAccessService, atLeastOnce()).assertAllowed(argThat(request ->
                BusinessFileAccessOperation.PREVIEW.equals(request.operation())
                        && Long.valueOf(8045L).equals(request.fileId())));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"dwg", "sldprt", "sldasm", "slddrw"})
    void getControlledFile_workingDrawingWithoutExtraPdfReturnsRealSourceKind(String extension) {
        DccControlledFileDO working = lifecycleFile(1046L, "A/2",
                DccControlledFileStatusEnum.WORKING.getStatus());
        working.setSourceFileId(7046L);
        working.setOriginalFileId(6046L);
        working.setDrawingPdfFileId(null);
        when(controlledFileMapper.selectById(1046L)).thenReturn(working);
        when(fileMapper.selectById(7046L)).thenReturn(FileDO.builder()
                .id(7046L)
                .configId(1L)
                .path("dcc/source/a2-source." + extension)
                .name("a2-source." + extension)
                .type("application/acad")
                .build());
        stubEmptyDetailRelations(1046L);

        DccControlledFileRespVO response = queryService.getControlledFile(99L, 1046L);

        assertEquals(1046L, response.getId());
        assertEquals("DOWNLOAD_ONLY", response.getPreviewKind());
        assertNull(response.getPreviewUnavailableReason());
        assertTrue(Boolean.TRUE.equals(response.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(response.getCanDownload()));

        verify(businessFileAccessService, never()).assertAllowed(argThat(request ->
                Long.valueOf(7046L).equals(request.fileId())));
        verify(previewAccessService, never()).prepareAccess(any(DccPreviewAccessRequest.class));
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
    }

    @Test
    void getControlledFile_readyToPublishDocControlCanPreviewStampedArtifactButCannotDownload() {
        DccControlledFileDO ready = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(1042L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(7042L)
                .stampedFileId(7042L)
                .title("Ready to publish")
                .fileNumber("SOP-1042")
                .versionNo("B/1")
                .status(DccControlledFileStatusEnum.READY_TO_PUBLISH.getStatus())
                .build();
        when(controlledFileMapper.selectById(1042L)).thenReturn(ready);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(permissionSupport.hasCategoryPermission(10L, 99L, DccFileCategoryPermissionActionEnum.APPROVE))
                .thenReturn(true);
        when(permissionApi.hasAnyPermissions(99L, "dcc:controlled-file:approve")).thenReturn(true);
        when(fileMapper.selectById(7042L)).thenReturn(FileDO.builder()
                .id(7042L)
                .name("ready-stamped.pdf")
                .type("application/pdf")
                .build());
        stubEmptyDetailRelations(1042L);

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 1042L);

        assertFalse(Boolean.TRUE.equals(respVO.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanDownload()));
        assertNull(respVO.getPreviewUnavailableReason());
        assertFalse(respVO.getActionProjection().getAllowedActions().contains("PREVIEW"));
        assertFalse(respVO.getActionProjection().getAllowedActions().contains("DOWNLOAD"));
    }

    @Test
    void readPreviewFile_readyToPublishDocControlReadsStampedBinary() throws Exception {
        when(controlledFileMapper.selectById(1043L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(1043L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(7043L)
                .stampedFileId(7043L)
                .fileNumber("SOP-1043")
                .versionNo("B/1")
                .status(DccControlledFileStatusEnum.READY_TO_PUBLISH.getStatus())
                .build());
        when(permissionSupport.hasCategoryPermission(10L, 99L, DccFileCategoryPermissionActionEnum.APPROVE))
                .thenReturn(true);
        when(fileMapper.selectById(7043L)).thenReturn(FileDO.builder()
                .id(7043L)
                .configId(1L)
                .path("dcc/stamped/ready-stamped.pdf")
                .name("ready-stamped.pdf")
                .type("application/pdf")
                .size((long)"ready-stamped".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L, "dcc/stamped/ready-stamped.pdf"))
                .thenReturn("ready-stamped".getBytes());
        when(watermarkService.build(99L, "preview", "ready-stamped.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());
        when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(1043L, "B/1"));
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(1043L, "B/1"));

        assertServiceException(() -> queryService.readPreviewFile(99L,1043L,VIEWER_TOKEN,ACCESS_EVENT_CODE,WATERMARK_TRACE_CODE,VIEWER_TOKEN_ID,VIEWER_TOKEN_NONCE,auditContext(PREVIEW_REQUEST_ID)),CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService,never()).getFileContent(1L,"dcc/stamped/ready-stamped.pdf");
    }

    @Test
    void readPreviewFile_readyToPublishOrdinaryReaderIsDeniedBeforeContentRead() throws Exception {
        when(controlledFileMapper.selectById(1044L)).thenReturn(DccControlledFileDO.builder()
                .id(1044L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(7044L)
                .stampedFileId(7044L)
                .fileNumber("SOP-1044")
                .versionNo("B/1")
                .status(DccControlledFileStatusEnum.READY_TO_PUBLISH.getStatus())
                .build());

        assertServiceException(() -> queryService.readPreviewFile(120L, 1044L,
                        VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                        auditContext(PREVIEW_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(fileMapper, never()).selectById(7044L);
        verify(fileService, never()).getFileContent(any(), any());
    }

    @Test
    void readPreviewFile_pendingRevisionSnapshotParticipantReadsOriginalBinaryWithoutCategoryReviewApprovePermission() throws Exception {
        when(fileMapper.selectById(602L)).thenReturn(FileDO.builder()
                .id(602L)
                .configId(1L)
                .path("dcc/original/pending-snapshot.pdf")
                .name("pending-snapshot.pdf")
                .type("application/pdf")
                .size((long)"pending-snapshot".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L, "dcc/original/pending-snapshot.pdf"))
                .thenReturn("pending-snapshot".getBytes());
        when(watermarkService.build(99L, "preview", "pending-snapshot.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder()
                        .label("受控预览")
                        .text("受控预览 | pending-snapshot.pdf")
                        .actorName("Quality User")
                        .actorAccount("quality.user")
                        .timestamp("2026-06-22 11:30:00")
                        .purpose("preview")
                        .overlay(DccControlledPreviewWatermarkOverlayRespVO.builder()
                                .textColor("#6b7280")
                                .opacity(0.18D)
                                .rotationDeg(-24)
                                .gapX(260)
                                .gapY(180)
                                .fontSize(18)
                                .build())
                        .build());
        when(controlledFileMapper.selectById(906L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(906L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .originalFileId(602L)
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .build());
        when(routeSnapshotMapper.selectListByControlledFileId(906L)).thenReturn(List.of(
                DccControlledFileRouteSnapshotDO.builder()
                        .id(1002L)
                        .controlledFileId(906L)
                        .stageNo(2)
                        .stageCode("MATRIX_REVIEW")
                        .resolvedUserIds("99,100")
                        .build()));
        when(permissionSupport.hasCategoryPermission(10L, 99L, DccFileCategoryPermissionActionEnum.REVIEW))
                .thenReturn(false);
        when(permissionSupport.hasCategoryPermission(10L, 99L, DccFileCategoryPermissionActionEnum.APPROVE))
                .thenReturn(false);
        when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(906L, "1.0"));
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(906L, "1.0"));

        assertServiceException(() -> queryService.readPreviewFile(99L,906L,VIEWER_TOKEN,ACCESS_EVENT_CODE,WATERMARK_TRACE_CODE,VIEWER_TOKEN_ID,VIEWER_TOKEN_NONCE,auditContext(PREVIEW_REQUEST_ID)),CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService,never()).getFileContent(anyLong(),anyString());
    }

    @Test
    void readPreviewFile_pendingRevisionFutureStageParticipantDenied() throws Exception {
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(controlledFileMapper.selectById(906L)).thenReturn(DccControlledFileDO.builder()
                .id(906L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .originalFileId(602L)
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .build());
        when(routeSnapshotMapper.selectListByControlledFileId(906L)).thenReturn(List.of(
                DccControlledFileRouteSnapshotDO.builder()
                        .id(1002L)
                        .controlledFileId(906L)
                        .stageNo(2)
                        .stageCode("MATRIX_REVIEW")
                        .resolvedUserIds("100")
                        .build(),
                DccControlledFileRouteSnapshotDO.builder()
                        .id(1003L)
                        .controlledFileId(906L)
                        .stageNo(3)
                        .stageCode("MATRIX_APPROVAL")
                        .resolvedUserIds("99")
                        .build()));

        assertServiceException(() -> queryService.readPreviewFile(99L, 906L,
                        VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                        auditContext(PREVIEW_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(fileMapper, never()).selectById(602L);
    }

    @Test
    void readDownloadFile_supersededRevisionDenied() {
        when(controlledFileMapper.selectById(901L)).thenReturn(DccControlledFileDO.builder()
                .id(901L)
                .categoryId(10L)
                .publishedFileId(502L)
                .status(DccControlledFileStatusEnum.SUPERSEDED.getStatus())
                .build());

        assertServiceException(() -> queryService.readDownloadFile(99L, 901L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.any(DccControlledFileAccessLogDO.class));
    }

    @Test void archiveDocumentControlDownloadsPublishedBytesWithoutOriginalProjectScope() throws Exception {
        var file=DccControlledFileDO.builder().id(901L).tenantId(31L).dccProjectCodeId(999L)
                .categoryId(10L).publishedFileId(502L).originalFileId(503L).versionNo("A.1").status("SUPERSEDED").build();
        when(controlledFileMapper.selectById(901L)).thenReturn(file);
        lenient().when(archiveAccess.canRead(99L,file)).thenReturn(true);
        when(archiveAccess.canDownload(99L,file,null)).thenReturn(true);
        when(fileMapper.selectById(502L)).thenReturn(FileDO.builder().id(502L).configId(1L)
                .path("dcc/published/archived.pdf").name("archived.pdf").type("application/pdf").build());
        var original=new java.io.ByteArrayOutputStream();
        try(var pdf=new org.apache.pdfbox.pdmodel.PDDocument()) {
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.save(original);
        }
        byte[] signedBytes=original.toByteArray();
        ReflectionTestUtils.setField(queryService,"archiveStamp",new DccPdfStampService());
        when(fileService.getFileContent(1L,"dcc/published/archived.pdf")).thenReturn(signedBytes);
        stubDownloadAccessEventInsert(88018L);stubDownloadRecordInsert(98018L);
        var result=queryService.readDownloadFile(99L,901L,true,DOWNLOAD_REQUEST_ID,auditContext(DOWNLOAD_REQUEST_ID));
        try(var pdf=org.apache.pdfbox.pdmodel.PDDocument.load(result.bytes())) {
            assertTrue(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf).contains("作废"));
        }
        verify(fileMapper,never()).selectById(503L);
        verify(archiveAccess).canDownload(99L,file,null);
    }

    @Test void archiveAccessDenialStopsAttachmentBeforeReadingBytes() {
        var file=DccControlledFileDO.builder().id(901L).tenantId(31L).dccProjectCodeId(999L)
                .categoryId(10L).publishedFileId(502L).versionNo("A.1").status("SUPERSEDED").build();
        when(controlledFileMapper.selectById(901L)).thenReturn(file);
        when(archiveAccess.canDownload(99L,file,77L)).thenReturn(false);
        assertServiceException(()->queryService.readAttachmentDownloadFile(99L,901L,77L,true,
                DOWNLOAD_REQUEST_ID,auditContext(DOWNLOAD_REQUEST_ID)),CONTROLLED_FILE_ACCESS_DENIED);
        verify(attachmentService,never()).getAttachment(anyLong(),anyLong());
    }

    @Test
    void getPreviewMetadata_missingPublishedArtifactStillAuthorizesBeforeProjection() {
        when(controlledFileMapper.selectById(996L)).thenReturn(DccControlledFileDO.builder()
                .id(996L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(7006L)
                .fileName("restricted.docx")
                .versionNo("V1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        when(businessFileAccessService.assertAllowed(any(BusinessFileAccessRequest.class)))
                .thenThrow(new BusinessFileAccessDeniedException("denied",
                        BusinessFileAccessOperation.PREVIEW, 7006L, "dcc"));

        assertServiceException(() -> queryService.getPreviewMetadata(99L, 996L,
                        auditContext(PREVIEW_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(fileMapper, never()).selectById(any());
        verify(watermarkService, never()).build(any(), any(), any());
        verify(previewAccessService, never()).prepareAccess(any());
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
        verify(onlyOfficePreviewTokenService, never()).issueControlledFile(anyLong(), anyLong(), anyLong(),
                anyString(), anyLong(), anyString(), anyLong(), anyLong(), any(BusinessFileAccessReference.class));
    }

    @Test
    void readDownloadFile_businessGateDenialStopsBeforeAccessEventRecordAndBytes() throws Exception {
        stubActiveDownloadFile(919L, 520L, "gate-denied.pdf");
        when(businessFileAccessService.assertAllowed(any(BusinessFileAccessRequest.class)))
                .thenThrow(new BusinessFileAccessDeniedException("denied",
                        BusinessFileAccessOperation.DOWNLOAD, 520L, "dcc"));

        assertServiceException(() -> queryService.readDownloadFile(99L, 919L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(accessEventMapper, never()).insert(any(DccControlledFileAccessEventDO.class));
        verify(downloadRecordMapper, never()).insert(any(DccControlledFileDownloadRecordDO.class));
        verify(fileService, never()).getFileContent(any(), any());
    }

    @Test
    void readDownloadFile_withoutWarningConfirmationDeniedBeforeContentRead() {
        when(controlledFileMapper.selectById(904L)).thenReturn(DccControlledFileDO.builder()
                .id(904L)
                .categoryId(10L)
                .publishedFileId(505L)
                .fileNumber("SOP-004")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());

        assertServiceException(() -> queryService.readDownloadFile(99L, 904L, false, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                CONTROLLED_FILE_DOWNLOAD_WARNING_UNCONFIRMED);

        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "WARNING_UNCONFIRMED".equals(log.getReason())));
    }

    @Test
    void readDownloadFile_rejectsMissingDownloadRequestIdBeforeSourceRead() throws Exception {
        assertServiceException(() -> queryService.readDownloadFile(99L, 904L, true, " ",
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_REQUEST_ID_REQUIRED);

        verify(downloadRecordMapper, never()).selectOne(any());
        verify(controlledFileMapper, never()).selectById(any());
        verify(accessEventMapper, never()).insert(any(DccControlledFileAccessEventDO.class));
        verify(downloadRecordMapper, never()).insert(any(DccControlledFileDownloadRecordDO.class));
        verify(fileService, never()).getFileContent(anyLong(), anyString());
    }

    @Test
    void readDownloadFile_rejectsReusedDownloadRequestIdBeforeSourceRead() throws Exception {
        when(downloadRecordMapper.selectOne(any())).thenReturn(DccControlledFileDownloadRecordDO.builder()
                .id(1001L)
                .downloadRequestId(DOWNLOAD_REQUEST_ID)
                .build());

        assertServiceException(() -> queryService.readDownloadFile(99L, 904L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_REQUEST_ID_REUSED);

        verify(controlledFileMapper, never()).selectById(any());
        verify(accessEventMapper, never()).insert(any(DccControlledFileAccessEventDO.class));
        verify(downloadRecordMapper, never()).insert(any(DccControlledFileDownloadRecordDO.class));
        verify(fileService, never()).getFileContent(anyLong(), anyString());
    }

    @Test
    void readDownloadFile_failsClosedWhenAccessEventInsertReturnsZero() throws Exception {
        stubActiveDownloadFile(910L, 511L, "audit-event-zero.pdf");
        when(accessEventMapper.insert(any(DccControlledFileAccessEventDO.class))).thenReturn(0);

        assertServiceException(() -> queryService.readDownloadFile(99L, 910L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_AUDIT_RECORD_FAILED);

        verify(downloadRecordMapper, never()).insert(any(DccControlledFileDownloadRecordDO.class));
        verify(fileService, never()).getFileContent(anyLong(), anyString());
    }

    @Test
    void readDownloadFile_failsClosedWhenAccessEventIdIsNotBackfilled() throws Exception {
        stubActiveDownloadFile(911L, 512L, "audit-event-id-null.pdf");
        when(accessEventMapper.insert(any(DccControlledFileAccessEventDO.class))).thenReturn(1);

        assertServiceException(() -> queryService.readDownloadFile(99L, 911L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_AUDIT_RECORD_FAILED);

        verify(downloadRecordMapper, never()).insert(any(DccControlledFileDownloadRecordDO.class));
        verify(fileService, never()).getFileContent(anyLong(), anyString());
    }

    @Test
    void readDownloadFile_failsClosedWhenDownloadRecordInsertReturnsZero() throws Exception {
        stubActiveDownloadFile(912L, 513L, "download-record-zero.pdf");
        stubDownloadAccessEventInsert(88012L);
        when(downloadRecordMapper.insert(any(DccControlledFileDownloadRecordDO.class))).thenReturn(0);

        assertServiceException(() -> queryService.readDownloadFile(99L, 912L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_AUDIT_RECORD_FAILED);

        verify(fileService, never()).getFileContent(anyLong(), anyString());
    }

    @Test
    void readDownloadFile_failsClosedWhenDownloadRecordIdIsNotBackfilled() throws Exception {
        stubActiveDownloadFile(913L, 514L, "download-record-id-null.pdf");
        stubDownloadAccessEventInsert(88013L);
        when(downloadRecordMapper.insert(any(DccControlledFileDownloadRecordDO.class))).thenReturn(1);

        assertServiceException(() -> queryService.readDownloadFile(99L, 913L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_AUDIT_RECORD_FAILED);

        verify(fileService, never()).getFileContent(anyLong(), anyString());
    }

    @Test
    void readDownloadFile_concurrentDuplicateDownloadRecordInsertReturnsRequestIdReused() throws Exception {
        stubActiveDownloadFile(914L, 515L, "download-record-duplicate.pdf");
        stubDownloadAccessEventInsert(88014L);
        when(downloadRecordMapper.insert(any(DccControlledFileDownloadRecordDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate download_request_id"));

        assertServiceException(() -> queryService.readDownloadFile(99L, 914L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_REQUEST_ID_REUSED);

        verify(fileService, never()).getFileContent(anyLong(), anyString());
    }

    @Test
    void readDownloadFile_prefixRecordRequiresExplicitCategoryDownloadPermission() throws Exception {
        when(controlledFileMapper.selectById(905L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(905L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(506L)
                .fileNumber("INT/RE-001")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        assertServiceException(() -> queryService.readDownloadFile(99L, 905L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(permissionSupport).hasFilePermission(permissionFile(10L, 905L), eq(99L), eq(DccFileCategoryPermissionActionEnum.DOWNLOAD));
        verify(fileService, never()).getFileContent(1L, "dcc/published/system-record.pdf");
        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "DOWNLOAD".equals(log.getActionType())
                        && "DENIED".equals(log.getResult())
                        && "ACCESS_DENIED".equals(log.getReason())));
    }

    @Test
    void readDownloadFile_returnsOpenableControlledPdfDirectly() throws Exception {
        byte[] pdfBytes = "%PDF-1.7 controlled copy".getBytes(StandardCharsets.UTF_8);
        String pdfSha256 = sha256Hex(pdfBytes);
        stubActiveDownloadFile(918L, 519L, "openable-controlled.pdf");
        stubDownloadAccessEventInsert(88018L);
        stubDownloadRecordInsert(98018L);
        when(fileService.getFileContent(1L, "dcc/published/openable-controlled.pdf")).thenReturn(pdfBytes);

        DccDownloadFileBinary result = queryService.readDownloadFile(99L, 918L, true, DOWNLOAD_REQUEST_ID,
                auditContext(DOWNLOAD_REQUEST_ID));

        assertEquals("openable-controlled.pdf", result.fileName());
        assertEquals("application/pdf", result.contentType());
        assertArrayEquals(pdfBytes, result.bytes());
        assertEquals(DOWNLOAD_REQUEST_ID, result.downloadRequestId());
        assertEquals(pdfSha256, result.plainSha256());
        verify(fileService).getFileContent(1L, "dcc/published/openable-controlled.pdf");
        verify(downloadRecordMapper).updateById(org.mockito.ArgumentMatchers.<DccControlledFileDownloadRecordDO>argThat(record ->
                Long.valueOf(98018L).equals(record.getId())
                        && "READY".equals(record.getDownloadStatus())
                        && pdfSha256.equals(record.getPlainSha256())
                        && record.getReturnedAt() != null));
        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "DOWNLOAD".equals(log.getActionType())
                        && "ALLOWED".equals(log.getResult())
                        && "OK".equals(log.getReason())));
    }

    @Test
    void readDownloadFile_createsEventAndRecordBeforePdfReadAndReturnsOpenablePdf() throws Exception {
        byte[] pdfBytes = "%PDF-1.7 contract-source".getBytes(StandardCharsets.UTF_8);
        String pdfSha256 = sha256Hex(pdfBytes);
        stubActiveDownloadFile(908L, 509L, "contract-source.pdf");
        stubDownloadAccessEventInsert(88008L);
        stubDownloadRecordInsert(98008L);
        when(fileService.getFileContent(1L, "dcc/published/contract-source.pdf")).thenReturn(pdfBytes);

        DccDownloadFileBinary result = queryService.readDownloadFile(99L, 908L, true, DOWNLOAD_REQUEST_ID,
                auditContext(DOWNLOAD_REQUEST_ID));

        assertEquals("contract-source.pdf", result.fileName());
        assertEquals("application/pdf", result.contentType());
        assertArrayEquals(pdfBytes, result.bytes());
        assertEquals(DOWNLOAD_REQUEST_ID, result.downloadRequestId());
        assertEquals(pdfSha256, result.plainSha256());

        ArgumentCaptor<DccControlledFileAccessEventDO> eventCaptor =
                ArgumentCaptor.forClass(DccControlledFileAccessEventDO.class);
        ArgumentCaptor<DccControlledFileDownloadRecordDO> insertedRecordCaptor =
                ArgumentCaptor.forClass(DccControlledFileDownloadRecordDO.class);
        ArgumentCaptor<DccControlledFileDownloadRecordDO> updatedRecordCaptor =
                ArgumentCaptor.forClass(DccControlledFileDownloadRecordDO.class);
        InOrder order = inOrder(accessEventMapper, downloadRecordMapper, fileService);
        order.verify(accessEventMapper).insert(eventCaptor.capture());
        order.verify(downloadRecordMapper).insert(insertedRecordCaptor.capture());
        order.verify(fileService).getFileContent(1L, "dcc/published/contract-source.pdf");
        order.verify(downloadRecordMapper).updateById(updatedRecordCaptor.capture());

        DccControlledFileAccessEventDO event = eventCaptor.getValue();
        assertEquals(908L, event.getControlledFileId());
        assertEquals("1.0", event.getFileVersionNo());
        assertEquals(99L, event.getUserId());
        assertEquals("DOWNLOAD", event.getAccessType());
        assertEquals("CONTROLLED_DOWNLOAD", event.getPurpose());
        assertEquals("SUCCESS", event.getResult());
        assertNotNull(event.getAccessEventCode());

        DccControlledFileDownloadRecordDO insertedRecord = insertedRecordCaptor.getValue();
        assertEquals(DOWNLOAD_REQUEST_ID, insertedRecord.getDownloadRequestId());
        assertEquals(88008L, insertedRecord.getAccessEventId());
        assertEquals(event.getAccessEventCode(), insertedRecord.getAccessEventCode());
        assertEquals(908L, insertedRecord.getControlledFileId());
        assertEquals("1.0", insertedRecord.getFileVersionNo());
        assertEquals(99L, insertedRecord.getUserId());
        assertEquals("dcc-download-policy-v1", insertedRecord.getPolicyVersion());
        assertEquals("REQUESTED", insertedRecord.getDownloadStatus());
        assertNotNull(insertedRecord.getRequestedAt());
        assertNull(insertedRecord.getReturnedAt());

        DccControlledFileDownloadRecordDO updatedRecord = updatedRecordCaptor.getValue();
        assertEquals(98008L, updatedRecord.getId());
        assertEquals("READY", updatedRecord.getDownloadStatus());
        assertEquals(pdfSha256, updatedRecord.getPlainSha256());
        assertNotNull(updatedRecord.getReturnedAt());
        assertNull(updatedRecord.getFailureCode());
        assertNull(updatedRecord.getFailureReason());
    }

    @Test
    void readDownloadFile_recordsRequestAuditContextOnEventAndAccessLog() throws Exception {
        stubActiveDownloadFile(917L, 518L, "audit-context.pdf");
        stubDownloadAccessEventInsert(88017L);
        stubDownloadRecordInsert(98017L);
        when(fileService.getFileContent(1L, "dcc/published/audit-context.pdf"))
                .thenReturn("%PDF audit-context".getBytes(StandardCharsets.UTF_8));

        queryService.readDownloadFile(99L, 917L, true, DOWNLOAD_REQUEST_ID,
                auditContext(DOWNLOAD_REQUEST_ID));

        ArgumentCaptor<DccControlledFileAccessEventDO> eventCaptor =
                ArgumentCaptor.forClass(DccControlledFileAccessEventDO.class);
        verify(accessEventMapper).insert(eventCaptor.capture());
        DccControlledFileAccessEventDO event = eventCaptor.getValue();
        assertEquals(SOURCE_IP, event.getSourceIp());
        assertEquals(USER_AGENT, event.getUserAgent());
        assertEquals(DOWNLOAD_REQUEST_ID, event.getRequestId());

        ArgumentCaptor<DccControlledFileAccessLogDO> logCaptor =
                ArgumentCaptor.forClass(DccControlledFileAccessLogDO.class);
        verify(accessLogMapper).insert(logCaptor.capture());
        DccControlledFileAccessLogDO log = logCaptor.getValue();
        assertEquals(SOURCE_IP, log.getSourceIp());
        assertEquals(USER_AGENT, log.getUserAgent());
        assertEquals(DOWNLOAD_REQUEST_ID, log.getRequestId());
    }

    @Test
    void readDownloadFile_failsClosedWhenAllowedAccessLogInsertReturnsZero() throws Exception {
        byte[] pdfBytes = "%PDF allowed-log-zero".getBytes(StandardCharsets.UTF_8);
        String pdfSha256 = sha256Hex(pdfBytes);
        stubActiveDownloadFile(916L, 517L, "allowed-log-zero.pdf");
        stubDownloadAccessEventInsert(88016L);
        stubDownloadRecordInsert(98016L);
        when(fileService.getFileContent(1L, "dcc/published/allowed-log-zero.pdf")).thenReturn(pdfBytes);
        when(accessLogMapper.insert(any(DccControlledFileAccessLogDO.class))).thenAnswer(invocation -> {
            DccControlledFileAccessLogDO log = invocation.getArgument(0);
            if ("DOWNLOAD".equals(log.getActionType()) && "ALLOWED".equals(log.getResult())) {
                return 0;
            }
            return 1;
        });

        assertServiceException(() -> queryService.readDownloadFile(99L, 916L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_AUDIT_RECORD_FAILED);

        verify(downloadRecordMapper).updateById(org.mockito.ArgumentMatchers.<DccControlledFileDownloadRecordDO>argThat(record ->
                Long.valueOf(98016L).equals(record.getId())
                        && "READY".equals(record.getDownloadStatus())
                        && pdfSha256.equals(record.getPlainSha256())));
        assertFailureUpdateClearsReturnableEvidence("AUDIT_RECORD_FAILED");
        verify(transactionManager).rollback(any());
        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "DOWNLOAD".equals(log.getActionType())
                        && "ALLOWED".equals(log.getResult())
                        && "OK".equals(log.getReason())));
        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "DOWNLOAD".equals(log.getActionType())
                        && "DENIED".equals(log.getResult())
                        && "AUDIT_RECORD_FAILED".equals(log.getReason())));
    }

    @Test
    void readDownloadFile_failsClosedWhenReadyAuditUpdateReturnsZero() throws Exception {
        stubActiveDownloadFile(915L, 516L, "ready-update-zero.pdf");
        stubDownloadAccessEventInsert(88015L);
        stubDownloadRecordInsert(98015L);
        when(fileService.getFileContent(1L, "dcc/published/ready-update-zero.pdf"))
                .thenReturn("%PDF ready-update-zero".getBytes(StandardCharsets.UTF_8));
        when(downloadRecordMapper.updateById(any(DccControlledFileDownloadRecordDO.class))).thenAnswer(invocation -> {
            DccControlledFileDownloadRecordDO record = invocation.getArgument(0);
            if ("READY".equals(record.getDownloadStatus())) {
                return 0;
            }
            return 1;
        });

        assertServiceException(() -> queryService.readDownloadFile(99L, 915L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                DCC_DOWNLOAD_AUDIT_RECORD_FAILED);

        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "DOWNLOAD".equals(log.getActionType())
                        && "DENIED".equals(log.getResult())
                        && "AUDIT_RECORD_FAILED".equals(log.getReason())));
        assertFailureUpdateClearsReturnableEvidence("AUDIT_RECORD_FAILED");
        verify(transactionManager).rollback(any());
    }

    @Test
    void readDownloadFile_categoryAndDirectoryAllowedReturnsPdfDirectly() throws Exception {
        byte[] pdfBytes = "%PDF allowed-download".getBytes(StandardCharsets.UTF_8);
        String pdfSha256 = sha256Hex(pdfBytes);
        when(controlledFileMapper.selectById(906L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(906L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(507L)
                .fileNumber("SOP-906")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 906L);
        when(fileMapper.selectById(507L)).thenReturn(FileDO.builder()
                .id(507L)
                .configId(1L)
                .path("dcc/published/allowed-download.pdf")
                .name("allowed-download.pdf")
                .type("application/pdf")
                .build());
        stubDownloadAccessEventInsert(88006L);
        stubDownloadRecordInsert(98006L);
        when(fileService.getFileContent(1L, "dcc/published/allowed-download.pdf")).thenReturn(pdfBytes);

        DccDownloadFileBinary result = queryService.readDownloadFile(99L, 906L, true, DOWNLOAD_REQUEST_ID,
                auditContext(DOWNLOAD_REQUEST_ID));

        assertEquals("allowed-download.pdf", result.fileName());
        assertEquals("application/pdf", result.contentType());
        assertArrayEquals(pdfBytes, result.bytes());
        assertEquals(pdfSha256, result.plainSha256());
        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "DOWNLOAD".equals(log.getActionType())
                        && "ALLOWED".equals(log.getResult())
                        && "OK".equals(log.getReason())));
    }

    @Test
    void readDownloadFile_sourceReadRuntimeExceptionMarksRecordFailedAndDoesNotReturnBytes() throws Exception {
        when(controlledFileMapper.selectById(907L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(907L)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(508L)
                .fileNumber("SOP-907")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 907L);
        when(fileMapper.selectById(508L)).thenReturn(FileDO.builder()
                .id(508L)
                .configId(1L)
                .path("dcc/published/invalid-evidence-download.pdf")
                .name("invalid-evidence-download.pdf")
                .type("application/pdf")
                .build());
        stubDownloadAccessEventInsert(88007L);
        stubDownloadRecordInsert(98007L);
        when(fileService.getFileContent(1L, "dcc/published/invalid-evidence-download.pdf"))
                .thenThrow(new IllegalStateException("file storage down"));

        assertServiceException(() -> queryService.readDownloadFile(99L, 907L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(fileService).getFileContent(1L, "dcc/published/invalid-evidence-download.pdf");
        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "DOWNLOAD".equals(log.getActionType())
                        && "DENIED".equals(log.getResult())
                        && "SOURCE_READ_FAILED".equals(log.getReason())));
        UpdateWrapper failureUpdate = assertFailureUpdateClearsReturnableEvidence("SOURCE_READ_FAILED");
        assertTrue(failureUpdate.getParamNameValuePairs().values().contains("file storage down"),
                failureUpdate.getParamNameValuePairs().values()::toString);
    }

    @Test
    void readDownloadFile_sourceReadServiceExceptionMarksRecordFailedAndDoesNotReturnBytes() throws Exception {
        stubActiveDownloadFile(909L, 510L, "source-read-exception.pdf");
        stubDownloadAccessEventInsert(88009L);
        stubDownloadRecordInsert(98009L);
        when(fileService.getFileContent(1L, "dcc/published/source-read-exception.pdf"))
                .thenThrow(new ServiceException(CONTROLLED_FILE_ACCESS_DENIED.getCode(),
                        CONTROLLED_FILE_ACCESS_DENIED.getMsg()));

        assertServiceException(() -> queryService.readDownloadFile(99L, 909L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(fileService).getFileContent(1L, "dcc/published/source-read-exception.pdf");
        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                "DOWNLOAD".equals(log.getActionType())
                        && "DENIED".equals(log.getResult())
                        && "SOURCE_READ_FAILED".equals(log.getReason())));
        assertFailureUpdateClearsReturnableEvidence("SOURCE_READ_FAILED");
    }

    @Test
    void getControlledFile_deniedWhenUserIsOutsideViewMatrixEvenWithLegacyViewPermission() {
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(controlledFileMapper.selectById(950L)).thenReturn(DccControlledFileDO.builder()
                .id(950L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(510L)
                .title("Directory denied detail")
                .fileNumber("SOP-950")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        lenient().when(fileMapper.selectById(510L)).thenReturn(FileDO.builder()
                .id(510L)
                .name("directory-denied-detail.pdf")
                .type("application/pdf")
                .build());
        stubEmptyDetailRelations(950L);

        assertServiceException(() -> queryService.getControlledFile(99L, 950L), CONTROLLED_FILE_ACCESS_DENIED);
    }

    @Test
    void getControlledFile_distributionRecipientMetadataDoesNotReplaceExactTaskPreviewContext() {
        when(controlledFileMapper.selectById(960L)).thenReturn(DccControlledFileDO.builder()
                .id(960L).categoryId(10L).directoryId(20L).requesterId(88L).publishedFileId(520L)
                .title("Recipient detail").fileNumber("SOP-960").versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus()).build());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(120L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 960L, 120L)).thenReturn(1L);
        when(fileMapper.selectById(520L)).thenReturn(FileDO.builder()
                .id(520L).name("recipient.pdf").type("application/pdf").build());
        stubEmptyDetailRelations(960L);

        DccControlledFileRespVO result = queryService.getControlledFile(120L, 960L);

        assertFalse(result.getCanPreview());
        assertFalse(result.getCanDownload());
        assertEquals("ELECTRONIC_DISTRIBUTION_RECIPIENT", result.getAccessExplanation().getDetailSource());
        verify(distributionRecipientMapper, atLeastOnce())
                .countActiveElectronicRecipientAccess(31L, 960L, 120L);
    }

    @Test
    void getPreviewMetadata_recipientRecordAloneCannotAuthorizeWithoutExactTaskContext() {
        when(controlledFileMapper.selectById(961L)).thenReturn(DccControlledFileDO.builder()
                .id(961L).categoryId(10L).directoryId(20L).requesterId(88L).publishedFileId(521L)
                .fileNumber("SOP-961").versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus()).build());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(120L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 961L, 120L)).thenReturn(1L);
        when(fileMapper.selectById(521L)).thenReturn(FileDO.builder()
                .id(521L).configId(1L).path("dcc/published/recipient-preview.pdf")
                .name("recipient-preview.pdf").type("application/pdf").size((long)METADATA_ONLY_PREVIEW_BYTES.length).build());
        when(watermarkService.build(120L, "preview", "recipient-preview.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        assertServiceException(() -> queryService.getPreviewMetadata(120L, 961L,
                auditContext(PREVIEW_REQUEST_ID)), CONTROLLED_FILE_ACCESS_DENIED);
        verify(previewAccessService, never()).prepareAccess(any());
        verify(previewAccessService, never()).prepareSourceBoundAccess(any(DccPreviewAccessRequest.class), any(DccPreviewSourceIdentity.class));
    }

    @Test
    void readDownloadFile_activeElectronicDistributionRecipientCannotDownloadWithoutIndependentGrants()
            throws Exception {
        when(projectAccessService.listReadableProjectIds(120L)).thenReturn(List.of(300L));
        byte[] pdfBytes = "%PDF-recipient-copy".getBytes(StandardCharsets.UTF_8);
        when(controlledFileMapper.selectById(962L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(962L).categoryId(10L).directoryId(20L).requesterId(88L).publishedFileId(522L)
                .fileNumber("SOP-962").versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus()).build());
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 962L, 120L)).thenReturn(1L);
        when(fileMapper.selectById(522L)).thenReturn(FileDO.builder()
                .id(522L).configId(1L).path("dcc/published/recipient-download.pdf")
                .name("recipient-download.pdf").type("application/pdf").build());
        when(fileService.getFileContent(1L, "dcc/published/recipient-download.pdf")).thenReturn(pdfBytes);
        stubDownloadAccessEventInsert(88062L);
        stubDownloadRecordInsert(98062L);

        assertServiceException(() -> queryService.readDownloadFile(120L, 962L, true, DOWNLOAD_REQUEST_ID,
                auditContext(DOWNLOAD_REQUEST_ID)), CONTROLLED_FILE_ACCESS_DENIED);
        verify(fileService, never()).getFileContent(1L, "dcc/published/recipient-download.pdf");
        verify(permissionSupport).hasFilePermission(permissionFile(10L, 962L), eq(120L),
                eq(DccFileCategoryPermissionActionEnum.DOWNLOAD));
        verify(directoryAccessPermissionService, never()).getAuthorizedDirectoryIds(120L, DccAccessTypeEnum.DOWNLOAD);
    }

    @Test
    void getControlledFile_recoveredPaperOrCrossTenantRelationDoesNotAuthorize() {
        when(controlledFileMapper.selectById(963L)).thenReturn(DccControlledFileDO.builder()
                .id(963L).categoryId(10L).directoryId(20L).requesterId(88L).publishedFileId(523L)
                .fileNumber("SOP-963").versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus()).build());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(120L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 963L, 120L)).thenReturn(0L);

        assertServiceException(() -> queryService.getControlledFile(120L, 963L), CONTROLLED_FILE_ACCESS_DENIED);

        verify(distributionRecipientMapper).countActiveElectronicRecipientAccess(31L, 963L, 120L);
    }

    @Test
    void readPreviewFile_activeFileDeniedWhenUserIsOutsideViewMatrixEvenWithLegacyViewPermission() throws Exception {
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(controlledFileMapper.selectById(951L)).thenReturn(DccControlledFileDO.builder()
                .tenantId(31L).dccProjectCodeId(300L)
                .id(951L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(511L)
                .fileNumber("SOP-951")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        lenient().when(fileMapper.selectById(511L)).thenReturn(FileDO.builder()
                .id(511L)
                .configId(1L)
                .path("dcc/published/directory-denied-preview.pdf")
                .name("directory-denied-preview.pdf")
                .type("application/pdf")
                .size((long)"preview".getBytes(StandardCharsets.UTF_8).length).build());
        lenient().when(fileService.getFileContent(1L, "dcc/published/directory-denied-preview.pdf"))
                .thenReturn("preview".getBytes());
        lenient().when(watermarkService.build(99L, "preview", "directory-denied-preview.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        assertServiceException(() -> queryService.readPreviewFile(99L, 951L, g07DeclaredContextFor(951L),
                VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                auditContext(PREVIEW_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                Long.valueOf(951L).equals(log.getControlledFileId())
                        && Long.valueOf(99L).equals(log.getUserId())
                        && "PREVIEW".equals(log.getActionType())
                        && "DENIED".equals(log.getResult())
                        && "ACCESS_DENIED".equals(log.getReason())
                        && SOURCE_IP.equals(log.getSourceIp())
                        && USER_AGENT.equals(log.getUserAgent())
                        && PREVIEW_REQUEST_ID.equals(log.getRequestId())));
    }

    @Test
    void readDownloadFile_activeFileDeniedWhenDirectoryCanDownloadFalseEvenWithCategoryDownload() throws Exception {
        when(controlledFileMapper.selectById(952L)).thenReturn(DccControlledFileDO.builder()
                .id(952L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(512L)
                .fileNumber("SOP-952")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        lenient().when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.DOWNLOAD))
                .thenReturn(Set.of(21L));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 952L);
        lenient().when(fileMapper.selectById(512L)).thenReturn(FileDO.builder()
                .id(512L)
                .configId(1L)
                .path("dcc/published/directory-denied-download.pdf")
                .name("directory-denied-download.pdf")
                .type("application/pdf")
                .build());
        lenient().when(fileService.getFileContent(1L, "dcc/published/directory-denied-download.pdf"))
                .thenReturn("download".getBytes());

        assertServiceException(() -> queryService.readDownloadFile(99L, 952L, true, DOWNLOAD_REQUEST_ID,
                        auditContext(DOWNLOAD_REQUEST_ID)),
                CONTROLLED_FILE_ACCESS_DENIED);

        verify(accessLogMapper).insert(org.mockito.ArgumentMatchers.<DccControlledFileAccessLogDO>argThat(log ->
                Long.valueOf(952L).equals(log.getControlledFileId())
                        && Long.valueOf(99L).equals(log.getUserId())
                        && "DOWNLOAD".equals(log.getActionType())
                        && "DENIED".equals(log.getResult())
                        && "ACCESS_DENIED".equals(log.getReason())));
    }

    @Test
    void getControlledFile_allowsDetailAndPreviewFromViewMatrixButKeepsDownloadDeniedByDownloadRule() {
        when(controlledFileMapper.selectById(953L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(953L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(513L)
                .title("Directory denied actions")
                .fileNumber("SOP-953")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(true);
        when(routeSnapshotMapper.selectListByControlledFileId(953L)).thenReturn(List.of(
                DccControlledFileRouteSnapshotDO.builder()
                        .id(1200L)
                        .controlledFileId(953L)
                        .stageNo(1)
                        .stageCode("DOC_CONTROL_REVIEW")
                        .resolvedUserIds("100")
                        .build()));
        lenient().when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.DOWNLOAD))
                .thenReturn(Set.of(21L));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, false, 953L);
        when(fileMapper.selectById(513L)).thenReturn(FileDO.builder()
                .id(513L)
                .name("directory-denied-actions.pdf")
                .type("application/pdf")
                .build());
        stubEmptyDetailRelations(953L);

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 953L);

        assertTrue(Boolean.TRUE.equals(respVO.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanDownload()));
    }

    @Test
    void getControlledFilePage_allowsViewMatrixParticipantWithoutLegacyViewOrDirectoryQuery() {
        stubReadMaster(740L, 954L, 954L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(954L)
                .masterId(740L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .title("Review matrix visible")
                .fileNumber("SOP-954")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 22))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L))))
                .thenReturn(List.of(file));
        when(controlledFileMapper.selectListByMasterId(740L)).thenReturn(List.of(file));
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, file)).thenReturn(true);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, false, 954L);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(List.of(954L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(directoryAccessPermissionService, never()).getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY);
    }

    @Test
    void getControlledFilePage_filtersBrowserExtensionBlacklistForProjectCodeAssociations() {
        stubReadMaster(741L, 955L, 955L);
        stubReadMaster(742L, 956L, 956L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDccProjectCodeId(3000L);
        DccControlledFileDO drawing = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(955L)
                .masterId(741L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .fileName("220YCK300-CP-103 按压式Y型连接器Ⅲ型.pdf")
                .fileNumber("YCKPR")
                .title("成品图纸")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 22))
                .build();
        DccControlledFileDO blacklisted = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(956L)
                .masterId(742L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .fileName("Thumbs.db")
                .fileNumber("Thumbs")
                .title("Thumbs")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 22))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(browserSettingsService.getBlacklistedExtensionPatterns()).thenReturn(List.of("*.db"));
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class)))
                .thenReturn(List.of(drawing, blacklisted));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(List.of(955L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
    }

    @Test
    void getControlledFile_explainsCurrentViewMatrixAccessAndSeparateDownloadDecision() {
        stubReadMaster(742L, 957L, 957L);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L,DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(957L)
                .masterId(742L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(517L)
                .title("Review matrix explained")
                .fileNumber("SOP-957")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 22))
                .build();
        when(controlledFileMapper.selectById(957L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, file)).thenReturn(true);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, false, 957L);
        when(fileMapper.selectById(517L)).thenReturn(FileDO.builder()
                .id(517L)
                .name("review-matrix-explained.pdf")
                .type("application/pdf")
                .build());
        stubEmptyDetailRelations(957L);

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 957L);

        assertEquals("CURRENT_VIEW_MATRIX", respVO.getAccessExplanation().getDetailSource());
        assertEquals("当前查看矩阵参与人", respVO.getAccessExplanation().getDetailReason());
        assertEquals("CURRENT_VIEW_MATRIX", respVO.getAccessExplanation().getPublishedPreviewSource());
        assertEquals("DOWNLOAD_POLICY", respVO.getAccessExplanation().getDownloadSource());
        assertEquals("CATEGORY_DOWNLOAD_DENIED", respVO.getAccessExplanation().getDownloadDeniedReason());
        assertTrue(Boolean.TRUE.equals(respVO.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanDownload()));
    }

    @Test
    void getControlledFile_readyToPublishWithApprovePermissionProjectsPublishAction() {
        DccControlledFileDO file = DccControlledFileDO.builder()
                .id(959L)
                .processType("CONTROLLED_FILE")
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Ready revision")
                .fileNumber("SOP-959")
                .versionNo("2.0")
                .status(DccControlledFileStatusEnum.READY_TO_PUBLISH.getStatus())
                .build();
        when(controlledFileMapper.selectById(959L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(permissionSupport.hasCategoryPermission(10L, 99L, DccFileCategoryPermissionActionEnum.APPROVE))
                .thenReturn(false);
        when(permissionApi.hasAnyPermissions(99L, "dcc:controlled-file:approve")).thenReturn(true);
        stubEmptyDetailRelations(959L);

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 959L);

        assertFalse(Boolean.TRUE.equals(respVO.getCanPublish()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanObsolete()));
        assertFalse(respVO.getActionProjection().getAllowedActions().contains("PUBLISH"));
    }

    @Test
    void getControlledFile_readyToPublishWithoutApprovePermissionDoesNotProjectPublishAction() {
        DccControlledFileDO file = DccControlledFileDO.builder()
                .id(960L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Ready revision without permission")
                .fileNumber("SOP-960")
                .versionNo("2.0")
                .status(DccControlledFileStatusEnum.READY_TO_PUBLISH.getStatus())
                .build();
        when(controlledFileMapper.selectById(960L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(permissionSupport.hasCategoryPermission(10L, 99L, DccFileCategoryPermissionActionEnum.APPROVE))
                .thenReturn(true);
        when(permissionApi.hasAnyPermissions(99L, "dcc:controlled-file:approve")).thenReturn(false);
        stubEmptyDetailRelations(960L);

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 960L);

        assertFalse(Boolean.TRUE.equals(respVO.getCanPublish()));
        assertFalse(respVO.getActionProjection().getAllowedActions().contains("PUBLISH"));
    }

    @Test
    void explainControlledFileAccess_returnsDeniedReasonWhenUserOutsideCurrentViewMatrix() {
        DccControlledFileDO file = DccControlledFileDO.builder()
                .id(958L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(518L)
                .title("Denied explained")
                .fileNumber("SOP-958")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        when(controlledFileMapper.selectById(958L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, file)).thenReturn(false);

        var explanation = queryService.explainControlledFileAccess(99L, 958L);

        assertEquals("DENIED", explanation.getDetailSource());
        assertEquals("不在当前文件类型查看矩阵解析主体内", explanation.getDetailDeniedReason());
        assertEquals("DOWNLOAD_POLICY", explanation.getDownloadSource());
    }

    @Test
    void readPreviewFile_activeFileAllowedForViewMatrixParticipantWithoutLegacyPreviewDirectory() throws Exception {
        when(controlledFileMapper.selectById(955L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(955L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(515L)
                .fileNumber("SOP-955")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(true);
        when(accessEventMapper.selectOne(any())).thenReturn(accessEvent(955L, "1.0"));
        when(watermarkTraceMapper.selectOne(any())).thenReturn(watermarkTrace(955L, "1.0"));
        when(fileMapper.selectById(515L)).thenReturn(FileDO.builder()
                .id(515L)
                .configId(1L)
                .path("dcc/published/review-matrix-preview.pdf")
                .name("review-matrix-preview.pdf")
                .type("application/pdf")
                .size((long)"preview".getBytes(StandardCharsets.UTF_8).length).build());
        when(fileService.getFileContent(1L, "dcc/published/review-matrix-preview.pdf"))
                .thenReturn("preview".getBytes());
        when(watermarkService.build(99L, "preview", "review-matrix-preview.pdf"))
                .thenReturn(DccControlledPreviewWatermarkRespVO.builder().purpose("preview").build());

        DccControlledFileBinary binary = queryService.readPreviewFile(99L, 955L, g07DeclaredContextFor(955L),
                VIEWER_TOKEN, ACCESS_EVENT_CODE, WATERMARK_TRACE_CODE, VIEWER_TOKEN_ID, VIEWER_TOKEN_NONCE,
                auditContext(PREVIEW_REQUEST_ID));

        assertArrayEquals("preview".getBytes(), binary.bytes());
    }

    @Test
    void getControlledFile_pendingFileAllowsSnapshotParticipantEvenWhenCurrentViewMatrixChanged() {
        stubReadMaster(741L, null, 956L);
        when(controlledFileMapper.selectById(956L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(956L)
                .masterId(741L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .originalFileId(516L)
                .title("Pending snapshot visible")
                .fileNumber("SOP-956")
                .versionNo("2.0")
                .processInstanceId("pi-956")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 22))
                .build());
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        when(routeSnapshotMapper.selectListByControlledFileId(956L)).thenReturn(List.of(
                DccControlledFileRouteSnapshotDO.builder()
                        .id(1201L)
                        .controlledFileId(956L)
                        .stageNo(2)
                        .stageCode("MATRIX_REVIEW")
                        .resolvedUserIds("99,100")
                        .build()));
        when(fileMapper.selectById(516L)).thenReturn(FileDO.builder()
                .id(516L)
                .name("pending-snapshot.docx")
                .type("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .build());

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 956L);

        assertFalse(Boolean.TRUE.equals(respVO.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanDownload()));
    }

    @Test
    void getControlledFile_pendingFileAllowsCurrentBpmAssigneeEvenWhenRouteSnapshotMissingAndAssignmentScopeExcludesFile() {
        stubReadMaster(742L, null, 957L);
        when(controlledFileMapper.selectById(957L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(957L)
                .masterId(742L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .originalFileId(517L)
                .title("Pending BPM visible")
                .fileNumber("SOP-957")
                .versionNo("2.0")
                .processInstanceId("pi-957")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 22))
                .build());
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(1074L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(1074L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        when(permissionApi.hasAnyPermissions(1074L, "dcc:controlled-file:scope:all")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(1074L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(
                eq(1074L), any(LocalDateTime.class))).thenReturn(List.of());
        when(distributionRecipientMapper.selectActiveElectronicControlledFileIdsByUserId(31L, 1074L))
                .thenReturn(List.of());
        when(routeSnapshotMapper.selectListByControlledFileId(957L)).thenReturn(List.of());
        Task runningTask = mock(Task.class);
        when(runningTask.getTaskDefinitionKey()).thenReturn("MATRIX_REVIEW");
        when(runningTask.getAssignee()).thenReturn("1074");
        when(bpmTaskService.getRunningTaskListByProcessInstanceId("pi-957", null, null))
                .thenReturn(List.of(runningTask));
        when(fileMapper.selectById(517L)).thenReturn(FileDO.builder()
                .id(517L)
                .name("pending-bpm.docx")
                .type("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .build());

        DccControlledFileRespVO respVO = queryService.getControlledFile(1074L, 957L);

        assertEquals("SOP-957", respVO.getFileNumber());
        assertTrue(Boolean.TRUE.equals(respVO.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanDownload()));
    }

    @Test
    void getControlledFile_requesterOutsideAssignmentHardScopeIsDenied() {
        when(controlledFileMapper.selectById(958L)).thenReturn(DccControlledFileDO.builder()
                .id(958L)
                .masterId(743L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(1074L)
                .originalFileId(518L)
                .title("Requester out of hard scope")
                .fileNumber("SOP-958")
                .versionNo("2.0")
                .processInstanceId("pi-958")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 22))
                .build());
        when(permissionApi.hasAnyPermissions(1074L, "dcc:controlled-file:scope:all")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(1074L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(
                eq(1074L), any(LocalDateTime.class))).thenReturn(List.of());
        when(distributionRecipientMapper.selectActiveElectronicControlledFileIdsByUserId(31L, 1074L))
                .thenReturn(List.of());
        when(bpmTaskService.getRunningTaskListByProcessInstanceId("pi-958", null, null))
                .thenReturn(List.of());

        assertServiceException(() -> queryService.getControlledFile(1074L, 958L),
                CONTROLLED_FILE_ACCESS_DENIED);
    }

    @Test
    void getControlledFile_pendingFileDeniesFutureStageParticipant() {
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW)).thenReturn(Set.of());
        when(controlledFileMapper.selectById(956L)).thenReturn(DccControlledFileDO.builder()
                .id(956L)
                .masterId(741L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .originalFileId(516L)
                .title("Pending snapshot future")
                .fileNumber("SOP-956")
                .versionNo("2.0")
                .processInstanceId("pi-956")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 22))
                .build());
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        when(routeSnapshotMapper.selectListByControlledFileId(956L)).thenReturn(List.of(
                DccControlledFileRouteSnapshotDO.builder()
                        .id(1201L)
                        .controlledFileId(956L)
                        .stageNo(2)
                        .stageCode("MATRIX_REVIEW")
                        .resolvedUserIds("100")
                        .build(),
                DccControlledFileRouteSnapshotDO.builder()
                        .id(1202L)
                        .controlledFileId(956L)
                        .stageNo(3)
                        .stageCode("MATRIX_APPROVAL")
                        .resolvedUserIds("99")
                        .build()));

        assertServiceException(() -> queryService.getControlledFile(99L, 956L),
                CONTROLLED_FILE_ACCESS_DENIED);
    }

    @Test
    void getControlledFile_activeCurrentVersionWithPendingNewVersionMarksModifying() {
        stubReadMaster(720L, 906L, 906L);
        when(controlledFileMapper.selectById(906L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(906L)
                .masterId(720L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(507L)
                .title("SOP-005")
                .fileNumber("SOP-005")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 5, 20))
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 906L);
        when(controlledFileMapper.selectListByMasterId(720L)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(906L)
                        .masterId(720L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .publishedFileId(507L)
                        .title("SOP-005")
                        .fileNumber("SOP-005")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 20))
                        .build(),
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                        .id(907L)
                        .masterId(720L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .originalFileId(508L)
                        .processInstanceId("proc-pending-907")
                        .title("SOP-005")
                        .fileNumber("SOP-005")
                        .versionNo("2.0")
                        .status(DccControlledFileStatusEnum.PENDING_DOC_CONTROL_REVIEW.getStatus())
                        .effectiveDate(LocalDate.of(2026, 6, 1))
                        .build()));

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 906L);

        assertTrue(Boolean.TRUE.equals(respVO.getModifying()));
    }

    @Test
    void pendingApplicantProjectionShouldBeConsistentBetweenDetailAndPage() {
        DccControlledFileDO pendingFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(1001L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Pending applicant projection")
                .versionNo("2.0")
                .processInstanceId("pi-1001")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .build();
        grantFixtureEditor(pendingFile, 99L);
        when(controlledFileMapper.selectById(1001L)).thenReturn(pendingFile);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(pendingFile));

        DccControlledFileRespVO detail = queryService.getControlledFile(99L, 1001L);
        PageResult<DccControlledFileRespVO> page = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, page.getTotal());
        var detailProjection = detail.getActionProjection();
        var pageProjection = page.getList().get(0).getActionProjection();
        assertEquals(detailProjection, pageProjection);
        assertTrue(Boolean.TRUE.equals(detailProjection.getActionLocked()));
        assertNotNull(detailProjection.getActionLockReason());
        assertEquals(List.of("VIEW", "WITHDRAW"), detailProjection.getAllowedActions());
        assertTrue(Boolean.TRUE.equals(detailProjection.getCanWithdraw()));
        assertEquals(1001L, detailProjection.getPendingRequestId());
        assertEquals("2.0", detailProjection.getPendingVersionNo());
    }

    @Test
    void pendingNonApplicantProjectionShouldLockWithdraw() {
        DccControlledFileDO pendingFile = DccControlledFileDO.builder()
                .id(1002L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .title("Pending non applicant projection")
                .versionNo("2.0")
                .processInstanceId("pi-1002")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .build();
        when(controlledFileMapper.selectById(1002L)).thenReturn(pendingFile);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        DccControlledFilePageReqVO reqVO = pageReq();
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(pendingFile));

        DccControlledFileRespVO detail = queryService.getControlledFile(99L, 1002L);

        var projection = detail.getActionProjection();
        assertPageProjectionMatches(99L, reqVO, detail);
        assertTrue(Boolean.TRUE.equals(projection.getActionLocked()));
        assertNotNull(projection.getActionLockReason());
        assertEquals(List.of("VIEW"), projection.getAllowedActions());
        assertFalse(Boolean.TRUE.equals(projection.getCanWithdraw()));
        assertEquals(1002L, projection.getPendingRequestId());
        assertEquals("2.0", projection.getPendingVersionNo());
    }

    @Test
    void trainingRecordProjectionUsesAuthoritativeOfflineTrainingEligibilityInsteadOfApprovalPermission() {
        DccControlledFileDO pendingFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(1013L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Pending training record projection")
                .sourceFileId(10130L)
                .versionNo("2.0")
                .processInstanceId("pi-1013")
                .processDefinitionKey(DccControlledFileProcessDefinitionKeys.UPLOAD)
                .needTraining(true)
                .status(DccControlledFileStatusEnum.PENDING_APPLICANT_TRAINING_RECORD.getStatus())
                .build();
        grantFixtureEditor(pendingFile, 99L);
        when(controlledFileMapper.selectById(1013L)).thenReturn(pendingFile);
        DccControlledFilePageReqVO reqVO = pageReq();
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(pendingFile));

        DccControlledFileRespVO detail = queryService.getControlledFile(99L, 1013L);

        var projection = detail.getActionProjection();
        assertPageProjectionMatches(99L, reqVO, detail);
        assertTrue(Boolean.TRUE.equals(projection.getActionLocked()));
        assertEquals(List.of("VIEW"), projection.getAllowedActions());
        assertFalse(Boolean.TRUE.equals(projection.getCanWithdraw()));
        assertEquals(1013L, projection.getPendingRequestId());
        assertEquals("2.0", projection.getPendingVersionNo());
        when(offlineTraining.canUpload(99L,pendingFile)).thenReturn(true);
        assertTrue(queryService.getControlledFile(99L,1013L).getActionProjection().getAllowedActions().contains("UPLOAD_TRAINING_RECORD"));
    }

    @Test
    void withdrawnApplicantProjectionShouldAllowOnlyWithdrawnFlowActions() {
        DccControlledFileDO reusableWithdrawnFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(1003L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Withdrawn without successor")
                .versionNo("2.0")
                .status(DccControlledFileStatusEnum.WITHDRAWN.getStatus())
                .build();
        grantFixtureEditor(reusableWithdrawnFile, 99L);
        DccControlledFileDO succeededWithdrawnFile = DccControlledFileDO.builder()
                .id(1004L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Withdrawn with successor")
                .versionNo("2.0")
                .status(DccControlledFileStatusEnum.WITHDRAWN.getStatus())
                .supersededByFileId(1005L)
                .build();
        when(controlledFileMapper.selectById(1003L)).thenReturn(reusableWithdrawnFile);
        when(controlledFileMapper.selectById(1004L)).thenReturn(succeededWithdrawnFile);
        DccControlledFilePageReqVO reqVO = pageReq();
        when(controlledFileMapper.selectWorkflowList(reqVO))
                .thenReturn(List.of(reusableWithdrawnFile, succeededWithdrawnFile));

        DccControlledFileRespVO reusableResp = queryService.getControlledFile(99L, 1003L);
        DccControlledFileRespVO succeededResp = queryService.getControlledFile(99L, 1004L);
        var reusableProjection = reusableResp.getActionProjection();
        var succeededProjection = succeededResp.getActionProjection();

        assertPageProjectionMatches(99L, reqVO, reusableResp);
        assertPageProjectionMatches(99L, reqVO, succeededResp);
        assertTrue(Boolean.TRUE.equals(reusableProjection.getActionLocked()));
        assertFalse(Boolean.TRUE.equals(reusableProjection.getCanWithdraw()));
        assertEquals(List.of("VIEW", "DELETE_WITHDRAWN_FLOW", "RESUBMIT_WITHDRAWN_FLOW"),
                reusableProjection.getAllowedActions());
        assertNull(reusableProjection.getPendingRequestId());
        assertEquals(List.of("VIEW"), succeededProjection.getAllowedActions());
        assertFalse(succeededProjection.getAllowedActions().contains("DELETE_WITHDRAWN_FLOW"));
        assertFalse(succeededProjection.getAllowedActions().contains("RESUBMIT_WITHDRAWN_FLOW"));
    }

    @Test
    void terminalProjectionShouldNotExposeOrdinaryActions() {
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        DccControlledFileDO obsoleteFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(1006L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Obsolete projection")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.OBSOLETE.getStatus())
                .build();
        DccControlledFileDO supersededFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(1007L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .publishedFileId(7007L)
                .title("Superseded projection")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.SUPERSEDED.getStatus())
                .build();
        when(controlledFileMapper.selectById(1006L)).thenReturn(obsoleteFile);
        when(controlledFileMapper.selectById(1007L)).thenReturn(supersededFile);
        when(fileMapper.selectById(7007L)).thenReturn(FileDO.builder()
                .id(7007L)
                .configId(1L)
                .path("dcc/published/superseded.pdf")
                .name("superseded.pdf")
                .type("application/pdf")
                .build());
        DccControlledFilePageReqVO reqVO = pageReq();
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(obsoleteFile, supersededFile));
        Set<String> ordinaryActions = Set.of("WITHDRAW", "OBSOLETE", "MANUAL_RELEASE",
                "DELETE_WITHDRAWN_FLOW", "RESUBMIT_WITHDRAWN_FLOW", "EDIT", "SUBMIT_RELEASE", "DISTRIBUTE");

        DccControlledFileRespVO obsoleteResp = queryService.getControlledFile(99L, 1006L);
        DccControlledFileRespVO supersededResp = queryService.getControlledFile(99L, 1007L);
        var obsoleteProjection = obsoleteResp.getActionProjection();
        var supersededProjection = supersededResp.getActionProjection();

        assertPageProjectionMatches(99L, reqVO, obsoleteResp);
        assertPageProjectionMatches(99L, reqVO, supersededResp);
        assertTrue(Boolean.TRUE.equals(obsoleteProjection.getActionLocked()));
        assertTrue(Boolean.TRUE.equals(supersededProjection.getActionLocked()));
        assertEquals(List.of("VIEW"), obsoleteProjection.getAllowedActions());
        assertEquals(List.of("VIEW", "PREVIEW"), supersededProjection.getAllowedActions());
        assertTrue(ordinaryActions.stream().noneMatch(obsoleteProjection.getAllowedActions()::contains));
        assertTrue(ordinaryActions.stream().noneMatch(supersededProjection.getAllowedActions()::contains));
    }

    @Test
    void activeProjectionShouldExposeObsoleteOnlyWhenAllowed() {
        DccControlledFileDO obsoleteAllowedFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(1008L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .publishedFileId(7008L)
                .title("Active obsolete allowed")
                .versionNo("3.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        DccControlledFileDO obsoleteDeniedFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(1009L)
                .categoryId(11L)
                .directoryId(20L)
                .requesterId(99L)
                .publishedFileId(7009L)
                .title("Active obsolete denied")
                .versionNo("3.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        when(controlledFileMapper.selectById(1008L)).thenReturn(obsoleteAllowedFile);
        when(controlledFileMapper.selectById(1009L)).thenReturn(obsoleteDeniedFile);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.OBSOLETE, true, 1008L);
        stubFilePermission(11L, 99L, DccFileCategoryPermissionActionEnum.OBSOLETE, false, 1009L);
        when(fileMapper.selectById(7008L)).thenReturn(FileDO.builder()
                .id(7008L)
                .configId(1L)
                .path("dcc/published/active-obsolete-allowed.pdf")
                .name("active-obsolete-allowed.pdf")
                .type("application/pdf")
                .build());
        when(fileMapper.selectById(7009L)).thenReturn(FileDO.builder()
                .id(7009L)
                .configId(1L)
                .path("dcc/published/active-obsolete-denied.pdf")
                .name("active-obsolete-denied.pdf")
                .type("application/pdf")
                .build());
        DccControlledFilePageReqVO reqVO = pageReq();
        when(controlledFileMapper.selectWorkflowList(reqVO))
                .thenReturn(List.of(obsoleteAllowedFile, obsoleteDeniedFile));

        DccControlledFileRespVO allowedResp = queryService.getControlledFile(99L, 1008L);
        DccControlledFileRespVO deniedResp = queryService.getControlledFile(99L, 1009L);

        assertPageProjectionMatches(99L, reqVO, allowedResp);
        assertPageProjectionMatches(99L, reqVO, deniedResp);
        assertFalse(Boolean.TRUE.equals(allowedResp.getActionProjection().getActionLocked()));
        assertEquals(List.of("VIEW", "PREVIEW", "OBSOLETE"), allowedResp.getActionProjection().getAllowedActions());
        assertTrue(Boolean.TRUE.equals(allowedResp.getCanObsolete()));
        assertFalse(Boolean.TRUE.equals(deniedResp.getActionProjection().getActionLocked()));
        assertEquals(List.of("VIEW", "PREVIEW"), deniedResp.getActionProjection().getAllowedActions());
        assertFalse(Boolean.TRUE.equals(deniedResp.getCanObsolete()));
    }

    @Test
    void pendingProjectionShouldFailFastWhenStableIdentityMissing() {
        when(controlledFileMapper.selectById(1010L)).thenReturn(DccControlledFileDO.builder()
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Pending projection without file id")
                .versionNo("2.0")
                .processInstanceId("pi-1010")
                .status(DccControlledFileStatusEnum.PENDING_DOC_CONTROL_REVIEW.getStatus())
                .build());

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> queryService.getControlledFile(99L, 1010L));

        assertTrue(ex.getMessage().contains("controlledFileId"));
    }

    @Test
    void pendingProjectionShouldFailFastWhenPendingProcessInstanceMissing() {
        when(controlledFileMapper.selectById(1011L)).thenReturn(DccControlledFileDO.builder()
                .id(1011L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(99L)
                .title("Pending projection without process instance")
                .versionNo("2.0")
                .status(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus())
                .build());

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> queryService.getControlledFile(99L, 1011L));

        assertTrue(ex.getMessage().contains("processInstanceId"));
    }

    @Test
    void activeProjectionShouldBeConsistentBetweenDetailPageAndBrowserPage() {
        stubReadMaster(812L, 1012L, 1012L);
        DccControlledFileDO activeFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(1012L)
                .masterId(812L)
                .categoryId(12L)
                .directoryId(20L)
                .requesterId(99L)
                .publishedFileId(7012L)
                .title("Active browser projection")
                .versionNo("3.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        when(controlledFileMapper.selectById(1012L)).thenReturn(activeFile);
        DccControlledFilePageReqVO pageReqVO = new DccControlledFilePageReqVO();
        pageReqVO.setPageNo(1);
        pageReqVO.setPageSize(10);
        DccControlledFilePageReqVO browserReqVO = new DccControlledFilePageReqVO();
        browserReqVO.setPageNo(1);
        browserReqVO.setPageSize(10);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectWorkflowList(pageReqVO)).thenReturn(List.of(activeFile));
        stubStorageBrowserPage(List.of(activeFile));
        when(controlledFileMapper.selectListByMasterId(812L)).thenReturn(List.of(activeFile));
        stubFilePermission(12L, 99L, DccFileCategoryPermissionActionEnum.OBSOLETE, true, 1012L);
        when(fileMapper.selectById(7012L)).thenReturn(FileDO.builder()
                .id(7012L)
                .configId(1L)
                .path("dcc/published/active-browser-projection.pdf")
                .name("active-browser-projection.pdf")
                .type("application/pdf")
                .build());

        DccControlledFileRespVO detail = queryService.getControlledFile(99L, 1012L);
        DccControlledFileRespVO pageRow = queryService.getControlledFilePage(99L, pageReqVO).getList().get(0);
        DccControlledFileRespVO browserRow = queryService.getControlledFileBrowserPage(99L, browserReqVO)
                .getList().get(0);

        assertEquals(detail.getActionProjection(), pageRow.getActionProjection());
        assertEquals(detail.getActionProjection(), browserRow.getActionProjection());
        assertEquals(List.of("VIEW", "PREVIEW", "OBSOLETE"),
                detail.getActionProjection().getAllowedActions());
    }

    @Test
    void getControlledFilePage_excludesObsoleteRowsForOrdinaryUser() {
        when(archiveAccess.canRead(eq(99L), any())).thenReturn(false);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(
                DccControlledFileDO.builder()
                        .id(900L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(11L)
                        .title("Visible")
                        .versionNo("2.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 1))
                        .build(),
                DccControlledFileDO.builder()
                        .id(901L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(12L)
                        .title("Obsolete")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.OBSOLETE.getStatus())
                        .effectiveDate(LocalDate.of(2025, 5, 1))
                        .build()));
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L))))
                .thenReturn(List.of(
                        DccControlledFileDO.builder()
                                .id(900L)
                                .categoryId(10L)
                                .directoryId(20L)
                                .requesterId(11L)
                                .title("Visible")
                                .versionNo("2.0")
                                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                                .effectiveDate(LocalDate.of(2026, 5, 1))
                                .build(),
                        DccControlledFileDO.builder()
                                .id(901L)
                                .categoryId(10L)
                                .directoryId(20L)
                                .requesterId(12L)
                                .title("Obsolete")
                                .versionNo("1.0")
                                .status(DccControlledFileStatusEnum.OBSOLETE.getStatus())
                                .effectiveDate(LocalDate.of(2025, 5, 1))
                                .build()));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.OBSOLETE, false, 900L, 901L);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(1, result.getList().size());
        assertEquals(900L, result.getList().get(0).getId());
        assertFalse(Boolean.TRUE.equals(result.getList().get(0).getCanDownload()));
    }

    @Test
    void getControlledFilePage_includeDescendantDirectories_returnsFilesFromParentSubtree() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setIncludeDescendantDirectories(true);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(20L, null, "父目录"),
                directory(21L, 20L, "子目录A"),
                directory(22L, 20L, "子目录B")));
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L, 21L, 22L))))
                .thenReturn(List.of(
                        DccControlledFileDO.builder()
                                .id(910L)
                                .categoryId(10L)
                                .directoryId(21L)
                                .requesterId(11L)
                                .title("A")
                                .versionNo("1.0")
                                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                                .effectiveDate(LocalDate.of(2026, 5, 1))
                                .build(),
                        DccControlledFileDO.builder()
                                .id(911L)
                                .categoryId(10L)
                                .directoryId(22L)
                                .requesterId(12L)
                                .title("B")
                                .versionNo("1.0")
                                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                                .effectiveDate(LocalDate.of(2026, 5, 2))
                                .build()));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(2L, result.getTotal());
        assertEquals(List.of(910L, 911L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
    }

    @Test
    void getControlledFilePage_includeDescendantDirectories_preservesProcessTypeFilter() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setProcessType(DccControlledFileProcessTypeEnum.EXTERNAL_REVIEW.getCode());
        reqVO.setIncludeDescendantDirectories(true);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(20L, null, "父目录"),
                directory(21L, 20L, "子目录A")));
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L, 21L))))
                .thenReturn(List.of());

        queryService.getControlledFilePage(99L, reqVO);

        ArgumentCaptor<DccControlledFilePageReqVO> reqCaptor = ArgumentCaptor.forClass(DccControlledFilePageReqVO.class);
        verify(controlledFileMapper).selectWorkflowList(reqCaptor.capture(), eq(Set.of(20L, 21L)));
        assertNull(reqCaptor.getValue().getDirectoryId());
        assertEquals(DccControlledFileProcessTypeEnum.EXTERNAL_REVIEW.getCode(), reqCaptor.getValue().getProcessType());
    }

    @Test
    void getControlledFilePage_includeDescendantDirectories_forOrdinaryUserFiltersRequestedSubtreeByViewMatrix() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setIncludeDescendantDirectories(true);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(20L, null, "父目录"),
                directory(21L, 20L, "授权目录"),
                directory(22L, 20L, "未授权目录")));
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L, 21L, 22L))))
                .thenReturn(List.of(
                        DccControlledFileDO.builder()
                                .id(920L)
                                .categoryId(10L)
                                .directoryId(21L)
                                .requesterId(11L)
                                .title("授权文件")
                                .versionNo("1.0")
                                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                                .effectiveDate(LocalDate.of(2026, 5, 3))
                                .build(),
                        DccControlledFileDO.builder()
                                .id(921L)
                                .categoryId(10L)
                                .directoryId(22L)
                                .requesterId(12L)
                                .title("未授权文件")
                                .versionNo("1.0")
                                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                                .effectiveDate(LocalDate.of(2026, 5, 4))
                                .build()));
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), argThat(file -> Long.valueOf(920L).equals(file.getId()))))
                .thenReturn(true);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), argThat(file -> Long.valueOf(921L).equals(file.getId()))))
                .thenReturn(false);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(920L, result.getList().get(0).getId());
    }

    @Test
    void getControlledFileBrowserPage_withoutIncludeDescendantDirectories_onlyReturnsCurrentDirectoryRows() {
        stubReadMaster(725L, 925L, 925L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        stubStorageBrowserPage(List.of(
                        DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                                .id(925L)
                                .masterId(725L)
                                .categoryId(10L)
                                .directoryId(20L)
                                .requesterId(11L)
                                .publishedFileId(510L)
                                .title("父目录文件")
                                .fileNumber("FI-925")
                                .versionNo("1.0")
                                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                                .effectiveDate(LocalDate.of(2026, 5, 5))
                                .build()));
        when(controlledFileMapper.selectListByMasterId(725L)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(925L)
                        .masterId(725L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(11L)
                        .publishedFileId(510L)
                        .title("父目录文件")
                        .fileNumber("FI-925")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 5))
                        .build()));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(20L, null, "父目录"),
                directory(21L, 20L, "子目录")));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 925L);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(List.of(925L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        ArgumentCaptor<DccControlledFilePageReqVO> reqCaptor = ArgumentCaptor.forClass(DccControlledFilePageReqVO.class);
        verify(controlledFileMapper).buildBrowserSummaryQuery(reqCaptor.capture());
        assertNull(reqCaptor.getValue().getDirectoryId());
    }

    @Test
    void getControlledFileBrowserPage_includeDescendantDirectoriesTrue_returnsCurrentAndChildDirectoryRows() {
        stubReadMaster(725L, 925L, 925L);
        stubReadMaster(726L, 926L, 926L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setIncludeDescendantDirectories(Boolean.TRUE);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(20L, null, "父目录"),
                directory(21L, 20L, "子目录")));
        stubStorageBrowserPage(List.of(
                        DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                                .id(925L)
                                .masterId(725L)
                                .categoryId(10L)
                                .directoryId(20L)
                                .requesterId(11L)
                                .publishedFileId(510L)
                                .title("父目录文件")
                                .fileNumber("FI-925")
                                .versionNo("1.0")
                                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                                .effectiveDate(LocalDate.of(2026, 5, 5))
                                .build(),
                        DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                                .id(926L)
                                .masterId(726L)
                                .categoryId(10L)
                                .directoryId(21L)
                                .requesterId(12L)
                                .publishedFileId(511L)
                                .title("子目录文件")
                                .fileNumber("FI-926")
                                .versionNo("1.0")
                                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                                .effectiveDate(LocalDate.of(2026, 5, 6))
                                .build()));
        when(controlledFileMapper.selectListByMasterId(725L)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(925L)
                        .masterId(725L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(11L)
                        .publishedFileId(510L)
                        .title("父目录文件")
                        .fileNumber("FI-925")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 5))
                        .build()));
        when(controlledFileMapper.selectListByMasterId(726L)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(926L)
                        .masterId(726L)
                        .categoryId(10L)
                        .directoryId(21L)
                        .requesterId(12L)
                        .publishedFileId(511L)
                        .title("子目录文件")
                        .fileNumber("FI-926")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 6))
                        .build()));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 925L, 926L);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(2L, result.getTotal());
        assertEquals(List.of(925L, 926L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        ArgumentCaptor<DccControlledFilePageReqVO> reqCaptor = ArgumentCaptor.forClass(DccControlledFilePageReqVO.class);
        verify(controlledFileMapper).buildBrowserSummaryQuery(reqCaptor.capture());
        assertNull(reqCaptor.getValue().getDirectoryId());
    }

    @Test
    void getControlledFileBrowserPage_filtersConfiguredExtensionBlacklistForEveryUser() {
        stubReadMaster(770L, 970L, 970L);
        stubReadMaster(771L, 971L, 971L);
        stubReadMaster(772L, 972L, 972L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        DccControlledFileDO pdfFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(970L)
                .masterId(770L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .publishedFileId(570L)
                .title("公开文件.pdf")
                .fileName("公开文件.pdf")
                .fileNumber("FI-970")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 11))
                .build();
        DccControlledFileDO dbFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(971L)
                .masterId(771L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(12L)
                .publishedFileId(571L)
                .title("数据库.db")
                .fileName("数据库.DB")
                .fileNumber("FI-971")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 11))
                .build();
        DccControlledFileDO pycFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(972L)
                .masterId(772L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(13L)
                .publishedFileId(572L)
                .title("缓存.pyc")
                .fileName("缓存.pyc")
                .fileNumber("FI-972")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 11))
                .build();
        when(browserSettingsService.getBlacklistedExtensionPatterns()).thenReturn(List.of("*.db", "*.pyc"));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        stubStorageBrowserPage(List.of(pdfFile));
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class))).thenReturn(true);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 970L, 971L, 972L);
        when(controlledFileMapper.selectListByMasterId(770L)).thenReturn(List.of(pdfFile));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(List.of(970L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(browserSettingsService, atLeastOnce()).getBlacklistedExtensionPatterns();
        verify(browserSqlAuthorization).scope(eq(99L), eq(false), isNull(), eq(false), eq(true), eq(List.of("*.db", "*.pyc")));
    }

    @Test
    void getControlledFileBrowserPage_reusesViewMatrixAccessByCategoryWithinOneRequest() {
        stubReadMaster(773L, 973L, 973L);
        stubReadMaster(774L, 974L, 974L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        DccControlledFileDO firstFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1)).masterId(773L)
                .id(973L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .publishedFileId(573L)
                .title("同类文件 A")
                .fileName("同类文件A.pdf")
                .fileNumber("FI-973")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 13))
                .build();
        DccControlledFileDO secondFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1)).masterId(774L)
                .id(974L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(12L)
                .publishedFileId(574L)
                .title("同类文件 B")
                .fileName("同类文件B.pdf")
                .fileNumber("FI-974")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 13))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class)))
                .thenReturn(List.of(firstFile, secondFile));
        stubStorageBrowserPage(List.of(firstFile, secondFile));
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(true);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 973L, 974L);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(2L, result.getTotal());
        assertEquals(List.of(973L, 974L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(viewMatrixAccessService, times(1))
                .canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class));
    }

    @Test
    void getControlledFileBrowserPage_pageVerificationReadsDirectoryGrantsOnceAndNewRequestRecompilesScope() {
        DccControlledFilePageReqVO request = new DccControlledFilePageReqVO();
        request.setPageNo(1);
        request.setPageSize(10);
        request.setLatestVersionOnly(Boolean.TRUE);
        List<DccControlledFileDO> candidates = new java.util.ArrayList<>();
        // Two QUERY matches must share one read; PREVIEW-only and denied rows exercise its lazy read.
        for (int index = 0; index < 4; index++) {
            long fileId = 9900L + index;
            long masterId = 8900L + index;
            long directoryId = index < 2 ? 20L : index == 2 ? 21L : 22L;
            stubReadMaster(masterId, fileId, fileId);
            when(controlledFileMapper.selectListByMasterId(masterId)).thenReturn(List.of());
            candidates.add(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                    .id(fileId).masterId(masterId).categoryId(10L).directoryId(directoryId)
                    .requesterId(11L).publishedFileId(5900L + index)
                    .fileName("directory-grants-" + index + ".pdf").fileNumber("DIR-GRANTS-" + index)
                    .versionNo("A/1").status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                    .controlledTime(LocalDateTime.of(2026, 10, 1, 10, 0))
                    .activatedTime(LocalDateTime.of(2026, 10, 1, 10, 1)).build());
        }
        stubStorageBrowserPage(List.of(candidates.get(0), candidates.get(1), candidates.get(2)));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        // SQL supplies the authorized page; the formal row guard must still keep these rows name-only.
        ReflectionTestUtils.setField(queryService, "detailAuthorizationGuard",
                mock(DccControlledFileDetailAuthorizationGuard.class));
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY))
                .thenReturn(Set.of(20L));
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of(21L));

        PageResult<DccControlledFileRespVO> first = queryService.getControlledFileBrowserPage(99L, request);

        assertEquals(3L, first.getTotal());
        assertEquals(List.of(9900L, 9901L, 9902L),
                first.getList().stream().map(DccControlledFileRespVO::getId).toList());
        assertTrue(first.getList().stream().allMatch(row -> Boolean.FALSE.equals(row.getCanPreview())
                && Boolean.FALSE.equals(row.getCanDownload())));
        verify(permissionApi, times(1)).hasAnyPermissions(99L, "dcc:controlled-file:scope:all");
        verify(permissionApi, times(1)).hasAnyPermissions(99L, "dcc:project-code-assignment:execute");
        verify(directoryAccessPermissionService, times(1))
                .getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY);
        verify(directoryAccessPermissionService, times(1))
                .getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW);

        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY))
                .thenReturn(Set.of());
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of());
        stubStorageBrowserPage(List.of());
        PageResult<DccControlledFileRespVO> second = queryService.getControlledFileBrowserPage(99L, request);

        assertEquals(0L, second.getTotal());
        assertTrue(second.getList().isEmpty(), "An independent request must observe revoked grants");
        verify(browserSqlAuthorization, times(2)).scope(eq(99L), eq(false), isNull(), eq(false), eq(true), any());
        verify(browserSqlAuthorization, times(2)).historyScope(eq(99L), eq(false), isNull(), any());
        verify(permissionApi, times(2)).hasAnyPermissions(99L, "dcc:controlled-file:scope:all");
        verify(permissionApi, times(2)).hasAnyPermissions(99L, "dcc:project-code-assignment:execute");
        verify(directoryAccessPermissionService, times(1))
                .getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY);
        verify(directoryAccessPermissionService, times(1))
                .getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW);
    }

    @Test
    void getControlledFileBrowserPage_pageVerificationReadsRecipientsOnceAndNewRequestRecompilesScope() {
        DccControlledFilePageReqVO request = new DccControlledFilePageReqVO();
        request.setPageNo(1);
        request.setPageSize(10);
        // Include pending candidates so authorization, rather than the current-version filter, must reject them.
        request.setLatestVersionOnly(Boolean.FALSE);
        List<DccControlledFileDO> candidates = new java.util.ArrayList<>();
        for (int index = 0; index < 5; index++) {
            long fileId = 9960L + index;
            long masterId = 8960L + index;
            long tenantId = index == 4 ? 32L : 31L;
            when(controlledFileMasterMapper.selectById(masterId)).thenReturn(
                    DccControlledFileMasterDO.builder().id(masterId).tenantId(tenantId).dccProjectCodeId(300L)
                            .currentActiveControlledFileId(fileId).latestControlledFileId(fileId).build());
            when(controlledFileMapper.selectListByMasterId(masterId)).thenReturn(List.of());
            candidates.add(DccControlledFileDO.builder().tenantId(tenantId).dccProjectCodeId(300L)
                    .id(fileId).masterId(masterId).categoryId(10L).directoryId(20L).requesterId(11L)
                    .publishedFileId(index == 3 ? null : 5960L + index)
                    .fileName("electronic-recipients-" + index + ".pdf").fileNumber("RECEIPIENTS-" + index)
                    .versionNo("A/1").status(index == 3
                            ? DccControlledFileStatusEnum.PENDING_SUPERVISOR_REVIEW.getStatus()
                            : DccControlledFileStatusEnum.ACTIVE.getStatus())
                    .controlledTime(index == 3 ? null : LocalDateTime.of(2026, 10, 1, 10, 0))
                    .activatedTime(index == 3 ? null : LocalDateTime.of(2026, 10, 1, 10, 1)).build());
        }
        stubStorageBrowserPage(List.of(candidates.get(0), candidates.get(1)));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY))
                .thenReturn(Set.of());
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of());
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        ReflectionTestUtils.setField(queryService, "detailAuthorizationGuard",
                mock(DccControlledFileDetailAuthorizationGuard.class));
        // Both existing mapper ports describe the same grants; the pending row still must not be admitted.
        when(distributionRecipientMapper.selectActiveElectronicControlledFileIdsByUserId(31L, 99L))
                .thenReturn(List.of(9960L, 9961L, 9963L));
        when(distributionRecipientMapper.selectActiveElectronicControlledFileIdsByUserId(32L, 99L))
                .thenReturn(List.of(9964L));
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 9960L, 99L)).thenReturn(1L);
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 9961L, 99L)).thenReturn(1L);
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 9963L, 99L)).thenReturn(1L);
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(32L, 9964L, 99L)).thenReturn(1L);

        PageResult<DccControlledFileRespVO> first = queryService.getControlledFileBrowserPage(99L, request);

        assertEquals(2L, first.getTotal());
        assertEquals(List.of(9960L, 9961L), first.getList().stream().map(DccControlledFileRespVO::getId).toList());
        assertTrue(first.getList().stream().allMatch(row -> Boolean.FALSE.equals(row.getCanPreview())
                && Boolean.FALSE.equals(row.getCanDownload())));
        verify(distributionRecipientMapper, times(1)).selectActiveElectronicControlledFileIdsByUserId(31L, 99L);
        verify(distributionRecipientMapper, never()).selectActiveElectronicControlledFileIdsByUserId(32L, 99L);
        verify(distributionRecipientMapper, never()).countActiveElectronicRecipientAccess(anyLong(), anyLong(), anyLong());

        when(distributionRecipientMapper.selectActiveElectronicControlledFileIdsByUserId(31L, 99L))
                .thenReturn(List.of());
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 9960L, 99L)).thenReturn(0L);
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 9961L, 99L)).thenReturn(0L);
        stubStorageBrowserPage(List.of());
        PageResult<DccControlledFileRespVO> second = queryService.getControlledFileBrowserPage(99L, request);

        assertEquals(0L, second.getTotal());
        assertTrue(second.getList().isEmpty(), "A new request must observe electronic-recipient revocation");
        verify(distributionRecipientMapper, times(1)).selectActiveElectronicControlledFileIdsByUserId(31L, 99L);
        verify(browserSqlAuthorization, times(2)).scope(eq(99L), eq(false), isNull(), eq(false), eq(false), any());
        verify(distributionRecipientMapper, never()).selectActiveElectronicControlledFileIdsByUserId(32L, 99L);
        verify(distributionRecipientMapper, never()).countActiveElectronicRecipientAccess(anyLong(), anyLong(), anyLong());
    }

    @Test
    void getControlledFileBrowserPage_activeProjectCodeAssignmentDoesNotBypassViewAuthorization() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        DccControlledFileDO assignedFile = DccControlledFileDO.builder()
                .id(981L)
                .masterId(781L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .publishedFileId(581L)
                .title("已分配项目代码文件")
                .fileName("assigned.pdf")
                .fileNumber("ASSIGNED-981")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 13))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.QUERY))
                .thenReturn(Set.of());
        when(directoryAccessPermissionService.getAuthorizedDirectoryIds(99L, DccAccessTypeEnum.PREVIEW))
                .thenReturn(Set.of());
        when(permissionApi.hasAnyPermissions(99L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(eq(99L), any(LocalDateTime.class)))
                .thenReturn(List.of(981L));
        stubStorageBrowserPage(List.of());
        when(controlledFileMapper.selectListByMasterId(781L)).thenReturn(List.of(assignedFile));
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(false);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(0L, result.getTotal());
        assertEquals(List.of(), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(controlledFileMapper, never()).selectBrowserSummaryList(any(DccControlledFilePageReqVO.class));
        verify(browserSqlAuthorization).scope(eq(99L), anyBoolean(), eq(Set.of(981L)), eq(false), eq(true), any());
    }

    @Test
    void getControlledFileBrowserPage_activeProjectCodeAssignmentRestrictsDirectoryManagerWhenNotDocControl() {
        stubReadMaster(781L, 981L, 981L);
        stubReadMaster(782L, 982L, 982L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        DccControlledFileDO assignedFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(981L)
                .masterId(781L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .publishedFileId(581L)
                .title("已分配项目代码文件")
                .fileName("assigned.pdf")
                .fileNumber("ASSIGNED-981")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 13))
                .build();
        DccControlledFileDO outsideFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(982L)
                .masterId(782L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(12L)
                .publishedFileId(582L)
                .title("范围外文件")
                .fileName("outside.pdf")
                .fileNumber("OUTSIDE-982")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 13))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(permissionApi.hasAnyPermissions(99L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(eq(99L), any(LocalDateTime.class)))
                .thenReturn(List.of(981L));
        stubStorageBrowserPage(List.of(assignedFile));
        when(controlledFileMapper.selectListByMasterId(781L)).thenReturn(List.of(assignedFile));
        when(controlledFileMapper.selectListByMasterId(782L)).thenReturn(List.of(outsideFile));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(List.of(981L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(browserSqlAuthorization).scope(eq(99L), anyBoolean(), eq(Set.of(981L)), eq(false), eq(true), any());
    }

    @Test
    void getControlledFileBrowserPage_activeProjectCodeAssignmentRestrictsDocControlRoleUser() {
        stubReadMaster(781L, 981L, 981L);
        stubReadMaster(782L, 982L, 982L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        DccControlledFileDO assignedFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(981L)
                .masterId(781L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .publishedFileId(581L)
                .title("已分配项目代码文件")
                .fileName("assigned.pdf")
                .fileNumber("ASSIGNED-981")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 13))
                .build();
        DccControlledFileDO outsideFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(982L)
                .masterId(782L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(12L)
                .publishedFileId(582L)
                .title("范围外文件")
                .fileName("outside.pdf")
                .fileNumber("OUTSIDE-982")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 13))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(permissionApi.hasAnyRoles(99L, DccControlledFileMetadataUpdateService.DOC_CONTROL_ROLE_CODE))
                .thenReturn(true);
        when(permissionApi.hasAnyPermissions(99L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(eq(99L), any(LocalDateTime.class)))
                .thenReturn(List.of(981L));
        stubStorageBrowserPage(List.of(assignedFile));
        when(controlledFileMapper.selectListByMasterId(781L)).thenReturn(List.of(assignedFile));
        when(controlledFileMapper.selectListByMasterId(782L)).thenReturn(List.of(outsideFile));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(List.of(981L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(browserSqlAuthorization).scope(eq(99L), anyBoolean(), eq(Set.of(981L)), eq(false), eq(true), any());
    }

    @Test
    void getControlledFileBrowserPage_emptyProjectCodeAssignmentStillUsesViewMatrixWithoutDirectoryFallback() {
        stubReadMaster(783L, 983L, 983L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        DccControlledFileDO matrixFile = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(983L)
                .masterId(783L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .publishedFileId(583L)
                .title("查看矩阵文件")
                .fileName("matrix.pdf")
                .fileNumber("MATRIX-983")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 13))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(permissionApi.hasAnyPermissions(99L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(eq(99L), any(LocalDateTime.class)))
                .thenReturn(List.of());
        stubStorageBrowserPage(List.of(matrixFile));
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(99L, matrixFile)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(783L)).thenReturn(List.of(matrixFile));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(List.of(983L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(browserSqlAuthorization).scope(eq(99L), eq(true), eq(Set.of()), eq(false), eq(true), any());
    }

    @Test
    void getControlledFile_assignmentExecutorCanAccessDistributedFileOutsideCorrectionAssignments() {
        DccControlledFileDO file = DccControlledFileDO.builder()
                .id(964L).categoryId(10L).directoryId(20L).requesterId(88L).publishedFileId(524L)
                .title("Distributed assignment scope").fileNumber("SOP-964").versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus()).build();
        when(controlledFileMapper.selectById(964L)).thenReturn(file);
        when(permissionApi.hasAnyPermissions(120L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(projectCodeAssignmentFileMapper.selectActiveControlledFileIdsByAssigneeUserId(
                eq(120L), any(LocalDateTime.class))).thenReturn(List.of());
        when(distributionRecipientMapper.selectActiveElectronicControlledFileIdsByUserId(31L, 120L))
                .thenReturn(List.of(964L));
        when(distributionRecipientMapper.countActiveElectronicRecipientAccess(31L, 964L, 120L)).thenReturn(1L);
        when(fileMapper.selectById(524L)).thenReturn(FileDO.builder()
                .id(524L).name("recipient-scope.pdf").type("application/pdf").build());
        stubEmptyDetailRelations(964L);

        DccControlledFileRespVO result = queryService.getControlledFile(120L, 964L);

        assertFalse(result.getCanPreview());
        assertFalse(result.getCanDownload());
    }

    @Test
    void getControlledFileBrowserPage_assignmentExecutorWithoutAssignmentDoesNotFallBackToDirectoryScope() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        DccControlledFileDO unrelated = DccControlledFileDO.builder()
                .id(961L)
                .masterId(761L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .publishedFileId(506L)
                .title("Unassigned")
                .fileName("unassigned.pdf")
                .fileNumber("FI-961")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        when(permissionApi.hasAnyPermissions(99L, "dcc:controlled-file:scope:all")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(99L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class)))
                .thenReturn(false);
        stubStorageBrowserPage(List.of());

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(0L, result.getTotal());
        assertTrue(result.getList().isEmpty());
        verify(browserSqlAuthorization).scope(eq(99L), eq(true), eq(Set.of()), eq(false), eq(true), any());
    }

    @Test
    void getControlledFile_assignmentExecutorCannotOpenUnassignedFileDespiteDirectoryManagement() {
        DccControlledFileDO file = DccControlledFileDO.builder()
                .id(962L)
                .masterId(762L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .publishedFileId(507L)
                .title("Unassigned detail")
                .fileName("unassigned-detail.pdf")
                .fileNumber("FI-962")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        when(controlledFileMapper.selectById(962L)).thenReturn(file);
        when(permissionApi.hasAnyPermissions(99L, "dcc:controlled-file:scope:all")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(99L, "dcc:project-code-assignment:execute")).thenReturn(true);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);

        assertServiceException(() -> queryService.getControlledFile(99L, 962L), CONTROLLED_FILE_ACCESS_DENIED);
    }

    @Test
    void getControlledFile_explicitFullFileScopeCanOpenFile() {
        stubReadMaster(763L, 963L, 963L);
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(963L)
                .masterId(763L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(11L)
                .title("Full scope")
                .fileName("full-scope.pdf")
                .fileNumber("FI-963")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        when(controlledFileMapper.selectById(963L)).thenReturn(file);
        when(permissionApi.hasAnyPermissions(99L, "dcc:controlled-file:scope:all")).thenReturn(true);
        stubEmptyDetailRelations(963L);

        DccControlledFileRespVO result = queryService.getControlledFile(99L, 963L);

        assertEquals(963L, result.getId());
    }

    @Test
    void getControlledFilePage_latestVersionOnly_returnsLatestRowPerMasterForBrowserView() {
        stubReadMaster(700L, 930L, 930L);
        stubReadMaster(701L, 931L, 931L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L)))).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(930L)
                        .masterId(700L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(11L)
                        .publishedFileId(503L)
                        .title("SOP-001")
                        .fileNumber("FI-001")
                        .versionNo("2.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 14))
                        .build(),
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                        .id(929L)
                        .masterId(700L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(11L)
                        .publishedFileId(502L)
                        .title("SOP-001")
                        .fileNumber("FI-001")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.SUPERSEDED.getStatus())
                        .effectiveDate(LocalDate.of(2025, 5, 14))
                        .build(),
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(931L)
                        .masterId(701L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(12L)
                        .publishedFileId(504L)
                        .title("SOP-002")
                        .fileNumber("FI-002")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 15))
                        .build()));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 929L, 930L, 931L);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 929L, 930L, 931L);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(930L)
                        .masterId(700L)
                        .categoryId(10L)
                        .publishedFileId(503L)
                        .title("SOP-001")
                        .fileNumber("FI-001")
                        .versionNo("2.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 14))
                        .build(),
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                        .id(929L)
                        .masterId(700L)
                        .categoryId(10L)
                        .publishedFileId(502L)
                        .title("SOP-001")
                        .fileNumber("FI-001")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.SUPERSEDED.getStatus())
                        .effectiveDate(LocalDate.of(2025, 5, 14))
                        .build()));
        when(controlledFileMapper.selectListByMasterId(701L)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(931L)
                        .masterId(701L)
                        .categoryId(10L)
                        .publishedFileId(504L)
                        .title("SOP-002")
                        .fileNumber("FI-002")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 15))
                        .build()));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(2L, result.getTotal());
        assertEquals(List.of(930L, 931L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        assertEquals(2, result.getList().get(0).getVersionHistory().size());
        assertEquals("2.0", result.getList().get(0).getVersionNo());
    }

    @Test
    void getControlledFilePage_slicesBeforeBuildingResponseRows() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(2);
        reqVO.setDirectoryId(20L);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        List<DccControlledFileDO> candidates = java.util.stream.IntStream.rangeClosed(1, 12)
                .mapToObj(index -> DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(1000L + index)
                        .masterId(2000L + index)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(11L)
                        .title("NAS-" + index)
                        .fileNumber("NAS-" + index)
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 6, 1))
                        .build())
                .toList();
        candidates.forEach(file -> stubReadMaster(file.getMasterId(), file.getId(), file.getId()));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L))))
                .thenReturn(candidates);
        candidates.stream().limit(2).forEach(file -> when(controlledFileMapper.selectListByMasterId(file.getMasterId()))
                .thenReturn(List.of(file)));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(12L, result.getTotal());
        assertEquals(List.of(1001L, 1002L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(controlledFileMapper, times(2)).selectListByMasterId(anyLong());
    }

    @Test
    void getControlledFilePage_pageSizeNoneReturnsAllVisibleRows() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        reqVO.setDirectoryId(20L);
        reqVO.setLatestVersionOnly(Boolean.FALSE);
        List<DccControlledFileDO> candidates = java.util.stream.IntStream.rangeClosed(1, 12)
                .mapToObj(index -> DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(1000L + index)
                        .masterId(2000L + index)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(11L)
                        .title("NAS-ALL-" + index)
                        .fileNumber("NAS-ALL-" + index)
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 6, 1))
                        .build())
                .toList();
        candidates.forEach(file -> stubReadMaster(file.getMasterId(), file.getId(), file.getId()));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L))))
                .thenReturn(candidates);
        candidates.forEach(file -> when(controlledFileMapper.selectListByMasterId(file.getMasterId()))
                .thenReturn(List.of(file)));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(12L, result.getTotal());
        assertEquals(candidates.stream().map(DccControlledFileDO::getId).toList(),
                result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(controlledFileMapper, times(12)).selectListByMasterId(anyLong());
    }

    @Test
    void getControlledFilePage_reusesDirectoryManagementPermissionDuringCandidateFiltering() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(2);
        reqVO.setDirectoryId(20L);
        List<DccControlledFileDO> candidates = java.util.stream.IntStream.rangeClosed(1, 12)
                .mapToObj(index -> DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(1100L + index)
                        .masterId(2100L + index)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(11L)
                        .title("NAS-CACHED-" + index)
                        .fileNumber("NAS-CACHED-" + index)
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 6, 1))
                        .build())
                .toList();
        candidates.forEach(file -> stubReadMaster(file.getMasterId(), file.getId(), file.getId()));
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class), eq(Set.of(20L))))
                .thenReturn(candidates);
        candidates.stream().limit(2).forEach(file -> when(controlledFileMapper.selectListByMasterId(file.getMasterId()))
                .thenReturn(List.of(file)));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(12L, result.getTotal());
        assertEquals(List.of(1101L, 1102L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        verify(directoryAccessPermissionService, times(1)).hasDirectoryManagementPermission(99L);
    }

    @Test
    void getControlledFilePage_withoutLatestVersionOnly_keepsRequesterRecordRows() {
        stubReadMaster(710L, 940L, 940L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setRequesterId(99L);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(false);
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(940L)
                        .masterId(710L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(99L)
                        .title("SOP-003")
                        .fileNumber("FI-003")
                        .versionNo("2.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 16))
                        .build(),
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                        .id(939L)
                        .masterId(710L)
                        .categoryId(10L)
                        .directoryId(20L)
                        .requesterId(99L)
                        .title("SOP-003")
                        .fileNumber("FI-003")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.SUPERSEDED.getStatus())
                        .effectiveDate(LocalDate.of(2025, 5, 16))
                        .build()));
        when(controlledFileMapper.selectListByMasterId(710L)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(940L)
                        .masterId(710L)
                        .categoryId(10L)
                        .title("SOP-003")
                        .fileNumber("FI-003")
                        .versionNo("2.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 16))
                        .build(),
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                        .id(939L)
                        .masterId(710L)
                        .categoryId(10L)
                        .title("SOP-003")
                        .fileNumber("FI-003")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.SUPERSEDED.getStatus())
                        .effectiveDate(LocalDate.of(2025, 5, 16))
                        .build()));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(2L, result.getTotal());
        assertEquals(List.of(940L, 939L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
    }

    @Test
    void getControlledFilePage_returnsProductName() {
        stubReadMaster(720L, 950L, 950L);
        when(projectAccessService.listReadableProjectIds(99L)).thenReturn(List.of(3000L));
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(950L)
                .masterId(720L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .title("SOP-004")
                .fileName("SOP-004")
                .fileNumber("FI-004")
                .productName("离心泵")
                .dccProjectCodeId(3000L)
                .fileTypeTaxonomyId(8803L)
                .fileTypeLevel1("一级")
                .fileTypeLevel2("二级")
                .fileTypeLevel3("三级")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 4))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(file));
        when(controlledFileMapper.selectListByMasterId(720L)).thenReturn(List.of(file));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals("离心泵", result.getList().get(0).getProductName());
        assertEquals(3000L, result.getList().get(0).getDccProjectCodeId());
        assertEquals(8803L, result.getList().get(0).getFileTypeTaxonomyId());
        assertEquals("一级", result.getList().get(0).getFileTypeLevel1());
        assertEquals("二级", result.getList().get(0).getFileTypeLevel2());
        assertEquals("三级", result.getList().get(0).getFileTypeLevel3());
    }

    @Test
    void getControlledFilePage_resolvesLegacyFileTypeTaxonomyIdFromStoredNames() {
        stubReadMaster(721L, 960L, 960L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(960L)
                .masterId(721L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .title("SOP-LEGACY")
                .fileName("SOP-LEGACY")
                .fileNumber("FI-LEGACY")
                .fileTypeLevel1("一级")
                .fileTypeLevel2("二级")
                .fileTypeLevel3("三级")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 7, 20))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectWorkflowList(reqVO)).thenReturn(List.of(file));
        when(controlledFileMapper.selectListByMasterId(721L)).thenReturn(List.of(file));
        when(fileTypeTaxonomyAdminService.resolveActiveIdByPath("一级", "二级", "三级", null, null))
                .thenReturn(8803L);

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(8803L, result.getList().get(0).getFileTypeTaxonomyId());
        assertEquals("一级", result.getList().get(0).getFileTypeLevel1());
        assertEquals("二级", result.getList().get(0).getFileTypeLevel2());
        assertEquals("三级", result.getList().get(0).getFileTypeLevel3());
    }

    @Test
    void getControlledFilePage_withLatestVersionOnlyFiltersKeywordAfterLatestAggregation() {
        stubReadMaster(730L, 970L, 970L);
        stubReadMaster(731L, 971L, 971L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        reqVO.setKeyword("NEW-SOP");
        DccControlledFileDO latestMatching = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(970L)
                .masterId(730L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .title("NEW-SOP 最新版")
                .fileName("latest.pdf")
                .fileNumber("DCC-970")
                .versionNo("2.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 17))
                .build();
        DccControlledFileDO latestWithoutKeyword = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(971L)
                .masterId(731L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .title("当前有效工艺规程")
                .fileName("current.pdf")
                .fileNumber("DCC-971")
                .versionNo("2.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 17))
                .build();
        DccControlledFileDO historicalKeywordOnly = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(972L)
                .masterId(731L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .title("NEW-SOP 历史版")
                .fileName("old.pdf")
                .fileNumber("DCC-OLD")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.SUPERSEDED.getStatus())
                .effectiveDate(LocalDate.of(2025, 6, 17))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectWorkflowList(any(DccControlledFilePageReqVO.class)))
                .thenReturn(List.of(latestMatching, latestWithoutKeyword, historicalKeywordOnly));
        when(controlledFileMapper.selectListByMasterId(730L)).thenReturn(List.of(latestMatching));

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFilePage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(List.of(970L), result.getList().stream().map(DccControlledFileRespVO::getId).toList());
        ArgumentCaptor<DccControlledFilePageReqVO> queryCaptor = ArgumentCaptor.forClass(DccControlledFilePageReqVO.class);
        verify(controlledFileMapper).selectWorkflowList(queryCaptor.capture());
        assertNull(queryCaptor.getValue().getKeyword());
    }

    @Test
    void getControlledFileBrowserPage_returnsLightweightRowsWithoutDetailSummaries() {
        stubReadMaster(730L, 960L, 960L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(960L)
                .masterId(730L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(560L)
                .title("受控浏览摘要")
                .fileName("受控浏览摘要.pdf")
                .fileNumber("FI-960")
                .productName("输注泵")
                .versionNo("3.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 6, 17))
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        stubStorageBrowserPage(List.of(file));
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 960L);
        when(controlledFileMapper.selectListByMasterId(730L)).thenReturn(List.of(file));
        when(fileMapper.selectById(560L)).thenReturn(FileDO.builder()
                .id(560L)
                .configId(1L)
                .path("dcc/published/browser-summary.pdf")
                .name("browser-summary.pdf")
                .type("application/pdf")
                .build());

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        assertEquals(1L, result.getTotal());
        DccControlledFileRespVO row = result.getList().get(0);
        assertEquals(960L, row.getId());
        assertEquals("输注泵", row.getProductName());
        assertEquals(1, row.getVersionHistory().size());
        assertTrue(Boolean.TRUE.equals(row.getCanPreview()));
        assertTrue(Boolean.TRUE.equals(row.getCanDownload()));
        assertNull(row.getDistributionStatuses());
        assertNull(row.getTrainingStatuses());
        assertNull(row.getSignatureSummaries());
        assertNull(row.getExternalReview());
        assertNull(row.getRouteSnapshots());
        verify(distributionMapper, never()).selectListByControlledFileId(anyLong());
        verify(trainingMapper, never()).selectListByControlledFileId(anyLong());
        verify(signatureMapper, never()).selectListByControlledFileId(anyLong());
        verify(externalReviewMapper, never()).selectByControlledFileId(anyLong());
    }

    @Test
    void getControlledFileBrowserPage_directoryManagerCannotPreviewOrDownloadWithoutTypeRule() {
        stubReadMaster(731L, 961L, 961L);
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setDirectoryId(20L);
        reqVO.setLatestVersionOnly(Boolean.TRUE);
        DccControlledFileDO file = DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(961L)
                .masterId(731L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(561L)
                .title("文控受控浏览")
                .fileName("文控受控浏览.pdf")
                .fileNumber("FI-961")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build();
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        stubStorageBrowserPage(List.of(file));
        when(viewMatrixAccessService.canAccessCurrentViewMatrix(eq(99L), any(DccControlledFileDO.class))).thenReturn(false);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, false, 961L);
        when(controlledFileMapper.selectListByMasterId(731L)).thenReturn(List.of(file));
        when(fileMapper.selectById(561L)).thenReturn(FileDO.builder()
                .id(561L)
                .configId(1L)
                .path("dcc/published/doc-control-browser.pdf")
                .name("doc-control-browser.pdf")
                .type("application/pdf")
                .build());

        PageResult<DccControlledFileRespVO> result = queryService.getControlledFileBrowserPage(99L, reqVO);

        DccControlledFileRespVO row = result.getList().get(0);
        assertFalse(Boolean.TRUE.equals(row.getCanPreview()));
        assertFalse(Boolean.TRUE.equals(row.getCanDownload()));
        assertEquals(1, row.getVersionHistory().size());
        assertFalse(Boolean.TRUE.equals(row.getVersionHistory().get(0).getCanPreview()));
        assertFalse(Boolean.TRUE.equals(row.getVersionHistory().get(0).getCanDownload()));
    }

    @Test
    void toSnapshotRespVO_deptRouteUsesDistinctTaskSnapshotDepartmentsWhenPersistedCandidateIdsAreEmpty() {
        DccControlledFileRouteSnapshotDO routeSnapshot = DccControlledFileRouteSnapshotDO.builder()
                .id(1002L)
                .stageNo(1)
                .stageCode("MATRIX_REVIEW")
                .stageName("Matrix Review")
                .candidateSourceType("DEPT")
                .candidateSourceId(700L)
                .candidateSourceIds(null)
                .build();
        List<DccControlledFileTaskAssigneeSnapshotDO> taskSnapshots = List.of(
                DccControlledFileTaskAssigneeSnapshotDO.builder()
                        .id(2001L)
                        .stageNo(1)
                        .stageCode("MATRIX_REVIEW")
                        .departmentId(700L)
                        .departmentName("生产部")
                        .assigneeUserId(11L)
                        .obligationId("1002:MATRIX_REVIEW:700")
                        .build(),
                DccControlledFileTaskAssigneeSnapshotDO.builder()
                        .id(2002L)
                        .stageNo(1)
                        .stageCode("MATRIX_REVIEW")
                        .departmentId(701L)
                        .departmentName("质量部")
                        .assigneeUserId(12L)
                        .obligationId("1002:MATRIX_REVIEW:701")
                        .build());
        when(deptApi.getDeptList(List.of(700L, 701L))).thenReturn(List.of(
                dept(700L, "生产部"),
                dept(701L, "质量部")));

        DccControlledFileRouteSnapshotRespVO result = ReflectionTestUtils.invokeMethod(
                queryService, "toSnapshotRespVO", routeSnapshot, taskSnapshots);

        assertEquals(List.of(700L, 701L), result.getCandidateSourceIds());
        assertEquals(List.of("生产部", "质量部"), result.getCandidateSourceNames());
        assertEquals(List.of(700L, 701L), result.getDepartmentObligations().stream()
                .map(DccControlledFileRouteSnapshotRespVO.DepartmentObligationRespVO::getDepartmentId)
                .toList());
    }

    @Test
    void toSnapshotRespVO_deptRouteUsesSingleTaskSnapshotDepartmentWhenCandidateIdsAreEmpty() {
        DccControlledFileRouteSnapshotDO routeSnapshot = DccControlledFileRouteSnapshotDO.builder()
                .id(1005L)
                .stageNo(1)
                .stageCode("MATRIX_REVIEW")
                .candidateSourceType("DEPT")
                .candidateSourceId(null)
                .candidateSourceIds(null)
                .build();
        List<DccControlledFileTaskAssigneeSnapshotDO> taskSnapshots = List.of(
                DccControlledFileTaskAssigneeSnapshotDO.builder()
                        .id(2005L)
                        .stageNo(1)
                        .stageCode("MATRIX_REVIEW")
                        .departmentId(701L)
                        .departmentName("质量部")
                        .assigneeUserId(12L)
                        .obligationId("1005:MATRIX_REVIEW:701")
                        .build());
        when(deptApi.getDeptList(List.of(701L))).thenReturn(List.of(dept(701L, "质量部")));

        DccControlledFileRouteSnapshotRespVO result = ReflectionTestUtils.invokeMethod(
                queryService, "toSnapshotRespVO", routeSnapshot, taskSnapshots);

        assertEquals(List.of(701L), result.getCandidateSourceIds());
        assertEquals(List.of("质量部"), result.getCandidateSourceNames());
        assertEquals(List.of(701L), result.getDepartmentObligations().stream()
                .map(DccControlledFileRouteSnapshotRespVO.DepartmentObligationRespVO::getDepartmentId)
                .toList());
    }

    @Test
    void toSnapshotRespVO_deptRoutePrefersSingleTaskSnapshotDepartmentOverLegacyCandidateId() {
        DccControlledFileRouteSnapshotDO routeSnapshot = DccControlledFileRouteSnapshotDO.builder()
                .id(1006L)
                .stageNo(1)
                .stageCode("MATRIX_REVIEW")
                .candidateSourceType("DEPT")
                .candidateSourceId(700L)
                .candidateSourceIds(null)
                .build();
        List<DccControlledFileTaskAssigneeSnapshotDO> taskSnapshots = List.of(
                DccControlledFileTaskAssigneeSnapshotDO.builder()
                        .id(2006L)
                        .stageNo(1)
                        .stageCode("MATRIX_REVIEW")
                        .departmentId(701L)
                        .departmentName("质量部")
                        .assigneeUserId(12L)
                        .obligationId("1006:MATRIX_REVIEW:701")
                        .build());
        when(deptApi.getDeptList(List.of(701L))).thenReturn(List.of(dept(701L, "质量部")));

        DccControlledFileRouteSnapshotRespVO result = ReflectionTestUtils.invokeMethod(
                queryService, "toSnapshotRespVO", routeSnapshot, taskSnapshots);

        assertEquals(List.of(701L), result.getCandidateSourceIds());
        assertEquals(List.of("质量部"), result.getCandidateSourceNames());
        assertEquals(List.of(701L), result.getDepartmentObligations().stream()
                .map(DccControlledFileRouteSnapshotRespVO.DepartmentObligationRespVO::getDepartmentId)
                .toList());
    }

    @Test
    void toSnapshotRespVO_deptRouteKeepsSingleCandidateWhenTaskSnapshotsAreAbsent() {
        DccControlledFileRouteSnapshotDO routeSnapshot = DccControlledFileRouteSnapshotDO.builder()
                .id(1003L)
                .stageNo(1)
                .stageCode("MATRIX_REVIEW")
                .candidateSourceType("DEPT")
                .candidateSourceId(700L)
                .build();
        DccControlledFileRouteSnapshotRespVO result = ReflectionTestUtils.invokeMethod(
                queryService, "toSnapshotRespVO", routeSnapshot, List.of());

        assertEquals(List.of(700L), result.getCandidateSourceIds());
        assertEquals(List.of("部门#700"), result.getCandidateSourceNames());
        assertTrue(result.getDepartmentObligations().isEmpty());
    }

    @Test
    void toSnapshotRespVO_nonDeptRouteDoesNotInferDepartmentsFromTaskSnapshots() {
        DccControlledFileRouteSnapshotDO routeSnapshot = DccControlledFileRouteSnapshotDO.builder()
                .id(1004L)
                .stageNo(1)
                .stageCode("MATRIX_REVIEW")
                .candidateSourceType("USER")
                .candidateSourceId(11L)
                .build();
        List<DccControlledFileTaskAssigneeSnapshotDO> taskSnapshots = List.of(
                DccControlledFileTaskAssigneeSnapshotDO.builder()
                        .stageNo(1).stageCode("MATRIX_REVIEW").departmentId(700L).build(),
                DccControlledFileTaskAssigneeSnapshotDO.builder()
                        .stageNo(1).stageCode("MATRIX_REVIEW").departmentId(701L).build());

        DccControlledFileRouteSnapshotRespVO result = ReflectionTestUtils.invokeMethod(
                queryService, "toSnapshotRespVO", routeSnapshot, taskSnapshots);

        assertEquals(List.of(11L), result.getCandidateSourceIds());
        assertTrue(result.getDepartmentObligations().isEmpty());
        verify(deptApi, never()).getDeptList(any());
    }

    @Test
    void getControlledFile_includesVersionHistoryRouteSnapshotsAndDownstreamSummaries() {
        stubReadMaster(700L, 902L, 902L);
        LocalDateTime signedAt = LocalDateTime.of(2026, 5, 14, 9, 0);
        when(controlledFileMapper.selectById(902L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(902L)
                .masterId(700L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .trainingRecordFileId(600L)
                .publishedFileId(503L)
                .title("SOP-001")
                .fileNumber("FI-001")
                .versionNo("2.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .effectiveDate(LocalDate.of(2026, 5, 14))
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 902L, 801L);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, 902L, 801L);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.OBSOLETE, true, 902L, 801L);
        when(fileMapper.selectById(503L)).thenReturn(FileDO.builder()
                .id(503L)
                .configId(1L)
                .path("dcc/published/sop-001-v2.pdf")
                .name("sop-001-v2.pdf")
                .type("application/pdf")
                .build());
        when(routeSnapshotMapper.selectListByControlledFileId(902L)).thenReturn(List.of(
                DccControlledFileRouteSnapshotDO.builder()
                        .id(1001L)
                        .controlledFileId(902L)
                        .stageNo(1)
                        .stageCode("MATRIX_REVIEW")
                        .stageName("Matrix Review")
                        .candidateSourceType("DEPT")
                        .candidateSourceIds("700,701")
                        .resolvedUserIds("11,11")
                        .build()));
        when(taskAssigneeSnapshotMapper.selectListByControlledFileId(902L)).thenReturn(List.of(
                DccControlledFileTaskAssigneeSnapshotDO.builder()
                        .id(2001L)
                        .controlledFileId(902L)
                        .stageCode("MATRIX_REVIEW")
                        .stageNo(1)
                        .departmentId(700L)
                        .departmentName("生产部")
                        .assigneeUserId(11L)
                        .assigneeName("负责人甲")
                        .leaderConfigDigest("leaderUserId@700=11")
                        .obligationId("902:MATRIX_REVIEW:700")
                        .build(),
                DccControlledFileTaskAssigneeSnapshotDO.builder()
                        .id(2002L)
                        .controlledFileId(902L)
                        .stageCode("MATRIX_REVIEW")
                        .stageNo(1)
                        .departmentId(701L)
                        .departmentName("质量部")
                        .assigneeUserId(11L)
                        .assigneeName("负责人甲")
                        .leaderConfigDigest("leaderUserId@701=11")
                        .obligationId("902:MATRIX_REVIEW:701")
                        .build()));
        when(deptApi.getDeptList(List.of(700L, 701L))).thenReturn(List.of(
                dept(700L, "生产部"),
                dept(701L, "质量部")));
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                        .id(902L)
                        .masterId(700L)
                        .categoryId(10L)
                        .title("SOP-001")
                        .fileNumber("FI-001")
                        .versionNo("2.0")
                        .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                        .effectiveDate(LocalDate.of(2026, 5, 14))
                        .build(),
                DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                        .id(801L)
                        .directoryId(20L)
                        .masterId(700L)
                        .categoryId(10L)
                        .title("SOP-001")
                        .fileNumber("FI-001")
                        .versionNo("1.0")
                        .status(DccControlledFileStatusEnum.SUPERSEDED.getStatus())
                        .effectiveDate(LocalDate.of(2025, 5, 14))
                        .build()));
        when(distributionMapper.selectListByControlledFileId(902L)).thenReturn(List.of(
                DccControlledFileDistributionDO.builder()
                        .id(301L)
                        .controlledFileId(902L)
                        .departmentId(500L)
                        .distributionMedium(DccDistributionMediumEnum.PAPER.getCode())
                        .acknowledgedBy(88L)
                        .acknowledgedAt(signedAt)
                        .status("PENDING")
                        .build()));
        when(distributionRecipientMapper.selectListByDistributionId(301L)).thenReturn(List.of(
                DccControlledFileDistributionRecipientDO.builder()
                        .id(401L)
                        .distributionId(301L)
                        .userId(91L)
                        .build()));
        when(trainingMapper.selectListByControlledFileId(902L)).thenReturn(List.of(
                DccControlledFileTrainingDO.builder()
                        .id(302L)
                        .controlledFileId(902L)
                        .departmentId(600L)
                        .status(DccControlledFileTrainingStatusEnum.ACKNOWLEDGED.getCode())
                        .build()));
        when(trainingAssignmentMapper.selectListByTrainingId(302L)).thenReturn(List.of(
                DccControlledFileTrainingAssignmentDO.builder()
                        .id(402L)
                        .trainingId(302L)
                        .userId(99L)
                        .status(DccControlledFileTrainingStatusEnum.ACKNOWLEDGED.getCode())
                        .acknowledgedAt(signedAt)
                        .build()));
        when(trainingProgressMapper.selectByControlledFileIdAndUserId(902L, 99L)).thenReturn(
                DccControlledFileTrainingProgressDO.builder()
                        .id(9001L)
                        .controlledFileId(902L)
                        .userId(99L)
                        .requiredViewSeconds(600)
                        .accumulatedViewSeconds(600)
                        .acknowledgedAt(signedAt)
                        .build());
        when(signatureMapper.selectListByControlledFileId(902L)).thenReturn(List.of(
                DccControlledFileSignatureDO.builder()
                        .id(501L)
                        .controlledFileId(902L)
                        .actorId(77L)
                        .actionType("APPROVE")
                        .signatureMode("PASSWORD")
                        .signedAt(signedAt)
                        .comment("Approved")
                        .build()));

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 902L);

        assertEquals(2, respVO.getVersionHistory().size());
        assertEquals(1, respVO.getRouteSnapshots().size());
        assertEquals(List.of(700L, 701L), respVO.getRouteSnapshots().get(0).getCandidateSourceIds());
        assertEquals(List.of("生产部", "质量部"), respVO.getRouteSnapshots().get(0).getCandidateSourceNames());
        assertEquals(2, respVO.getRouteSnapshots().get(0).getDepartmentObligations().size());
        assertEquals("902:MATRIX_REVIEW:700",
                respVO.getRouteSnapshots().get(0).getDepartmentObligations().get(0).getObligationId());
        assertEquals("生产部",
                respVO.getRouteSnapshots().get(0).getDepartmentObligations().get(0).getDepartmentName());
        assertEquals(2001L,
                respVO.getRouteSnapshots().get(0).getDepartmentObligations().get(0).getSnapshotId());
        assertEquals(11L,
                respVO.getRouteSnapshots().get(0).getDepartmentObligations().get(0).getAssigneeUserId());
        assertEquals("leaderUserId@700=11",
                respVO.getRouteSnapshots().get(0).getDepartmentObligations().get(0).getLeaderConfigDigest());
        assertEquals(1, respVO.getDistributionStatuses().size());
        assertEquals(1, respVO.getTrainingStatuses().size());
        assertEquals(1, respVO.getSignatureSummaries().size());
        assertTrue(Boolean.TRUE.equals(respVO.getCanPreview()));
        assertTrue(Boolean.TRUE.equals(respVO.getCanDownload()));
        assertTrue(Boolean.TRUE.equals(respVO.getCanObsolete()));
        assertFalse(Boolean.TRUE.equals(respVO.getHasPendingTrainingAcknowledgement()));
        assertEquals(600, respVO.getTrainingStatuses().get(0).getAssignments().get(0).getAccumulatedViewSeconds());
        assertEquals(600, respVO.getTrainingStatuses().get(0).getAssignments().get(0).getRequiredViewSeconds());
        assertFalse(Boolean.TRUE.equals(respVO.getTrainingStatuses().get(0).getAssignments().get(0).getEligibleToAcknowledge()));
    }

    @Test
    void getControlledFile_pendingManualDistribution_exposesManualReleaseFlag() {
        stubReadMaster(701L, null, null);
        when(controlledFileMapper.selectById(903L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(903L)
                .processType("CONTROLLED_FILE")
                .masterId(701L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .publishedFileId(504L)
                .title("SOP-002")
                .fileNumber("FI-002")
                .versionNo("3.0")
                .status(DccControlledFileStatusEnum.PENDING_MANUAL_DISTRIBUTION.getStatus())
                .effectiveDate(LocalDate.of(2026, 5, 15))
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.VIEW, true, 903L);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DISTRIBUTE, true, 903L);
        when(trainingMapper.selectListByControlledFileId(903L)).thenReturn(List.of(
                DccControlledFileTrainingDO.builder()
                        .id(303L)
                        .controlledFileId(903L)
                        .departmentId(600L)
                        .status(DccControlledFileTrainingStatusEnum.ACKNOWLEDGED.getCode())
                        .build()));
        when(trainingAssignmentMapper.selectListByTrainingId(303L)).thenReturn(List.of(
                DccControlledFileTrainingAssignmentDO.builder()
                        .id(403L)
                        .trainingId(303L)
                        .userId(99L)
                        .status(DccControlledFileTrainingStatusEnum.ACKNOWLEDGED.getCode())
                        .acknowledgedAt(LocalDateTime.of(2026, 5, 15, 9, 0))
                        .build()));
        when(trainingProgressMapper.selectByControlledFileIdAndUserId(903L, 99L)).thenReturn(
                DccControlledFileTrainingProgressDO.builder()
                        .id(9002L)
                        .controlledFileId(903L)
                        .userId(99L)
                        .requiredViewSeconds(600)
                        .accumulatedViewSeconds(600)
                        .acknowledgedAt(LocalDateTime.of(2026, 5, 15, 9, 0))
                        .build());

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 903L);

        assertFalse(Boolean.TRUE.equals(respVO.getCanManualRelease()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanDownload()));
        assertFalse(Boolean.TRUE.equals(respVO.getCanPreview()));
    }

    @Test
    void getControlledFile_nativeUploadWithTrainingRecordAllowsManualReleaseBeforeAudienceAcknowledgement() {
        stubReadMaster(702L, null, null);
        when(controlledFileMapper.selectById(904L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(904L)
                .processType(DccControlledFileProcessTypeEnum.CONTROLLED_FILE.getCode())
                .processDefinitionKey(DccControlledFileProcessDefinitionKeys.UPLOAD)
                .masterId(702L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .status(DccControlledFileStatusEnum.PENDING_MANUAL_DISTRIBUTION.getStatus())
                .needTraining(true)
                .trainingRecordFileId(551L)
                .build());
        when(fileMapper.selectById(551L)).thenReturn(FileDO.builder()
                .id(551L)
                .name("training-record-904.png")
                .type("image/png")
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DISTRIBUTE, true, 904L);
        when(trainingMapper.selectListByControlledFileId(904L)).thenReturn(List.of());

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 904L);

        assertTrue(Boolean.TRUE.equals(respVO.getTrainingRecordAvailable()));
        assertEquals("training-record-904.png", respVO.getTrainingRecordFileName());
        assertTrue(Boolean.TRUE.equals(respVO.getCanManualRelease()));
        assertTrue(respVO.getActionProjection().getAllowedActions().contains("MANUAL_RELEASE"));
        verify(fileMapper, times(1)).selectById(551L);
    }

    @Test
    void getControlledFile_nativeUploadWithMissingTrainingFileDoesNotAllowManualRelease() {
        stubReadMaster(707L, null, null);
        when(controlledFileMapper.selectById(909L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(909L)
                .processType(DccControlledFileProcessTypeEnum.CONTROLLED_FILE.getCode())
                .processDefinitionKey(DccControlledFileProcessDefinitionKeys.UPLOAD)
                .masterId(707L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .status(DccControlledFileStatusEnum.PENDING_MANUAL_DISTRIBUTION.getStatus())
                .needTraining(true)
                .trainingRecordFileId(554L)
                .build());
        when(fileMapper.selectById(554L)).thenReturn(null);
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DISTRIBUTE, true, 909L);
        when(trainingMapper.selectListByControlledFileId(909L)).thenReturn(List.of());

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 909L);

        assertFalse(Boolean.TRUE.equals(respVO.getTrainingRecordAvailable()));
        assertNull(respVO.getTrainingRecordFileName());
        assertFalse(Boolean.TRUE.equals(respVO.getCanManualRelease()));
        assertFalse(respVO.getActionProjection().getAllowedActions().contains("MANUAL_RELEASE"));
        verify(fileMapper, times(1)).selectById(554L);
    }

    @Test
    void getControlledFile_nativeUploadWithTrainingRecordProjectsEvidenceAndCompletedDistribution() {
        stubReadMaster(704L, 906L, 906L);
        when(controlledFileMapper.selectById(906L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(906L)
                .processType(DccControlledFileProcessTypeEnum.CONTROLLED_FILE.getCode())
                .processDefinitionKey(DccControlledFileProcessDefinitionKeys.UPLOAD)
                .masterId(704L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .processInstanceId("native-upload-906")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .needTraining(true)
                .trainingRecordFileId(552L)
                .build());
        when(fileMapper.selectById(552L)).thenReturn(FileDO.builder()
                .id(552L)
                .name("training-record-906.png")
                .type("image/png")
                .build());
        when(trainingMapper.selectListByControlledFileId(906L)).thenReturn(List.of());
        when(distributionMapper.selectListByControlledFileId(906L)).thenReturn(List.of());
        stubCompletedNativeDistribution("native-upload-906");

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 906L);

        assertTrue(Boolean.TRUE.equals(respVO.getTrainingRecordAvailable()));
        assertEquals("training-record-906.png", respVO.getTrainingRecordFileName());
        assertFalse(Boolean.TRUE.equals(respVO.getDistributionCompleted()));
    }

    @Test
    void getControlledFile_nativeUploadTrainingRecordProjectsEvidenceBeforeDistribution() {
        stubReadMaster(705L, null, null);
        when(controlledFileMapper.selectById(907L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(907L)
                .processType(DccControlledFileProcessTypeEnum.CONTROLLED_FILE.getCode())
                .processDefinitionKey(DccControlledFileProcessDefinitionKeys.REVISION)
                .masterId(705L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .status(DccControlledFileStatusEnum.PENDING_MANUAL_DISTRIBUTION.getStatus())
                .needTraining(true)
                .trainingRecordFileId(553L)
                .build());
        when(fileMapper.selectById(553L)).thenReturn(FileDO.builder()
                .id(553L)
                .name("training-record-907.png")
                .type("image/png")
                .build());
        when(trainingMapper.selectListByControlledFileId(907L)).thenReturn(List.of());
        when(distributionMapper.selectListByControlledFileId(907L)).thenReturn(List.of());

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 907L);

        assertTrue(Boolean.TRUE.equals(respVO.getTrainingRecordAvailable()));
        assertEquals("training-record-907.png", respVO.getTrainingRecordFileName());
        assertFalse(Boolean.TRUE.equals(respVO.getDistributionCompleted()));
    }

    @Test
    void getControlledFile_nativeUploadWithoutTrainingDoesNotProjectTrainingEvidence() {
        stubReadMaster(706L, 908L, 908L);
        when(controlledFileMapper.selectById(908L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L).controlledTime(LocalDateTime.of(2026,10,1,10,0)).activatedTime(LocalDateTime.of(2026,10,1,10,1))
                .id(908L)
                .processType(DccControlledFileProcessTypeEnum.CONTROLLED_FILE.getCode())
                .processDefinitionKey(DccControlledFileProcessDefinitionKeys.UPLOAD)
                .masterId(706L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .processInstanceId("native-upload-908")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .needTraining(false)
                .build());
        when(trainingMapper.selectListByControlledFileId(908L)).thenReturn(List.of());
        when(distributionMapper.selectListByControlledFileId(908L)).thenReturn(List.of());
        stubCompletedNativeDistribution("native-upload-908");

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 908L);

        assertFalse(Boolean.TRUE.equals(respVO.getTrainingRecordAvailable()));
        assertNull(respVO.getTrainingRecordFileName());
        assertFalse(Boolean.TRUE.equals(respVO.getDistributionCompleted()));
    }

    @Test
    void getControlledFile_nativeUploadWithoutTrainingSkipsTrainingAcknowledgementGate() {
        stubReadMaster(703L, null, null);
        when(controlledFileMapper.selectById(905L)).thenReturn(DccControlledFileDO.builder().tenantId(31L).dccProjectCodeId(300L)
                .id(905L)
                .processType(DccControlledFileProcessTypeEnum.CONTROLLED_FILE.getCode())
                .processDefinitionKey(DccControlledFileProcessDefinitionKeys.UPLOAD)
                .masterId(703L)
                .categoryId(10L)
                .directoryId(20L)
                .requesterId(88L)
                .status(DccControlledFileStatusEnum.PENDING_MANUAL_DISTRIBUTION.getStatus())
                .needTraining(false)
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DISTRIBUTE, true, 905L);
        when(trainingMapper.selectListByControlledFileId(905L)).thenReturn(List.of());

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 905L);

        assertTrue(Boolean.TRUE.equals(respVO.getCanManualRelease()));
        assertTrue(respVO.getActionProjection().getAllowedActions().contains("MANUAL_RELEASE"));
    }

    @Test
    void getControlledFile_nativeUploadRejectedAfterCompletedDistributionKeepsDistributionFact() {
        DccControlledFileDO file = lifecycleFile(910L, "A/1",
                DccControlledFileStatusEnum.REJECTED.getStatus());
        file.setProcessDefinitionKey(DccControlledFileProcessDefinitionKeys.UPLOAD);
        file.setProcessInstanceId("native-upload-910");
        file.setRejectReason("文控审核驳回");
        when(controlledFileMapper.selectById(910L)).thenReturn(file);
        when(trainingMapper.selectListByControlledFileId(910L)).thenReturn(List.of());
        when(distributionMapper.selectListByControlledFileId(910L)).thenReturn(List.of());
        stubCompletedNativeDistribution("native-upload-910");

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 910L);

        assertTrue(Boolean.TRUE.equals(respVO.getDistributionCompleted()));
        assertEquals("文控审核驳回", respVO.getRejectReason());
    }

    @Test
    void getControlledFile_nativeUploadFinalizationFailedAfterCompletedDistributionKeepsDistributionFact() {
        DccControlledFileDO file = lifecycleFile(911L, "A/1",
                DccControlledFileStatusEnum.FINALIZATION_FAILED.getStatus());
        file.setProcessDefinitionKey(DccControlledFileProcessDefinitionKeys.REVISION);
        file.setProcessInstanceId("native-revision-911");
        file.setFinalizationError("盖章失败");
        when(controlledFileMapper.selectById(911L)).thenReturn(file);
        when(trainingMapper.selectListByControlledFileId(911L)).thenReturn(List.of());
        when(distributionMapper.selectListByControlledFileId(911L)).thenReturn(List.of());
        stubCompletedNativeDistribution("native-revision-911");

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 911L);

        assertTrue(Boolean.TRUE.equals(respVO.getDistributionCompleted()));
        assertEquals("盖章失败", respVO.getFinalizationError());
    }

    @Test
    void getControlledFile_nativeUploadFinalizationFailedBeforeDistributionDoesNotProjectDistributionFact() {
        stubReadMaster(708L, null, null);
        DccControlledFileDO file = lifecycleFile(912L, "A/1",
                DccControlledFileStatusEnum.FINALIZATION_FAILED.getStatus());
        file.setProcessDefinitionKey(DccControlledFileProcessDefinitionKeys.REVISION);
        file.setProcessInstanceId("native-revision-912");
        when(controlledFileMapper.selectById(912L)).thenReturn(file);
        when(trainingMapper.selectListByControlledFileId(912L)).thenReturn(List.of());
        when(distributionMapper.selectListByControlledFileId(912L)).thenReturn(List.of());
        HistoricActivityInstance distributionActivity = mock(HistoricActivityInstance.class);
        when(distributionActivity.getActivityId()).thenReturn("DISTRIBUTION");
        when(distributionActivity.getEndTime()).thenReturn(null);
        when(bpmTaskService.getActivityListByProcessInstanceId("native-revision-912"))
                .thenReturn(List.of(distributionActivity));

        DccControlledFileRespVO respVO = queryService.getControlledFile(99L, 912L);

        assertFalse(Boolean.TRUE.equals(respVO.getDistributionCompleted()));
    }

    private DccFileDirectoryDO directory(Long id, Long parentId, String name) {
        return directory(id, parentId, name, "DIR-" + id);
    }

    private static DeptRespDTO dept(Long id, String name) {
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(id);
        dept.setName(name);
        return dept;
    }

    private DccFileDirectoryDO directory(Long id, Long parentId, String name, String code) {
        return DccFileDirectoryDO.builder()
                .id(id)
                .parentId(parentId)
                .code(code)
                .name(name)
                .active(Boolean.TRUE)
                .sort(1)
                .build();
    }

    private DccControlledFilePageReqVO pageReq() {
        DccControlledFilePageReqVO reqVO = new DccControlledFilePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        return reqVO;
    }

    private void assertPageProjectionMatches(Long userId, DccControlledFilePageReqVO reqVO,
                                             DccControlledFileRespVO detail) {
        PageResult<DccControlledFileRespVO> page = queryService.getControlledFilePage(userId, reqVO);
        DccControlledFileRespVO pageRow = page.getList().stream()
                .filter(row -> detail.getId().equals(row.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(detail.getActionProjection(), pageRow.getActionProjection());
    }

    private void stubEmptyDetailRelations(Long controlledFileId) {
        lenient().when(routeSnapshotMapper.selectListByControlledFileId(controlledFileId)).thenReturn(List.of());
        lenient().when(distributionMapper.selectListByControlledFileId(controlledFileId)).thenReturn(List.of());
        lenient().when(trainingMapper.selectListByControlledFileId(controlledFileId)).thenReturn(List.of());
        lenient().when(signatureMapper.selectListByControlledFileId(controlledFileId)).thenReturn(List.of());
    }

    private void stubCompletedNativeDistribution(String processInstanceId) {
        HistoricActivityInstance distributionActivity = mock(HistoricActivityInstance.class);
        when(distributionActivity.getActivityId()).thenReturn("DISTRIBUTION");
        when(distributionActivity.getEndTime()).thenReturn(java.sql.Timestamp.valueOf("2026-09-29 10:15:00"));
        when(bpmTaskService.getActivityListByProcessInstanceId(processInstanceId))
                .thenReturn(List.of(distributionActivity));
    }

    private DccPreviewAccessResult previewAccessResult() {
        return new DccPreviewAccessResult(
                88001L,
                ACCESS_EVENT_CODE,
                99001L,
                WATERMARK_TRACE_CODE,
                VIEWER_TOKEN,
                VIEWER_TOKEN_ID,
                VIEWER_TOKEN_NONCE,
                LocalDateTime.of(2026, 5, 28, 3, 30),
                LocalDateTime.of(2026, 5, 28, 3, 45),
                "{\"traceCode\":\"" + WATERMARK_TRACE_CODE + "\"}");
    }

    private DccControlledFileAccessEventDO accessEvent(Long controlledFileId, String versionNo) {
        return DccControlledFileAccessEventDO.builder()
                .tenantId(31L)
                .id(88001L)
                .accessEventCode(ACCESS_EVENT_CODE)
                .controlledFileId(controlledFileId)
                .fileVersionNo(versionNo)
                .userId(99L)
                .accessType("PREVIEW")
                .purpose("CONTROLLED_PREVIEW")
                .result("SUCCESS")
                .build();
    }

    private DccControlledFileDO permissionFile(Long categoryId, Long... controlledFileIds) {
        return permissionFileInProject(300L, categoryId, controlledFileIds);
    }

    private DccControlledFileDO permissionFileInProject(Long projectId, Long categoryId, Long... controlledFileIds) {
        Set<Long> ids = Set.of(controlledFileIds);
        return argThat(file -> file != null && ids.contains(file.getId())
                && Objects.equals(31L, TenantContextHolder.getTenantId()) && !TenantContextHolder.isIgnore()
                && Objects.equals(31L, file.getTenantId()) && !Boolean.TRUE.equals(file.getDeleted())
                && Objects.equals(projectId, file.getDccProjectCodeId())
                && Objects.equals(categoryId, file.getCategoryId()));
    }

    private void stubFilePermission(Long categoryId, Long actorId, DccFileCategoryPermissionActionEnum action,
                                    boolean allowed, Long... controlledFileIds) {
        when(permissionSupport.hasFilePermission(permissionFile(categoryId, controlledFileIds), eq(actorId), eq(action)))
                .thenReturn(allowed);
    }

    private void grantFixtureEditor(DccControlledFileDO file, Long actorId) {
        assertEquals(31L, file.getTenantId());
        Long projectId = Objects.requireNonNull(file.getDccProjectCodeId());
        Long categoryId = Objects.requireNonNull(file.getCategoryId());
        Long fileId = Objects.requireNonNull(file.getId());
        when(permissionApi.hasAnyPermissions(actorId, "dcc:controlled-file:edit")).thenReturn(true);
        when(projectAccessService.hasProjectEditorOrOwner(actorId, projectId)).thenReturn(true);
        when(permissionSupport.hasFilePermission(permissionFileInProject(projectId, categoryId, fileId), eq(actorId),
                eq(DccFileCategoryPermissionActionEnum.UPLOAD))).thenReturn(true);
        when(permissionSupport.hasFilePermission(permissionFileInProject(projectId, categoryId, fileId), eq(actorId),
                eq(DccFileCategoryPermissionActionEnum.EDIT))).thenReturn(true);
    }

    private DccControlledFileDO lifecycleFile(Long id, String versionNo, String status) {
        DccControlledFileVersionPolicy.VersionNumber version = DccControlledFileVersionPolicy.defaultPolicy().parse(versionNo);
        DccControlledFileDO fixture = DccControlledFileDO.builder()
                .id(id)
                .tenantId(31L)
                .masterId(700L)
                .categoryId(10L)
                .directoryId(20L)
                .sourceFileId(100L)
                .originalFileId(100L)
                .fileName("SOP-001.docx")
                .sourceOriginalFileName("updated.docx")
                .sourceSha256("old-sha")
                .title("SOP-001")
                .fileNumber("SOP-001")
                .versionNo(versionNo)
                .revisionCode(version.majorIdentity())
                .iterationNo(version.iterationNo())
                .dccProjectCodeId(300L)
                .fileTypeTaxonomyId(66L)
                .processType(DccControlledFileProcessTypeEnum.CONTROLLED_FILE.getCode())
                .changeType("NEW")
                .needTraining(false)
                .requesterId(99L)
                .submitterId(99L)
                .status(status)
                .controlledTime("ACTIVE".equals(status) ? LocalDateTime.of(2026,10,1,10,0) : null)
                .activatedTime("ACTIVE".equals(status) ? LocalDateTime.of(2026,10,1,10,1) : null)
                .build();
        if("WORKING".equals(status)) preparedFixture.prepareRoot(fixture);
        else if(Set.of("ACTIVE","CONTROLLED_PENDING_EFFECTIVE","REJECTED","WITHDRAWN","PENDING_APPLICANT_REWORK").contains(status))
            preparedFixture.bindDeclaredProcess(fixture);
        return fixture;
    }

    private DccControlledFileWatermarkTraceDO watermarkTrace(Long controlledFileId, String versionNo) {
        return DccControlledFileWatermarkTraceDO.builder()
                .id(99001L)
                .traceCode(WATERMARK_TRACE_CODE)
                .accessEventId(88001L)
                .accessEventCode(ACCESS_EVENT_CODE)
                .controlledFileId(controlledFileId)
                .fileVersionNo(versionNo)
                .userId(99L)
                .build();
    }

    /** Explicit fixture identity, scoped to the calling scenario; never answers unknown Master IDs. */
    private void stubReadMaster(Long masterId, Long currentId, Long latestId) {
        var master = DccControlledFileMasterDO.builder().id(masterId).tenantId(31L).dccProjectCodeId(300L)
                .currentActiveControlledFileId(currentId).latestControlledFileId(latestId).build();
        when(controlledFileMasterMapper.selectById(masterId)).thenReturn(master);
    }

    private void stubActiveDownloadFile(Long controlledFileId, Long publishedFileId, String fileName) {
        when(controlledFileMapper.selectById(controlledFileId)).thenReturn(DccControlledFileDO.builder()
                .tenantId(31L).dccProjectCodeId(300L)
                .id(controlledFileId)
                .categoryId(10L)
                .directoryId(20L)
                .publishedFileId(publishedFileId)
                .fileNumber("SOP-" + controlledFileId)
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .build());
        stubFilePermission(10L, 99L, DccFileCategoryPermissionActionEnum.DOWNLOAD, true, controlledFileId);
        when(fileMapper.selectById(publishedFileId)).thenReturn(FileDO.builder()
                .id(publishedFileId)
                .configId(1L)
                .path("dcc/published/" + fileName)
                .name(fileName)
                .type("application/pdf")
                .build());
    }

    private void stubDownloadAccessEventInsert(Long accessEventId) {
        doAnswer(invocation -> {
            DccControlledFileAccessEventDO event = invocation.getArgument(0);
            event.setId(accessEventId);
            return 1;
        }).when(accessEventMapper).insert(any(DccControlledFileAccessEventDO.class));
    }

    private void stubDownloadRecordInsert(Long recordId) {
        doAnswer(invocation -> {
            DccControlledFileDownloadRecordDO record = invocation.getArgument(0);
            record.setId(recordId);
            return 1;
        }).when(downloadRecordMapper).insert(any(DccControlledFileDownloadRecordDO.class));
    }

    private UpdateWrapper assertFailureUpdateClearsReturnableEvidence(String failureCode) {
        ArgumentCaptor<UpdateWrapper> updateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(downloadRecordMapper, atLeastOnce()).update(isNull(), updateCaptor.capture());
        UpdateWrapper failureUpdate = updateCaptor.getValue();
        String sqlSet = failureUpdate.getSqlSet();
        assertTrue(sqlSet.contains("plain_sha256="), sqlSet);
        assertTrue(sqlSet.contains("returned_at="), sqlSet);
        var values = failureUpdate.getParamNameValuePairs().values();
        assertTrue(values.stream().filter(Objects::isNull).count() >= 2, values::toString);
        assertTrue(values.contains("FAILED"), values::toString);
        assertTrue(values.contains(failureCode), values::toString);
        return failureUpdate;
    }

    private DccRequestAuditContext auditContext(String requestId) {
        return new DccRequestAuditContext(SOURCE_IP, USER_AGENT, requestId);
    }

    private String sha256Hex(byte[] bytes) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte value : hash) {
                builder.append(String.format("%02x", value));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 digest is unavailable", ex);
        }
    }

    @Test void authorizedDetailUsesFormalProjectNameInsteadOfItsFrozenProductIdentity() {
        var file=lifecycleFile(900L,"A/1","ACTIVE");file.setProductName("真实产品名称");file.setProductCode("PRODUCT-ONLY");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var project=cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.builder()
                .id(300L).projectName("准确正式项目").projectCode("PROJECT-ONLY").status("DISABLE").build();
        project.setTenantId(31L);
        lenient().when(projectCodeMapper.selectById(300L)).thenReturn(project);
        var result=queryService.getControlledFile(99L,900L);
        assertEquals("准确正式项目",result.getProjectName());
        assertEquals("PROJECT-ONLY",result.getProjectCode());
        assertEquals("真实产品名称",result.getProductName());assertEquals("PRODUCT-ONLY",result.getProductCode());
        assertEquals(300L,result.getDccProjectCodeId());
        verify(controlledFileMapper,never()).updateById(any(DccControlledFileDO.class));
    }

    @Test void unboundHistoricalDetailDoesNotBorrowItsProductAsAProject() {
        var file=lifecycleFile(900L,"A/1","ACTIVE");file.setDccProjectCodeId(null);
        file.setProductName("旧产品事实");file.setProductCode("OLD-PRODUCT");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var result=queryService.getControlledFile(99L,900L);
        assertNull(result.getProjectName());assertNull(result.getProjectCode());assertNull(result.getDccProjectCodeId());
        assertEquals("旧产品事实",result.getProductName());assertEquals("OLD-PRODUCT",result.getProductCode());
        verify(projectCodeMapper,never()).selectById(anyLong());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"missing","foreignTenant","wrongId","deleted"})
    void boundDetailRejectsMissingOrForeignOfficialProjectWithoutAProductFallback(String problem) {
        var file=lifecycleFile(900L,"A/1","ACTIVE");file.setProductName("不可替代项目的产品");file.setProductCode("PRODUCT-ONLY");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(directoryAccessPermissionService.hasDirectoryManagementPermission(99L)).thenReturn(true);
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(directoryMapper.selectEnabledList()).thenReturn(List.of());
        var project=cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.builder()
                .id("wrongId".equals(problem)?301L:300L)
                .projectName("实际行").projectCode("ACTUAL-ROW").build();
        project.setTenantId("foreignTenant".equals(problem)?122L:31L);
        if("deleted".equals(problem)) project.setDeleted(true);
        when(projectCodeMapper.selectById(300L)).thenReturn("missing".equals(problem)?null:project);
        var failure=assertThrows(ServiceException.class,()->queryService.getControlledFile(99L,900L));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.PROJECT_CODE_NOT_EXISTS.getCode(),failure.getCode());
        verify(controlledFileMapper,never()).updateById(any(DccControlledFileDO.class));
    }

    private void assertNoForbiddenProperties(Class<?> responseType) throws IntrospectionException {
        Set<String> propertyNames = Arrays.stream(Introspector.getBeanInfo(responseType, Object.class).getPropertyDescriptors())
                .map(PropertyDescriptor::getName)
                .collect(Collectors.toSet());
        Set<String> exposedForbidden = ORDINARY_RESPONSE_FORBIDDEN_CAPABILITY_FIELDS.stream()
                .filter(propertyNames::contains)
                .collect(Collectors.toSet());
        assertTrue(exposedForbidden.isEmpty(),
                () -> responseType.getSimpleName() + " exposes forbidden file capability fields " + exposedForbidden);
    }

    /** A21 fixture: no selected attachment is an explicit read/ready empty list. */
    private static DccControlledFileCheckinReqVO a21ExplicitCheckinRequest() {
        var input = new DccControlledFileCheckinReqVO();
        input.setRemark("检入备注");
        input.setNeedTraining(false);
        input.setAttachmentUploadTickets(java.util.List.of());
        input.setSessionId(checkinSession("session-checkin"));
        return input;
    }

    private void a21StubExactCheckoutResult(DccControlledFileCheckinReqVO request, Long resultId, Long sourceId, String sourceHash) {
        lenient().doReturn(true).when(permissionSupport).hasFilePermission(permissionFile(10L,resultId),eq(99L),
                eq(DccFileCategoryPermissionActionEnum.UPLOAD));
        lenient().doReturn(true).when(permissionSupport).hasFilePermission(permissionFile(10L,resultId),eq(99L),
                eq(DccFileCategoryPermissionActionEnum.EDIT));
        var latest=checkoutMapper.selectLatestByBaseIterationId(31L,900L);
        if(latest!=null && "CHECKED_IN".equals(latest.getStatus()) && Long.valueOf(99L).equals(latest.getActorId())) { var saved=controlledFileMapper.selectById(resultId); if(saved!=null){saved.setSourceFileId(sourceId);saved.setSourceSha256(sourceHash);} }
        if (latest!=null && "CHECKED_IN".equals(latest.getStatus())) latest.setCheckinPayloadHash(a21ExpectedCheckinHash(request));
        if (cn.hutool.core.util.StrUtil.isNotBlank(request.getUploadTicket())) {
            String ticket=cn.hutool.core.util.StrUtil.trim(request.getUploadTicket());
            String name="UT-DRAWING".equals(ticket)?"current-drawing.dwg":"updated.docx";
            String type="UT-DRAWING".equals(ticket)?"application/acad":"application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            var bound=new DccUploadTicketBoundFile(ticket,101L,name,type,10L);
            lenient().when(uploadTicketService.resolveBoundFile(new DccUploadTicketResolveCommand(request.getUploadTicket(),99L,10L,request.getSessionId(),"SOURCE"),resultId)).thenReturn(bound);
            var formal=cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO.builder()
                    .uploadTicket(ticket).sessionId(request.getSessionId()).purpose("SOURCE").categoryId(10L).uploaderId(99L)
                    .storageFileId(101L).originalFileName(name).contentType(type).fileSize(10L).fileSha256(sourceHash)
                    .status("BOUND").cleanupStatus("BOUND").boundControlledFileId(resultId).build();formal.setTenantId(31L);formal.setCreateTime(LocalDateTime.of(2026,10,1,10,0));
            lenient().when(checkinTemporaryFileMapper.selectOne(org.mockito.ArgumentMatchers.<com.baomidou.mybatisplus.core.toolkit.support.SFunction<cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO,?>>any(),eq(ticket))).thenReturn(formal);
            lenient().when(sourceOwnershipService.inspectSource(101L)).thenReturn(new DccControlledFilePreparedSource(101L,101L,sourceHash,false));
            lenient().when(sourceOwnershipService.inspectSource(sourceId)).thenReturn(new DccControlledFilePreparedSource(sourceId,101L,sourceHash,false));
            lenient().when(sourceOwnershipMapper.selectByControlledFileId(31L,resultId)).thenReturn(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSourceOwnershipDO.builder()
                    .tenantId(31L).controlledFileId(resultId).sourceFileId(sourceId).originSourceFileId(101L).sourceSha256(sourceHash).build());
        }
        lenient().when(checkoutMapper.markCheckedIn(org.mockito.ArgumentMatchers.eq(31L), org.mockito.ArgumentMatchers.eq(1001L),
                org.mockito.ArgumentMatchers.eq(99L), org.mockito.ArgumentMatchers.eq(cn.hutool.core.util.StrUtil.trimToNull(request.getUploadTicket())),
                org.mockito.ArgumentMatchers.eq(resultId), org.mockito.ArgumentMatchers.eq(sourceId), org.mockito.ArgumentMatchers.eq(sourceHash),
                org.mockito.ArgumentMatchers.eq(a21ExpectedCheckinHash(request)))).thenReturn(1);
    }
    private static String a21ExpectedCheckinHash(DccControlledFileCheckinReqVO r) {
        var tickets = r.getAttachmentUploadTickets().stream().map(t -> (Object)java.util.Arrays.asList(t.getUploadTicket(),t.getSessionId())).toList();
        return cn.hutool.crypto.digest.DigestUtil.sha256Hex(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                "DCC_CHECKIN_PAYLOAD_V1",31L,99L,900L,r.getVersionChangeType(),r.getRevisionChangeType(),
                cn.hutool.core.util.StrUtil.trimToNull(r.getUploadTicket()),cn.hutool.core.util.StrUtil.trimToNull(r.getDrawingPdfUploadTicket()),
                cn.hutool.core.util.StrUtil.trimToNull(r.getSessionId()),cn.hutool.core.util.StrUtil.trim(r.getChangeDescription()),
                r.getRemark()==null?null:cn.hutool.core.util.StrUtil.trim(r.getRemark()),r.getNeedTraining(),tickets)));
    }
}
