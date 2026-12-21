package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_EXECUTION_STATE_BLOCKED;

class MesFrontlineExecutionStateGuardTest {
    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void activeExecutionDoesNotTreatErpCompletionAsSiteCompletion(int status) {
        var active = MesProcessPoolActiveOrderDO.builder().id(41L).activeStatus("ACTIVE")
                .businessStatus("ACTIVE").build();
        var work = MesProWorkOrderDO.builder().status(status).build();
        work.setTenantId(166L);
        assertTrue(MesFrontlineExecutionStateGuard.isOpenActiveOrder(active));
        assertTrue(MesFrontlineExecutionStateGuard.isExecutableWorkOrder(work, 166L));
        assertDoesNotThrow(() -> {
            MesFrontlineExecutionStateGuard.requireOpenActiveOrder(active);
            MesFrontlineExecutionStateGuard.requireExecutableWorkOrder(work, 166L);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"COMPLETED", "RELEASED", "CLOSED", "REMOVED", "VOIDED", "releaseDecision", "releasedAt", "missing"})
    void siteCompletionAndReleaseRemainBlocked(String state) {
        var active = MesProcessPoolActiveOrderDO.builder().activeStatus("ACTIVE")
                .businessStatus(state).build();
        if (state.equals("releaseDecision")) {
            active.setBusinessStatus("ACTIVE").setReleaseDecisionId(8L);
        }
        if (state.equals("releasedAt")) {
            active.setBusinessStatus("ACTIVE").setReleasedAt(java.time.LocalDateTime.now());
        }
        assertFalse(MesFrontlineExecutionStateGuard.isOpenActiveOrder(state.equals("missing") ? null : active));
        var error = assertThrows(ServiceException.class, () ->
                MesFrontlineExecutionStateGuard.requireOpenActiveOrder(state.equals("missing") ? null : active));
        assertEquals(PRO_FRONTLINE_EXECUTION_STATE_BLOCKED.getCode(), error.getCode());
        assertFalse(error.getMessage().contains("缺少必填字段"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "foreign", "draft", "canceled", "unknown", "frozen", "releaseDecision", "releasedAt", "nullStatus"})
    void erpCompletionNeverBypassesOtherWorkOrderRestrictions(String state) {
        var work = MesProWorkOrderDO.builder().status(2).build();
        work.setTenantId(state.equals("foreign") ? 2L : 166L);
        switch (state) {
            case "draft" -> work.setStatus(0);
            case "canceled" -> work.setStatus(3);
            case "unknown" -> work.setStatus(4);
            case "nullStatus" -> work.setStatus(null);
            case "frozen" -> work.setTemporaryFrozen(true);
            case "releaseDecision" -> work.setReleaseDecisionId(8L);
            case "releasedAt" -> work.setReleasedAt(java.time.LocalDateTime.now());
        }
        assertFalse(MesFrontlineExecutionStateGuard.isExecutableWorkOrder(state.equals("missing") ? null : work, 166L));
        var error = assertThrows(ServiceException.class, () -> MesFrontlineExecutionStateGuard
                .requireExecutableWorkOrder(state.equals("missing") ? null : work, 166L));
        assertEquals(PRO_FRONTLINE_EXECUTION_STATE_BLOCKED.getCode(), error.getCode());
    }
}
