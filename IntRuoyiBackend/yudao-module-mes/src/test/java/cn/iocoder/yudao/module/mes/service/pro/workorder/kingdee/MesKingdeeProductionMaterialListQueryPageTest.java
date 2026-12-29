package cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListGroupRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class MesKingdeeProductionMaterialListQueryPageTest {

    @Test
    void defaultPage_shouldLoadOrdersForOnlyTheReturnedBillsAndUseWindowCount() {
        var mapper = mock(MesKingdeeProductionMaterialListMapper.class);
        var request = new MesKingdeeProductionMaterialListPageReqVO();
        request.setPageNo(2);
        request.setPageSize(20);
        var row = row("BILL-PAGE");
        var emptyOrdersRow = row("BILL-EMPTY");
        row.setMatchedBillCount(25);
        when(mapper.selectGroupPage(any(), same(request), any(), any())).thenAnswer(invocation -> {
            Page<MesKingdeeProductionMaterialListGroupRespVO> page = invocation.getArgument(0);
            assertFalse(page.searchCount());
            assertEquals(2, page.getCurrent());
            assertEquals(20, page.getSize());
            return page.setTotal(25).setRecords(List.of(row, emptyOrdersRow));
        });
        when(mapper.selectGroupProductionOrders(List.of("BILL-PAGE", "BILL-EMPTY"))).thenReturn(List.of(
                MesKingdeeProductionMaterialListDO.builder().sourceBillNo("BILL-PAGE").productionOrderNo("WO-A").build(),
                MesKingdeeProductionMaterialListDO.builder().sourceBillNo("BILL-PAGE").productionOrderNo("WO-Z").build()));

        var result = service(mapper).getGroupPage(request);

        assertEquals(25, result.getTotal());
        assertEquals("WO-A、WO-Z", row.getProductionOrderSummary());
        assertNull(emptyOrdersRow.getProductionOrderSummary());
        assertEquals(2L, row.getProductionOrderCount());
        assertEquals(0L, emptyOrdersRow.getProductionOrderCount());
        verify(mapper).selectGroupPage(any(), same(request), any(), any());
        verify(mapper).selectGroupProductionOrders(List.of("BILL-PAGE", "BILL-EMPTY"));
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void summaryTextFilter_shouldUseSummaryFromTheFilteredPageWithoutAnotherOrderQuery() {
        var mapper = mock(MesKingdeeProductionMaterialListMapper.class);
        var request = new MesKingdeeProductionMaterialListPageReqVO();
        request.setListFilters("[{\"key\":\"productionOrderSummary\",\"operator\":\"contains\",\"value\":\"WO-A、WO-Z\"}]");
        var row = row("BILL-A");
        row.setProductionOrderSummary("WO-A、WO-Z");
        row.setMatchedBillCount(1);
        when(mapper.selectGroupPage(any(), same(request), any(), any()))
                .thenReturn(new Page<MesKingdeeProductionMaterialListGroupRespVO>(1, 20).setTotal(1).setRecords(List.of(row)));

        assertEquals("WO-A、WO-Z", service(mapper).getGroupPage(request).getList().get(0).getProductionOrderSummary());
        verify(mapper, never()).selectGroupProductionOrders(any());
    }

    @Test
    void emptyPage_shouldSkipOrderQueryAndUnpagedListShouldKeepItsExistingSummary() {
        var mapper = mock(MesKingdeeProductionMaterialListMapper.class);
        var request = new MesKingdeeProductionMaterialListPageReqVO();
        when(mapper.selectGroupPage(any(), same(request), any(), any()))
                .thenReturn(new Page<MesKingdeeProductionMaterialListGroupRespVO>(1, 20).setTotal(0).setRecords(List.of()));
        assertEquals(0, service(mapper).getGroupPage(request).getTotal());
        verify(mapper, never()).selectGroupProductionOrders(any());
        request.setPageSize(PageParam.PAGE_SIZE_NONE);
        var row = row("BILL-A");
        row.setProductionOrderSummary("WO-A");
        when(mapper.selectGroupList(same(request), any(), any())).thenReturn(List.of(row));
        var unpaged = service(mapper).getGroupPage(request);
        assertEquals(1, unpaged.getTotal());
        assertEquals("WO-A", unpaged.getList().get(0).getProductionOrderSummary());
        verify(mapper, never()).selectGroupProductionOrders(any());
    }

    @Test
    void pageAndOrderSummaryReads_shouldShareOneReadOnlyRepeatableReadTransaction() throws Exception {
        var annotation = MesKingdeeProductionMaterialListQueryServiceImpl.class
                .getMethod("getGroupPage", MesKingdeeProductionMaterialListPageReqVO.class)
                .getAnnotation(Transactional.class);
        assertNotNull(annotation);
        assertTrue(annotation.readOnly());
        assertEquals(Isolation.REPEATABLE_READ, annotation.isolation());
    }

    @Test
    void outOfRangePage_shouldRunSeparateCountOnlyWhenWindowHasNoRows() {
        var mapper = mock(MesKingdeeProductionMaterialListMapper.class);
        var request = new MesKingdeeProductionMaterialListPageReqVO();
        request.setPageNo(99);
        when(mapper.selectGroupPage(any(), same(request), any(), any()))
                .thenReturn(new Page<MesKingdeeProductionMaterialListGroupRespVO>(99, 20).setRecords(List.of()));
        when(mapper.selectGroupCount(same(request), any(), any())).thenReturn(25L);
        assertEquals(25, service(mapper).getGroupPage(request).getTotal());
        verify(mapper).selectGroupCount(same(request), any(), any());
        verify(mapper, never()).selectGroupProductionOrders(any());
    }

    @Test
    void windowCount_shouldStayInternalToTheQueryResponse() throws Exception {
        var row = row("BILL-A");
        row.setMatchedBillCount(505766);
        var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(row));
        assertEquals("BILL-A", json.get("sourceBillNo").asText());
        assertFalse(json.has("matchedBillCount"));
    }

    private static MesKingdeeProductionMaterialListMapper.GroupPageRow row(String bill) {
        var row = new MesKingdeeProductionMaterialListMapper.GroupPageRow();
        row.setSourceBillNo(bill);
        return row;
    }

    private static MesKingdeeProductionMaterialListQueryServiceImpl service(MesKingdeeProductionMaterialListMapper mapper) {
        var service = new MesKingdeeProductionMaterialListQueryServiceImpl();
        ReflectionTestUtils.setField(service, "productionMaterialListMapper", mapper);
        return service;
    }
}
