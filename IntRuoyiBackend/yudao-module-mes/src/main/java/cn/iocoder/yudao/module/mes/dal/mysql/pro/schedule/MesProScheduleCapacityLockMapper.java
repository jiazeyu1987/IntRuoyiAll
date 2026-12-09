package cn.iocoder.yudao.module.mes.dal.mysql.pro.schedule;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** Shares one database lock across all work orders using a tenant's capacity. */
@Mapper
@InterceptorIgnore(tenantLine = "true")
public interface MesProScheduleCapacityLockMapper {
    @Select("SELECT id FROM system_tenant WHERE id = #{tenantId} AND deleted = 0 FOR UPDATE")
    Long lockTenantCapacity(@Param("tenantId") Long tenantId);
}
