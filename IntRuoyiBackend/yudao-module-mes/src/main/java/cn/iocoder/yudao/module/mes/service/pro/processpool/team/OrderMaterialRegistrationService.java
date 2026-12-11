package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListRespVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection.invalid;

@Service
@RequiredArgsConstructor
public class OrderMaterialRegistrationService {
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesProWorkOrderMapper works;
    private final OrderMaterialRegistrationMapper revisions;
    private final OrderPickMaterialCatalog catalog;
    private final MesPackagingLeaderAccess packaging;

    public record Entry(Long materialId, String usage, BigDecimal quantity) {}
    public record Command(int revision, String reason, List<Entry> rows) {}
    public record Line(Long id, OrderPickMaterialCatalog.Material material, String usage, BigDecimal quantity) {}
    public record Selection(int revision, String billNo, String productionOrderNo, Long actorId,
                            LocalDateTime registeredAt, String reason, List<Line> rows) {}
    public record View(Selection selection, boolean editable, List<OrderPickMaterialCatalog.Material> materials,
                       List<Selection> history) {}

    public static Selection read(String json) {
        return json == null ? null : JsonUtils.parseObject(json, Selection.class);
    }
    private MesProcessPoolActiveOrderDO owned(Long actor, MesProcessPoolActiveOrderDO order) {
        if (order == null || actor == null || !Objects.equals(TenantContextHolder.getRequiredTenantId(), order.getTenantId())
                || !(actor.equals(order.getLeaderUserId()) || packaging.canAccess(actor, order)))
            throw invalid("没有维护该活跃工单的权限");
        return order;
    }
    private boolean editable(MesProcessPoolActiveOrderDO order) {
        return "ACTIVE".equals(order.getActiveStatus()) && "ACTIVE".equals(order.getBusinessStatus())
                && OrderPickSelection.read(order.getPickSelectionJson()) == null
                && !orders.pickSourceReferenced(order.getTenantId(), order.getId());
    }
    public View view(Long actor, Long id) {
        var order = owned(actor, orders.selectById(id));
        var history = revisions.history(order.getTenantId(), id).stream().map(OrderMaterialRegistrationService::read).toList();
        return new View(history.isEmpty() ? null : history.get(0), editable(order), catalog.frozenInputs(order), history);
    }
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ORDER_MATERIAL_REGISTER")
    public View save(Long actor, Long id, Command command) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actor", actor);
        MesWorkflowDiagnostics.reference("activeOrderId", id);

        var order = owned(actor, orders.selectByIdForUpdate(id));
        if (!editable(order)) throw invalid("工单已结束或领料已登记、已使用，不能修改生产用料清单");
        var previous = read(revisions.latest(order.getTenantId(), id));
        int revision = previous == null ? 0 : previous.revision();
        if (command == null || command.revision() != revision) throw invalid("生产用料清单已变更，请刷新");
        if (command.reason() == null || command.reason().isBlank() || command.reason().length() > 500)
            throw invalid("请填写登记或修改原因（不超过500字）");
        var materials = catalog.frozenInputs(order);
        if (materials.isEmpty()) throw invalid("订单已确定的工序没有输入物料，请先核对工艺配置");
        if (command.rows() == null || command.rows().size() != materials.size())
            throw invalid("请逐项确认全部工序输入物料");
        var byId = new LinkedHashMap<Long, OrderPickMaterialCatalog.Material>();
        materials.forEach(m -> byId.put(m.materialId(), m));
        var lines = new ArrayList<Line>();
        for (var entry : command.rows()) {
            var material = entry == null ? null : byId.remove(entry.materialId());
            if (material == null) throw invalid("物料不属于本订单工序输入或存在重复");
            if (!Set.of("ISSUE", "TRANSFER").contains(entry.usage() == null ? "" : entry.usage()))
                throw invalid("请确认物料属于需要领用或工序间流转");
            if ("ISSUE".equals(entry.usage())) {
                if (entry.quantity() == null || entry.quantity().signum() <= 0 || entry.quantity().scale() > 6
                        || entry.quantity().compareTo(new BigDecimal("1000000000000")) >= 0)
                    throw invalid("需要领用的物料应发数量必须大于0，最多6位小数且小于一万亿");
            } else if (entry.quantity() != null) throw invalid("工序间流转物料不填写仓库应发数量");
            lines.add(new Line(IdUtil.getSnowflakeNextId(), material, entry.usage(), entry.quantity()));
        }
        var work = works.selectById(order.getWorkOrderId());
        if (work == null || work.getCode() == null || work.getCode().isBlank()) throw invalid("工单缺少生产订单编号");
        var next = new Selection(revision + 1, previous == null ? "MES-BOM-" + IdUtil.getSnowflakeNextId() : previous.billNo(),
                work.getCode(), actor, LocalDateTime.now().withNano(0), command.reason().trim(), List.copyOf(lines));
        if (revisions.append(order.getTenantId(), id, next.revision(), JsonUtils.toJsonString(next)) != 1)
            throw invalid("生产用料清单保存失败");
        return view(actor, id);
    }
    /** Both the batch dossier and leader detail use this confirmed source, including transfer rows. */
    public List<MesKingdeeProductionMaterialListRespVO> selectedRows(Long id, Long workId, String code) {
        var selected = read(revisions.latest(TenantContextHolder.getRequiredTenantId(), id));
        if (selected == null) return null;
        if (!Objects.equals(code, selected.productionOrderNo())) throw invalid("手工用料清单与工单不一致");
        return selected.rows().stream().map(line -> {
            var row = new MesKingdeeProductionMaterialListRespVO();
            row.setId(line.id()); row.setSourceFormId("MES_MANUAL"); row.setSourceBillNo(selected.billNo());
            row.setProductionOrderNo(code); row.setWorkOrderId(workId); row.setWorkOrderCode(code);
            row.setChildMaterialId(line.material().materialId()); row.setChildMaterialCode(line.material().code());
            row.setChildMaterialName(line.material().name()); row.setChildMaterialSpecification(line.material().specification());
            row.setChildUnitName(line.material().unit()); row.setRequiredQuantity(line.quantity());
            row.setIssueMethod("ISSUE".equals(line.usage()) ? "手工登记·需要领用" : "工序间流转");
            row.setCreateTime(selected.registeredAt());
            return row;
        }).toList();
    }
}
