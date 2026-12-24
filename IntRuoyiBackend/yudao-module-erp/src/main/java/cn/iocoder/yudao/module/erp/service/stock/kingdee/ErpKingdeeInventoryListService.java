package cn.iocoder.yudao.module.erp.service.stock.kingdee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListRespVO;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;

import java.time.LocalDateTime;
import java.util.List;

public interface ErpKingdeeInventoryListService {

    PageResult<ErpKingdeeInventoryListRespVO> getPage(ErpKingdeeInventoryListPageReqVO pageReqVO);

    ErpKingdeeInventoryListSyncResult insertMissingLots(List<ErpKingdeeInventoryRow> rows);

    int syncAll();
    ErpKingdeeInventoryListSyncResult syncAllWithUpdates();

    ErpKingdeeInventoryListSyncResult syncAllSkipExisting();

    ErpKingdeeInventoryListSyncResult syncAllSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd);

    int syncLotSnapshot(List<ErpKingdeeInventoryRow> rows);

    int syncByCode(String code);

}
