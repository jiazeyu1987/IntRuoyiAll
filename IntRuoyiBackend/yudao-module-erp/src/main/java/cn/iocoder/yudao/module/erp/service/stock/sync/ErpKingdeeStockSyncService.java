package cn.iocoder.yudao.module.erp.service.stock.sync;

import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;

import java.time.LocalDateTime;
import java.util.List;

public interface ErpKingdeeStockSyncService {

    ErpKingdeeStockSyncResult syncWindowCheckpoint(Long runId, LocalDateTime start, LocalDateTime end);

    ErpKingdeeStockSyncResult syncStocks();

    ErpKingdeeStockSyncResult syncStocksFullSkipExisting();

    ErpKingdeeStockSyncResult syncStocksFullSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd);

    List<ErpKingdeeInventoryRow> readChangedSnapshot(LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeeStockSyncResult syncStockSnapshot(List<ErpKingdeeInventoryRow> rows);

    int syncByCode(String code);

}
