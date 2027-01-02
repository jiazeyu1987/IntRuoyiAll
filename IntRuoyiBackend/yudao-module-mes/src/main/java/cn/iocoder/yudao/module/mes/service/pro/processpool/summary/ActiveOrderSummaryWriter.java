package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlineActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineExecutionStateGuard;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineOrderProjectCodeService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlinePqcContextService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineReworkContextService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Materialize formal business calculations, independently of the identity of the user who made the edit. */
@Service
@RequiredArgsConstructor
public class ActiveOrderSummaryWriter {
    private static final int BATCH_SIZE = 100;
    private final NamedParameterJdbcTemplate jdbc;
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesTeamLeaderActiveOrderService leaders;
    private final MesFrontlinePqcContextService inspections;
    private final MesFrontlineOrderProjectCodeService projects;
    private final MesFrontlineReworkContextService rework;
    private final MesProWorkOrderMapper workOrders;
    private final MesReportAllocationReleaseStateService releases;
    private final MesProEdhrNonconformanceReviewMapper reviews;

    @Transactional(propagation = Propagation.MANDATORY)
    public void flushCurrentTransaction() {
        // Our transaction already holds the write locks on these keys. Avoid taking a gap lock
        // on other connections' inserts while projecting this transaction's changes.
        while (flush("writer = CONNECTION_ID()", Map.of(), false) == BATCH_SIZE) { /* next batch */ }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void flushCommitted(long connection) {
        while (flush("writer = :connection", Map.of("connection", connection), true) == BATCH_SIZE) { /* next batch */ }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int initializeBatch() {
        return flush("1 = 1", Map.of(), true);
    }

    /** Maintenance uses the same calculation and locking as business writes, never a list-read fallback. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void rebuild(long tenant, long id) {
        jdbc.getJdbcTemplate().update("""
                INSERT INTO mes_pro_active_order_dirty (tenant_id,active_order_id,writer)
                SELECT tenant_id,id,CONNECTION_ID() FROM mes_pro_process_pool_active_order
                WHERE tenant_id=? AND id=?
                ON DUPLICATE KEY UPDATE writer=CONNECTION_ID()
                """, tenant, id);
        if (flush("tenant_id=:tenant AND active_order_id=:id", Map.of("tenant", tenant, "id", id), true) != 1) {
            throw new IllegalArgumentException("找不到指定租户的活跃订单：" + id);
        }
    }

    private int flush(String where, Map<String, ?> params, boolean lock) {
        var keys = jdbc.query("SELECT tenant_id, active_order_id FROM mes_pro_active_order_dirty WHERE " + where
                + " ORDER BY tenant_id, active_order_id LIMIT " + BATCH_SIZE + (lock ? " FOR UPDATE" : ""), params,
                (rs, i) -> new Key(rs.getLong(1), rs.getLong(2)));
        keys.stream().collect(Collectors.groupingBy(Key::tenant, Collectors.mapping(Key::id, Collectors.toList())))
                .forEach((tenant, ids) -> TenantUtils.execute(tenant, () ->
                        DataPermissionUtils.executeIgnore(() -> refresh(tenant, ids))));
        return keys.size();
    }

    private record Key(long tenant, long id) {}

    // 两个入口提交事件前都会校验工单冻结。放行锁仅针对当前活跃订单，不能误挡同工单的返工轮次。
    private List<MesProcessPoolActiveOrderDO> executableOrders(List<MesProcessPoolActiveOrderDO> active) {
        var open = active.stream().filter(MesFrontlineExecutionStateGuard::isOpenActiveOrder).toList();
        if (open.isEmpty()) return List.of();
        var ids = open.stream().map(MesProcessPoolActiveOrderDO::getId).toList();
        var locked = releases.findReleaseApplicationLockedActiveOrderIds(ids);
        var workIds = open.stream().map(MesProcessPoolActiveOrderDO::getWorkOrderId).distinct().toList();
        var byId = workOrders.selectListByIds(workIds).stream()
                .collect(Collectors.toMap(MesProWorkOrderDO::getId, Function.identity()));
        var frozen = reviews.selectBlockingByWorkOrderIds(workIds).stream()
                .map(MesProEdhrNonconformanceReviewDO::getWorkOrderId).collect(Collectors.toSet());
        return open.stream()
                .filter(o -> !locked.contains(o.getId()) && !frozen.contains(o.getWorkOrderId()))
                .filter(o -> MesFrontlineExecutionStateGuard.isExecutableWorkOrder(
                        byId.get(o.getWorkOrderId()), o.getTenantId()))
                .toList();
    }

    private void refresh(long tenant, List<Long> ids) {
        var args = Map.of("tenant", tenant, "ids", ids);
        var previous = new HashMap<Long, Long>();
        jdbc.query("SELECT active_order_id, revision FROM mes_pro_active_order_summary "
                + "WHERE tenant_id = :tenant AND active_order_id IN (:ids)", args, rs -> {
            previous.put(rs.getLong(1), rs.getLong(2));
        });
        var active = orders.selectByIds(ids).stream().filter(o -> "ACTIVE".equals(o.getActiveStatus())).toList();
        if (active.stream().anyMatch(o -> !Objects.equals(o.getTenantId(), tenant) || !ids.contains(o.getId()))) {
            throw new IllegalStateException("活跃订单汇总来源与租户或订单不一致");
        }
        var rows = leaders.projectActiveOrders(active).stream()
                .collect(Collectors.toMap(row -> row.getId(), Function.identity()));
        var voided = jdbc.queryForList("""
                SELECT n.active_order_id FROM mes_pro_edhr_nonconformance_review n
                JOIN mes_pro_process_pool_active_order a ON a.id=n.active_order_id AND a.tenant_id=n.tenant_id
                    AND a.work_order_id=n.work_order_id
                WHERE n.tenant_id=:tenant AND n.active_order_id IN (:ids) AND n.deleted=0
                    AND n.review_status='closed' AND n.disposition='void'
                """, args, Long.class);
        var executable = executableOrders(active);
        var production = executable.stream()
                .filter(o -> !voided.contains(o.getId()))
                .map(o -> Objects.requireNonNull(rows.get(o.getId()), "活跃订单缺少组长汇总"))
                .filter(row -> !Boolean.TRUE.equals(row.getReadBlocked()))
                .map(ActiveOrderListPayload::production)
                .collect(Collectors.toMap(MesFrontlineActiveOrderRespVO::getActiveOrderId, Function.identity()));
        var pqcFrozen = reviews.selectBlockingPqcSubmissionsByActiveOrderIds(
                        executable.stream().map(MesProcessPoolActiveOrderDO::getId).toList()).stream()
                .map(MesProEdhrNonconformanceReviewDO::getActiveOrderId).collect(Collectors.toSet());
        var inspectable = executable.stream().filter(o -> !pqcFrozen.contains(o.getId())).toList();
        var pqc = inspections.projectActiveOrders(inspectable).stream()
                .filter(candidate -> !candidate.readBlocked())
                .map(ActiveOrderListPayload::pqc)
                .collect(Collectors.toMap(MesFrontlineActiveOrderRespVO::getActiveOrderId, Function.identity()));
        var candidates = new ArrayList<>(production.values());
        candidates.addAll(pqc.values());
        var codes = projects.resolve(candidates.stream().map(MesFrontlineActiveOrderRespVO::getActiveOrderId).distinct().toList());
        candidates.forEach(row -> row.setDccProjectCode(codes.get(row.getActiveOrderId())));
        rework.enrich(candidates);

        // In REPEATABLE READ a writer may have started before a competing transaction committed.
        // Never publish calculations from that older snapshot over the newer committed revision.
        previous.forEach((id, revision) -> {
            if (jdbc.getJdbcTemplate().update("DELETE FROM mes_pro_active_order_summary "
                    + "WHERE tenant_id=? AND active_order_id=? AND revision=?", tenant, id, revision) != 1) {
                throw new ServiceException(409, "活跃订单已被其他操作更新。请刷新并核对最新记录，确认未提交后再重试。");
            }
        });
        for (var order : active) {
            Long id = order.getId();
            var row = Objects.requireNonNull(rows.get(id), "活跃订单缺少组长汇总");
            row.setStage1GeneratedActiveOrderId(null).setStage1GeneratedWorkOrderCode(null);
            Long source = null;
            if (Boolean.TRUE.equals(order.getSimulated()) && "STAGE1".equals(order.getSimulationStage())) {
                String remark = jdbc.getJdbcTemplate().queryForObject(
                        "SELECT remark FROM mes_pro_work_order WHERE tenant_id=? AND id=? AND deleted=0",
                        String.class, tenant, order.getWorkOrderId());
                source = MesTeamLeaderActiveOrderServiceImpl.sourceActiveOrderIdFromStage1Marker(remark, order.getLeaderUserId());
            }
            jdbc.getJdbcTemplate().update("""
                    INSERT INTO mes_pro_active_order_summary
                    (tenant_id,active_order_id,leader_user_id,work_order_id,sort_order,joined_at,
                     leader_visible,production_visible,pqc_visible,leader_payload,production_payload,pqc_payload,
                     stage1_source_id,revision,refreshed_at)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,NOW(6))
                    """, tenant, id, order.getLeaderUserId(), order.getWorkOrderId(), order.getSortOrder(),
                    order.getJoinedAt(), !voided.contains(id), production.containsKey(id), pqc.containsKey(id),
                    JsonUtils.toJsonString(row), payload(production.get(id)), payload(pqc.get(id)),
                    id.equals(source) ? null : source, previous.getOrDefault(id, 0L) + 1);
        }
        if (jdbc.update("DELETE FROM mes_pro_active_order_dirty WHERE tenant_id=:tenant AND active_order_id IN (:ids)",
                args) != ids.size()) throw new IllegalStateException("活跃订单汇总同步集合已变化");
    }

    private static String payload(MesFrontlineActiveOrderRespVO row) {
        return row == null ? null : JsonUtils.toJsonString(row);
    }
}
