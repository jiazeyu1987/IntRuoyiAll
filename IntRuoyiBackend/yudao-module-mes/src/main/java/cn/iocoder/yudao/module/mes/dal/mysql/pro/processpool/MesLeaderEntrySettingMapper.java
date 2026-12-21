package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MesLeaderEntrySettingMapper {
    record Setting(Boolean productionRequired, Boolean packagingRequired) {}

    @Select("""
            SELECT production_leader_entry_signature_required AS productionRequired,
                   packaging_leader_entry_signature_required AS packagingRequired
            FROM system_tenant WHERE id = #{tenantId} AND deleted = 0
            """)
    Setting get(@Param("tenantId") Long tenantId);

    @Update("""
            UPDATE system_tenant
            SET production_leader_entry_signature_required = #{productionRequired},
                packaging_leader_entry_signature_required = #{packagingRequired},
                updater = #{actor}, update_time = CURRENT_TIMESTAMP
            WHERE id = #{tenantId} AND deleted = 0
            """)
    int update(@Param("tenantId") Long tenantId, @Param("productionRequired") boolean productionRequired,
               @Param("packagingRequired") boolean packagingRequired, @Param("actor") String actor);
}
