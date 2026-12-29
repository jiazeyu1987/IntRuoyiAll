package cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionOrderSyncRecordDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface MesKingdeeProductionOrderSyncRecordMapper extends BaseMapperX<MesKingdeeProductionOrderSyncRecordDO> {

    /** Reconciliation needs only the identity of each source link. Retain tenant and logical-delete filtering. */
    default List<MesKingdeeProductionOrderSyncRecordDO> selectHistoryPage(Long afterId, int pageSize) {
        return selectList(new Page<>(1, pageSize, false),
                new LambdaQueryWrapper<MesKingdeeProductionOrderSyncRecordDO>()
                        .select(MesKingdeeProductionOrderSyncRecordDO::getId,
                                MesKingdeeProductionOrderSyncRecordDO::getSourceFid,
                                MesKingdeeProductionOrderSyncRecordDO::getSourceBillNo,
                                MesKingdeeProductionOrderSyncRecordDO::getWorkOrderId)
                        .gt(afterId != null, MesKingdeeProductionOrderSyncRecordDO::getId, afterId)
                        .orderByAsc(MesKingdeeProductionOrderSyncRecordDO::getId));
    }

    default MesKingdeeProductionOrderSyncRecordDO selectBySourceKey(String sourceFid, String sourceMaterialNumber) {
        return selectOne(MesKingdeeProductionOrderSyncRecordDO::getSourceFid, sourceFid,
                MesKingdeeProductionOrderSyncRecordDO::getSourceMaterialNumber, sourceMaterialNumber);
    }

    default List<MesKingdeeProductionOrderSyncRecordDO> selectByWorkOrderIds(Collection<Long> workOrderIds) {
        return selectList(MesKingdeeProductionOrderSyncRecordDO::getWorkOrderId, workOrderIds);
    }

    default MesKingdeeProductionOrderSyncRecordDO selectByWorkOrderId(Long workOrderId) {
        return selectOne(MesKingdeeProductionOrderSyncRecordDO::getWorkOrderId, workOrderId);
    }

}
