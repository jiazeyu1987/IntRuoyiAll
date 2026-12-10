package cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QuickFilterUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo.MesProScheduleOrderPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO;
import cn.iocoder.yudao.module.mes.enums.pro.MesProScheduleOrderCompletionFilterEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProScheduleOrderStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import cn.hutool.core.collection.CollUtil;

/**
 * MES 排产工单 Mapper
 */
@Mapper
public interface MesProScheduleOrderMapper extends BaseMapperX<MesProScheduleOrderDO> {

    java.util.Map<String, ListFilterQueryUtils.Field> LIST_FILTER_FIELDS = java.util.Map.ofEntries(
            java.util.Map.entry("id", ListFilterQueryUtils.number("id")),
            java.util.Map.entry("code", ListFilterQueryUtils.text("code")),
            java.util.Map.entry("workOrderId", ListFilterQueryUtils.number("work_order_id")),
            java.util.Map.entry("erpWorkOrderCode", ListFilterQueryUtils.text("erp_work_order_code")),
            java.util.Map.entry("productId", ListFilterQueryUtils.number("product_id")),
            java.util.Map.entry("quantity", ListFilterQueryUtils.number("quantity")),
            java.util.Map.entry("promiseDate", ListFilterQueryUtils.date("promise_date")),
            java.util.Map.entry("priorityNo", ListFilterQueryUtils.number("priority_no")),
            java.util.Map.entry("status", ListFilterQueryUtils.number("status")),
            java.util.Map.entry("diffStatus", ListFilterQueryUtils.number("diff_status")),
            java.util.Map.entry("riskStatus", ListFilterQueryUtils.number("risk_status")),
            java.util.Map.entry("routeStatus", ListFilterQueryUtils.number("route_status")),
            java.util.Map.entry("autoSchedulable", ListFilterQueryUtils.bool("auto_schedulable")),
            java.util.Map.entry("routeId", ListFilterQueryUtils.number("route_id")),
            java.util.Map.entry("routeVersionId", ListFilterQueryUtils.number("route_version_id")),
            java.util.Map.entry("routeVersion", ListFilterQueryUtils.text("route_version")),
            java.util.Map.entry("scheduleConfigVersion", ListFilterQueryUtils.text("schedule_config_version")),
            java.util.Map.entry("latestStartTime", ListFilterQueryUtils.dateTime("latest_start_time")),
            java.util.Map.entry("plannedStartTime", ListFilterQueryUtils.dateTime("planned_start_time")),
            java.util.Map.entry("plannedEndTime", ListFilterQueryUtils.dateTime("planned_end_time")),
            java.util.Map.entry("startRiskFlag", ListFilterQueryUtils.bool("start_risk_flag")),
            java.util.Map.entry("delayRiskFlag", ListFilterQueryUtils.bool("delay_risk_flag")),
            java.util.Map.entry("totalQuantity", ListFilterQueryUtils.number("total_quantity")),
            java.util.Map.entry("completedQuantity", ListFilterQueryUtils.number("completed_quantity")),
            java.util.Map.entry("uncompletedQuantity", ListFilterQueryUtils.number("uncompleted_quantity")),
            java.util.Map.entry("progressPercent", ListFilterQueryUtils.number("progress_percent")),
            java.util.Map.entry("frozen", ListFilterQueryUtils.bool("frozen")),
            java.util.Map.entry("frozenTime", ListFilterQueryUtils.dateTime("frozen_time")),
            java.util.Map.entry("frozenBy", ListFilterQueryUtils.number("frozen_by")),
            java.util.Map.entry("freezeReason", ListFilterQueryUtils.text("freeze_reason")),
            java.util.Map.entry("manualFinished", ListFilterQueryUtils.bool("manual_finished")),
            java.util.Map.entry("manualFinishedTime", ListFilterQueryUtils.dateTime("manual_finished_time")),
            java.util.Map.entry("manualFinishedBy", ListFilterQueryUtils.number("manual_finished_by")),
            java.util.Map.entry("manualFinishedReason", ListFilterQueryUtils.text("manual_finished_reason")),
            java.util.Map.entry("removedFromSchedule", ListFilterQueryUtils.bool("removed_from_schedule")),
            java.util.Map.entry("removedFromScheduleTime", ListFilterQueryUtils.dateTime("removed_from_schedule_time")),
            java.util.Map.entry("removedFromScheduleBy", ListFilterQueryUtils.number("removed_from_schedule_by")),
            java.util.Map.entry("removedFromScheduleReason", ListFilterQueryUtils.text("removed_from_schedule_reason")),
            java.util.Map.entry("removedFromScheduleStatus", ListFilterQueryUtils.number("removed_from_schedule_status")),
            java.util.Map.entry("reentryBlocked", ListFilterQueryUtils.bool("reentry_blocked")),
            java.util.Map.entry("sourceSnapshotJson", ListFilterQueryUtils.text("source_snapshot_json")),
            java.util.Map.entry("routeSnapshotJson", ListFilterQueryUtils.text("route_snapshot_json")),
            java.util.Map.entry("capacitySnapshotJson", ListFilterQueryUtils.text("capacity_snapshot_json")),
            java.util.Map.entry("remark", ListFilterQueryUtils.text("remark")),
            java.util.Map.entry("createTime", ListFilterQueryUtils.dateTime("create_time")),
            java.util.Map.entry("creator", ListFilterQueryUtils.text("creator")),
            java.util.Map.entry("productCode", ListFilterQueryUtils.text("(SELECT x.code FROM mes_md_item x WHERE x.id=mes_pro_schedule_order.product_id AND x.tenant_id=mes_pro_schedule_order.tenant_id AND x.deleted=0)")),
            java.util.Map.entry("productSpecification", ListFilterQueryUtils.text("(SELECT x.specification FROM mes_md_item x WHERE x.id=mes_pro_schedule_order.product_id AND x.tenant_id=mes_pro_schedule_order.tenant_id AND x.deleted=0)")),
            java.util.Map.entry("productName", ListFilterQueryUtils.text("(SELECT x.name FROM mes_md_item x WHERE x.id=mes_pro_schedule_order.product_id AND x.tenant_id=mes_pro_schedule_order.tenant_id AND x.deleted=0)")),
            java.util.Map.entry("productionMaterialList", ListFilterQueryUtils.text("COALESCE(JSON_UNQUOTE(CONCAT(CHAR(34),REPLACE(SUBSTRING(CAST((SELECT JSON_ARRAYAGG(x.source_bill_no) OVER(ORDER BY x.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list x WHERE x.work_order_id=mes_pro_schedule_order.work_order_id AND x.tenant_id=mes_pro_schedule_order.tenant_id AND x.deleted=0 AND x.source_bill_no IS NOT NULL AND x.source_bill_no<>'' AND NOT EXISTS(SELECT 1 FROM mes_kingdee_production_material_list y WHERE y.work_order_id=x.work_order_id AND y.tenant_id=x.tenant_id AND y.deleted=0 AND y.source_bill_no=x.source_bill_no AND y.id<x.id) LIMIT 1) AS CHAR),3,CHAR_LENGTH(CAST((SELECT JSON_ARRAYAGG(x.source_bill_no) OVER(ORDER BY x.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list x WHERE x.work_order_id=mes_pro_schedule_order.work_order_id AND x.tenant_id=mes_pro_schedule_order.tenant_id AND x.deleted=0 AND x.source_bill_no IS NOT NULL AND x.source_bill_no<>'' AND NOT EXISTS(SELECT 1 FROM mes_kingdee_production_material_list y WHERE y.work_order_id=x.work_order_id AND y.tenant_id=x.tenant_id AND y.deleted=0 AND y.source_bill_no=x.source_bill_no AND y.id<x.id) LIMIT 1) AS CHAR))-4),CONCAT(CHAR(34),', ',CHAR(34)), '、'),CHAR(34))),'')"))
    );



