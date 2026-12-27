package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesPqcProductionMappingDO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MesPqcProductionMappingMapper extends BaseMapperX<MesPqcProductionMappingDO> {
    default MesPqcProductionMappingDO latest(Long route, Long regulation) {
        return selectOne(Wrappers.<MesPqcProductionMappingDO>lambdaQuery()
                .eq(MesPqcProductionMappingDO::getRouteVersionId, route)
                .eq(MesPqcProductionMappingDO::getRegulationVersionId, regulation)
                .orderByDesc(MesPqcProductionMappingDO::getRevision).last("LIMIT 1"));
    }
}
