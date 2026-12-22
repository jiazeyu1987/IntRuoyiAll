package cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QuickFilterUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import cn.hutool.core.util.StrUtil;

@Mapper
public interface MesProEdhrBatchExecutionMapper extends BaseMapperX<MesProEdhrBatchExecutionDO> {

    int BATCH_STATUS_ARCHIVED = 40;
    int BATCH_STATUS_FROZEN = 15;
    int BATCH_STATUS_REJECTED = 50;
    int BATCH_STATUS_VOIDED = 60;
    DateTimeFormatter SQL_DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Update("UPDATE mes_pro_edhr_batch_execution SET active_context_key = NULL WHERE id = #{id}")
    void clearActiveContextKey(@Param("id") Long id);

    @Select("SELECT * FROM mes_pro_edhr_batch_execution WHERE id = #{id} "
            + "AND deleted = b'0' FOR UPDATE")
    MesProEdhrBatchExecutionDO selectByIdForUpdate(@Param("id") Long id);

    default MesProEdhrBatchExecutionDO selectByTenantIdAndIdForUpdate(Long tenantId, Long id) {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .eq(MesProEdhrBatchExecutionDO::getTenantId, tenantId)
                .eq(MesProEdhrBatchExecutionDO::getId, id)
                .eq(MesProEdhrBatchExecutionDO::getDeleted, false)
                .last("FOR UPDATE"));
    }

    default MesProEdhrBatchExecutionDO selectByTenantIdAndId(Long tenantId, Long id) {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .eq(MesProEdhrBatchExecutionDO::getTenantId, tenantId)
                .eq(MesProEdhrBatchExecutionDO::getId, id));
    }

    default PageResult<MesProEdhrBatchExecutionDO> selectDeviationOptionsPage(
            PageParam pageParam, Long tenantId, String search) {
        LambdaQueryWrapperX<MesProEdhrBatchExecutionDO> query = new LambdaQueryWrapperX<>();
        query.eq(MesProEdhrBatchExecutionDO::getTenantId, tenantId)
                .ne(MesProEdhrBatchExecutionDO::getStatus, BATCH_STATUS_VOIDED)
                .notExists("SELECT 1 FROM mes_pro_edhr_release_transaction rt "
                        + "WHERE rt.tenant_id = mes_pro_edhr_batch_execution.tenant_id "
                        + "AND rt.batch_execution_id = mes_pro_edhr_batch_execution.id "
                        + "AND rt.deleted = 0 AND rt.release_status = 'RELEASED'");
        // Deviations must be traceable from the active-order detail. Exclude legacy/manual
        // batches that have no formal active-order origin from the initiation selector.
        query.exists("SELECT 1 FROM mes_pro_edhr_batch_execution_origin origin "
                + "WHERE origin.tenant_id = mes_pro_edhr_batch_execution.tenant_id "
                + "AND origin.batch_execution_id = mes_pro_edhr_batch_execution.id "
                + "AND origin.deleted = 0 AND origin.active_order_id IS NOT NULL "
                + "AND origin.entry_type IN ('ACTIVE_ORDER_COMPLETION','ACTIVE_ORDER_SCHEDULED',"
                + "'ACTIVE_ORDER_PQC','MANUAL_CONTROLLED_RETRY')");
        if (StrUtil.isNotBlank(search)) {
            query.and(wrapper -> wrapper
                    .like(MesProEdhrBatchExecutionDO::getBatchExecutionCode, search)
                    .or()
                    .like(MesProEdhrBatchExecutionDO::getBatchCode, search));
        }
        query.orderByDesc(MesProEdhrBatchExecutionDO::getId);
        return selectPage(pageParam, query);
    }

    @Update("UPDATE mes_pro_edhr_batch_execution SET provisioning_status = #{status} "
            + "WHERE tenant_id = #{tenantId} AND id = #{id}")
    int updateProvisioningStatus(@Param("tenantId") Long tenantId,
                                 @Param("id") Long id,
                                 @Param("status") String status);

    @Update("""
            UPDATE mes_pro_edhr_batch_execution
            SET status = 20,
                provisioning_status = 'BATCH_READY',
                updater = CAST(#{actorUserId} AS CHAR),
                update_time = NOW()
            WHERE tenant_id = #{tenantId}
              AND id = #{id}
              AND deleted = b'0'
              AND status IN (0, 10, 20)
            """)
    int markActiveOrderPqcReleasedReadyForMarketRelease(@Param("tenantId") Long tenantId,
                                                        @Param("id") Long id,
                                                        @Param("actorUserId") Long actorUserId);

    @Update("""
            UPDATE mes_pro_edhr_batch_execution
            SET status = 60,
                active_context_key = NULL,
                remark = CONCAT(COALESCE(remark, ''), #{reason}),
                updater = CAST(#{actorUserId} AS CHAR),
                update_time = NOW()
            WHERE id = #{id}
              AND deleted = b'0'
              AND status <> 60
            """)
    int voidForVersionUpgrade(@Param("id") Long id,
                              @Param("actorUserId") Long actorUserId,
                              @Param("reason") String reason);

    default MesProEdhrBatchExecutionDO selectByActiveContextKey(String activeContextKey) {
        if (activeContextKey == null || activeContextKey.isBlank()) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .eq(MesProEdhrBatchExecutionDO::getActiveContextKey, activeContextKey)
                .notIn(MesProEdhrBatchExecutionDO::getStatus, BATCH_STATUS_VOIDED));
    }

    default MesProEdhrBatchExecutionDO selectByContext(Long workOrderId, String batchCode, Long routeId) {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .eq(MesProEdhrBatchExecutionDO::getWorkOrderId, workOrderId)
                .eq(MesProEdhrBatchExecutionDO::getBatchCode, batchCode)
                .eq(MesProEdhrBatchExecutionDO::getRouteId, routeId)
                .notIn(MesProEdhrBatchExecutionDO::getStatus, BATCH_STATUS_VOIDED)
                .orderByDesc(MesProEdhrBatchExecutionDO::getId));
    }

    default List<MesProEdhrBatchExecutionDO> selectListByWorkOrderIdAndBatchCode(Long workOrderId,
                                                                                 String batchCode) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .eq(MesProEdhrBatchExecutionDO::getWorkOrderId, workOrderId)
                .eq(MesProEdhrBatchExecutionDO::getBatchCode, batchCode)
                .notIn(MesProEdhrBatchExecutionDO::getStatus, BATCH_STATUS_VOIDED)
                .orderByDesc(MesProEdhrBatchExecutionDO::getId));
    }

    default PageResult<MesProEdhrBatchExecutionDO> selectPage(EdhrBatchExecutionPageReqVO reqVO) {
        return selectPage(reqVO, buildPageQuery(reqVO));
    }

    default List<MesProEdhrBatchExecutionDO> selectList(EdhrBatchExecutionPageReqVO reqVO) {
        return selectList(buildPageQuery(reqVO));
    }

    /** Stable descending keyset scan for predicates that require formal business evidence. */
    default List<MesProEdhrBatchExecutionDO> selectScanWindow(EdhrBatchExecutionPageReqVO reqVO, Long beforeId) {
        var query = buildPageQuery(reqVO);
        if (beforeId != null) {
            query.lt(MesProEdhrBatchExecutionDO::getId, beforeId);
        }
        return selectList(query.last("LIMIT 128"));
    }

    default LambdaQueryWrapperX<MesProEdhrBatchExecutionDO> buildPageQuery(EdhrBatchExecutionPageReqVO reqVO) {
        return buildPageQuery(reqVO, java.util.Set.of());
    }

    default LambdaQueryWrapperX<MesProEdhrBatchExecutionDO> buildPageQuery(
            EdhrBatchExecutionPageReqVO reqVO, java.util.Set<Long> completedFlowIds) {
        LambdaQueryWrapperX<MesProEdhrBatchExecutionDO> queryWrapper = new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .inIfPresent(MesProEdhrBatchExecutionDO::getId, reqVO.getBatchExecutionIds())
                .likeIfPresent(MesProEdhrBatchExecutionDO::getBatchExecutionCode, reqVO.getBatchExecutionCode())
                .eqIfPresent(MesProEdhrBatchExecutionDO::getWorkOrderId, reqVO.getWorkOrderId())
                .likeIfPresent(MesProEdhrBatchExecutionDO::getWorkOrderCode, reqVO.getWorkOrderCode())
                .likeIfPresent(MesProEdhrBatchExecutionDO::getBatchCode, reqVO.getBatchCode())
                .likeIfPresent(MesProEdhrBatchExecutionDO::getProductCode, reqVO.getProductCode())
                .likeIfPresent(MesProEdhrBatchExecutionDO::getProductName, reqVO.getProductName())
                .eqIfPresent(MesProEdhrBatchExecutionDO::getRouteId, reqVO.getRouteId())
                .likeIfPresent(MesProEdhrBatchExecutionDO::getRouteCode, reqVO.getRouteCode())
                .eqIfPresent(MesProEdhrBatchExecutionDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(MesProEdhrBatchExecutionDO::getCreateTime, reqVO.getCreateTime());
        if (StrUtil.isNotBlank(reqVO.getExactBatchCode())) {
            queryWrapper.eq(MesProEdhrBatchExecutionDO::getBatchCode, reqVO.getExactBatchCode().trim());
        }
        if (StrUtil.isNotBlank(reqVO.getMaterialSpecification()) || reqVO.getOrderQuantity() != null) {
            String orderSql = "EXISTS (SELECT 1 FROM mes_pro_work_order w WHERE w.id=mes_pro_edhr_batch_execution.work_order_id"
                    + " AND w.tenant_id=mes_pro_edhr_batch_execution.tenant_id AND w.deleted=0";
            java.util.List<Object> args = new java.util.ArrayList<>();
            if (StrUtil.isNotBlank(reqVO.getMaterialSpecification())) {
                orderSql += " AND LOCATE({0},w.material_specification)>0";
                args.add(reqVO.getMaterialSpecification().trim());
            }
            if (reqVO.getOrderQuantity() != null) {
                orderSql += " AND w.quantity={" + args.size() + "}";
                args.add(reqVO.getOrderQuantity());
            }
            queryWrapper.apply(orderSql + ")", args.toArray());
        }
        // 与 selectHistoryTimes 使用相同的正式来源，不能把同一工单的其他生产周期算进来。
        var joined = reqVO.getJoinedDateRange();
        if (joined != null) {
            queryWrapper.apply("""
                    EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution_origin o
                      JOIN mes_pro_process_pool_active_order a
                        ON a.id=o.active_order_id AND a.tenant_id=o.tenant_id AND a.work_order_id=o.work_order_id
                     WHERE o.tenant_id=mes_pro_edhr_batch_execution.tenant_id AND o.deleted=0
                       AND o.batch_execution_id=mes_pro_edhr_batch_execution.id
                       AND a.joined_at >= {0} AND a.joined_at < {1})
                    """, joined[0].atStartOfDay(), joined[1].plusDays(1).atStartOfDay());
        }
        MesMarketReleaseHandoverMapper.readable(queryWrapper,"mes_pro_edhr_batch_execution.id");
        if (reqVO.getStatuses() != null && !reqVO.getStatuses().isEmpty()) {
            queryWrapper.in(MesProEdhrBatchExecutionDO::getStatus, reqVO.getStatuses());
        }
        if (reqVO.getExcludeStatuses() != null && !reqVO.getExcludeStatuses().isEmpty()) {
            queryWrapper.notIn(MesProEdhrBatchExecutionDO::getStatus, reqVO.getExcludeStatuses());
        }
        if (Boolean.TRUE.equals(reqVO.getExcludeReleased())) {
            queryWrapper.notExists("SELECT 1 FROM mes_pro_edhr_release_transaction rt "
                    + "WHERE rt.tenant_id = mes_pro_edhr_batch_execution.tenant_id "
                    + "AND rt.batch_execution_id = mes_pro_edhr_batch_execution.id "
                    + "AND rt.deleted = 0 "
                    + "AND rt.release_status = 'RELEASED'");
        }
        if (Boolean.TRUE.equals(reqVO.getReleasedOnly())) {
            queryWrapper.and(w -> w.exists(releasedTransactionExistsSql(reqVO.getReleaseApprovedTime()))
                    .or(!completedFlowIds.isEmpty()).in(!completedFlowIds.isEmpty(),
                            MesProEdhrBatchExecutionDO::getId, completedFlowIds));
        }
        if (Boolean.TRUE.equals(reqVO.getCompletedTraceOnly())) {
            queryWrapper.and(wrapper -> wrapper
                    .in(MesProEdhrBatchExecutionDO::getStatus,
                            BATCH_STATUS_ARCHIVED, BATCH_STATUS_REJECTED, BATCH_STATUS_VOIDED)
                    .or()
                    .exists(releasedTransactionExistsSql())
                    .or(!completedFlowIds.isEmpty()).in(!completedFlowIds.isEmpty(),
                            MesProEdhrBatchExecutionDO::getId, completedFlowIds));
        } else {
            queryWrapper.notIn(MesProEdhrBatchExecutionDO::getStatus, BATCH_STATUS_VOIDED);
        }
        QuickFilterUtils.filter(queryWrapper, reqVO.getQuickFilter(), Map.of(
                "batchExecutionCode", QuickFilterUtils.QuickFilterField.text(MesProEdhrBatchExecutionDO::getBatchExecutionCode),
                "workOrderCode", QuickFilterUtils.QuickFilterField.text(MesProEdhrBatchExecutionDO::getWorkOrderCode),
                "batchCode", QuickFilterUtils.QuickFilterField.text(MesProEdhrBatchExecutionDO::getBatchCode),
                "product", QuickFilterUtils.QuickFilterField.text(MesProEdhrBatchExecutionDO::getProductCode),
                "productName", QuickFilterUtils.QuickFilterField.text(MesProEdhrBatchExecutionDO::getProductName),
                "status", QuickFilterUtils.QuickFilterField.integerSelect(MesProEdhrBatchExecutionDO::getStatus),
                "createTime", QuickFilterUtils.QuickFilterField.localDateTimeRange(MesProEdhrBatchExecutionDO::getCreateTime)
        ));
        ListFilterQueryUtils.apply(reqVO, queryWrapper, java.util.Map.ofEntries(
                java.util.Map.entry("batchExecutionCode", text("batch_execution_code")),
                java.util.Map.entry("batchCode", text("batch_code")),
                java.util.Map.entry("createTime", dateTime("create_time")),
                java.util.Map.entry("workOrderCode", text("work_order_code")),
                java.util.Map.entry("product", text("COALESCE(NULLIF(product_name,''),NULLIF(product_code,''),'--')")),
                java.util.Map.entry("route", text("COALESCE(NULLIF(route_name,''),route_code,'')")),
                java.util.Map.entry("status", text("CONCAT(CASE status WHEN 0 THEN '已创建' WHEN 10 THEN '执行中' WHEN 15 THEN '冻结中' WHEN 20 THEN '待关闭' WHEN 25 THEN '需返工' WHEN 30 THEN '已关闭' WHEN 40 THEN '已放行' WHEN 50 THEN '已返工' WHEN 60 THEN '已作废' ELSE COALESCE(CAST(status AS CHAR),'--') END,' ',CASE (SELECT r.release_status FROM mes_pro_edhr_release_transaction r WHERE r.batch_execution_id = mes_pro_edhr_batch_execution.id AND r.tenant_id = mes_pro_edhr_batch_execution.tenant_id AND r.deleted = 0 ORDER BY r.id DESC LIMIT 1) WHEN 'PENDING_APPROVAL' THEN '放行审批中' WHEN 'RELEASED' THEN '已放行' WHEN 'REJECTED' THEN '放行退回' WHEN 'WITHDRAWN' THEN '放行退回' ELSE CASE status WHEN 10 THEN '填写中' WHEN 20 THEN '待关闭' WHEN 25 THEN '待返工' WHEN 30 THEN '待放行' WHEN 40 THEN '已放行' WHEN 50 THEN '放行退回' ELSE '待开始' END END)")),
                java.util.Map.entry("blockedCount", number("blocked_count")),
                java.util.Map.entry("updateTime", dateTime("update_time"))));
        return queryWrapper.orderByDesc(MesProEdhrBatchExecutionDO::getId);
    }

    private String releasedTransactionExistsSql() {
        return releasedTransactionExistsSql(null);
    }

    private String releasedTransactionExistsSql(LocalDateTime[] releaseApprovedTime) {
        String sql = "SELECT 1 FROM mes_pro_edhr_release_transaction rt "
                + "WHERE rt.tenant_id = mes_pro_edhr_batch_execution.tenant_id "
                + "AND rt.batch_execution_id = mes_pro_edhr_batch_execution.id "
                + "AND rt.deleted = 0 "
                + "AND rt.release_status = 'RELEASED'";
        if (releaseApprovedTime == null || releaseApprovedTime.length == 0) {
            return sql;
        }
        LocalDateTime start = releaseApprovedTime.length > 0 ? releaseApprovedTime[0] : null;
        LocalDateTime end = releaseApprovedTime.length > 1 ? releaseApprovedTime[1] : null;
        if (start != null) {
            sql += " AND rt.approved_at >= TIMESTAMP '" + SQL_DATETIME_FORMATTER.format(start) + "'";
        }
        if (end != null) {
            sql += " AND rt.approved_at <= TIMESTAMP '" + SQL_DATETIME_FORMATTER.format(end) + "'";
        }
        return sql;
    }

    default List<MesProEdhrBatchExecutionDO> selectUnarchivedListByBatchCode(String batchCode) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .eq(MesProEdhrBatchExecutionDO::getBatchCode, batchCode)
                .notIn(MesProEdhrBatchExecutionDO::getStatus, 40, 50, BATCH_STATUS_VOIDED)
                .orderByDesc(MesProEdhrBatchExecutionDO::getId));
    }

    default MesProEdhrBatchExecutionDO selectLatestStage4Simulation() {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .like(MesProEdhrBatchExecutionDO::getRemark, "[STAGE4_SIMULATION]")
                .orderByDesc(MesProEdhrBatchExecutionDO::getId)
                .last("LIMIT 1"));
    }

    default MesProEdhrBatchExecutionDO selectLatestStage5Simulation() {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .like(MesProEdhrBatchExecutionDO::getRemark, "[STAGE5_SIMULATION]")
                .orderByDesc(MesProEdhrBatchExecutionDO::getId)
                .last("LIMIT 1"));
    }

    default MesProEdhrBatchExecutionDO selectStage5SimulationByRemark(String remark) {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                .eq(MesProEdhrBatchExecutionDO::getRemark, remark));
    }
}
