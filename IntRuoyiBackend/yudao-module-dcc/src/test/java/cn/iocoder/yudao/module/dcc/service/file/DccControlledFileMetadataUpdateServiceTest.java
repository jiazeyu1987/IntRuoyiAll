package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileMetadataUpdateReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccCategoryDirectoryBindingDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.directory.DccFileDirectoryDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccCategoryDirectoryBindingMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.directory.DccFileDirectoryMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMasterMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileStatusEnum;
import cn.iocoder.yudao.module.dcc.service.category.DccFileTypeTaxonomyAdminService;
import cn.iocoder.yudao.module.dcc.service.category.DccFileTypeTaxonomyPath;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignment.DccProjectCodeAssignmentAuthorization;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignment.DccProjectCodeAssignmentService;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignmentaudit.DccProjectCodeMetadataChangeAuditService;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignmentaudit.DccProjectCodeMetadataChangeCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_FILE_NUMBER_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_METADATA_UPDATE_NOT_ALLOWED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SUBMIT_REQUIRED_METADATA_MISSING;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SUBMIT_DIRECTORY_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.PROJECT_CODE_ASSIGNMENT_TARGET_PROJECT_MISMATCH;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.PROJECT_CODE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DccControlledFileMetadataUpdateServiceTest extends BaseMockitoUnitTest {

    @Mock
    private DccFileCategoryMapper categoryMapper;
    @Mock
    private DccCategoryDirectoryBindingMapper categoryDirectoryBindingMapper;
    @Mock
    private DccFileDirectoryMapper directoryMapper;
    @Mock
    private DccControlledFileMapper controlledFileMapper;
    @Mock
    private DccControlledFileMasterMapper controlledFileMasterMapper;
    @Mock
    private DccProjectCodeMapper projectCodeMapper;
    @Mock
    private cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccApprovedProductIdentityMapper approvedProductIdentityMapper;
    @Mock
    private cn.iocoder.yudao.module.mdm.api.product.MdmProductApi mdmProductApi;
    @Mock
    private DccControlledFileEditPermissionSupport editPermissions;
    @Mock
    private cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectFilePlacementMapper placementMapper;
    @Mock
    private DccFileTypeTaxonomyAdminService fileTypeTaxonomyAdminService;
    @Mock
    private DccProjectCodeAssignmentService projectCodeAssignmentService;
    @Mock
    private DccProjectCodeMetadataChangeAuditService metadataChangeAuditService;
    @Mock
    private DccControlledFilePendingActionGuard pendingActionGuard;

    @InjectMocks
    private DccControlledFileMetadataUpdateServiceImpl metadataUpdateService;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(1L);
        org.mockito.Mockito.lenient().when(approvedProductIdentityMapper.selectApprovedProduct(any(),any())).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(controlledFileMapper.update(isNull(),any())).thenReturn(1);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void updateMetadataUsesTheSameApprovedProductInsteadOfProjectCodeAndName() {
        var file=activeFile();mockProject();mockTargetCategoryAndDirectory();mockMasterIdentityUpdateSuccess();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(approvedProductIdentityMapper.selectApprovedProduct(1L,3000L)).thenReturn(List.of(
                new cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccApprovedProductIdentityMapper.ApprovedProduct(
                        3000L,401L,402L,403L,"BUSINESS-PRODUCT-LONG-CODE","批准产品名称","BUSINESS-PRODUCT-LONG-CODE","批准产品名称")));
        when(approvedProductIdentityMapper.countDeclaredProductEvidence(1L,3000L)).thenReturn(2L);
        metadataUpdateService.updateMetadata(99L,900L,updateReq());
        var changed=ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).updateById(changed.capture());
        assertEquals("BUSINESS-PRODUCT-LONG-CODE",changed.getValue().getProductCode());
        assertEquals("批准产品名称",changed.getValue().getProductName());
        assertEquals("DCC_CATALOG",changed.getValue().getProductSource());
        assertEquals(401L,changed.getValue().getProductCatalogId());
        assertNull(changed.getValue().getProductMasterId());
    }

    @Test
    void updateMetadata_docControlUpdatesFieldsMaintainsMasterAndDoesNotTouchWorkflow() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        DccControlledFileDO file = activeFile();
        doAnswer(invocation -> {
            DccControlledFileDO update = invocation.getArgument(0);
            assertNull(update.getVersionNo(), "Ordinary metadata edits must not write back a stale version");
            return 1;
        }).when(controlledFileMapper).updateById(any(DccControlledFileDO.class));
        mockProject();
        mockTargetCategoryAndDirectory();
        mockMasterIdentityUpdateSuccess();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));

        metadataUpdateService.updateMetadata(99L, 900L, reqVO);

        verify(controlledFileMasterMapper).updateMetadataIdentity(
                eq(700L), eq(11L), eq(31L), eq("NEW-SOP"), eq("DOC-NEW"),
                eq(3000L), isNull(), eq("DOC-NEW"), eq(900L), eq("99"));

        ArgumentCaptor<DccControlledFileDO> fileCaptor = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).updateById(fileCaptor.capture());
        assertEquals(900L, fileCaptor.getValue().getId());
        assertEquals(700L, fileCaptor.getValue().getMasterId());
        assertEquals(11L, fileCaptor.getValue().getCategoryId());
        assertEquals(31L, fileCaptor.getValue().getDirectoryId());
        assertEquals("NEW-SOP", fileCaptor.getValue().getFileName());
        assertEquals("NEW-SOP", fileCaptor.getValue().getTitle());
        assertEquals("DOC-NEW", fileCaptor.getValue().getFileNumber());
        assertNull(fileCaptor.getValue().getProductMasterId());
        assertNull(fileCaptor.getValue().getProductCode());
        assertNull(fileCaptor.getValue().getProductName());
        assertEquals(3000L, fileCaptor.getValue().getDccProjectCodeId());
        assertEquals(Boolean.TRUE, fileCaptor.getValue().getNeedTraining());
        assertEquals("体系文件", fileCaptor.getValue().getFileTypeLevel1());
        assertEquals("技术文件", fileCaptor.getValue().getFileTypeLevel2());
        assertEquals("设计开发", fileCaptor.getValue().getFileTypeLevel3());
        assertEquals("验证资料", fileCaptor.getValue().getFileTypeLevel4());
        assertEquals("归档件", fileCaptor.getValue().getFileTypeLevel5());
        assertEquals(null, fileCaptor.getValue().getStatus());
        assertEquals(null, fileCaptor.getValue().getProcessInstanceId());
        var command = ArgumentCaptor.forClass(DccProjectCodeMetadataChangeCommand.class);
        verify(metadataChangeAuditService).recordMetadataChange(command.capture());
        assertEquals(file.getVersionNo(), command.getValue().afterFile().getVersionNo());
    }

    @Test
    void updateMetadata_identityChangeSyncsMasterLogicalKey() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setFileTypeTaxonomyId(8801L);
        DccControlledFileDO file = activeFile();
        mockProject();
        mockTargetCategoryAndDirectory();
        mockMasterIdentityUpdateSuccess();
        when(fileTypeTaxonomyAdminService.resolveActivePath(8801L)).thenReturn(new DccFileTypeTaxonomyPath(
                8801L, "技术文档", "设计和开发策划阶段", "项目策划书", "草案", "归档件"));
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));

        metadataUpdateService.updateMetadata(99L, 900L, reqVO);

        verify(controlledFileMasterMapper).selectByNewLogicalIdentity(1L, 3000L, 8801L, "DOC-NEW");
        verify(controlledFileMasterMapper).updateMetadataIdentity(
                eq(700L), eq(11L), eq(31L), eq("NEW-SOP"), eq("DOC-NEW"),
                eq(3000L), eq(8801L), eq("DOC-NEW"), eq(900L), eq("99"));
    }

    @Test
    void updateMetadata_conflictingLogicalIdentityFailsBeforeWriting() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setFileTypeTaxonomyId(8801L);
        DccControlledFileDO file = activeFile();
        mockProject();
        mockTargetCategoryAndDirectory();
        when(fileTypeTaxonomyAdminService.resolveActivePath(8801L)).thenReturn(new DccFileTypeTaxonomyPath(
                8801L, "技术文档", "设计和开发策划阶段", "项目策划书", "草案", "归档件"));
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        when(controlledFileMasterMapper.selectByNewLogicalIdentity(1L, 3000L, 8801L, "DOC-NEW"))
                .thenReturn(DccControlledFileMasterDO.builder()
                        .id(800L)
                        .dccProjectCodeId(3000L)
                        .fileTypeTaxonomyLeafId(8801L)
                        .normalizedFileNumber("DOC-NEW")
                        .currentActiveControlledFileId(901L)
                        .build());

        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, reqVO),
                CONTROLLED_FILE_FILE_NUMBER_CONFLICT);

        verify(controlledFileMasterMapper, never()).updateMetadataIdentity(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
    }

    @Test
    void updateMetadata_withConfiguredFileTypeTaxonomyWritesResolvedFiveLevelPath() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setFileTypeTaxonomyId(8801L);
        reqVO.setFileTypeLevel1("手工一级");
        reqVO.setFileTypeLevel2("手工二级");
        reqVO.setFileTypeLevel3("手工三级");
        reqVO.setFileTypeLevel4("手工四级");
        reqVO.setFileTypeLevel5("手工五级");
        DccControlledFileDO file = activeFile();
        mockProject();
        mockTargetCategoryAndDirectory();
        mockMasterIdentityUpdateSuccess();
        when(fileTypeTaxonomyAdminService.resolveActivePath(8801L)).thenReturn(new DccFileTypeTaxonomyPath(
                8801L, "技术文档", "设计和开发策划阶段", "项目策划书", "草案", "归档件"));
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));

        metadataUpdateService.updateMetadata(99L, 900L, reqVO);

        ArgumentCaptor<DccControlledFileDO> fileCaptor = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).updateById(fileCaptor.capture());
        assertEquals(8801L, fileCaptor.getValue().getFileTypeTaxonomyId());
        assertEquals("技术文档", fileCaptor.getValue().getFileTypeLevel1());
        assertEquals("设计和开发策划阶段", fileCaptor.getValue().getFileTypeLevel2());
        assertEquals("项目策划书", fileCaptor.getValue().getFileTypeLevel3());
        assertEquals("草案", fileCaptor.getValue().getFileTypeLevel4());
        assertEquals("归档件", fileCaptor.getValue().getFileTypeLevel5());
    }

    @Test
    void updateMetadata_assignedUserUpdatesAssignedFileAndWritesAudit() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setAssignmentId(9100L);
        reqVO.setChangeReason("修正 AI 分类和产品参数");
        DccControlledFileDO file = activeFile();
        when(projectCodeAssignmentService.assertMetadataUpdateAllowed(123L, 900L, 9100L))
                .thenReturn(DccProjectCodeAssignmentAuthorization.assignedUser(9100L, 3000L));
        when(projectCodeMapper.selectById(3000L)).thenReturn(
                cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.builder()
                        .id(3000L)
                        .projectName("按压式Y型连接器")
                        .projectCode("YCKPR")
                        .status("ENABLE")
                        .build());
        projectCodeMapper.selectById(3000L).setTenantId(1L);
        mockTargetCategoryAndDirectory();
        mockMasterIdentityUpdateSuccess();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));

        metadataUpdateService.updateMetadata(123L, 900L, reqVO);

        verify(projectCodeAssignmentService).assertMetadataUpdateAllowed(123L, 900L, 9100L);
        verify(controlledFileMapper).updateById(any(DccControlledFileDO.class));
        verify(metadataChangeAuditService).recordMetadataChange(any());
    }

    @Test
    void updateMetadata_assignedUserCannotChangeOutsideAssignmentTargetProject() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setAssignmentId(9100L);
        reqVO.setDccProjectCodeId(3001L);
        when(projectCodeAssignmentService.assertMetadataUpdateAllowed(123L, 900L, 9100L))
                .thenReturn(DccProjectCodeAssignmentAuthorization.assignedUser(9100L, 3000L));
        when(projectCodeMapper.selectById(3001L)).thenReturn(
                cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.builder()
                        .id(3001L)
                        .projectName("其他项目")
                        .projectCode("OTHER")
                        .status("ENABLE")
                        .build());
        projectCodeMapper.selectById(3001L).setTenantId(1L);

        assertServiceException(() -> metadataUpdateService.updateMetadata(123L, 900L, reqVO),
                PROJECT_CODE_ASSIGNMENT_TARGET_PROJECT_MISMATCH);

        verify(controlledFileMapper, never()).selectById(900L);
        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
        verify(metadataChangeAuditService, never()).recordMetadataChange(any());
    }

    @Test
    void updateMetadata_pendingObsoleteActionFailsBeforeWritingMetadata() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        DccControlledFileDO file = activeFile();
        mockProject();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        doThrow(new IllegalStateException("controlled file is locked by active form action"))
                .when(pendingActionGuard).assertNoPendingBusinessAction(file);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> metadataUpdateService.updateMetadata(99L, 900L, reqVO));

        verify(pendingActionGuard).assertNoPendingBusinessAction(file);
        verify(controlledFileMasterMapper, never()).selectById(700L);
        verify(controlledFileMasterMapper, never()).updateMetadataIdentity(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
        verify(metadataChangeAuditService, never()).recordMetadataChange(any());
    }

    @Test
    void updateMetadata_invalidProjectCodeFailsBeforeUpdatingFile() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        when(projectCodeMapper.selectById(3000L)).thenReturn(null);

        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, reqVO),
                PROJECT_CODE_NOT_EXISTS);

        verify(controlledFileMapper, never()).selectById(900L);
        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
    }

    @Test
    void updateMetadata_requiresDccProjectCodeProductNumber() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setProductMasterId(null);
        reqVO.setProductName(null);
        reqVO.setProductCode(null);
        reqVO.setDccProjectCodeId(null);

        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, reqVO),
                CONTROLLED_FILE_SUBMIT_REQUIRED_METADATA_MISSING);

        verify(controlledFileMapper, never()).selectById(900L);
        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
    }

    @Test
    void updateMetadata_allowsBlankFileNumber() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setFileNumber("   ");
        DccControlledFileDO file = activeFile();
        mockProject();
        mockTargetCategoryAndDirectory();
        mockMasterIdentityUpdateSuccess();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));

        metadataUpdateService.updateMetadata(99L, 900L, reqVO);

        verify(controlledFileMasterMapper).updateMetadataIdentity(
                eq(700L), eq(11L), eq(31L), eq("NEW-SOP"), eq(""),
                eq(3000L), isNull(), isNull(), eq(900L), eq("99"));

        ArgumentCaptor<DccControlledFileDO> fileCaptor = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).updateById(fileCaptor.capture());
        assertEquals("", fileCaptor.getValue().getFileNumber());
    }

    @Test
    void updateMetadata_pendingApprovalFileFailsFastWithoutUpdatingMasterOrFile() {
        DccControlledFileDO file = activeFile();
        file.setStatus(DccControlledFileStatusEnum.PENDING_MATRIX_REVIEW.getStatus());
        mockProject();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);

        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, updateReq()),
                CONTROLLED_FILE_METADATA_UPDATE_NOT_ALLOWED);

        verify(controlledFileMasterMapper, never()).updateMetadataIdentity(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
        verify(metadataChangeAuditService, never()).recordMetadataChange(any());
    }

    @Test
    void updateMetadata_terminalWithdrawnFileFailsFastWithoutUpdatingMasterOrFile() {
        DccControlledFileDO file = activeFile();
        file.setStatus(DccControlledFileStatusEnum.WITHDRAWN.getStatus());
        mockProject();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);

        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, updateReq()),
                CONTROLLED_FILE_METADATA_UPDATE_NOT_ALLOWED);

        verify(controlledFileMasterMapper, never()).updateMetadataIdentity(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
        verify(metadataChangeAuditService, never()).recordMetadataChange(any());
    }

    @Test
    void updateMetadata_missingTargetEditGrantFailsBeforeReadingFile() {
        mockProject();
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED))
                .when(editPermissions).assertEditableProjectCategory(99L, 3000L, 11L);
        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, updateReq()),
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED);
        verify(controlledFileMapper, never()).selectById(900L);
    }

    @Test
    void updateMetadata_missingOriginalTypeEditGrantFailsBeforeWriting() {
        mockProject(); var file=activeFile();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        org.mockito.Mockito.doNothing().when(editPermissions).assertEditableProjectCategory(99L, 3000L, 11L);
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED))
                .when(editPermissions).assertEditableProjectCategory(99L, 3000L, 10L);
        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, updateReq()),
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED);
        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
    }

    @Test
    void registeredPlacementAllowsNameAndNumberEditAndPreservesOmittedDirectory() {
        mockProject(); var file=activeFile(); var req=updateReq();
        req.setCategoryId(10L); req.setDirectoryId(null);
        when(categoryMapper.selectById(10L)).thenReturn(DccFileCategoryDO.builder().id(10L).active(true).build());
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(file));
        mockPlacement(); mockMasterIdentityUpdateSuccess();
        metadataUpdateService.updateMetadata(99L,900L,req);
        verify(controlledFileMasterMapper).updateMetadataIdentity(eq(700L),eq(10L),eq(21L),eq("NEW-SOP"),eq("DOC-NEW"),
                eq(3000L),isNull(),eq("DOC-NEW"),eq(900L),eq("99"));
        verify(categoryDirectoryBindingMapper,never()).selectActiveByCategoryId(any());
        verify(editPermissions,org.mockito.Mockito.times(2)).assertEditableProjectCategory(99L,3000L,10L);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"project","category","taxonomy","directory"})
    void registeredPlacementRejectsIdentityMigrationBeforeWriting(String changed) {
        mockProject(); var file=activeFile(); var req=updateReq();
        req.setCategoryId(10L); req.setDirectoryId(21L);
        switch(changed) {
            case "project" -> file.setDccProjectCodeId(2999L);
            case "category" -> req.setCategoryId(11L);
            case "taxonomy" -> file.setFileTypeTaxonomyId(66L);
            case "directory" -> req.setDirectoryId(22L);
        }
        when(categoryMapper.selectById(req.getCategoryId())).thenReturn(DccFileCategoryDO.builder().id(req.getCategoryId()).active(true).build());
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        mockPlacement();
        assertServiceException(() -> metadataUpdateService.updateMetadata(99L,900L,req),CONTROLLED_FILE_METADATA_UPDATE_NOT_ALLOWED);
        verify(controlledFileMapper,never()).updateById(any(DccControlledFileDO.class));
        verify(metadataChangeAuditService,never()).recordMetadataChange(any());
    }

    private void mockPlacement() {
        var placement=new cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectFilePlacementDO();
        placement.setTenantId(1L); placement.setProjectCodeId(3000L); placement.setControlledFileId(900L);
        placement.setProjectFolderId(400L); placement.setStorageDirectoryId(21L);
        when(placementMapper.findFile(900L)).thenReturn(placement);
    }

    @Test
    void updateMetadata_productCodeMustKeepExistingFourteenAlnumRule() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        mockProject();
        reqVO.setProductMasterId(5000L);
        reqVO.setProductCode("client-value-is-ignored");
        reqVO.setProductName("client-name-is-ignored");
        mockTargetCategoryAndDirectory();
        mockMasterIdentityUpdateSuccess();
        when(controlledFileMapper.selectById(900L)).thenReturn(activeFile());
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(activeFile()));

        metadataUpdateService.updateMetadata(99L, 900L, reqVO);

        ArgumentCaptor<DccControlledFileDO> fileCaptor = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).updateById(fileCaptor.capture());
        assertNull(fileCaptor.getValue().getProductMasterId());
        assertNull(fileCaptor.getValue().getProductCode());
        assertNull(fileCaptor.getValue().getProductName());
    }

    @Test
    void updateMetadata_directoryMustStayInsideCategoryBindingScope() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setDirectoryId(99L);
        mockProject();
        when(controlledFileMapper.selectById(900L)).thenReturn(activeFile());
        when(categoryMapper.selectById(11L)).thenReturn(DccFileCategoryDO.builder().id(11L).active(Boolean.TRUE).build());
        when(categoryDirectoryBindingMapper.selectActiveByCategoryId(11L)).thenReturn(
                DccCategoryDirectoryBindingDO.builder().id(1L).categoryId(11L).directoryId(30L).active(Boolean.TRUE).build());
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(30L, null),
                directory(31L, 30L),
                directory(99L, null)));

        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, reqVO),
                CONTROLLED_FILE_SUBMIT_DIRECTORY_INVALID);

        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
    }

    @Test
    void updateMetadata_unboundCategoryUsesUnclassifiedDirectory() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        reqVO.setDirectoryId(null);
        mockProject();
        when(controlledFileMapper.selectById(900L)).thenReturn(activeFile());
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(activeFile()));
        when(categoryMapper.selectById(11L)).thenReturn(DccFileCategoryDO.builder().id(11L).active(Boolean.TRUE).build());
        when(categoryDirectoryBindingMapper.selectActiveByCategoryId(11L)).thenReturn(null);
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(unclassifiedDirectory(910000L)));
        mockMasterIdentityUpdateSuccess();

        metadataUpdateService.updateMetadata(99L, 900L, reqVO);

        verify(controlledFileMasterMapper).updateMetadataIdentity(
                eq(700L), eq(11L), eq(910000L), eq("NEW-SOP"), eq("DOC-NEW"),
                eq(3000L), isNull(), eq("DOC-NEW"), eq(900L), eq("99"));

        ArgumentCaptor<DccControlledFileDO> fileCaptor = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(controlledFileMapper).updateById(fileCaptor.capture());
        assertEquals(910000L, fileCaptor.getValue().getDirectoryId());
        verify(controlledFileMasterMapper).selectByCategoryIdAndDirectoryIdAndFileName(11L, 910000L, "NEW-SOP");
    }

    @Test
    void updateMetadata_conflictingTargetMasterFailsInsteadOfMergingChains() {
        DccControlledFileMetadataUpdateReqVO reqVO = updateReq();
        mockProject();
        mockTargetCategoryAndDirectory();
        when(controlledFileMapper.selectById(900L)).thenReturn(activeFile());
        when(controlledFileMasterMapper.selectById(700L)).thenReturn(oldMaster());
        when(controlledFileMapper.selectListByMasterId(700L)).thenReturn(List.of(activeFile()));
        when(controlledFileMasterMapper.selectByCategoryIdAndDirectoryIdAndFileName(11L, 31L, "NEW-SOP")).thenReturn(
                DccControlledFileMasterDO.builder()
                        .id(800L)
                        .categoryId(11L)
                        .directoryId(31L)
                        .fileName("NEW-SOP")
                        .fileNumber("OTHER-NUMBER")
                        .currentActiveControlledFileId(901L)
                        .build());

        assertServiceException(() -> metadataUpdateService.updateMetadata(99L, 900L, reqVO),
                CONTROLLED_FILE_FILE_NUMBER_CONFLICT);

        verify(controlledFileMapper, never()).updateById(any(DccControlledFileDO.class));
    }

    private void mockProject() {
        when(projectCodeMapper.selectById(3000L)).thenReturn(
                cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO.builder()
                        .id(3000L)
                        .projectName("按压式Y型连接器")
                        .projectCode("YCKPR")
                        .status("ENABLE")
                        .build());
        projectCodeMapper.selectById(3000L).setTenantId(1L);
    }

    private void mockTargetCategoryAndDirectory() {
        when(categoryMapper.selectById(11L)).thenReturn(DccFileCategoryDO.builder().id(11L).active(Boolean.TRUE).build());
        when(categoryDirectoryBindingMapper.selectActiveByCategoryId(11L)).thenReturn(
                DccCategoryDirectoryBindingDO.builder().id(1L).categoryId(11L).directoryId(30L).active(Boolean.TRUE).build());
        when(directoryMapper.selectEnabledList()).thenReturn(List.of(
                directory(30L, null),
                directory(31L, 30L)));
    }

    private void mockMasterIdentityUpdateSuccess() {
        when(controlledFileMasterMapper.updateMetadataIdentity(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1);
    }

    private DccControlledFileDO activeFile() {
        return DccControlledFileDO.builder()
                .id(900L)
                .tenantId(1L).dccProjectCodeId(3000L)
                .masterId(700L)
                .categoryId(10L)
                .directoryId(21L)
                .fileName("OLD-SOP")
                .title("OLD-SOP")
                .fileNumber("DOC-OLD")
                .productCode("PRD20260525001")
                .versionNo("1.0")
                .status(DccControlledFileStatusEnum.ACTIVE.getStatus())
                .processInstanceId("proc-1")
                .processDefinitionKey(DccControlledFileWorkflowServiceImpl.BPM_PROCESS_DEFINITION_KEY)
                .build();
    }

    private DccControlledFileMasterDO oldMaster() {
        return DccControlledFileMasterDO.builder()
                .id(700L)
                .categoryId(10L)
                .directoryId(21L)
                .fileName("OLD-SOP")
                .fileNumber("DOC-OLD")
                .currentActiveControlledFileId(900L)
                .build();
    }

    private DccControlledFileMetadataUpdateReqVO updateReq() {
        DccControlledFileMetadataUpdateReqVO reqVO = new DccControlledFileMetadataUpdateReqVO();
        reqVO.setProductMasterId(5000L);
        reqVO.setProductName("离心泵");
        reqVO.setFileName("NEW-SOP");
        reqVO.setProductCode("PRD20260604001");
        reqVO.setFileNumber("DOC-NEW");
        reqVO.setCategoryId(11L);
        reqVO.setDirectoryId(31L);
        reqVO.setDccProjectCodeId(3000L);
        reqVO.setNeedTraining(Boolean.TRUE);
        reqVO.setFileTypeLevel1(" 体系文件 ");
        reqVO.setFileTypeLevel2("技术文件");
        reqVO.setFileTypeLevel3("设计开发");
        reqVO.setFileTypeLevel4("验证资料");
        reqVO.setFileTypeLevel5("归档件");
        return reqVO;
    }

    private DccFileDirectoryDO directory(Long id, Long parentId) {
        return DccFileDirectoryDO.builder()
                .id(id)
                .parentId(parentId)
                .code("DIR-" + id)
                .name("目录-" + id)
                .active(Boolean.TRUE)
                .sort(1)
                .build();
    }

    private DccFileDirectoryDO unclassifiedDirectory(Long id) {
        return DccFileDirectoryDO.builder()
                .id(id)
                .parentId(null)
                .code(DccUploadDirectoryResolver.UNCLASSIFIED_UPLOAD_DIRECTORY_CODE)
                .name("未分类")
                .active(Boolean.TRUE)
                .sort(99)
                .build();
    }
}
