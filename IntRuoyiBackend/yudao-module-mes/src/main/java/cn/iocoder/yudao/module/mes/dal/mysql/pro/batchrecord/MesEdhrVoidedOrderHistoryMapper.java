package cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchHistoryRowRespVO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.util.List;

/** Pre-batch voids have no batch ID. Read their formal review and production-cycle identities. */
@Mapper
public interface MesEdhrVoidedOrderHistoryMapper {
    String FROM = " FROM mes_pro_edhr_nonconformance_review r "
            + "JOIN mes_pro_process_pool_active_order ao ON ao.id=r.active_order_id AND ao.tenant_id=r.tenant_id AND ao.deleted=0 AND ao.work_order_id=r.work_order_id "
            + "JOIN mes_pro_work_order w ON w.id=r.work_order_id AND w.tenant_id=r.tenant_id AND w.deleted=0 "
            + "LEFT JOIN mes_md_item i ON i.id=w.product_id AND i.tenant_id=r.tenant_id AND i.deleted=0 "
            + "WHERE r.tenant_id=#{tenantId} AND r.deleted=0 AND r.review_status='closed' AND r.disposition='void' "
            + "AND r.batch_execution_id IS NULL "
            + "AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution_origin o WHERE o.tenant_id=r.tenant_id AND o.deleted=0 AND o.active_order_id=r.active_order_id) "
            + "AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_nonconformance_review newer WHERE newer.tenant_id=r.tenant_id AND newer.deleted=0 "
            + "AND newer.active_order_id=r.active_order_id AND newer.review_status='closed' AND newer.disposition='void' AND newer.id &gt; r.id) "
            + "<if test='ew != null and ew.sqlSegment != null and ew.sqlSegment != &quot;&quot;'> AND ${ew.sqlSegment}</if> ";

    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Select("<script>SELECT COUNT(*)" + FROM + "</script>")
    long count(@Param("tenantId") Long tenantId, @Param("ew") LambdaQueryWrapperX<MesProEdhrBatchExecutionDO> query);

    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Select("<script>SELECT r.id, r.active_order_id, r.review_code AS record_code, r.work_order_code, r.batch_code, i.name AS product_name, w.material_specification, w.quantity AS order_quantity, "
            + "60 AS status, ao.joined_at AS started_at, r.create_time, r.update_time" + FROM
            + "ORDER BY r.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<EdhrBatchHistoryRowRespVO> page(@Param("tenantId") Long tenantId,
            @Param("ew") LambdaQueryWrapperX<MesProEdhrBatchExecutionDO> query, @Param("offset") long offset, @Param("limit") int limit);
}
