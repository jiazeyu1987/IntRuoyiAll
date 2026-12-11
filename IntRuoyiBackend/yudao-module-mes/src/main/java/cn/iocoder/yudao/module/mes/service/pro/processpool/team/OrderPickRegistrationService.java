package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection.invalid;

@Service
@RequiredArgsConstructor
public class OrderPickRegistrationService {
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesProWorkOrderMapper workOrders;
    private final OrderPickMaterialCatalog materials;
    private final MesFormalProductionPickListSourceResolver erp;
    private final MesLocalTestRunSourceGuard localSources;
    private final MesPackagingLeaderAccess packagingAccess;

    public record Entry(Long materialId, String lot, BigDecimal quantity) {}
    public record Command(int revision, String mode, String paperNo, String reason, List<Entry> rows) {}
    public record View(int revision, OrderPickSelection selection, boolean editable) {}
    public record ErpRow(String billNo,String code,String name,String unit,String lot,BigDecimal quantity) {}
    public List<OrderPickMaterialCatalog.Material> materials(Long actor, Long id) {
        return materials.list(owned(orders.selectById(id), actor));
    }
    public View view(Long actor, Long id) {
        var order = owned(orders.selectById(id),actor);
        var selected = OrderPickSelection.read(order.getPickSelectionJson());
        return new View(selected == null ? 0 : selected.revision(), selected, editable(order));
    }
    public List<ErpRow> preview(Long actor, Long id) {
        var order = owned(orders.selectById(id),actor);
        return erp.preview(order.getWorkOrderId()).sources().stream().flatMap(s -> s.items().stream()
            .map(i -> new ErpRow(s.header().getSourceBillNo(),i.getMaterialNumber(),i.getMaterialName(),
                    i.getUnitName(),i.getLotNumber(),i.getActualQuantity()))).toList();
    }
    private MesProcessPoolActiveOrderDO owned(MesProcessPoolActiveOrderDO order,Long actor) {
        if (order == null || actor == null || !(actor.equals(order.getLeaderUserId()) || packagingAccess.canAccess(actor,order))) throw invalid("没有维护该活跃工单的权限");
        return order;
    }
    private boolean editable(MesProcessPoolActiveOrderDO o) {
        return "ACTIVE".equals(o.getActiveStatus()) && "ACTIVE".equals(o.getBusinessStatus())
                && !orders.pickSourceReferenced(o.getTenantId(),o.getId());
    }
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ORDER_PICK_REGISTER")
    public View save(Long actor, Long id, Command command) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actor", actor);
        MesWorkflowDiagnostics.reference("activeOrderId", id);

        var order = owned(orders.selectByIdForUpdate(id),actor);
        if (!editable(order)) throw invalid("工单不可编辑或领料来源已被引用，不能覆盖原记录");
        var previous = OrderPickSelection.read(order.getPickSelectionJson());
        int revision = previous == null ? 0 : previous.revision();
        if (command == null || command.revision != revision) throw invalid("领料记录已变更，请刷新");
        var work = workOrders.selectById(order.getWorkOrderId());
        if (work == null || work.getCode() == null) throw invalid("缺少生产工单");
        localSources.validate(work,true);
        List<OrderPickSelection.Line> rows = new ArrayList<>();
        Long documentId = null;
        String bill = null;
        if ("MANUAL".equals(command.mode)) {
            if (command.reason != null && command.reason.length()>500
                    || command.paperNo != null && command.paperNo.length()>128
                    || command.rows == null || command.rows.isEmpty()) throw invalid("请填写有效的领料明细");
            var catalog = materials.list(order);
            Set<List<String>> keys = new HashSet<>();
            for (Entry entry: command.rows) {
                if (entry == null || entry.lot == null || entry.lot.isBlank() || entry.lot.length()>128
                        || entry.quantity == null || entry.quantity.signum()<=0 || entry.quantity.scale()>6
                        || entry.quantity.compareTo(new BigDecimal("1000000000000"))>=0) throw invalid("批号或实领数量无效");
                var m = catalog.stream().filter(x -> x.materialId().equals(entry.materialId))
                        .findFirst().orElseThrow(() -> invalid("所选物料不属于本工单需要领用的工序输入物料"));
                if (!keys.add(List.of(m.code(),entry.lot.trim()))) throw invalid("同一物料的同一批号请合并为一行");
                rows.add(new OrderPickSelection.Line(IdUtil.getSnowflakeNextId(),null,m.code(),
                        m.name(),m.specification(),m.unit(),entry.lot.trim(),entry.quantity,m.materialId()));
            }
            documentId=IdUtil.getSnowflakeNextId();
            bill="MES-ML-"+documentId;
        } else if ("ERP".equals(command.mode)) {
            if (!OrderPickSelection.manual(previous)) throw invalid("工单已使用ERP领料来源");
            erp.resolve(work.getId());
        } else throw invalid("未知领料来源");
        var next=new OrderPickSelection(revision+1,command.mode,documentId,bill,command.paperNo,
                command.reason,actor,LocalDateTime.now().withNano(0),work.getCode(),List.copyOf(rows));
        String json=JsonUtils.toJsonString(next);
        if (orders.appendPickRevision(order.getTenantId(),id,next.revision(),json)!=1
                || orders.selectPickSource(id,order.getVersion(),json)!=1) throw invalid("领料来源保存冲突，请刷新");
        return new View(next.revision(),next,true);
    }
}
