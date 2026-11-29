package cn.iocoder.yudao.module.erp.service.sync.runtime;

import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

@Value
@Builder
public class ErpKingdeeSyncContext {

    Long runId;
    ErpKingdeeSyncTypeEnum syncType;
    ErpKingdeeSyncTriggerTypeEnum triggerType;
    String targetCode;
    boolean initialSync;
    boolean pageTransactions;
    LocalDateTime windowStart;
    LocalDateTime windowEnd;

}
