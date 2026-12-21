package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesReleaseMaterialQuantityGuardTest {
    @Test void fourMaterialsAtTenEachAreTenProcessUnits() { assertDoesNotThrow(() -> check("10")); }
    @Test void oneMaterialOverTargetIsAdvisoryWhenOtherMaterialsAreAtTarget() {
        assertDoesNotThrow(() -> check("11"));
    }
    @Test void incompleteCurrentMaterialDetailsStillBlockRelease() {
        var failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> check("10", false));
        assertTrue(failure.getMessage().contains("PRODUCTION_OUTPUT_MATERIAL_COMPLETENESS"));
    }
    private void check(String firstQuantity) { check(firstQuantity, true); }
    private void check(String firstQuantity, boolean complete) {
        var allocationMapper = mock(MesProcessPoolReportAllocationMapper.class);
        var eventMapper = mock(MesProProcessPoolEventMapper.class);
        var service = new MesTeamLeaderActiveOrderReleaseGenerationService(null,null,null,null,null,null,
                allocationMapper,null,null,null,null,null,null,null);
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        ReflectionTestUtils.setField(service,"productionEventMapper",eventMapper);
        var order = MesProcessPoolActiveOrderDO.builder().id(1L).workOrderId(2L).routeId(3L).build();
        var process = MesProcessPoolActiveOrderProcessSnapshotDO.builder().routeProcessId(4L).processId(5L)
                .erpFixedQuantitySnapshot(BigDecimal.TEN).productionQuantityFactorSnapshot(BigDecimal.ONE)
                .plannedQuantitySnapshot(BigDecimal.TEN).productionConfigSnapshotJson("""
                        {"outputMaterialIds":[101,102,103,104],"outputMaterialQuantityFactors":{"101":1,"102":1,"103":1,"104":1}}
                        """).build();
        var allocations = new java.util.ArrayList<MesProcessPoolReportAllocationDO>();
        var events = new java.util.ArrayList<MesProProcessPoolEventDO>();
        for (long i=1; i<=4; i++) {
            BigDecimal qty = new BigDecimal(i==1 ? firstQuantity : "10");
            allocations.add(MesProcessPoolReportAllocationDO.builder().id(200+i).activeOrderId(1L).workOrderId(2L)
                    .routeProcessId(4L).processId(5L).eventId(300+i).allocatedQuantity(qty).build());
            // 当前报工提交整组物料，每笔只有一个规格为正；不得把缺行当成实报的零。
            var details = new java.util.ArrayList<java.util.Map<String, Object>>();
            for (long j = 1; j <= 4; j++) {
                if (complete || i == j) details.add(java.util.Map.of("materialId", 100 + j,
                        "outputQuantity", i == j ? qty : BigDecimal.ZERO));
            }
            events.add(MesProProcessPoolEventDO.builder().id(300+i).workOrderId(2L).routeId(3L).routeProcessId(4L)
                    .processId(5L).eventType("PRODUCTION_SUBMIT").reportOutputQuantity(qty)
                    .rawPayload(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                            java.util.Map.of("materialDetails", details))).build());
        }
        when(allocationMapper.selectListByActiveOrderIds(List.of(1L))).thenReturn(allocations);
        when(eventMapper.selectProductionSubmitsByIdsForUpdate(List.of(301L,302L,303L,304L))).thenReturn(events);
        ReflectionTestUtils.invokeMethod(service,"requireValidProductionAllocations",order,List.of(process));
    }
}
