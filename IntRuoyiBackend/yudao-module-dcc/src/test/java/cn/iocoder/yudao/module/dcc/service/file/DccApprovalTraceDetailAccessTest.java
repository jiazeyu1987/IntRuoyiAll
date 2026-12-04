package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.dcc.controller.admin.file.DccControlledFileController;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileApplicationEvidenceMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.service.directory.DccDirectoryAccessPermissionService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccApprovalTraceDetailAccessTest extends BaseMockitoUnitTest {
    @InjectMocks private DccControlledFileQueryServiceImpl query;
    @Mock private DccControlledFileMapper controlledFileMapper;
    @Mock private DccControlledFileApplicationEvidenceMapper applicationEvidenceMapper;
    @Mock private DccControlledFileDetailAuthorizationGuard detailAuthorizationGuard;
    @Mock private DccDirectoryAccessPermissionService directoryAccessPermissionService;

    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @ParameterizedTest
    @ValueSource(strings = {"WORKING", "REJECTED", "ACTIVE", "SUPERSEDED", "OBSOLETE"})
    void detailVisibleRecordsNeedNoBodyGrant(String status) {
        TenantContextHolder.setTenantId(31L);
        var file = DccControlledFileDO.builder().id(910L).tenantId(31L)
                .dccProjectCodeId(300L).status(status).versionNo("C/1").build();
        when(controlledFileMapper.selectById(910L)).thenReturn(file);
        when(detailAuthorizationGuard.isAllowed(99L, file, false, null)).thenReturn(true);
        when(applicationEvidenceMapper.selectApplicationRounds(31L, 300L, 910L)).thenReturn(List.of());

        assertTrue(query.listApplicationRounds(99L, 910L).isEmpty());
        verify(detailAuthorizationGuard, never()).requireBodyRead(any(), any(), any());
        verify(detailAuthorizationGuard, never()).requireApplicationHistoryRead(any(), any(), any());
    }

    @Test void retainedDetailGrantAlsoAuthorizesApplicationMetadata() {
        TenantContextHolder.setTenantId(31L);
        var file = DccControlledFileDO.builder().id(910L).tenantId(31L)
                .dccProjectCodeId(300L).status("SUPERSEDED").versionNo("C/1").build();
        when(controlledFileMapper.selectById(910L)).thenReturn(file);
        when(detailAuthorizationGuard.canReadRetainedVersion(99L, file, null)).thenReturn(true);
        when(applicationEvidenceMapper.selectApplicationRounds(31L, 300L, 910L)).thenReturn(List.of());
        assertTrue(query.listApplicationRounds(99L, 910L).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {31L, 32L})
    void deniedDetailOrForeignTenantCannotReadRoundsOrEvidence(long tenant) {
        TenantContextHolder.setTenantId(31L);
        var file = DccControlledFileDO.builder().id(910L).tenantId(tenant)
                .dccProjectCodeId(300L).status("WORKING").build();
        when(controlledFileMapper.selectById(910L)).thenReturn(file);
        assertThrows(ServiceException.class, () -> query.listApplicationRounds(99L, 910L));
        assertThrows(ServiceException.class, () -> query.getApplicationEvidence(99L, 910L, "UPLOAD", "round"));
        verifyNoInteractions(applicationEvidenceMapper);
    }

    @Test void explicitBodyContextDenialCannotRetryThroughDetailPermission() {
        TenantContextHolder.setTenantId(31L);
        var file = DccControlledFileDO.builder().id(910L).tenantId(31L)
                .dccProjectCodeId(300L).status("REJECTED").versionNo("A/1").build();
        when(controlledFileMapper.selectById(910L)).thenReturn(file);
        var context = new DccControlledFileBodyReadContext(DccControlledFileBodyReadContext.Intent.VERSION_HISTORY,
                "910", "A/1", null, null, null);
        doThrow(new ServiceException(1080000012, "denied")).when(detailAuthorizationGuard).requireBodyRead(99L, file, context);
        assertThrows(ServiceException.class, () -> query.listApplicationRounds(99L, 910L, context));
        assertThrows(ServiceException.class, () -> query.getApplicationEvidence(99L, 910L, "UPLOAD", "round", context));
        verifyNoInteractions(applicationEvidenceMapper);
        verify(detailAuthorizationGuard, never()).isAllowed(any(), any(), anyBoolean(), any());
    }

    @Test void traceEndpointsUseTheDetailEntryRequirement() throws Exception {
        var detail = DccControlledFileController.class.getMethod("readControlledFileDetail", Long.class, HttpServletRequest.class)
                .getAnnotation(PreAuthorize.class).value();
        assertEquals(detail, DccControlledFileController.class.getMethod("listApplicationRounds", Long.class, HttpServletRequest.class)
                .getAnnotation(PreAuthorize.class).value());
        assertEquals(detail, DccControlledFileController.class.getMethod("getApplicationEvidence", Long.class, String.class, String.class, HttpServletRequest.class)
                .getAnnotation(PreAuthorize.class).value());
    }
}
