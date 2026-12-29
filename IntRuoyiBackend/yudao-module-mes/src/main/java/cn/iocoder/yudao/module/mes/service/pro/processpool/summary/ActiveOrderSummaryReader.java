package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlineActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRow;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_SUMMARY_PENDING;

/** Reads only committed projections. Never run the production or inspection calculators on a list request. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ActiveOrderSummaryReader {
    private static final String FROM = " FROM mes_pro_active_order_summary WHERE tenant_id = :tenant";
    private static final String ORDER = " ORDER BY sort_order, joined_at, active_order_id";
    private final NamedParameterJdbcTemplate jdbc;
    private final MesPackagingLeaderAccess access;
    private final MesReleaseRehearsalService signatureFlows;

    public PageResult<MesTeamLeaderActiveOrderRow> leaderPage(Long leader, PageParam page, Long activeOrderId) {
        var args = leaderScope(leader);
        String where = leaderFrom(args);
        if (activeOrderId != null) {
            where += " AND active_order_id = :id";
            args.addValue("id", activeOrderId);
        }
        long total = jdbc.queryForObject("SELECT COUNT(*)" + where, args, Long.class);
        if (total == 0) return new PageResult<>(List.of(), 0L);
        long start = Math.min((long) page.getPageNo() - 1, (total - 1) / page.getPageSize()) * page.getPageSize();
        args.addValue("size", page.getPageSize()).addValue("start", start);
        return new PageResult<>(leaderRows(where + ORDER + " LIMIT :size OFFSET :start", args), total);
    }

    /** The column filter needs values across all pages, only when the user applies it. */
    public List<MesTeamLeaderActiveOrderRow> leaderList(Long leader) {
        var args = leaderScope(leader);
        return leaderRows(leaderFrom(args) + ORDER, args);
    }

    private MapSqlParameterSource leaderScope(Long leader) {
        var args = scope(leader);
        var completed = signatureFlows.completedActiveOrderIds();
        if (!completed.isEmpty()) args.addValue("completedIds", completed);
        return args;
    }

    private static String leaderFrom(MapSqlParameterSource args) {
        return FROM + " AND leader_visible = 1" + leaderCondition(args)
                + (args.hasValue("completedIds") ? " AND active_order_id NOT IN (:completedIds)" : "");
    }

    public List<MesFrontlineActiveOrderRespVO> production(Long leader) {
        var args = scope(leader);
        return picker("SELECT production_payload" + FROM + " AND production_visible = 1"
                + leaderCondition(args) + ORDER, args);
    }

    public List<MesFrontlineActiveOrderRespVO> pqc() {
        return jdbc.query("SELECT pqc_payload, leader_payload" + FROM
                + " AND pqc_visible = 1 ORDER BY joined_at DESC, active_order_id", tenant(), (rs, i) -> {
            var order = Objects.requireNonNull(JsonUtils.parseObject(rs.getString(1),
                    MesFrontlineActiveOrderRespVO.class), "检验订单选择数据缺失");
            var leader = Objects.requireNonNull(JsonUtils.parseObject(rs.getString(2),
                    MesTeamLeaderActiveOrderRow.class), "生产进度汇总缺失");
            order.setProductionProgressPercent(leader.getReportedProductionProgressPercent());
            return order;
        });
    }

    public void requirePqcVisible(Long activeOrderId) {
        if (!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1" + FROM
                + " AND pqc_visible = 1 AND active_order_id = :id)", tenant().addValue("id", activeOrderId), Boolean.class))) {
            throw new IllegalStateException("订单已不在检验填报范围，请刷新订单列表");
        }
    }

    private MapSqlParameterSource scope(Long leader) {
        Objects.requireNonNull(leader, "缺少负责组长");
        var args = tenant();
        if (!access.isPackagingLeader(leader)) args.addValue("leader", leader);
        return args;
    }

    private static String leaderCondition(MapSqlParameterSource args) {
        return args.hasValue("leader") ? " AND leader_user_id = :leader" : "";
    }

    private MapSqlParameterSource tenant() {
        var args = new MapSqlParameterSource("tenant", TenantContextHolder.getRequiredTenantId());
        if (jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM mes_pro_active_order_dirty WHERE tenant_id = :tenant)",
                args, Boolean.class)) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_SUMMARY_PENDING);
        }
        return args;
    }

    private List<MesFrontlineActiveOrderRespVO> picker(String sql, MapSqlParameterSource args) {
        return jdbc.query(sql, args, (rs, i) -> Objects.requireNonNull(
                JsonUtils.parseObject(rs.getString(1), MesFrontlineActiveOrderRespVO.class), "活跃订单选择数据缺失"));
    }

    private List<MesTeamLeaderActiveOrderRow> leaderRows(String sql, MapSqlParameterSource args) {
        var rows = jdbc.query("SELECT leader_payload" + sql, args, (rs, i) -> Objects.requireNonNull(
                JsonUtils.parseObject(rs.getString(1), MesTeamLeaderActiveOrderRow.class), "活跃订单汇总内容缺失"));
        if (rows.isEmpty()) return rows;
        // Stage-1 links can cross pages. Select the latest visible target, not just the latest on this page.
        Map<Long, MesTeamLeaderActiveOrderRow> sources = rows.stream()
                .collect(Collectors.toMap(MesTeamLeaderActiveOrderRow::getId, Function.identity()));
        args.addValue("sourceIds", sources.keySet());
        jdbc.query("SELECT stage1_source_id, active_order_id, leader_payload" + leaderFrom(args)
                + " AND stage1_source_id IN (:sourceIds) ORDER BY joined_at, active_order_id", args, rs -> {
            sources.get(rs.getLong(1)).setStage1GeneratedActiveOrderId(rs.getLong(2))
                    .setStage1GeneratedWorkOrderCode(JsonUtils.parseObject(rs.getString(3), MesTeamLeaderActiveOrderRow.class)
                            .getWorkOrderCode());
        });
        return rows;
    }
}
