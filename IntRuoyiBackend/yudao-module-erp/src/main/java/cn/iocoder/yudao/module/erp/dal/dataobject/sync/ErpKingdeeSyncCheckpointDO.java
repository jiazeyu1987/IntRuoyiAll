package cn.iocoder.yudao.module.erp.dal.dataobject.sync;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
@TableName("erp_kingdee_sync_checkpoint")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ErpKingdeeSyncCheckpointDO extends BaseDO {
    @TableId private Long id;
    private Long runId;
    private String syncType;
    private String sourceFingerprint;
    private String mode;
    @TableField("cursor_json")
    private String cursorJson;
    private Boolean exhausted;
    private Integer resumeCount;
}
