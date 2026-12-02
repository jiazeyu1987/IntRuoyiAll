package cn.iocoder.yudao.module.erp.service.production.kingdee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionPickListPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionPickListRespVO;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionPickListSyncResult;

import java.time.LocalDateTime;

public interface ErpKingdeeProductionPickListService {

    PageResult<ErpProductionPickListRespVO> getPage(
            ErpProductionPickListPageReqVO pageReqVO);

    ErpKingdeeProductionPickListSyncResult syncAll(
            LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeeProductionPickListSyncResult syncAllSkipExisting(
            LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeeProductionPickListSyncResult syncRecentSkipExisting(
            LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeeProductionPickListSyncResult syncModifiedBetween(
            LocalDateTime windowStart, LocalDateTime windowEnd);


    void retryExact(String fid, String code);

    int syncByCode(String code);

    /** Import complete ERP bills for one production order, joining the caller's transaction. */
    int syncByProductionOrderNo(String productionOrderNo);

    ErpKingdeeProductionPickListSyncResult syncCheckpoint(Long runId, LocalDateTime start, LocalDateTime end, boolean recent);
}
