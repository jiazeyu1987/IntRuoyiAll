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

    @org.apache.ibatis.annotations.Select("""
            SELECT JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType'))
              FROM dcc_registration_certificate c
              JOIN dcc_registration_certificate_snapshot s ON s.id=c.current_snapshot_id
                   AND s.tenant_id=c.tenant_id AND s.deleted=0
             WHERE c.tenant_id=#{tenantId} AND c.id=#{certificateId} AND c.deleted=0
            """)
    String currentCertificateType(@Param("tenantId") Long tenantId, @Param("certificateId") Long certificateId);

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
