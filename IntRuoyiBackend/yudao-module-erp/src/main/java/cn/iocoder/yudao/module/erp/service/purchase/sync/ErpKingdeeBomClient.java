package cn.iocoder.yudao.module.erp.service.purchase.sync;

import java.time.LocalDateTime;
import java.util.List;

public interface ErpKingdeeBomClient {

    List<ErpKingdeeBomLine> fetchApprovedBomByParentMaterialNumber(ErpKingdeeProperties properties,
                                                                   String parentMaterialNumber);

    void streamCompleteBoms(ErpKingdeeProperties properties, LocalDateTime start, LocalDateTime end,
                            String afterFid, java.util.function.BiConsumer<String, List<ErpKingdeeBomLine>> sink);

    List<ErpKingdeeBomLine> fetchBomLines(ErpKingdeeProperties properties);

    List<ErpKingdeeBomLine> fetchBomLinesModifiedBetween(ErpKingdeeProperties properties,
                                                         LocalDateTime windowStart,
                                                         LocalDateTime windowEnd);

}
