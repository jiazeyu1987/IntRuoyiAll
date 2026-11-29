package cn.iocoder.yudao.module.erp.service.purchase.sync;

import java.time.LocalDateTime;
import java.util.List;

public interface ErpKingdeeSaleOrderClient {

    ErpKingdeeSaleOrder fetchUniqueByFid(ErpKingdeeProperties properties, String fid);

    /** Continue past identified invalid documents; transport and query errors still abort. */
    ErpKingdeeSaleOrderReadResult fetchSaleOrderBatch(ErpKingdeeProperties properties, boolean fullHistory,
                                                    LocalDateTime windowStart, LocalDateTime windowEnd);

    java.util.function.LongFunction<ErpKingdeeSaleOrderReadResult> openSaleOrderReader(ErpKingdeeProperties properties, boolean fullHistory,
                                                    LocalDateTime windowStart, LocalDateTime windowEnd);

    List<ErpKingdeeSaleOrder> fetchSaleOrders(ErpKingdeeProperties properties);

    List<ErpKingdeeSaleOrder> fetchAllSaleOrders(ErpKingdeeProperties properties);

    List<ErpKingdeeSaleOrder> fetchSaleOrdersByBillNo(ErpKingdeeProperties properties, String billNo);

    List<ErpKingdeeSaleOrder> fetchSaleOrdersModifiedBetween(ErpKingdeeProperties properties,
                                                             LocalDateTime windowStart,
                                                             LocalDateTime windowEnd);

}
