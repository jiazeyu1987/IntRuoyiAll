package cn.iocoder.yudao.module.erp.dal.mysql.sync;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncFailurePageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncFailureDO;
import org.apache.ibatis.annotations.Mapper;
@Mapper
public interface ErpKingdeeSyncFailureMapper extends BaseMapperX<ErpKingdeeSyncFailureDO> {
    default PageResult<ErpKingdeeSyncFailureDO> selectPage(ErpKingdeeSyncFailurePageReqVO req) {
        return selectPage(req, new LambdaQueryWrapperX<ErpKingdeeSyncFailureDO>()
                .eq(ErpKingdeeSyncFailureDO::getRunId, req.getRunId())
                .orderByAsc(ErpKingdeeSyncFailureDO::getId));
    }
}
