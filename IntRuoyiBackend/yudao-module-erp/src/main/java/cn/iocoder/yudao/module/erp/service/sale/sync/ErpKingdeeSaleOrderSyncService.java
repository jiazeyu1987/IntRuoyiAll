package cn.iocoder.yudao.module.erp.service.sale.sync;

import java.time.LocalDateTime;

public interface ErpKingdeeSaleOrderSyncService {

    void retryByFid(String fid);

    ErpKingdeeSaleOrderSyncResult syncSaleOrders();

    ErpKingdeeSaleOrderSyncResult syncAllWithUpdates();

    int syncByCode(String billNo);

    ErpKingdeeSaleOrderSyncResult syncSaleOrdersFullSkipExisting();

    ErpKingdeeSaleOrderSyncResult syncSaleOrdersFullSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeeSaleOrderSyncResult syncSaleOrdersModifiedBetween(LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeeSaleOrderSyncResult syncCheckpoint(Long runId, LocalDateTime start, LocalDateTime end);
}
