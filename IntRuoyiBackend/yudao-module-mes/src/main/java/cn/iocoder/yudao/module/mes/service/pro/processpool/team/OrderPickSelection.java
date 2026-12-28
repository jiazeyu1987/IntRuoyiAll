package cn.iocoder.yudao.module.mes.service.pro.processpool.team;


import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.*;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

public record OrderPickSelection(int revision, String mode, Long documentId, String billNo, String paperNo,
        String reason, Long actorId, LocalDateTime registeredAt, String productionOrderNo, List<Line> rows) {
    public static final String MANUAL = "MES_MANUAL_PICK";
    public static final String CONFIRMED = "MANUAL_CONFIRMED";
    public record Line(Long id, Long materialListId, String code, String name, String specification,
                       String unit, String lot, BigDecimal quantity, Long materialId) {
        // Historical revisions keep their ERP material-list identity; new revisions store the route material identity.
        public Line(Long id, Long materialListId, String code, String name, String specification,
                    String unit, String lot, BigDecimal quantity) {
            this(id, materialListId, code, name, specification, unit, lot, quantity, null);
        }
    }
    public static OrderPickSelection read(String json) {
        if (json == null) return null; // Existing orders have no explicit selection and use ERP.
        var selection = JsonUtils.parseObject(json, OrderPickSelection.class);
        if (selection == null || !("ERP".equals(selection.mode) || "MANUAL".equals(selection.mode))
                || selection.revision <= 0 || selection.actorId == null || selection.registeredAt == null)
            throw invalid("领料来源记录不完整，请核对登记历史");
        if (manual(selection) && (selection.documentId == null || selection.billNo == null
                || selection.rows == null || selection.rows.isEmpty()))
            throw invalid("手工领料记录缺少登记单或明细");
        return selection;
    }
    public static boolean manual(OrderPickSelection s) { return s != null && "MANUAL".equals(s.mode); }
    public static ServiceException invalid(String message) { return new ServiceException(400, message); }

    // Translate the selected document into the existing completion snapshot shape, without writing ERP tables.
    public MesFormalProductionPickListSourceResolver.Source source() {
        if (!manual(this)) throw invalid("当前领料来源不是手工登记");
        var header = ErpKingdeeProductionPickListDO.builder().id(documentId).sourceFid(documentId.toString())
                .sourceFormId(MANUAL).sourceBillNo(billNo).documentStatus(CONFIRMED).billDate(registeredAt)
                .description("登记人：" + actorId + "；纸质单号：" + Objects.toString(paperNo,"") + (reason == null || reason.isBlank() ? "" : "；原因：" + reason))
                .sourceModifyTime(registeredAt).build();
        List<ErpKingdeeProductionPickListItemDO> items = rows.stream().map(r ->
                ErpKingdeeProductionPickListItemDO.builder().id(r.id).productionPickListId(documentId)
                .sourceFormId(MANUAL).sourceBillNo(billNo).sourceFid(documentId.toString())
                .sourceEntryId(r.id.toString()).sourceLineKey("MES:" + r.id).materialNumber(r.code)
                .materialName(r.name).materialSpecification(r.specification).unitName(r.unit)
                .actualQuantity(r.quantity).lotNumber(r.lot).productionOrderNo(productionOrderNo)
                .sourceModifyTime(registeredAt).build()).toList();
        return new MesFormalProductionPickListSourceResolver.Source(header, items,
                MesFormalProductionPickListSourceResolver.snapshotHash(header,items));
    }

    public MesFrontlineProcessMaterial withEvidence(MesFrontlineProcessMaterial material, String hash) {
        if (!MesFrontlineProcessMaterial.ROLE_INPUT.equals(material.materialRole())) return material;
        var matches = rows.stream().filter(r -> r.code.equals(material.materialCode())).toList();
        if (matches.isEmpty()) return material;
        return new MesFrontlineProcessMaterial(material.materialId(), material.materialCode(), material.materialName(),
                material.materialSpecification(), material.materialRole(), material.bomQuantity(),
                matches.stream().map(Line::lot).distinct().toList(), null,
                matches.stream().map(Line::quantity).reduce(BigDecimal.ZERO,BigDecimal::add), null,
                List.of(documentId), List.of(billNo), matches.stream().map(Line::id).toList(), hash,
                material.quantityFactor(), material.plannedQuantity(), material.balanceClass(), material.unitName());
    }
}
