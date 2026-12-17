package cn.iocoder.yudao.module.dcc.dal.dataobject.file;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

@TableName("dcc_controlled_file_distribution_recipient")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DccControlledFileDistributionRecipientDO extends BaseDO {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long distributionId;
    private Long userId;
    private String recipientRole;
    private Long designatedByUserId;
    private LocalDateTime designatedAt;
    private Long messageJobId;
    private LocalDateTime readAt;
    private LocalDateTime acknowledgedAt;
    private String ackComment;

}
