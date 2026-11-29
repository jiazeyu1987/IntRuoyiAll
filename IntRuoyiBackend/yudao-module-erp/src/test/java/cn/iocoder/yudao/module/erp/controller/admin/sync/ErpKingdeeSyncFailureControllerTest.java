package cn.iocoder.yudao.module.erp.controller.admin.sync;

import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncFailurePageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncRunDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncFailureMapper;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeSyncRunRecoveryService;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpKingdeeSyncFailureControllerTest {
    @Test void rejectsRunOutsideCurrentTenantBeforeReadingFailures() {
        var controller = new ErpKingdeeSyncController();
        var recovery = mock(ErpKingdeeSyncRunRecoveryService.class);
        var mapper = mock(ErpKingdeeSyncFailureMapper.class);
        ReflectionTestUtils.setField(controller, "runRecoveryService", recovery);
        ReflectionTestUtils.setField(controller, "failureMapper", mapper);
        var req = new ErpKingdeeSyncFailurePageReqVO();
        req.setRunId(123L);
        assertThrows(RuntimeException.class, () -> controller.getFailurePage(req));
        verify(recovery).getRun(123L);
        verifyNoInteractions(mapper);
    }
    @Test void returnsFailuresForVerifiedRun() {
        var controller = new ErpKingdeeSyncController();
        var recovery = mock(ErpKingdeeSyncRunRecoveryService.class);
        var mapper = mock(ErpKingdeeSyncFailureMapper.class);
        ReflectionTestUtils.setField(controller, "runRecoveryService", recovery);
        ReflectionTestUtils.setField(controller, "failureMapper", mapper);
        var req = new ErpKingdeeSyncFailurePageReqVO();
        req.setRunId(123L);
        when(recovery.getRun(123L)).thenReturn(new ErpKingdeeSyncRunDO());
        when(mapper.selectPage(req)).thenReturn(PageResult.empty());
        assertEquals(0L, controller.getFailurePage(req).getData().getTotal());
        verify(mapper).selectPage(req);
    }
    @Test void requiresExistingQueryPermission() throws Exception {
        var method = ErpKingdeeSyncController.class.getMethod("getFailurePage", ErpKingdeeSyncFailurePageReqVO.class);
        assertEquals("@ss.hasPermission('erp:kingdee-sync:query')", method.getAnnotation(PreAuthorize.class).value());
    }
}
