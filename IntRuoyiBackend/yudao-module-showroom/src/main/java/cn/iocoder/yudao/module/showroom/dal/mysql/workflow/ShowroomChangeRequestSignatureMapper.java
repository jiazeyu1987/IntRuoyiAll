package cn.iocoder.yudao.module.showroom.dal.mysql.workflow;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import cn.iocoder.yudao.module.showroom.dal.dataobject.workflow.ShowroomChangeRequestSignatureDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ShowroomChangeRequestSignatureMapper extends BaseMapperX<ShowroomChangeRequestSignatureDO> {

    @Select("""
            SELECT id, CAST(subject_id AS UNSIGNED) AS change_request_id, node_code AS approval_stage,
                   action_code AS action_type, actor_id, reason AS comment, signed_at, business_occurred_at,
                   CASE WHEN authentication_method LIKE '%PIN' THEN 'PIN' ELSE 'PASSWORD' END AS signature_mode,
                   1 AS password_verified
              FROM system_electronic_signature
             WHERE deleted = 0 AND verification_status = 'VALID' AND module_code = 'SHOWROOM'
               AND subject_type = 'SHOWROOM_CHANGE_REQUEST' AND subject_id = CAST(#{id} AS CHAR)
             ORDER BY signed_at, id
            """)
    List<ShowroomChangeRequestSignatureDO> selectListByChangeRequestId(@Param("id") Long changeRequestId);
}
