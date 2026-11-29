package cn.iocoder.yudao.module.erp.dal.dataobject.sync;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
@TableName("erp_kingdee_sync_failure")
@KeySequence("erp_kingdee_sync_failure_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ErpKingdeeSyncFailureDO extends BaseDO {
    @TableId private Long id;
    private Long runId;
    private String syncType;
    private String sourceId;
    private String sourceCode;
    @com.fasterxml.jackson.annotation.JsonIgnore private String sourceFingerprint;
    private String stage;
    private String reason;
}