    default PageResult<MesProScheduleOrderDO> selectPage(MesProScheduleOrderPageReqVO reqVO) {
        return selectPageByProductIds(reqVO, null);
    }

    default PageResult<MesProScheduleOrderDO> selectPageByProductIds(MesProScheduleOrderPageReqVO reqVO,
                                                                     Collection<Long> productIds) {
        LambdaQueryWrapperX<MesProScheduleOrderDO> queryWrapper = new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .likeIfPresent(MesProScheduleOrderDO::getCode, reqVO.getCode())
                .likeIfPresent(MesProScheduleOrderDO::getErpWorkOrderCode, reqVO.getErpWorkOrderCode())
                .eqIfPresent(MesProScheduleOrderDO::getWorkOrderId, reqVO.getWorkOrderId())
                .eqIfPresent(MesProScheduleOrderDO::getProductId, reqVO.getProductId())
                .inIfPresent(MesProScheduleOrderDO::getProductId, productIds)
                .eqIfPresent(MesProScheduleOrderDO::getDiffStatus, reqVO.getDiffStatus())
                .betweenIfPresent(MesProScheduleOrderDO::getPromiseDate, reqVO.getPromiseDate());
        queryWrapper.eq(MesProScheduleOrderDO::getRemovedFromSchedule,
                Boolean.TRUE.equals(reqVO.getRemovedFromSchedule()));
        if (MesProScheduleOrderCompletionFilterEnum.INCOMPLETE.getValue().equals(reqVO.getCompletionFilter())) {
            queryWrapper.in(MesProScheduleOrderDO::getStatus,
                    MesProScheduleOrderStatusEnum.PREPARE.getStatus(),
                    MesProScheduleOrderStatusEnum.SCHEDULED.getStatus(),
                    MesProScheduleOrderStatusEnum.IN_PROGRESS.getStatus());
        } else if (MesProScheduleOrderCompletionFilterEnum.COMPLETED.getValue().equals(reqVO.getCompletionFilter())) {
            queryWrapper.eq(MesProScheduleOrderDO::getStatus, MesProScheduleOrderStatusEnum.FINISHED.getStatus());
        } else if (reqVO.getCompletionFilter() == null) {
            queryWrapper.eqIfPresent(MesProScheduleOrderDO::getStatus, reqVO.getStatus());
        }
        QuickFilterUtils.filter(queryWrapper, reqVO.getQuickFilter(), Map.of(
                "code", QuickFilterUtils.QuickFilterField.text(MesProScheduleOrderDO::getCode),
                "erpWorkOrderCode", QuickFilterUtils.QuickFilterField.text(MesProScheduleOrderDO::getErpWorkOrderCode),
                "promiseDate", QuickFilterUtils.QuickFilterField.localDateRange(MesProScheduleOrderDO::getPromiseDate),
                "status", QuickFilterUtils.QuickFilterField.integerSelect(MesProScheduleOrderDO::getStatus)
        ));
        if (CollUtil.isNotEmpty(reqVO.getResolvedCurrentProcessFilterIds())) {
            String placeholders = java.util.stream.IntStream.range(0, reqVO.getResolvedCurrentProcessFilterIds().size())
                    .mapToObj(i -> "{" + i + "}").collect(java.util.stream.Collectors.joining(","));
            queryWrapper.apply("EXISTS (SELECT 1 FROM mes_pro_schedule_order_process sp "
                    + "JOIN mes_pro_route_process rp ON rp.id=sp.route_process_id "
                    + "AND rp.route_id=mes_pro_schedule_order.route_id AND rp.tenant_id=sp.tenant_id "
                    + "WHERE sp.schedule_order_id=mes_pro_schedule_order.id "
                    + "AND sp.tenant_id=mes_pro_schedule_order.tenant_id AND sp.deleted=0 AND sp.enabled=1 "
                    + "AND (sp.progress_percent IS NULL OR sp.progress_percent<100) "
                    + "AND rp.process_id IN (" + placeholders + "))", reqVO.getResolvedCurrentProcessFilterIds().toArray());
        }
        if (reqVO.getResolvedSourceScheduleOrderIds() != null) {
            if (reqVO.getResolvedSourceScheduleOrderIds().isEmpty()) throw new IllegalArgumentException("来源订单范围不能为空");
            queryWrapper.in(MesProScheduleOrderDO::getId, reqVO.getResolvedSourceScheduleOrderIds());
        }
        applyPageSort(queryWrapper, reqVO);
        return selectPage(reqVO, ListFilterQueryUtils.apply(reqVO, queryWrapper, MesScheduleOrderListFilters.augment(LIST_FILTER_FIELDS)));
    }

