package cn.iocoder.yudao.module.showroom.dal.mysql.workflow;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import cn.iocoder.yudao.module.showroom.dal.dataobject.workflow.ShowroomChangeRequestSignatureDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ShowroomChangeRequestSignatureMapper {

    @Select("SELECT id FROM system_electronic_signature WHERE tenant_id = #{tenantId} "
            + "AND deleted = 0 AND idempotency_key = #{key} FOR UPDATE")
    Long selectDecisionForUpdate(@Param("tenantId") Long tenantId, @Param("key") String key);

    default List<ShowroomChangeRequestSignatureDO> selectListByChangeRequestId(Long changeRequestId) {
        return selectSignatures(TenantContextHolder.getRequiredTenantId(), changeRequestId);
    }

    @Select("""
            SELECT id, subject_id AS change_request_id, node_code AS approval_stage,
                   action_code AS action_type, actor_id, reason AS comment, signed_at, business_occurred_at,
                   CASE WHEN authentication_method LIKE '%PIN' THEN 'PIN' ELSE 'PASSWORD' END AS signature_mode,
                   1 AS password_verified
              FROM system_electronic_signature
             WHERE tenant_id = #{tenantId} AND deleted = 0 AND verification_status = 'VALID' AND module_code = 'SHOWROOM'
               AND subject_type = 'SHOWROOM_CHANGE_REQUEST' AND subject_id = CONCAT('', #{id})
             ORDER BY signed_at, id
            """)
    List<ShowroomChangeRequestSignatureDO> selectSignatures(@Param("tenantId") Long tenantId, @Param("id") Long changeRequestId);
}
