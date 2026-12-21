package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface MesProcessPoolWorkOrderAbnormalMapper extends BaseMapperX<MesProcessPoolWorkOrderAbnormalDO> {

    default MesProcessPoolWorkOrderAbnormalDO selectLatestOpenForUpdate(Long tenantId, Long workOrderId) {
        return selectOne(new LambdaQueryWrapperX<MesProcessPoolWorkOrderAbnormalDO>()
                .eq(MesProcessPoolWorkOrderAbnormalDO::getTenantId, tenantId)
                .eq(MesProcessPoolWorkOrderAbnormalDO::getWorkOrderId, workOrderId)
                .in(MesProcessPoolWorkOrderAbnormalDO::getReportStatus,
                        MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_REPORTED,
                        MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_PROCESSING)
                .orderByDesc(MesProcessPoolWorkOrderAbnormalDO::getReportedAt)
                .orderByDesc(MesProcessPoolWorkOrderAbnormalDO::getId)
                .last("LIMIT 1 FOR UPDATE"));
    }

    default int closeOpen(MesProcessPoolWorkOrderAbnormalDO current, String remark, LocalDateTime signedAt) {
        return update(null, new LambdaUpdateWrapper<MesProcessPoolWorkOrderAbnormalDO>()
                .eq(MesProcessPoolWorkOrderAbnormalDO::getTenantId, current.getTenantId())
                .eq(MesProcessPoolWorkOrderAbnormalDO::getWorkOrderId, current.getWorkOrderId())
                .eq(MesProcessPoolWorkOrderAbnormalDO::getId, current.getId())
                .eq(MesProcessPoolWorkOrderAbnormalDO::getReportStatus, current.getReportStatus())
                .isNull(MesProcessPoolWorkOrderAbnormalDO::getClosedAt)
                .set(MesProcessPoolWorkOrderAbnormalDO::getReportStatus, MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_CLOSED)
                .set(MesProcessPoolWorkOrderAbnormalDO::getCloseRemark, remark)
                .set(MesProcessPoolWorkOrderAbnormalDO::getClosedAt, signedAt));
    }

    default List<MesProcessPoolWorkOrderAbnormalDO> selectListByWorkOrderId(Long workOrderId) {
        return selectList(new LambdaQueryWrapperX<MesProcessPoolWorkOrderAbnormalDO>()
                .eq(MesProcessPoolWorkOrderAbnormalDO::getWorkOrderId, workOrderId)
                .orderByAsc(MesProcessPoolWorkOrderAbnormalDO::getMarkedAt)
                .orderByAsc(MesProcessPoolWorkOrderAbnormalDO::getId));
    }

    default List<MesProcessPoolWorkOrderAbnormalDO> selectOpenListByWorkOrderIds(Collection<Long> workOrderIds) {
        return selectList(new LambdaQueryWrapperX<MesProcessPoolWorkOrderAbnormalDO>()
                .in(MesProcessPoolWorkOrderAbnormalDO::getWorkOrderId, workOrderIds)
                .in(MesProcessPoolWorkOrderAbnormalDO::getReportStatus,
                        MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_REPORTED,
                        MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_PROCESSING)
                .orderByDesc(MesProcessPoolWorkOrderAbnormalDO::getReportedAt)
                .orderByDesc(MesProcessPoolWorkOrderAbnormalDO::getId));
    }
}