    default void applyPageSort(LambdaQueryWrapperX<MesProScheduleOrderDO> queryWrapper,
                               MesProScheduleOrderPageReqVO reqVO) {
        boolean hasSortField = hasText(reqVO.getSortField());
        boolean hasSortOrder = hasText(reqVO.getSortOrder());
        if (hasSortField != hasSortOrder) {
            throw new IllegalArgumentException("排产工单排序字段和方向必须同时提供");
        }
        if (!hasSortField) {
            queryWrapper.orderByAsc(MesProScheduleOrderDO::getPromiseDate)
                    .orderByAsc(MesProScheduleOrderDO::getPriorityNo)
                    .orderByAsc(MesProScheduleOrderDO::getId);
            return;
        }
        if (!"priorityNo".equals(reqVO.getSortField())) {
            throw new IllegalArgumentException("排产工单排序字段不支持: " + reqVO.getSortField());
        }
        if ("asc".equals(reqVO.getSortOrder())) {
            queryWrapper.orderByAsc(MesProScheduleOrderDO::getPriorityNo);
        } else if ("desc".equals(reqVO.getSortOrder())) {
            queryWrapper.orderByDesc(MesProScheduleOrderDO::getPriorityNo);
        } else {
            throw new IllegalArgumentException("排产工单排序方向不支持: " + reqVO.getSortOrder());
        }
        queryWrapper.orderByAsc(MesProScheduleOrderDO::getPromiseDate)
                .orderByAsc(MesProScheduleOrderDO::getId);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    default MesProScheduleOrderDO selectEffectiveByWorkOrderId(Long workOrderId) {
        return selectOne(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .eq(MesProScheduleOrderDO::getWorkOrderId, workOrderId)
                .and(wrapper -> wrapper.eq(MesProScheduleOrderDO::getRemovedFromSchedule, Boolean.FALSE)
                        .or().eq(MesProScheduleOrderDO::getReentryBlocked, Boolean.TRUE))
                .ne(MesProScheduleOrderDO::getStatus, MesProScheduleOrderStatusEnum.FINISHED.getStatus())
                .ne(MesProScheduleOrderDO::getStatus, MesProScheduleOrderStatusEnum.CANCELED.getStatus())
                .orderByAsc(MesProScheduleOrderDO::getRemovedFromSchedule)
                .orderByDesc(MesProScheduleOrderDO::getId)
                .last("LIMIT 1"));
    }

    default MesProScheduleOrderDO selectByIdForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .eq(MesProScheduleOrderDO::getId, id)
                .last("FOR UPDATE"));
    }

    default List<MesProScheduleOrderDO> selectListByWorkOrderIds(Collection<Long> workOrderIds) {
        if (workOrderIds == null || workOrderIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .in(MesProScheduleOrderDO::getWorkOrderId, workOrderIds)
                .orderByDesc(MesProScheduleOrderDO::getId));
    }

    @Select("SELECT MAX(code) FROM mes_pro_schedule_order "
            + "WHERE deleted = b'0' AND code LIKE CONCAT(#{prefix}, '%')")
    String selectMaxCodeByPrefix(String prefix);

    @Select("SELECT MAX(route_version) FROM mes_pro_schedule_order "
            + "WHERE deleted = b'0' AND route_version LIKE CONCAT(#{prefix}, '%')")
    String selectMaxRouteVersionByPrefix(String prefix);

    default List<MesProScheduleOrderDO> selectListByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .in(MesProScheduleOrderDO::getId, ids)
                .orderByDesc(MesProScheduleOrderDO::getId));
    }

    default List<MesProScheduleOrderDO> selectEffectiveListByWorkOrderIds(Collection<Long> workOrderIds) {
        if (workOrderIds == null || workOrderIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .in(MesProScheduleOrderDO::getWorkOrderId, workOrderIds)
                .and(wrapper -> wrapper.eq(MesProScheduleOrderDO::getRemovedFromSchedule, Boolean.FALSE)
                        .or().eq(MesProScheduleOrderDO::getReentryBlocked, Boolean.TRUE))
                .ne(MesProScheduleOrderDO::getStatus, MesProScheduleOrderStatusEnum.FINISHED.getStatus())
                .ne(MesProScheduleOrderDO::getStatus, MesProScheduleOrderStatusEnum.CANCELED.getStatus())
                .orderByDesc(MesProScheduleOrderDO::getId));
    }

    default List<MesProScheduleOrderDO> selectListForNightlyReplan() {
        return selectList(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .in(MesProScheduleOrderDO::getStatus,
                        MesProScheduleOrderStatusEnum.PREPARE.getStatus(),
                        MesProScheduleOrderStatusEnum.SCHEDULED.getStatus(),
                        MesProScheduleOrderStatusEnum.IN_PROGRESS.getStatus())
                .eq(MesProScheduleOrderDO::getRemovedFromSchedule, Boolean.FALSE)
                .eq(MesProScheduleOrderDO::getFrozen, Boolean.FALSE)
                .notExists("SELECT 1 FROM mes_pro_work_order wo WHERE wo.id = mes_pro_schedule_order.work_order_id"
                        + " AND wo.tenant_id = mes_pro_schedule_order.tenant_id"
                        + " AND wo.deleted = false AND wo.temporary_frozen = true")
                .orderByAsc(MesProScheduleOrderDO::getPromiseDate)
                .orderByAsc(MesProScheduleOrderDO::getPriorityNo)
                .orderByAsc(MesProScheduleOrderDO::getId));
    }

    default List<MesProScheduleOrderDO> selectListForProcessWip() {
        return selectList(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .in(MesProScheduleOrderDO::getStatus,
                        MesProScheduleOrderStatusEnum.PREPARE.getStatus(),
                        MesProScheduleOrderStatusEnum.SCHEDULED.getStatus(),
                        MesProScheduleOrderStatusEnum.IN_PROGRESS.getStatus())
                .eq(MesProScheduleOrderDO::getRemovedFromSchedule, Boolean.FALSE)
                .eq(MesProScheduleOrderDO::getFrozen, Boolean.FALSE)
                .orderByAsc(MesProScheduleOrderDO::getPromiseDate)
                .orderByAsc(MesProScheduleOrderDO::getPriorityNo)
                .orderByAsc(MesProScheduleOrderDO::getId));
    }

    default List<MesProScheduleOrderDO> selectListWithoutRoute() {
        return selectList(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .eq(MesProScheduleOrderDO::getRemovedFromSchedule, Boolean.FALSE)
                .eq(MesProScheduleOrderDO::getAutoSchedulable, Boolean.FALSE)
                .isNull(MesProScheduleOrderDO::getRouteId)
                .orderByAsc(MesProScheduleOrderDO::getPromiseDate)
                .orderByAsc(MesProScheduleOrderDO::getId));
    }

    default List<MesProScheduleOrderDO> selectAutoSchedulableByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProScheduleOrderDO>()
                .in(MesProScheduleOrderDO::getId, ids)
                .in(MesProScheduleOrderDO::getStatus,
                        MesProScheduleOrderStatusEnum.PREPARE.getStatus(),
                        MesProScheduleOrderStatusEnum.SCHEDULED.getStatus(),
                        MesProScheduleOrderStatusEnum.IN_PROGRESS.getStatus())
                .eq(MesProScheduleOrderDO::getRemovedFromSchedule, Boolean.FALSE)
                .eq(MesProScheduleOrderDO::getAutoSchedulable, Boolean.TRUE)
                .eq(MesProScheduleOrderDO::getFrozen, Boolean.FALSE)
                .notExists("SELECT 1 FROM mes_pro_work_order wo WHERE wo.id = mes_pro_schedule_order.work_order_id"
                        + " AND wo.tenant_id = mes_pro_schedule_order.tenant_id"
                        + " AND wo.deleted = false AND wo.temporary_frozen = true")
                .orderByAsc(MesProScheduleOrderDO::getPromiseDate)
                .orderByAsc(MesProScheduleOrderDO::getPriorityNo)
                .orderByAsc(MesProScheduleOrderDO::getId));
    }

    default int updateProgress(Long id, BigDecimal completedQuantity, BigDecimal uncompletedQuantity,
            BigDecimal progressPercent) {
        MesProScheduleOrderDO updateObj = new MesProScheduleOrderDO();
        updateObj.setId(id);
        updateObj.setCompletedQuantity(completedQuantity);
        updateObj.setUncompletedQuantity(uncompletedQuantity);
        updateObj.setProgressPercent(progressPercent);
        return updateById(updateObj);
    }

    default int updateProgressSummary(Long id, BigDecimal totalQuantity, BigDecimal completedQuantity,
            BigDecimal uncompletedQuantity, BigDecimal progressPercent, Integer status) {
        MesProScheduleOrderDO updateObj = new MesProScheduleOrderDO();
        updateObj.setId(id);
        updateObj.setTotalQuantity(totalQuantity);
        updateObj.setCompletedQuantity(completedQuantity);
        updateObj.setUncompletedQuantity(uncompletedQuantity);
        updateObj.setProgressPercent(progressPercent);
        updateObj.setStatus(status);
        if (completedQuantity != null && completedQuantity.compareTo(BigDecimal.ZERO) > 0) {
            updateObj.setReentryBlocked(Boolean.TRUE);
        }
        return updateById(updateObj);
    }

    default int clearManualFinishAndUpdateProgress(Long id, Integer status, BigDecimal totalQuantity,
            BigDecimal completedQuantity, BigDecimal uncompletedQuantity, BigDecimal progressPercent) {
        return update(null, new LambdaUpdateWrapper<MesProScheduleOrderDO>()
                .eq(MesProScheduleOrderDO::getId, id)
                .set(MesProScheduleOrderDO::getManualFinished, Boolean.FALSE)
                .set(MesProScheduleOrderDO::getManualFinishedTime, null)
                .set(MesProScheduleOrderDO::getManualFinishedBy, null)
                .set(MesProScheduleOrderDO::getManualFinishedReason, null)
                .set(MesProScheduleOrderDO::getStatus, status)
                .set(MesProScheduleOrderDO::getTotalQuantity, totalQuantity)
                .set(MesProScheduleOrderDO::getCompletedQuantity, completedQuantity)
                .set(MesProScheduleOrderDO::getUncompletedQuantity, uncompletedQuantity)
                .set(MesProScheduleOrderDO::getProgressPercent, progressPercent));
    }

    default int clearFrozen(Long id) {
        // 传入实体，使用与冻结相同的应用审计字段填充器；wrapper 显式清空冻结附属字段。
        return update(new MesProScheduleOrderDO(), new LambdaUpdateWrapper<MesProScheduleOrderDO>()
                .eq(MesProScheduleOrderDO::getId, id)
                .set(MesProScheduleOrderDO::getFrozen, Boolean.FALSE)
                .set(MesProScheduleOrderDO::getFrozenTime, null)
                .set(MesProScheduleOrderDO::getFrozenBy, null)
                .set(MesProScheduleOrderDO::getFreezeReason, null));
    }

}
