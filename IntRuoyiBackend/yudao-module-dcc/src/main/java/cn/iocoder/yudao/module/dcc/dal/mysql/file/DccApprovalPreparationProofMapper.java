package cn.iocoder.yudao.module.dcc.dal.mysql.file;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;

@Mapper
@InterceptorIgnore(tenantLine = "true") // Both operations explicitly bind the authenticated tenant.
public interface DccApprovalPreparationProofMapper {
    @Insert("INSERT INTO dcc_approval_preparation_proof(tenant_id,proof_type,token_hash,payload_json) "
            + "VALUES(#{tenant},#{type},#{hash},#{payload})")
    int insert(@Param("tenant") Long tenant, @Param("type") String type,
               @Param("hash") String hash, @Param("payload") String payload);

    @Select("SELECT payload_json FROM dcc_approval_preparation_proof "
            + "WHERE tenant_id=#{tenant} AND proof_type=#{type} AND token_hash=#{hash}")
    String selectPayload(@Param("tenant") Long tenant, @Param("type") String type, @Param("hash") String hash);
}
