package cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesProductionMaterialListUpdateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProductionMaterialListUpdateServiceTest {
    private final MesProductionMaterialListUpdateService service = new MesProductionMaterialListUpdateService();
    private final MesKingdeeProductionMaterialListMapper mapper = mock(MesKingdeeProductionMaterialListMapper.class);
    private final DataSyncEditHistoryService history = mock(DataSyncEditHistoryService.class);

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(7L);
        ReflectionTestUtils.setField(service, "materialListMapper", mapper);
        ReflectionTestUtils.setField(service, "historyService", history);
        when(mapper.updateEditableFields(eq(7L), eq("BILL-1"), any())).thenReturn(1);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    private MesKingdeeProductionMaterialListDO row(long id, String order, String quantity) {
        return MesKingdeeProductionMaterialListDO.builder().id(id).sourceBillNo("BILL-1")
                .sourceFormId("PRD_PPBOM").sourceEntryId("ERP-" + id).productionOrderNo(order)
                .childMaterialCode("M-" + id).requiredQuantity(new BigDecimal(quantity))
                .drawingNumber("图号").sourceModifyTime(LocalDateTime.of(2026, 12, 1, 0, 0)).build();
    }
    private MesProductionMaterialListUpdateReqVO request(Long... ids) {
        var req = new MesProductionMaterialListUpdateReqVO(); req.setSourceBillNo("BILL-1");
        req.setDetails(Arrays.stream(ids).map(id -> {
            var detail = new MesProductionMaterialListUpdateReqVO.Detail();
            detail.setId(id); detail.setRequiredQuantity(new BigDecimal("3")); return detail;
        }).toList()); return req;
    }
    @Test void editsAllRowsAcrossMultipleOrdersAndAuditsActualReread() {
        var beforeRows = List.of(row(2, "ORDER-B", "1"), row(1, "ORDER-A", "2"));
        var savedRows = List.of(row(2, "ORDER-B", "3.000000"), row(1, "ORDER-A", "3.000000"));
        savedRows.forEach(row -> row.setDrawingNumber(null));
        when(mapper.selectBillForEdit(7L, "BILL-1", true)).thenReturn(beforeRows);
        when(mapper.selectBillForEdit(7L, "BILL-1", false)).thenReturn(savedRows);
        var req = request(2L, 1L); service.update(req);
        var ordered = inOrder(mapper, history);
        ordered.verify(mapper).selectBillForEdit(7L, "BILL-1", true);
        ordered.verify(mapper).updateEditableFields(7L, "BILL-1", req.getDetails().get(1));
        ordered.verify(mapper).updateEditableFields(7L, "BILL-1", req.getDetails().get(0));
        ordered.verify(mapper).selectBillForEdit(7L, "BILL-1", false);
        ordered.verify(history).record("material", "BILL-1",
                MesProductionMaterialListUpdateService.snapshot(beforeRows),
                MesProductionMaterialListUpdateService.snapshot(savedRows));
        ordered.verifyNoMoreInteractions();
    }
    @Test void missingBillCannotWriteOrAudit() {
        when(mapper.selectBillForEdit(7L, "BILL-1", true)).thenReturn(List.of());
        assertThrows(ServiceException.class, () -> service.update(request(1L)));
        verify(mapper, never()).updateEditableFields(any(), any(), any()); verifyNoInteractions(history);
    }
    @Test void rejectsMissingExtraForeignAndDuplicateDetailIds() {
        when(mapper.selectBillForEdit(7L, "BILL-1", true))
                .thenReturn(List.of(row(1, "ORDER-A", "1"), row(2, "ORDER-B", "2")));
        for (var req : List.of(request(1L), request(1L, 3L), request(1L, 1L), request(1L, 2L, 3L))) {
            assertThrows(ServiceException.class, () -> service.update(req));
        }
        verify(mapper, never()).updateEditableFields(any(), any(), any()); verifyNoInteractions(history);
    }
    @Test void failedWriteCannotReportAuditSuccess() {
        when(mapper.selectBillForEdit(7L, "BILL-1", true)).thenReturn(List.of(row(1, "ORDER-A", "1")));
        when(mapper.updateEditableFields(any(), any(), any())).thenReturn(0);
        assertThrows(ServiceException.class, () -> service.update(request(1L))); verifyNoInteractions(history);
    }
    @Test void auditFailurePropagatesInsideRollbackTransaction() throws Exception {
        var rows = List.of(row(1, "ORDER-A", "1"));
        when(mapper.selectBillForEdit(7L, "BILL-1", true)).thenReturn(rows);
        when(mapper.selectBillForEdit(7L, "BILL-1", false)).thenReturn(rows);
        var failure = new IllegalStateException("修改记录保存失败");
        doThrow(failure).when(history).record(any(), any(), any(), any());
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.update(request(1L))));
        var annotation = service.getClass().getMethod("update", MesProductionMaterialListUpdateReqVO.class)
                .getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[] { Exception.class }, annotation.rollbackFor());
    }
    @Test void editReadReturnsAllOrdersUsingCurrentTenant() {
        when(mapper.selectBillForEdit(7L, "BILL-1", false))
                .thenReturn(List.of(row(1, "ORDER-A", "1"), row(2, "ORDER-B", "2")));
        var details = service.getDetails("BILL-1");
        assertEquals(List.of(1L, 2L), details.stream().map(row -> row.getId()).toList());
        assertEquals(List.of("ORDER-A", "ORDER-B"), details.stream().map(row -> row.getProductionOrderNo()).toList());
        verifyNoInteractions(history);
    }
    @Test void snapshotPreservesNullsAndUsesStableDetailOrderWithoutTechnicalFields() {
        var first = row(1, "ORDER-A", "1.000000"); first.setDrawingNumber(null);
        var rows = List.of(row(2, "ORDER-B", "2"), first);
        var snapshot = MesProductionMaterialListUpdateService.snapshot(rows);
        @SuppressWarnings("unchecked") var details = (List<Map<String, Object>>) snapshot.get("details");
        assertEquals(1L, details.get(0).get("id"));
        assertEquals(BigDecimal.ONE, details.get(0).get("requiredQuantity"));
        assertEquals(Set.of("id", "requiredQuantity", "numerator", "denominator", "demandTime", "drawingNumber"), details.get(0).keySet());
        assertTrue(details.get(0).containsKey("drawingNumber")); assertNull(details.get(0).get("drawingNumber"));
        assertNull(details.get(0).get("demandTime"));
    }
    @Test void validatesZeroQuantityOptionalClearingAndInvalidNegativeOrPrecision() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator(); var req = request(1L);
            req.getDetails().get(0).setRequiredQuantity(BigDecimal.ZERO);
            assertTrue(validator.validate(req).isEmpty());
            req.getDetails().get(0).setNumerator(new BigDecimal("-1"));
            assertFalse(validator.validate(req).isEmpty());
            req.getDetails().get(0).setNumerator(null);
            req.getDetails().get(0).setDenominator(BigDecimal.ZERO);
            assertFalse(validator.validate(req).isEmpty());
            req.getDetails().get(0).setDenominator(null);
            req.getDetails().get(0).setRequiredQuantity(new BigDecimal("0.0000001"));
            assertFalse(validator.validate(req).isEmpty());
        }
    }
    @Test @SuppressWarnings({"unchecked", "rawtypes"})
    void mapperLocksByTenantAndBillAndOnlySetsEditableColumnsIncludingNulls() {
        var actual = mock(MesKingdeeProductionMaterialListMapper.class, CALLS_REAL_METHODS);
        actual.selectBillForEdit(7L, "BILL-1", true);
        var queryCapture = org.mockito.ArgumentCaptor.forClass(
                com.baomidou.mybatisplus.core.conditions.query.QueryWrapper.class);
        verify(actual).selectList(queryCapture.capture());
        var query = queryCapture.getValue();
        assertTrue(query.getSqlSegment().contains("tenant_id"));
        assertTrue(query.getSqlSegment().contains("source_bill_no"));
        assertTrue(query.getSqlSegment().contains("FOR UPDATE"));
        assertTrue(query.getParamNameValuePairs().containsValue(7L));
        assertTrue(query.getParamNameValuePairs().containsValue("BILL-1"));

        actual.updateEditableFields(7L, "BILL-1", request(1L).getDetails().get(0));
        var updateCapture = org.mockito.ArgumentCaptor.forClass(
                com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(actual).update(any(MesKingdeeProductionMaterialListDO.class), updateCapture.capture());
        var update = (com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<?>) updateCapture.getValue();
        String sets = update.getSqlSet();
        for (var column : List.of("required_quantity", "numerator", "denominator", "demand_time", "drawing_number")) {
            assertTrue(sets.contains(column + "="));
        }
        for (var protectedColumn : List.of("source_", "child_material", "product_", "work_order", "last_sync")) {
            assertFalse(sets.contains(protectedColumn));
        }
        assertTrue(update.getSqlSegment().contains("tenant_id"));
        assertTrue(update.getSqlSegment().contains("source_bill_no"));
        assertTrue(update.getSqlSegment().contains("id"));
        assertEquals(4L, update.getParamNameValuePairs().values().stream().filter(Objects::isNull).count());
    }

}
