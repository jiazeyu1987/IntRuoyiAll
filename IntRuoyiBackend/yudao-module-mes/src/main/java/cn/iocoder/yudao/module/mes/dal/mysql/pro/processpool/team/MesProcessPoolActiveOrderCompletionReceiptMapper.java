package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MesProcessPoolActiveOrderCompletionReceiptMapper
        extends BaseMapperX<MesProcessPoolActiveOrderCompletionReceiptDO> {

    default MesProcessPoolActiveOrderCompletionReceiptDO selectByActiveOrderId(Long activeOrderId) {
        return selectOne(new LambdaQueryWrapperX<MesProcessPoolActiveOrderCompletionReceiptDO>()
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getActiveOrderId, activeOrderId)
                .apply("withdrawn_application_id = 0"));
    }

    default MesProcessPoolActiveOrderCompletionReceiptDO selectFirstByWorkOrderIdForUpdate(Long workOrderId) {
        return selectOne(new LambdaQueryWrapperX<MesProcessPoolActiveOrderCompletionReceiptDO>()
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getWorkOrderId, workOrderId)
                .orderByAsc(MesProcessPoolActiveOrderCompletionReceiptDO::getId)
                .last("LIMIT 1 FOR UPDATE"));
    }

    default MesProcessPoolActiveOrderCompletionReceiptDO selectByActiveOrderIdForUpdate(Long activeOrderId) {
        if (activeOrderId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProcessPoolActiveOrderCompletionReceiptDO>()
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getActiveOrderId, activeOrderId)
                .apply("withdrawn_application_id = 0")
                .last("FOR UPDATE"));
    }

    default MesProcessPoolActiveOrderCompletionReceiptDO selectByActiveOrderIdAndTenantIdForUpdate(
            Long activeOrderId, Long tenantId) {
        if (activeOrderId == null || tenantId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProcessPoolActiveOrderCompletionReceiptDO>()
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getActiveOrderId, activeOrderId)
                .apply("withdrawn_application_id = 0")
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getTenantId, tenantId)
                .last("FOR UPDATE"));
    }

    default MesProcessPoolActiveOrderCompletionReceiptDO selectByIdempotencyKey(String idempotencyKey) {
        return selectOne(new LambdaQueryWrapperX<MesProcessPoolActiveOrderCompletionReceiptDO>()
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getRequestIdempotencyKey, idempotencyKey));
    }

    default MesProcessPoolActiveOrderCompletionReceiptDO selectByIdempotencyKeyForUpdate(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProcessPoolActiveOrderCompletionReceiptDO>()
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getRequestIdempotencyKey, idempotencyKey)
                .last("FOR UPDATE"));
    }

    default MesProcessPoolActiveOrderCompletionReceiptDO selectByIdAndTenantId(Long receiptId, Long tenantId) {
        if (receiptId == null || tenantId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProcessPoolActiveOrderCompletionReceiptDO>()
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getId, receiptId)
                .eq(MesProcessPoolActiveOrderCompletionReceiptDO::getTenantId, tenantId));
    }
}
