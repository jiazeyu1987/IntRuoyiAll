package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlineActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlineActiveOrderProcessRespVO;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineActiveOrderCandidate;
import cn.iocoder.yudao.module.mes.service.pro.processpool.summary.ActiveOrderSummaryReader;
import cn.iocoder.yudao.module.mes.service.pro.processpool.summary.ActiveOrderListPayload;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineActiveOrderProcess;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineActiveOrderProcessService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlinePqcContextService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDeviceAccountContextService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesFrontlineActiveOrderControllerTest {

    @Test
    void unboundProjectIsExplicitNullEvenWhenOtherNullFieldsAreOmitted() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL);
        var json = mapper.readTree(mapper.writeValueAsString(new MesFrontlineActiveOrderRespVO()));
        org.junit.jupiter.api.Assertions.assertTrue(json.has("dccProjectCode"));
        org.junit.jupiter.api.Assertions.assertTrue(json.get("dccProjectCode").isNull());
    }

    @Mock
    private MesFrontlinePqcContextService pqcContextService;
    @Mock
    private MesFrontlineDeviceAccountContextService contextService;
    @Mock
    private ActiveOrderSummaryReader summaries;
    @Mock
    private MesFrontlineActiveOrderProcessService activeOrderProcessService;

    @InjectMocks
    private MesFrontlineDeviceAccountController controller;

    @Test
    void pqcProgressOnlyReadsVisibleOrderAndProjectsProductionFields() {
        var process = new MesFrontlineActiveOrderProcess(48L, 2001L, 501L, "R", "路线",
                980645L, 3001L, "P", "精洗", 10, 4001L, "WS", "工位", BigDecimal.ONE, BigDecimal.TEN);
        when(activeOrderProcessService.listPqcProductionProgress(48L)).thenReturn(List.of(process));
        var order = org.mockito.Mockito.inOrder(summaries, activeOrderProcessService);
        var progress = controller.getPqcProductionProgress(48L).getData().get(0);
        order.verify(summaries).requirePqcVisible(48L);
        order.verify(activeOrderProcessService).listPqcProductionProgress(48L);
        assertEquals("精洗", progress.processName());
        assertEquals(BigDecimal.TEN, progress.targetQuantity());
        assertEquals(BigDecimal.ZERO, progress.submittedQuantity());
        assertEquals(BigDecimal.ZERO, progress.totalLossQuantity());
    }

    @Test
    void getPqcActiveOrders_mapsFormalProductNameAndProductionQuantity() {
        when(summaries.pqc()).thenReturn(List.of(ActiveOrderListPayload.pqc(new MesFrontlineActiveOrderCandidate(
                5001L, 1001L, "WO-PQC-001", "PQC 活跃订单", 3001L, "ITEM-PQC", "PQC 产品",
                "20 mL", "PQC-BATCH-001", new BigDecimal("125.500"), 2001L, 2101L, "ROUTE-PQC", "PQC 产品路线",
                LocalDateTime.of(2026, 8, 1, 9, 0), new BigDecimal("37.5"), false, null)).setDccProjectCode("ID-001")));

        CommonResult<List<MesFrontlineActiveOrderRespVO>> response = controller.getPqcActiveOrders();

        MesFrontlineActiveOrderRespVO activeOrder = response.getData().get(0);
        assertEquals(5001L, activeOrder.getActiveOrderId());
        assertEquals(new BigDecimal("37.5"), activeOrder.getInspectionProgressPercent());
        assertEquals("ID-001", activeOrder.getDccProjectCode());
        assertEquals("PQC 产品", activeOrder.getProductName());
        assertEquals("20 mL", activeOrder.getProductSpecification());
        assertEquals("PQC-BATCH-001", activeOrder.getBatchCode());
        assertEquals(new BigDecimal("125.500"), activeOrder.getQuantity());
        assertEquals(2101L, activeOrder.getRouteVersionId());
        assertEquals(false, activeOrder.getReadBlocked());
        assertNull(activeOrder.getReadBlockReason());
    }

    @Test
    void getPqcActiveOrders_preservesBlockedOrderIdentityAndReason() {
        when(summaries.pqc()).thenReturn(List.of(ActiveOrderListPayload.pqc(new MesFrontlineActiveOrderCandidate(
                5001L, 1001L, "WO-PQC-001", "PQC 活跃订单", 3001L, "ITEM-PQC", "PQC 产品",
                null, "PQC-BATCH-001", new BigDecimal("125.500"), 2001L, 2101L, "ROUTE-PQC", "PQC 产品路线",
                LocalDateTime.of(2026, 8, 1, 9, 0), null, true, "订单缺少检验规程来源快照"))));
        MesFrontlineActiveOrderRespVO order = controller.getPqcActiveOrders().getData().get(0);
        assertEquals(5001L, order.getActiveOrderId());
        assertEquals(true, order.getReadBlocked());
        assertNull(order.getProductSpecification());
        assertEquals("订单缺少检验规程来源快照", order.getReadBlockReason());
    }

    @Test
    void getProductionActiveOrders_returnsOnlyResponsibleLeaderOrders() {
        when(contextService.resolveResponsibleLeaderUserId(null)).thenReturn(7001L);
        when(summaries.production(7001L)).thenReturn(List.of(ActiveOrderListPayload.production(
                new MesTeamLeaderActiveOrderRow()
                        .setId(5001L)
                        .setWorkOrderId(1001L)
                        .setWorkOrderCode("WO-PROD-001")
                        .setBatchCode("PROD-BATCH-001")
                        .setProductId(3001L)
                        .setProductName("生产产品")
                        .setProductionProgressPercent(new BigDecimal("62.5"))
                        .setProductCode("ITEM-PROD")
                        .setErpFixedQuantitySnapshot(new BigDecimal("100"))
                        .setQuantity(new BigDecimal("120"))
                        .setRouteId(2001L)
                        .setRouteVersionId(2101L)
                        .setRouteVersionNo("V14")
                        .setRouteName("生产路线")
                        .setBusinessStatus("ACTIVE")
                        .setJoinedAt(LocalDateTime.of(2026, 8, 12, 9, 0))).setDccProjectCode("ID-002")));

        CommonResult<List<MesFrontlineActiveOrderRespVO>> response = controller.getProductionActiveOrders();

        assertEquals(5001L, response.getData().get(0).getActiveOrderId());
        assertEquals(new BigDecimal("62.5"), response.getData().get(0).getProductionProgressPercent());
        assertEquals("ID-002", response.getData().get(0).getDccProjectCode());
        assertEquals("WO-PROD-001", response.getData().get(0).getWorkOrderCode());
        assertEquals("PROD-BATCH-001", response.getData().get(0).getBatchCode());
        assertEquals(3001L, response.getData().get(0).getProductId());
        assertEquals(new BigDecimal("100"), response.getData().get(0).getQuantity());
        assertEquals(2101L, response.getData().get(0).getRouteVersionId());
        assertEquals("V14", response.getData().get(0).getRouteVersionNo());
    }

    @Test
    void getProductionActiveOrders_returnsRowsVisibleInSummary() {
        when(contextService.resolveResponsibleLeaderUserId(null)).thenReturn(7001L);
        when(summaries.production(7001L)).thenReturn(List.of(
                ActiveOrderListPayload.production(new MesTeamLeaderActiveOrderRow()
                        .setId(5002L)
                        .setWorkOrderId(1002L)
                        .setWorkOrderCode("WO-ACTIVE-001")
                        .setProductId(3002L)
                        .setProductName("可填写产品")
                        .setQuantity(new BigDecimal("80"))
                        .setRouteId(2002L)
                        .setRouteVersionId(2102L)
                        .setBusinessStatus("ACTIVE"))));

        CommonResult<List<MesFrontlineActiveOrderRespVO>> response = controller.getProductionActiveOrders();

        assertEquals(1, response.getData().size());
        assertEquals(5002L, response.getData().get(0).getActiveOrderId());
        assertEquals("WO-ACTIVE-001", response.getData().get(0).getWorkOrderCode());
    }

    @Test
    void getProductionActiveOrderProcesses_returnsFrozenProcessSnapshot() {
        when(contextService.resolveResponsibleLeaderUserId(null)).thenReturn(7001L);
        when(activeOrderProcessService.listProcesses(7001L, 48L)).thenReturn(List.of(
                new MesFrontlineActiveOrderProcess(48L, 2001L, 501L, "R-OLD", "旧版路线",
                        980645L, 3001L, "P-OLD", "旧版精洗", 10, 4001L, "WS-OLD", "旧版工位",
                        new BigDecimal("1.500000"), new BigDecimal("150.000000"),
                        new BigDecimal("45.000000"), new BigDecimal("3"), Boolean.FALSE, java.util.Map.of(9001L, new BigDecimal("45.000000")),
                        java.util.Map.of(9001L, BigDecimal.TEN), BigDecimal.TEN, true, 980645L)));

        CommonResult<List<MesFrontlineActiveOrderProcessRespVO>> response =
                controller.getProductionActiveOrderProcesses(48L);

        MesFrontlineActiveOrderProcessRespVO process = response.getData().get(0);
        assertEquals(48L, process.getActiveOrderId());
        assertEquals(new BigDecimal("3"), process.getTotalLossQuantity());
        assertEquals(501L, process.getRouteVersionId());
        assertEquals(980645L, process.getRouteProcessId());
        assertEquals(new BigDecimal("1.500000"), process.getLossCoefficient());
        assertEquals(new BigDecimal("150.000000"), process.getTargetQuantity());
        assertEquals(new BigDecimal("45.000000"), process.getSubmittedQuantity());
        assertEquals(new BigDecimal("45.000000"), process.getOutputSubmittedQuantities().get(9001L));
        assertEquals(BigDecimal.TEN, process.getLastOutputQuantities().get(9001L));
        assertEquals(BigDecimal.TEN, process.getLastSubmittedQuantity());
        assertEquals(true, process.isReportAnyOutput());
        assertEquals(4001L, process.getWorkstationId());
    }

    @Test
    void getProductionProcessSop_returnsOrderLockedVersionBinding() {
        when(contextService.resolveResponsibleLeaderUserId(null)).thenReturn(7001L);
        when(activeOrderProcessService.getFrozenSopFileUrl(7001L, 48L, 2001L, 980645L, 3001L))
                .thenReturn("https://files.example.test/sop/frozen-v1.pdf");

        var result = controller.getProductionProcessSop(48L, 2001L, 980645L, 3001L).getData();

        assertEquals(3001L, result.getProcessId());
        assertEquals("https://files.example.test/sop/frozen-v1.pdf", result.getFileUrl());
    }

    @Test
    void getProductionProcessSop_returnsExplicitlyUnboundFrozenSop() {
        when(contextService.resolveResponsibleLeaderUserId(null)).thenReturn(7001L);
        when(activeOrderProcessService.getFrozenSopFileUrl(7001L, 48L, 2001L, 980645L, 3001L))
                .thenReturn(null);

        var result = controller.getProductionProcessSop(48L, 2001L, 980645L, 3001L).getData();

        assertEquals(3001L, result.getProcessId());
        assertNull(result.getFileUrl());
    }

    @Test
    void getProductionProcessSop_propagatesFrozenSnapshotFailures() {
        when(contextService.resolveResponsibleLeaderUserId(null)).thenReturn(7001L);
        var failure = new IllegalArgumentException("冻结工序缺少 SOP 文件绑定字段");
        when(activeOrderProcessService.getFrozenSopFileUrl(7001L, 48L, 2001L, 980645L, 3001L))
                .thenThrow(failure);

        org.junit.jupiter.api.Assertions.assertSame(failure, assertThrows(IllegalArgumentException.class,
                () -> controller.getProductionProcessSop(48L, 2001L, 980645L, 3001L)));
    }
}
