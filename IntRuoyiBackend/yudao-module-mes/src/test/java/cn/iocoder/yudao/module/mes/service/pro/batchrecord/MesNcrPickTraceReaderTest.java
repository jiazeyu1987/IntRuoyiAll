package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.MesProEdhrNonconformanceReviewController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesNcrPickTraceReaderTest {
    private static final String WORK = "881MO085766", BILL = "881SOUT00252219", SPRING = "A001.02.034.201";
    @Mock SecurityFrameworkService security;
    @Mock MesProcessPoolActiveOrderPickListBindingMapper bindings;
    @Mock MesProcessPoolActiveOrderPickListBindingItemMapper bindingItems;
    @Mock ErpKingdeeProductionPickListMapper headers;
    @Mock ErpKingdeeProductionPickListItemMapper items;
    @InjectMocks MesNcrPickTraceReader reader;
    final MesProcessPoolActiveOrderDO order = new MesProcessPoolActiveOrderDO().setId(409L).setWorkOrderId(201L);
    final MesTeamLeaderActiveOrderDetail detail = new MesTeamLeaderActiveOrderDetail()
            .setActiveOrderId(409L).setWorkOrderId(201L).setWorkOrderCode(WORK);

    @BeforeEach void init() {
        TenantContextHolder.setTenantId(1L);
        order.setTenantId(1L);
        order.setDeleted(true);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    private ErpKingdeeProductionPickListDO header(long id, String bill) {
        var value = ErpKingdeeProductionPickListDO.builder().id(id).sourceFid("F" + id).sourceFormId("PRD_PickMtrl")
                .sourceBillNo(bill).documentStatus("C").build();
        value.setTenantId(1L);
        return value;
    }
    private ErpKingdeeProductionPickListItemDO row(ErpKingdeeProductionPickListDO bill, long id, String lot) {
        var value = ErpKingdeeProductionPickListItemDO.builder().id(id).productionOrderNo(WORK)
                .productionPickListId(bill.getId()).sourceFormId(bill.getSourceFormId()).sourceFid(bill.getSourceFid())
                .sourceEntryId("E" + id).sourceLineKey(bill.getSourceFid() + "|E" + id).sourceBillNo(bill.getSourceBillNo())
                .materialNumber(SPRING).materialName("弹簧").lotNumber(lot).actualQuantity(new BigDecimal("3019")).build();
        value.setTenantId(1L);
        return value;
    }
    private void allowErp() { when(security.hasPermission("erp:production-pick-list:query")).thenReturn(true); }

    @Test void voidedReviewKeepsEachBillAndMaterialSeparateWithoutWritingFormalUsage() {
        allowErp();
        var a = header(10, BILL);
        var b = header(11, "OTHER-BILL");
        var other = row(a, 3, "OTHER-MATERIAL");
        other.setMaterialNumber(SPRING + "0");
        when(items.selectListByProductionOrderNo(WORK)).thenReturn(List.of(row(a, 1, "YG250901"),
                row(b, 2, "OTHER-LOT"), other, row(b, 4, "SECOND-LOT")));
        when(headers.selectBatchIds(Set.of(10L, 11L))).thenReturn(List.of(b, a));
        var result = reader.read(order, WORK, detail);
        assertEquals("ERP_CURRENT", result.source());
        assertTrue(result.note().contains("不是评审时的快照"));
        assertEquals(List.of(BILL + "/" + SPRING + "/YG250901", "OTHER-BILL/" + SPRING + "/OTHER-LOT",
                        BILL + "/" + SPRING + "0/OTHER-MATERIAL", "OTHER-BILL/" + SPRING + "/SECOND-LOT"),
                result.lines().stream().map(l -> l.billNo() + "/" + l.materialCode() + "/" + l.lotNumber()).toList());
        assertEquals(new BigDecimal("3019"), result.lines().get(0).actualQuantity());
        assertTrue(detail.getInputMaterialUsages().isEmpty());
        assertTrue(detail.getProcesses().isEmpty());
        verifyNoMoreInteractions(items, headers);
    }

    @Test void mismatchOrDuplicateCannotEnterReview() {
        allowErp();
        var a = header(10, BILL);
        var line = row(a, 1, "X");
        when(items.selectListByProductionOrderNo(WORK)).thenReturn(List.of(line));
        line.setProductionOrderNo(WORK + "1");
        assertThrows(ServiceException.class, () -> reader.read(order, WORK, detail));
        line.setProductionOrderNo(WORK);
        line.setTenantId(2L);
        assertThrows(ServiceException.class, () -> reader.read(order, WORK, detail));
        verifyNoInteractions(headers);
        line.setTenantId(1L);
        when(headers.selectBatchIds(Set.of(10L))).thenReturn(List.of(a));
        a.setTenantId(2L);
        assertThrows(ServiceException.class, () -> reader.read(order, WORK, detail));
        a.setTenantId(1L);
        line.setSourceBillNo("OTHER");
        assertThrows(ServiceException.class, () -> reader.read(order, WORK, detail));
        line.setSourceBillNo(BILL);
        when(items.selectListByProductionOrderNo(WORK)).thenReturn(List.of(line, line));
        assertThrows(ServiceException.class, () -> reader.read(order, WORK, detail));
    }

    @Test void missingOrUnapprovedSourcesGiveSpecificReasons() {
        allowErp();
        assertTrue(reader.read(order, WORK, detail).note().contains("未查到工单 " + WORK));
        var a = header(10, BILL);
        var b = header(11, "DRAFT");
        b.setDocumentStatus("A");
        var zero = row(a, 4, "NOT-ISSUED");
        zero.setActualQuantity(BigDecimal.ZERO);
        when(items.selectListByProductionOrderNo(WORK)).thenReturn(List.of(row(a, 1, " "), row(b, 2, "NOT-APPROVED"),
                row(header(12, "MISSING"), 3, "NO-HEADER"), zero));
        when(headers.selectBatchIds(Set.of(10L, 11L, 12L))).thenReturn(List.of(a, b));
        var result = reader.read(order, WORK, detail);
        assertTrue(result.note().contains("DRAFT 未审核"));
        assertTrue(result.note().contains("缺少表头"));
        assertEquals(List.of("明细未记录批号", "实发数量不大于零"), result.lines().stream().map(l -> l.missingReason()).toList());
        assertTrue(result.lines().stream().allMatch(l -> l.lotNumber() == null));
    }

    @Test void unauthorizedOrChangedOrderNumberNeverQueriesErp() {
        assertTrue(reader.read(order, WORK, detail).note().contains("无权"));
        assertTrue(reader.read(order, "OLD", detail).note().contains("工单号缺失或与当前工单不符"));
        detail.setActiveOrderId(410L);
        assertThrows(ServiceException.class, () -> reader.read(order, WORK, detail));
        verifyNoInteractions(headers, items);
    }

    @Test void manualSelectionCannotBorrowErpBatches() {
        var selection = new OrderPickSelection(1, "MANUAL", 100L, "MES-100", null, null, 20L,
                java.time.LocalDateTime.of(2026, 12, 1, 8, 0), WORK, List.of(
                new OrderPickSelection.Line(1L, 1L, SPRING, "弹簧", null, "件", "MANUAL", BigDecimal.ONE)));
        order.setPickSelectionJson(JsonUtils.toJsonString(selection));
        assertEquals("MANUAL", reader.read(order, WORK, detail).source());
        verifyNoInteractions(headers, items, security);
    }

    @Test void completedEvenWithEmptySnapshotNeverBorrowsCurrentSource() {
        detail.setCompletionPickSnapshotPresent(true);
        assertTrue(reader.read(order, WORK, detail).note().contains("完工快照没有冻结领料明细"));
        detail.setInputMaterialUsages(List.of(new MesTeamLeaderActiveOrderDetail.InputMaterialDetail()
                .setMaterialCode(SPRING).setBatchCodes(List.of("OLD"))));
        assertEquals("COMPLETION", reader.read(order, WORK, detail).source());
        assertEquals(List.of("OLD"), detail.getInputMaterialUsages().get(0).getBatchCodes());
        verifyNoInteractions(bindings, bindingItems, headers, items, security);
    }

    @Test void bindingWithoutBackfillUsesOnlyThisCyclesFrozenItems() {
        var binding = MesProcessPoolActiveOrderPickListBindingDO.builder().id(51L).activeOrderId(409L).workOrderId(201L)
                .pickListId(10L).sourceBillNo(BILL).bindingStatus("BOUND").sourceSnapshotHash("frozen").build();
        binding.setTenantId(1L);
        var item = MesProcessPoolActiveOrderPickListBindingItemDO.builder().id(1L).bindingId(51L).pickListItemId(9L)
                .itemSnapshotHash("line").productionOrderNo(WORK).materialNumber(SPRING).lotNumber("OLD")
                .actualQuantity(BigDecimal.ONE).build();
        item.setTenantId(1L);
        when(bindings.selectListByActiveOrderId(409L)).thenReturn(List.of(binding));
        when(bindingItems.selectListByBindingId(51L)).thenReturn(List.of(item));
        var result = reader.read(order, WORK, detail);
        assertEquals("BOUND", result.source());
        assertEquals("OLD", result.lines().get(0).lotNumber());
        item.setProductionOrderNo("OTHER");
        assertThrows(ServiceException.class, () -> reader.read(order, WORK, detail));
        verifyNoInteractions(headers, items, security);
    }

    @Test void onlyReviewControllerProjectsTheTrace() {
        var service = mock(MesProEdhrNonconformanceReviewService.class);
        var controller = new MesProEdhrNonconformanceReviewController();
        ReflectionTestUtils.setField(controller, "nonconformanceReviewService", service);
        var trace = reader.read(order, WORK, detail);
        when(service.getActiveOrderDetail(501L)).thenReturn(detail.setReviewPickTrace(trace));
        assertSame(trace, controller.getActiveOrderDetail(501L).getData().getReviewPickTrace());
        assertNull(MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(detail).getReviewPickTrace());
    }
}
