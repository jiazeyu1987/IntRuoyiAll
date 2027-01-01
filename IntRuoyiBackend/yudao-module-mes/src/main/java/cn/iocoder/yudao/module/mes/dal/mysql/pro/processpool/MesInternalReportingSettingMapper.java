package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MesInternalReportingSettingMapper {
    @Select("SELECT internal_process_reporting_enabled FROM system_tenant WHERE id = #{tenantId} AND deleted = 0")
    Boolean getEnabled(@Param("tenantId") Long tenantId);

    @Update("""
            UPDATE system_tenant SET internal_process_reporting_enabled = #{enabled},
                updater = #{actor}, update_time = CURRENT_TIMESTAMP
            WHERE id = #{tenantId} AND deleted = 0
            """)
    int updateEnabled(@Param("tenantId") Long tenantId, @Param("enabled") boolean enabled, @Param("actor") String actor);
}
