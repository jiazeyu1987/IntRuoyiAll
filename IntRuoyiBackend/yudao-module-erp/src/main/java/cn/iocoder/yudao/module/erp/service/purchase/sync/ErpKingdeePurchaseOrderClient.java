package cn.iocoder.yudao.module.erp.service.purchase.sync;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface ErpKingdeePurchaseOrderClient {

    ErpKingdeePurchaseOrder fetchUniqueByFid(ErpKingdeeProperties properties, String fid);

    List<ErpKingdeePurchaseOrder> fetchPurchaseOrders(ErpKingdeeProperties properties);

    List<ErpKingdeePurchaseOrder> fetchAllPurchaseOrders(ErpKingdeeProperties properties);

    List<ErpKingdeePurchaseOrder> fetchPurchaseOrdersModifiedBetween(ErpKingdeeProperties properties,
                                                                     LocalDateTime windowStart,
                                                                     LocalDateTime windowEnd);

    ErpKingdeePurchaseOrderReadResult fetchPurchaseOrderBatch(ErpKingdeeProperties properties, boolean fullHistory, LocalDateTime windowStart, LocalDateTime windowEnd);

    java.util.function.LongFunction<ErpKingdeePurchaseOrderReadResult> openPurchaseOrderReader(ErpKingdeeProperties properties, boolean fullHistory, LocalDateTime windowStart, LocalDateTime windowEnd);

    Map<String, ErpKingdeeMaterialDetail> fetchMaterialDetails(ErpKingdeeProperties properties,
                                                               Collection<String> materialNumbers);

}
