package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionOrderClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionOrderSyncRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionOrderSyncRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesKingdeeProductionOrderHistoryTest {

    private final MesKingdeeProductionOrderSyncRecordMapper links =
            mock(MesKingdeeProductionOrderSyncRecordMapper.class, CALLS_REAL_METHODS);
    private final MesProWorkOrderMapper orders = mock(MesProWorkOrderMapper.class);
    private final ErpKingdeeProductionOrderClient client = mock(ErpKingdeeProductionOrderClient.class);
    private final ErpKingdeeProperties properties = mock(ErpKingdeeProperties.class);
    private final ErpKingdeeConfigService config = mock(ErpKingdeeConfigService.class);
    private final MesKingdeeProductionOrderSyncServiceImpl service = new MesKingdeeProductionOrderSyncServiceImpl(
            client, config, null, orders, links, null, null, null, null, null, null, null);

    @BeforeEach
    void setUp() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                MesKingdeeProductionOrderSyncRecordDO.class);
        ReflectionTestUtils.setField(service, "itemExecutor", mock(ErpKingdeeSyncItemExecutor.class));
        when(config.getEffectiveProperties()).thenReturn(properties);
    }

    @Test
    @SuppressWarnings("unchecked")
    void pagesByIdWithoutCountAndBatchesLocalReadsBeforeDeduplicatedStatusQuery() {
        var pageCalls = new AtomicInteger();
        var batchSizes = new ArrayList<Integer>();
        doAnswer(invocation -> {
            IPage<?> page = invocation.getArgument(0);
            Wrapper<?> query = invocation.getArgument(1);
            assertEquals(1, page.getCurrent());
            assertFalse(page.searchCount());
            assertTrue(page.getSize() > 1 && page.getSize() <= 1000);
            String sql = query.getSqlSegment().toLowerCase();
            assertTrue(sql.contains("order by id asc"), sql);
            int n = pageCalls.getAndIncrement();
            assertTrue(n < 2, "history paging did not terminate");
            if (n == 1) {
                assertTrue(sql.contains("id >"), sql);
                return List.of(link(10001L, "DONE"), link(10002L, "UNKNOWN"));
            }
            List<MesKingdeeProductionOrderSyncRecordDO> first = new ArrayList<>();
            for (long i = 1; i <= page.getSize(); i++) {
                first.add(link(i, i == 1 ? "DONE" : "CANCELED-" + i));
            }
            return first;
        }).when(links).selectList(any(IPage.class), any(Wrapper.class));
        when(orders.selectListByIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            batchSizes.add(ids.size());
            return ids.stream().map(id -> MesProWorkOrderDO.builder().id(id)
                    .status(id == 10002L ? null : id == 1L || id == 10001L
                            ? MesProWorkOrderStatusEnum.FINISHED.getStatus()
                            : MesProWorkOrderStatusEnum.CANCELED.getStatus()).build()).toList();
        });

        var result = service.syncWorkOrders();

        assertEquals(2, pageCalls.get());
        assertEquals(2, batchSizes.size());
        assertEquals(2, batchSizes.get(1));
        assertEquals(0, result.getCanceledCount());
        verify(links, never()).selectList();
        verify(orders, never()).selectById(anyLong());
        verify(client).fetchProductionOrdersByBillNos(properties, List.of("DONE", "UNKNOWN"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void missingLinkTargetPreventsAllHistoricalStatusRequests() {
        doReturn(List.of(link(3L, "OK"), link(9L, "BROKEN")))
                .when(links).selectList(any(IPage.class), any(Wrapper.class));
        when(orders.selectListByIds(anyCollection())).thenReturn(List.of(MesProWorkOrderDO.builder().id(3L).build()));

        var error = assertThrows(ServiceException.class, service::syncWorkOrders);

        assertTrue(error.getMessage().contains("missing work order: 9"));
        verify(client, never()).fetchProductionOrdersByBillNos(any(), any());
    }

    @Test
    void interruptedBeforeHistoryReadDoesNotFetchLinksOrStatuses() {
        Thread.currentThread().interrupt();
        try {
            assertThrows(java.util.concurrent.CancellationException.class, service::syncWorkOrders);
        } finally {
            Thread.interrupted();
        }
        verifyNoInteractions(links, orders);
        verify(client, never()).fetchProductionOrdersByBillNos(any(), any());
    }

    private MesKingdeeProductionOrderSyncRecordDO link(long id, String billNo) {
        return new MesKingdeeProductionOrderSyncRecordDO().setId(id).setWorkOrderId(id).setSourceBillNo(billNo);
    }
}
