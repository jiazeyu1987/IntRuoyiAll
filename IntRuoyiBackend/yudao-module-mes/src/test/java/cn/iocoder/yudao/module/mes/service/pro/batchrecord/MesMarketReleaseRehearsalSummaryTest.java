package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService.Item;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MesMarketReleaseRehearsalSummaryTest {
    @Test void summaryDoesNotExposeFormalRecordsOrClaimRelease() {
        var batch = new MesProEdhrBatchExecutionDO().setId(31L).setWorkOrderCode("WO").setBatchCode("LOT")
                .setWorkOrderId(99L).setCloseSignatureId(77L).setStatus(30);
        var item = new Item(90L, "12", "31", "WO", "LOT", 1, List.of(), "101", "102");
        var row = MesProEdhrBatchExecutionServiceImpl.rehearsalSummary(batch, item);
        assertSame(item, row.getReleaseRehearsal());
        assertNull(row.getReleaseTransactionId());
        assertNull(row.getReleaseStatus());
        assertNull(row.getCloseSignatureId());
        assertNull(row.getWorkOrderId());
        assertThrows(IllegalStateException.class,
                () -> MesProEdhrBatchExecutionServiceImpl.rehearsalSummary(batch.setId(32L), item));
    }
}
