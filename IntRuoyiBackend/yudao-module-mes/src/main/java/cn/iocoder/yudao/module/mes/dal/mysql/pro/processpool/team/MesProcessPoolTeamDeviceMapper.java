package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MesProcessPoolTeamDeviceMapper extends BaseMapperX<MesProcessPoolTeamDeviceDO> {

    // 台账关联、班组新增和解析发布均先锁定同一台账，不能只靠按组长划分的唯一索引。
    @Select("SELECT id, code, name, status FROM mes_dv_machinery "
            + "WHERE tenant_id=#{tenant} AND code=#{code} AND deleted=0 FOR UPDATE")
    List<MesDvMachineryDO> lockMachinery(@Param("tenant") Long tenant, @Param("code") String code);
}
