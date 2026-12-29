package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesPqcProductionMappingDO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface MesPqcProductionMappingMapper extends BaseMapperX<MesPqcProductionMappingDO> {
    default List<MesPqcProductionMappingDO> revisionsForPublish(Long routeVersionId) {
        return selectList(Wrappers.<MesPqcProductionMappingDO>lambdaQuery()
                .eq(MesPqcProductionMappingDO::getRouteVersionId, routeVersionId)
                .orderByAsc(MesPqcProductionMappingDO::getRegulationVersionId)
                .orderByDesc(MesPqcProductionMappingDO::getRevision).last("FOR UPDATE"));
    }

    default MesPqcProductionMappingDO latest(Long route, Long regulation) {
        return selectOne(Wrappers.<MesPqcProductionMappingDO>lambdaQuery()
                .eq(MesPqcProductionMappingDO::getRouteVersionId, route)
                .eq(MesPqcProductionMappingDO::getRegulationVersionId, regulation)
                .orderByDesc(MesPqcProductionMappingDO::getRevision).last("LIMIT 1"));
    }
}
