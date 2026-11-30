package cn.iocoder.yudao.module.mes.service.pro.batchrecord;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.*;
@TableName("mes_released_attachment_file")
@Data @EqualsAndHashCode(callSuper=true)
public class MesReleasedAttachmentFileDO extends TenantBaseDO {
    @TableId(type=IdType.AUTO) private Long id;
    private Long batchId;
    private Long activeOrderId;
    private String categoryKey;
    private Long sourceAttachmentId;
    private Long fileId;
    private String fileName;
    private String contentType;
    private String sha256;
    private Long actorId;
}
