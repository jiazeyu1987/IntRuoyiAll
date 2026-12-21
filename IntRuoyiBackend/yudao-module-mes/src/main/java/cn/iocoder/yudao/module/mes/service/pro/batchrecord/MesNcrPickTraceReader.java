package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionPickList;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.ReviewPickLine;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.ReviewPickTrace;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 评审专用只读视图。当前源单绝不进入工序、订单用量、完工快照或签名证据。 */
@Component
@RequiredArgsConstructor
public class MesNcrPickTraceReader {
    private final SecurityFrameworkService security;
    private final MesProcessPoolActiveOrderPickListBindingMapper bindings;
    private final MesProcessPoolActiveOrderPickListBindingItemMapper bindingItems;
    private final ErpKingdeeProductionPickListMapper headers;
    private final ErpKingdeeProductionPickListItemMapper items;

    public ReviewPickTrace read(MesProcessPoolActiveOrderDO order, String reviewWorkOrderCode, MesTeamLeaderActiveOrderDetail detail) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        String number = StrUtil.trim(detail.getWorkOrderCode());
        if (TenantContextHolder.isIgnore() || !tenant.equals(order.getTenantId())
                || !order.getId().equals(detail.getActiveOrderId()) || !order.getWorkOrderId().equals(detail.getWorkOrderId())
                || StrUtil.isBlank(number)) {
            throw new ServiceException(400, "评审领料追溯的租户、周期或工单不一致");
        }
        // 空快照也是历史结论，不用后来同步的源单填补。
        if (detail.isCompletionPickSnapshotPresent()) {
            return new ReviewPickTrace("COMPLETION", detail.getInputMaterialUsages().isEmpty()
                    ? "本周期完工快照没有冻结领料明细，不能用当前源单补录批号。" : "本周期完工冻结的领料记录。", List.of());
        }
        var frozen = bindings.selectListByActiveOrderId(order.getId());
        if (!frozen.isEmpty()) return bound(order, number, frozen);
        var selection = OrderPickSelection.read(order.getPickSelectionJson());
        if (selection != null && !number.equals(selection.productionOrderNo())) {
            throw new ServiceException(400, "评审领料来源与工单不一致");
        }
        if (OrderPickSelection.manual(selection)) {
            return new ReviewPickTrace("MANUAL", "本周期选用组长手工领料登记，未生成完工快照，不引用 ERP 源单。", List.of());
        }
        if (!number.equals(StrUtil.trim(reviewWorkOrderCode))) {
            return new ReviewPickTrace("UNAVAILABLE", "本周期没有冻结领料记录，评审中的工单号缺失或与当前工单不符，无法匹配 ERP 源单。", List.of());
        }
        if (!security.hasPermission("erp:production-pick-list:query")) {
            return new ReviewPickTrace("UNAVAILABLE", "本周期没有冻结领料记录，当前账号无权查询 ERP 生产领料单。", List.of());
        }
        return current(tenant, number);
    }

    private ReviewPickTrace bound(MesProcessPoolActiveOrderDO order, String number,
                        List<MesProcessPoolActiveOrderPickListBindingDO> frozen) {
        List<ReviewPickLine> lines = new ArrayList<>();
        Set<Long> bills = new HashSet<>(), ids = new HashSet<>();
        for (var binding : frozen) {
            if (!order.getTenantId().equals(binding.getTenantId()) || !order.getId().equals(binding.getActiveOrderId())
                    || !order.getWorkOrderId().equals(binding.getWorkOrderId()) || !"BOUND".equals(binding.getBindingStatus())
                    || binding.getId() == null || binding.getPickListId() == null || !bills.add(binding.getPickListId())
                    || StrUtil.isBlank(binding.getSourceBillNo()) || StrUtil.isBlank(binding.getSourceSnapshotHash())) {
                throw new ServiceException(400, "评审领料冻结绑定身份缺失、重复或不一致");
            }
            var rows = bindingItems.selectListByBindingId(binding.getId());
            if (rows.isEmpty()) throw new ServiceException(400, "冻结领料单缺少明细：" + binding.getSourceBillNo());
            for (var item : rows) {
                if (!order.getTenantId().equals(item.getTenantId()) || !binding.getId().equals(item.getBindingId())
                        || !number.equals(StrUtil.trim(item.getProductionOrderNo())) || item.getPickListItemId() == null
                        || !ids.add(item.getPickListItemId()) || StrUtil.isBlank(item.getItemSnapshotHash())) {
                    throw new ServiceException(400, "评审领料冻结明细身份缺失、重复或不一致");
                }
                lines.add(line(binding.getPickListId(), binding.getSourceBillNo(), item.getMaterialNumber(), item.getMaterialName(),
                        item.getActualQuantity(), item.getUnitName(), item.getLotNumber()));
            }
        }
        return new ReviewPickTrace("BOUND", "本周期已冻结的领料绑定，尚无完工快照。", List.copyOf(lines));
    }

    private ReviewPickTrace current(Long tenant, String number) {
        var rows = items.selectListByProductionOrderNo(number);
        Set<Long> billIds = new LinkedHashSet<>(), itemIds = new HashSet<>();
        Set<String> sourceLines = new HashSet<>();
        for (var row : rows) {
            if (!tenant.equals(row.getTenantId()) || !number.equals(StrUtil.trim(row.getProductionOrderNo()))
                    || row.getProductionPickListId() == null || row.getId() == null || !itemIds.add(row.getId())
                    || StrUtil.isBlank(row.getSourceLineKey()) || !sourceLines.add(row.getSourceLineKey())) {
                throw new ServiceException(400, "ERP 领料明细的租户、工单或行标识不一致或重复");
            }
            billIds.add(row.getProductionPickListId());
        }
        String note = "本周期没有冻结领料记录。";
        if (billIds.isEmpty()) return new ReviewPickTrace("UNAVAILABLE", note + "本地 ERP 未查到工单 " + number + " 的领料明细。", List.of());
        var byId = headers.selectBatchIds(billIds).stream().collect(Collectors.toMap(
                ErpKingdeeProductionPickListDO::getId, Function.identity()));
        List<ReviewPickLine> lines = new ArrayList<>();
        Set<String> exclusions = new LinkedHashSet<>();
        Set<List<String>> entries = new HashSet<>();
        for (var row : rows) {
            var header = byId.get(row.getProductionPickListId());
            if (header == null) {
                exclusions.add("领料单 ID " + row.getProductionPickListId() + " 缺少表头。");
                continue;
            }
            verifyBill(tenant, header, row);
            if (!entries.add(List.of(header.getSourceFid(), row.getSourceEntryId()))) {
                throw new ServiceException(400, "ERP 领料单来源分录重复：" + header.getSourceBillNo());
            }
            if (!"C".equalsIgnoreCase(header.getDocumentStatus())) {
                exclusions.add("领料单 " + header.getSourceBillNo() + " 未审核，不作为批号依据。");
                continue;
            }
            lines.add(line(header.getId(), header.getSourceBillNo(), row.getMaterialNumber(), row.getMaterialName(),
                    row.getActualQuantity(), row.getUnitName(), row.getLotNumber()));
        }
        return new ReviewPickTrace("ERP_CURRENT", note + "仅供核对：ERP 当前已审核源单，不是评审时的快照，不能证明本周期实际投料。"
                + String.join("", exclusions), List.copyOf(lines));
    }

    private static void verifyBill(Long tenant, ErpKingdeeProductionPickListDO header, ErpKingdeeProductionPickListItemDO row) {
        if (!tenant.equals(header.getTenantId()) || !ErpKingdeeProductionPickList.FORM_ID.equals(header.getSourceFormId())
                || !header.getSourceFormId().equals(row.getSourceFormId()) || StrUtil.isBlank(header.getSourceFid())
                || !header.getSourceFid().equals(row.getSourceFid()) || StrUtil.isBlank(header.getSourceBillNo())
                || !header.getSourceBillNo().equals(row.getSourceBillNo()) || StrUtil.isBlank(row.getSourceEntryId())) {
            throw new ServiceException(400, "ERP 领料单的租户、单号或来源行与明细不一致");
        }
    }

    private static ReviewPickLine line(Long pickListId, String bill, String code, String name,
                                       BigDecimal quantity, String unit, String lot) {
        String reason = StrUtil.isBlank(code) ? "明细缺少物料编码" : quantity == null ? "缺少实发数量"
                : quantity.signum() <= 0 ? "实发数量不大于零" : StrUtil.isBlank(lot) ? "明细未记录批号" : null;
        return new ReviewPickLine(pickListId.toString(), bill, StrUtil.trim(code), name, quantity, unit, reason == null ? lot.trim() : null, reason);
    }
}
