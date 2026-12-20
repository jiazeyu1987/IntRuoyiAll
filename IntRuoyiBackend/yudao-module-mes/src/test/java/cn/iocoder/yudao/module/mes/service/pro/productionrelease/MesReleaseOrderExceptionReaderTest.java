package cn.iocoder.yudao.module.mes.service.pro.productionrelease;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import cn.iocoder.yudao.module.mes.productionrelease.core.MesPendingReleaseFixture;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesReleaseOrderExceptionReaderTest {
    @Mock private MesProEdhrBatchExecutionOriginMapper origins;
    @Mock private MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort receipts;
    private MesReleaseOrderExceptionReader reader;
    private MesProEdhrBatchExecutionOriginDO origin;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        reader = new MesReleaseOrderExceptionReader(origins, receipts);
        origin = MesProEdhrBatchExecutionOriginDO.builder().tenantId(1L).batchExecutionId(10L)
                .entryType("ACTIVE_ORDER_COMPLETION").activeOrderId(20L).workOrderId(30L)
                .completionBackfillReceiptId(40L).completionBackfillReceiptHash("frozen").build();
    }

    @AfterEach
    void clear() {
        TenantContextHolder.clear();
    }

    private MesFlow6CompletionBackfillReceipt bind(String snapshot) {
        when(origins.selectListByBatchExecutionId(10L)).thenReturn(List.of(origin));
        var receipt = new MesFlow6CompletionBackfillReceipt().setTenantId(1L).setActiveOrderId(20L)
                .setWorkOrderId(30L).setReceiptId(40L).setReceiptHash("frozen").setFormalSourceSnapshotJson(snapshot);
        when(receipts.getByReceiptId(40L, 1L)).thenReturn(receipt);
        return receipt;
    }

    @Test
    void readsOnlyTheBoundRoundAndPreservesAllExceptionsInOrder() {
        bind("""
                {"orderExceptions":[{"code":"PQC_INCOMPLETE","message":"待检"},
                {"code":"PICK_LIST_MISSING","message":"无领料"},
                {"code":"PRODUCTION_INCOMPLETE","message":"产量不足"},
                {"code":"OTHER","message":"其他差异"}]}
                """);
        assertEquals(List.of(new MesOrderException("PQC_INCOMPLETE", "待检"),
                new MesOrderException("PICK_LIST_MISSING", "无领料"),
                new MesOrderException("PRODUCTION_INCOMPLETE", "产量不足"),
                new MesOrderException("OTHER", "其他差异")), reader.read(10L, 20L, 30L));
        verify(receipts).getByReceiptId(40L, 1L);
        verifyNoMoreInteractions(receipts);
    }

    @Test
    void boundPendingLossIsVisibleButCannotBeReinterpretedAsNoLoss() {
        var receipt = MesPendingReleaseFixture.pending(bind(MesPendingReleaseFixture.SNAPSHOT));
        assertEquals(List.of("PRODUCTION_INCOMPLETE", "PQC_INCOMPLETE", "LOSS_SOURCE_NOT_FORMED"),
                reader.read(10L, 20L, 30L).stream().map(MesOrderException::code).toList());
        origin.setHasActualLoss(false);
        assertThrows(IllegalStateException.class, () -> reader.read(10L, 20L, 30L));
        origin.setHasActualLoss(null);
        receipt.setLossQuantity(java.math.BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class, () -> reader.read(10L, 20L, 30L));
    }

    @Test
    void historicalSnapshotWithoutListIsDistinctFromCorruptEvidence() {
        var receipt = bind("{}");
        assertEquals(List.of(), reader.read(10L, 20L, 30L));
        receipt.setFormalSourceSnapshotJson("{");
        assertThrows(IllegalArgumentException.class, () -> reader.read(10L, 20L, 30L));
    }

    @Test
    void rejectsMissingOrAmbiguousOriginBeforeFetchingReceipt() {
        when(origins.selectListByBatchExecutionId(10L)).thenReturn(List.of()).thenReturn(List.of(origin, origin));
        assertThrows(IllegalStateException.class, () -> reader.read(10L, 20L, 30L));
        assertThrows(IllegalStateException.class, () -> reader.read(10L, 20L, 30L));
        verifyNoInteractions(receipts);
    }

    @Test
    void rejectsCrossTenantOriginAndMismatchedReceipt() {
        var receipt = bind("{}").setReceiptHash("another-round");
        assertThrows(IllegalStateException.class, () -> reader.read(10L, 20L, 30L));
        receipt.setReceiptHash("frozen").setActiveOrderId(21L);
        assertThrows(IllegalStateException.class, () -> reader.read(10L, 20L, 30L));
        origin.setTenantId(2L);
        receipt.setActiveOrderId(20L);
        assertThrows(IllegalStateException.class, () -> reader.read(10L, 20L, 30L));
    }
}
