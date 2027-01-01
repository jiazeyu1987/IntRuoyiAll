package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ReplacementLotNumberMapper {
    record Source(long node, long input, String code, String lot) {}

    @Select("""
            SELECT mapped_lot FROM mes_pro_replacement_lot_number
            WHERE tenant_id=#{tenant} AND route_process_id=#{s.node} AND input_material_id=#{s.input}
              AND actual_code=#{s.code} AND original_lot=#{s.lot}
            """)
    // 取号事务内的再次查询必须看到并发提交，不能复用首次未命中的会话缓存。
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    String find(@Param("tenant") long tenant, @Param("s") Source source);

    @Select("""
            SELECT EXISTS(SELECT 1 FROM mes_pro_replacement_lot_number
              WHERE tenant_id=#{tenant} AND (mapped_lot=#{number} OR original_lot=#{number}))
            """)
    boolean occupied(@Param("tenant") long tenant, @Param("number") String number);

    // 两个唯一键分别保护同一来源并发取号、不同来源竞争同一个号码。冲突时不改动已有对应关系。
    @Insert("""
            INSERT INTO mes_pro_replacement_lot_number
            (tenant_id, route_process_id, input_material_id, actual_code, original_lot, mapped_lot)
            VALUES (#{tenant}, #{s.node}, #{s.input}, #{s.code}, #{s.lot}, #{number})
            ON DUPLICATE KEY UPDATE id=id
            """)
    void reserve(@Param("tenant") long tenant, @Param("s") Source source, @Param("number") String number);
}
