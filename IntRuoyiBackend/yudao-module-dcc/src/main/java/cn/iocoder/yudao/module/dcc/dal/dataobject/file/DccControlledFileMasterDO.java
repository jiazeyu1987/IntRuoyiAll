package cn.iocoder.yudao.module.dcc.dal.dataobject.file;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

@TableName("dcc_controlled_file_master")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DccControlledFileMasterDO extends BaseDO {

    @TableId
    private Long id;
    private Long categoryId;
    private Long directoryId;
    private String fileName;
    private String fileNumber;
    private Long tenantId;
    private Long dccProjectCodeId;
    private Long fileTypeTaxonomyLeafId;
    private String normalizedFileNumber;
    /** Empty for ordinary workflow chains, version + original name digest for controlled uploads. */
    private String importVariant;
    private Long currentActiveControlledFileId;
    private Long latestControlledFileId;
    private String status;

}
