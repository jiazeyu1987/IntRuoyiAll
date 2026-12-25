package cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface DccRegistrationCertificateAccessRequestMapper
        extends BaseMapperX<DccRegistrationCertificateAccessRequestDO> {

    @Update("""
            UPDATE dcc_registration_certificate_access_request_file SET status = 'WITHDRAWN'
             WHERE tenant_id = #{tenantId} AND request_id = #{requestId} AND status = 'REQUESTED' AND deleted = 0
            """)
    int withdrawRequestedFiles(@Param("tenantId") Long tenantId, @Param("requestId") Long requestId);

    default DccRegistrationCertificateAccessRequestDO selectForDecision(Long tenantId, Long requestId) {
        return selectOne(new LambdaQueryWrapperX<DccRegistrationCertificateAccessRequestDO>()
                .eq(DccRegistrationCertificateAccessRequestDO::getTenantId, tenantId)
                .eq(DccRegistrationCertificateAccessRequestDO::getId, requestId)
                .last("FOR UPDATE"));
    }

    default DccRegistrationCertificateAccessRequestDO selectByTenantAndRequestKey(Long tenantId, String requestKey) {
        return selectOne(new LambdaQueryWrapperX<DccRegistrationCertificateAccessRequestDO>()
                .eq(DccRegistrationCertificateAccessRequestDO::getTenantId, tenantId)
                .eq(DccRegistrationCertificateAccessRequestDO::getRequestKey, requestKey));
    }
}
