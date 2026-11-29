package cn.iocoder.yudao.module.erp.dal.mysql.sync;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO;
import org.apache.ibatis.annotations.Mapper;
@Mapper
public interface ErpKingdeeSyncCheckpointMapper extends BaseMapperX<ErpKingdeeSyncCheckpointDO> {
    default ErpKingdeeSyncCheckpointDO selectByRunId(Long runId) {
        return selectOne(new LambdaQueryWrapperX<ErpKingdeeSyncCheckpointDO>().eq(ErpKingdeeSyncCheckpointDO::getRunId, runId));
    }
}
