package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface OrderMaterialRegistrationMapper {
    @Select("SELECT selection_json FROM mes_pro_order_material_revision WHERE tenant_id=#{tenant} AND active_order_id=#{id} ORDER BY revision DESC LIMIT 1")
    String latest(@Param("tenant") Long tenant, @Param("id") Long id);

    @Select("SELECT selection_json FROM mes_pro_order_material_revision WHERE tenant_id=#{tenant} AND active_order_id=#{id} ORDER BY revision DESC")
    List<String> history(@Param("tenant") Long tenant, @Param("id") Long id);

    @Insert("INSERT INTO mes_pro_order_material_revision (tenant_id,active_order_id,revision,selection_json) VALUES (#{tenant},#{id},#{revision},#{json})")
    int append(@Param("tenant") Long tenant, @Param("id") Long id, @Param("revision") int revision, @Param("json") String json);
}
