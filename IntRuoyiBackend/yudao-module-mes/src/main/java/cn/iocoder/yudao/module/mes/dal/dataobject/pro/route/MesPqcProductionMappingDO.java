package cn.iocoder.yudao.module.mes.dal.dataobject.pro.route;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_pqc_production_mapping")
public class MesPqcProductionMappingDO extends TenantBaseDO {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long routeVersionId;
    private Long regulationVersionId;
    private Integer revision;
    private String bindingsJson;
}
