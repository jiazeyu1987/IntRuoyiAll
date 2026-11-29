package cn.iocoder.yudao.module.mes.service.md.item.kingdee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListRespVO;

import java.time.LocalDateTime;

public interface MesKingdeeBomListService {

    PageResult<MesKingdeeBomListRespVO> getPage(MesKingdeeBomListPageReqVO pageReqVO);

    MesKingdeeBomListSyncResult syncCheckpointed(Long runId, LocalDateTime start, LocalDateTime end, boolean skip);

    int syncAll();
    MesKingdeeBomListSyncResult syncAllWithUpdates();

    MesKingdeeBomListSyncResult syncAllSkipExisting();

    MesKingdeeBomListSyncResult syncAllSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd);

    int syncModifiedBetween(LocalDateTime windowStart, LocalDateTime windowEnd);


    int syncByCode(String code);

}
