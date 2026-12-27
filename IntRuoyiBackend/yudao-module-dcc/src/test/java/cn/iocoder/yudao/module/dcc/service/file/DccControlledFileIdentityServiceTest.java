package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.dcc.controller.admin.file.DccControlledFileIdentityController;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileIdentityUpdateReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMasterMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileNameClaimMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccSourceNameReservationMapper;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignmentaudit.DccProjectCodeMetadataChangeAuditService;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignmentaudit.DccProjectCodeMetadataChangeCommand;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.security.access.prepost.PreAuthorize;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccControlledFileIdentityServiceTest extends BaseMockitoUnitTest {
    @Mock private PermissionApi permissionApi;
    @Mock private DccControlledFileMapper files;
    @Mock private DccControlledFileQueryService queryService;
    @Mock private DccControlledFileMasterMapper masters;
    @Mock private DccControlledFileNameClaimMapper claims;
    @Mock private DccSourceNameReservationMapper reservations;
    @Mock private DccControlledFilePendingActionGuard pendingActionGuard;
    @Mock private DccProjectCodeMetadataChangeAuditService audit;
    @Spy private DccControlledFileVersionPolicy versionPolicy = DccControlledFileVersionPolicy.defaultPolicy();
    @InjectMocks private DccControlledFileIdentityService service;

    private final DccControlledFileDO current = DccControlledFileDO.builder()
            .id(10L).masterId(20L).tenantId(1L).dccProjectCodeId(30L).fileTypeTaxonomyId(40L)
            .fileName("INT/PD/4.2.4 文件控制程序.pdf").title("原有标题").fileNumber("Int-PD")
            .versionNo("B/4").revisionCode("B").iterationNo(4).status("ACTIVE")
            .sourceFileId(51L).sourceOriginalFileName("原件.pdf").sourceSha256("original-hash").build();
    private final DccControlledFileMasterDO master = DccControlledFileMasterDO.builder()
            .id(20L).tenantId(1L).categoryId(6L).directoryId(7L).dccProjectCodeId(30L).fileTypeTaxonomyLeafId(40L)
            .fileName(current.getFileName()).fileNumber("Int-PD").normalizedFileNumber("Int-PD")
            .currentActiveControlledFileId(10L).build();
    private final DccControlledFileIdentityUpdateReqVO request = new DccControlledFileIdentityUpdateReqVO();

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        request.setExpectedFileName(current.getFileName());
        request.setExpectedFileNumber(current.getFileNumber());
        request.setExpectedVersionNo(current.getVersionNo());
        request.setFileName(current.getFileName());
        request.setFileNumber(current.getFileNumber());
        request.setVersionNo(current.getVersionNo());
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void controllerAndServiceBothRequireTheDocumentControlRole() throws NoSuchMethodException {
        var method = DccControlledFileIdentityController.class.getMethod("updateIdentity", Long.class,
                DccControlledFileIdentityUpdateReqVO.class);
        assertEquals("@ss.hasRole('doc_control')", method.getAnnotation(PreAuthorize.class).value());
        assertRejected(CONTROLLED_FILE_METADATA_UPDATE_NOT_ALLOWED);
        verify(permissionApi).hasAnyRoles(99L, "doc_control");
        verifyNoInteractions(files, masters);
    }

    @Test
    void rejectsCrossTenantIdentityBeforeLockingTheMaster() {
        when(permissionApi.hasAnyRoles(99L, "doc_control")).thenReturn(true);
        current.setTenantId(2L);
        when(files.selectById(10L)).thenReturn(current);
        assertRejected(CONTROLLED_FILE_NOT_EXISTS);
        verifyNoInteractions(masters, queryService);
    }

    @Test
    void aFixedReferenceAloneCannotAuthorizeSourceChanges() {
        lockFile(false);
        request.setVersionNo("B/5");
        assertRejected(CONTROLLED_FILE_ACCESS_DENIED);
    }

    @Test
    void rejectsAnOldVersionEvenWhenItsStatusStillSaysActive() {
        lockFile(true);
        master.setCurrentActiveControlledFileId(11L);
        assertRejected(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID);
    }

    @Test
    void rejectsNonEffectiveFiles() {
        lockFile(true);
        current.setStatus("CONTROLLED_PENDING_EFFECTIVE");
        assertRejected(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID);
    }

    @Test
    void rejectsConcurrentEditsUsingTheLockedValues() {
        lockFile(true);
        request.setExpectedFileNumber("旧编号");
        request.setVersionNo("B/5");
        assertTrue(assertRejected(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID).getMessage().contains("刷新"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "V1", "I/2", "A/10", "B/4-1", "AAAAAAAAA/1", "a/1", "B/4"})
    void rejectsInvalidWorkingDuplicateOrUnchangedVersion(String version) {
        lockFile(true);
        request.setVersionNo(version);
        assertRejected(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID);
        verifyNoInteractions(claims, reservations);
    }

    @Test
    void importedVersionCorrectionUpdatesTheOriginalNameKey() {
        lockFile(true);
        current.setImportSource(DccControlledFileHistoricalImportService.SOURCE);
        master.setImportVariant(DccControlledImportIdentity.variant("B/4", "原件.pdf"));
        request.setVersionNo(" m ∕ 3 ");
        when(masters.updateById(any(DccControlledFileMasterDO.class))).thenReturn(1);
        when(files.updateById(any(DccControlledFileDO.class))).thenReturn(1);
        save();
        var change = org.mockito.ArgumentCaptor.forClass(DccControlledFileMasterDO.class);
        verify(masters).updateById(change.capture());
        assertEquals(DccControlledImportIdentity.variant("M/3", "原件.pdf"), change.getValue().getImportVariant());
    }

    @Test
    void onlyVersionChangesKeepOriginalNumberTitleAndStorage() {
        lockFile(true);
        request.setVersionNo(" m/3 ");
        when(files.updateById(any(DccControlledFileDO.class))).thenReturn(1);
        save();

        var changes = capturedChanges();
        assertEquals("M/3", changes.getVersionNo());
        assertEquals("M", changes.getRevisionCode());
        assertEquals(3, changes.getIterationNo());
        assertNull(changes.getTitle());
        assertNull(changes.getFileName());
        assertNull(changes.getFileNumber());
        verify(masters, never()).updateById(any(DccControlledFileMasterDO.class));
        verifyNoInteractions(claims);
        var command = capturedAudit();
        assertEquals("B/4", command.beforeFile().getVersionNo());
        assertEquals("M/3", command.afterFile().getVersionNo());
        assertEquals("Int-PD", command.afterFile().getFileNumber());
        assertEquals("原有标题", command.afterFile().getTitle());
        assertEquals("原件.pdf", command.afterFile().getSourceOriginalFileName());
    }

    @Test
    void renamesDisplayOnlyWithoutRevalidatingOrRewritingHistoricalVersion() {
        lockFile(true);
        request.setFileName("INT/PD/4.2.4 修订.pdf");
        current.setVersionNo("1.0");
        request.setVersionNo("1.0");
        request.setExpectedVersionNo("1.0");
        when(masters.updateById(any(DccControlledFileMasterDO.class))).thenReturn(1);
        when(files.updateById(any(DccControlledFileDO.class))).thenReturn(1);
        save();
        var changes = capturedChanges();
        assertEquals(request.getFileName(), changes.getFileName());
        assertNull(changes.getVersionNo());
        assertNull(changes.getFileNumber());
        assertEquals("1.0", capturedAudit().afterFile().getVersionNo());
        verify(reservations, never()).countAffectedLegacyEvidence(anyLong(), anyLong(), anyLong(), anyBoolean());
    }

    @Test
    void savesAllThreeFieldsAndRecordsTheOriginalAndNewValues() {
        lockFile(true);
        request.setFileName(" 文件控制程序.pdf ");
        request.setFileNumber(" int-pd/4.2.4 ");
        request.setVersionNo("B/5");
        when(claims.updateActiveNumber(1L, 20L, 30L, 40L, bytes("Int-PD"), "INT-PD/4.2.4", "99")).thenReturn(1);
        when(masters.updateById(any(DccControlledFileMasterDO.class))).thenReturn(1);
        when(files.updateById(any(DccControlledFileDO.class))).thenReturn(1);
        save();

        verify(pendingActionGuard).assertNoPendingBusinessAction(current);
        var updatedMaster = ArgumentCaptor.forClass(DccControlledFileMasterDO.class);
        verify(masters).updateById(updatedMaster.capture());
        assertEquals(20L, updatedMaster.getValue().getId());
        assertEquals("文件控制程序.pdf", updatedMaster.getValue().getFileName());
        assertEquals("INT-PD/4.2.4", updatedMaster.getValue().getNormalizedFileNumber());
        assertEquals("INT-PD/4.2.4", updatedMaster.getValue().getFileNumber());
        var changes = capturedChanges();
        assertEquals("文件控制程序.pdf", changes.getTitle());
        assertEquals(changes.getFileName(), changes.getTitle());
        assertEquals("INT-PD/4.2.4", changes.getFileNumber());
        assertEquals("B/5", changes.getVersionNo());
        var command = capturedAudit();
        assertEquals(99L, command.operatorUserId());
        assertEquals(30L, command.authorization().projectCodeId());
        assertEquals("Int-PD", command.beforeFile().getFileNumber());
        assertEquals("INT-PD/4.2.4", command.afterFile().getFileNumber());
        assertEquals("B/5", command.afterFile().getVersionNo());
        assertEquals("文件控制程序.pdf", command.afterFile().getFileName());
        assertEquals("原件.pdf", command.afterFile().getSourceOriginalFileName());
        assertEquals("original-hash", command.afterFile().getSourceSha256());
    }

    @Test
    void rejectsConflictingNameOrNumberAndRetainedNumbers() {
        lockFile(true);
        var other = DccControlledFileMasterDO.builder().id(21L).build();
        request.setFileName("重名.pdf");
        when(masters.selectByCategoryIdAndDirectoryIdAndFileName(6L, 7L, "重名.pdf")).thenReturn(other);
        assertRejected(CONTROLLED_FILE_NAME_EXISTS);
        request.setFileName(current.getFileName());
        request.setFileNumber("ABC");
        when(masters.selectByNewLogicalIdentity(1L, 30L, 40L, "ABC")).thenReturn(other);
        assertRejected(CONTROLLED_FILE_FILE_NUMBER_CONFLICT);
        request.setFileNumber("DEF");
        when(claims.lockRetainedNumberOwners(1L, bytes("DEF"), 20L)).thenReturn(List.of(21L));
        assertRejected(CONTROLLED_FILE_RETAINED_NUMBER_EXISTS);
    }

    @Test
    void missingNumberReservationCannotProducePartialSuccess() {
        lockFile(true);
        request.setFileNumber("NEW-001");
        assertTrue(assertRejected(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID).getMessage().contains("保留记录"));
        verify(claims).updateActiveNumber(1L, 20L, 30L, 40L, bytes("Int-PD"), "NEW-001", "99");
    }

    @Test
    void protectsVersionBoundBySealedLegacyEvidence() {
        lockFile(true);
        request.setVersionNo("C/2");
        when(reservations.countAffectedLegacyEvidence(1L, 20L, 10L, false)).thenReturn(1L);
        assertTrue(assertRejected(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID).getMessage().contains("历史原件"));
    }

    @Test
    void rejectsPendingBusinessActionBeforeChangingAnyIdentifiers() {
        lockFile(true);
        request.setFileNumber("NEW-001");
        doThrow(new ServiceException(CONTROLLED_FILE_ACTION_LOCKED)).when(pendingActionGuard)
                .assertNoPendingBusinessAction(current);
        assertRejected(CONTROLLED_FILE_ACTION_LOCKED);
        verifyNoInteractions(claims, reservations);
    }

    private void lockFile(boolean visible) {
        when(permissionApi.hasAnyRoles(99L, "doc_control")).thenReturn(true);
        when(files.selectById(10L)).thenReturn(current);
        when(masters.selectByIdAndTenantForUpdate(1L, 20L)).thenReturn(master);
        var history = DccControlledFileDO.builder().id(9L).tenantId(1L).masterId(20L)
                .versionNo("A/1").status("SUPERSEDED").build();
        when(files.selectListByMasterIdForUpdate(20L)).thenReturn(List.of(history, current));
        when(queryService.canViewSourceFileName(99L, current)).thenReturn(visible);
    }

    private void save() {
        service.updateIdentity(99L, 10L, request);
    }

    private ServiceException assertRejected(ErrorCode expected) {
        ServiceException failure = assertThrows(ServiceException.class, this::save);
        assertEquals(expected.getCode(), failure.getCode());
        verify(files, never()).updateById(any(DccControlledFileDO.class));
        verify(masters, never()).updateById(any(DccControlledFileMasterDO.class));
        verifyNoInteractions(audit);
        return failure;
    }

    private DccControlledFileDO capturedChanges() {
        var capture = ArgumentCaptor.forClass(DccControlledFileDO.class);
        verify(files).updateById(capture.capture());
        var changes = capture.getValue();
        assertEquals(10L, changes.getId());
        assertNull(changes.getSourceFileId());
        assertNull(changes.getSourceOriginalFileName());
        assertNull(changes.getStatus());
        return changes;
    }

    private DccProjectCodeMetadataChangeCommand capturedAudit() {
        var capture = ArgumentCaptor.forClass(DccProjectCodeMetadataChangeCommand.class);
        verify(audit).recordMetadataChange(capture.capture());
        return capture.getValue();
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
