package cn.iocoder.yudao.module.mes.service.pro.lossreason;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesRouteStartProductionLeaderAuthorizationService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** 本人负责工序的即时损耗原因关联。报工会话保留当次使用的原因快照。 */
@Service
public class MesProLossReasonBindingService {
    @Resource private MesRouteStartProductionLeaderAuthorizationService authorization;
    @Resource private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper processMapper;

    @Resource private MesProLossReasonService reasons;

    public record ProcessOption(Long routeId, Long routeProcessId, String label) {}
    public List<ProcessOption> processes() {
        var routes = authorization.listResponsibleRoutes(SecurityFrameworkUtils.getLoginUserId());
        Map<Long, String> names = new HashMap<>();
        routes.forEach(r -> names.put(r.getId(), r.getName()));
        return authorization.listAuthorizedRouteProcesses(SecurityFrameworkUtils.getLoginUserId()).stream()
                .filter(p -> names.containsKey(p.getRouteId()))
                .map(p -> {
                    var detail = processMapper.selectById(p.getProcessId());
                    if (detail == null) throw MesProLossReasonService.invalid("工序信息缺失，请核对路线配置");
                    return new ProcessOption(p.getRouteId(), p.getId(), names.get(p.getRouteId())
                            + " / " + detail.getName());
                }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long bind(Long routeProcessId, Long reasonId, String reasonName) {
        Long user = SecurityFrameworkUtils.getLoginUserId();
        authorization.assertCanMaintainRouteProcess(user, routeProcessId);
        var process = authorization.listAuthorizedRouteProcesses(user).stream()
                .filter(p -> Objects.equals(p.getId(), routeProcessId)).findFirst()
                .orElseThrow(() -> MesProLossReasonService.invalid("无权维护该工序"));
        var reason = reasonId == null ? reasons.create(List.of(reasonName)).get(0)
                : reasons.list(null).stream().filter(r -> Objects.equals(r.id(), reasonId)).findFirst()
                .orElseThrow(() -> MesProLossReasonService.invalid("损耗原因不存在"));
        Long tenant = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        Long id = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        try {
            jdbc.update("INSERT INTO mes_pro_loss_reason_direct_binding "
                    + "(id,tenant_id,route_id,route_process_id,process_id,reason_id,creator) VALUES (?,?,?,?,?,?,?)",
                    id, tenant, process.getRouteId(), routeProcessId, process.getProcessId(), reason.id(), user.toString());
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            throw MesProLossReasonService.invalid("该工序已关联此损耗原因");
        }
        return id;
    }

    /** Explicit live additions, scoped by tenant and full route/process identity. */
    public List<cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDefectReasonOption> available(
            Long routeId, Long routeProcessId, Long processId) {
        return jdbc.query("SELECT r.id,r.reason_code,r.reason_name FROM mes_pro_loss_reason_direct_binding b "
                + "JOIN mes_pro_loss_reason r ON r.id=b.reason_id AND r.tenant_id=b.tenant_id "
                + "WHERE b.tenant_id=? AND b.route_id=? AND b.route_process_id=? AND b.process_id=? ORDER BY b.id",
                (rs, index) -> new cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDefectReasonOption(
                        rs.getLong(1), "LOSS", rs.getString(2), rs.getString(3)),
                cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId(),
                routeId, routeProcessId, processId);
    }
}
