package cn.iocoder.yudao.module.erp.service.purchase.sync;

import java.time.LocalDateTime;

public interface ErpKingdeePurchaseOrderSyncService {

    void retryByFid(String fid);

    ErpKingdeePurchaseOrderSyncResult syncPurchaseOrders();

    ErpKingdeePurchaseOrderSyncResult syncAllWithUpdates();

    ErpKingdeePurchaseOrderSyncResult syncPurchaseOrdersFullSkipExisting();

    ErpKingdeePurchaseOrderSyncResult syncPurchaseOrdersFullSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeePurchaseOrderSyncResult syncPurchaseOrdersModifiedBetween(LocalDateTime windowStart,
                                                                        LocalDateTime windowEnd);

    ErpKingdeePurchaseOrderSyncResult syncCheckpoint(Long runId, LocalDateTime start, LocalDateTime end);
}
