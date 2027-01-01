package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements;
import java.math.BigDecimal;
import java.util.List;

@lombok.extern.slf4j.Slf4j
public record MesFrontlineProcessMaterial(Long materialId,
                                          String materialCode,
                                          String materialName,
                                          String materialSpecification,
                                          String materialRole,
                                          BigDecimal bomQuantity,
                                          List<String> batchCodes,
                                          BigDecimal requestedQuantity,
                                          BigDecimal actualQuantity,
                                          BigDecimal baseActualQuantity,
                                          List<Long> sourcePickListIds,
                                          List<String> sourcePickListNos,
                                          List<Long> sourcePickListItemIds,
                                          String sourceSnapshotHash,
                                          BigDecimal quantityFactor,
                                          BigDecimal plannedQuantity,
                                          String balanceClass,
                                          String unitName,
                                           @com.fasterxml.jackson.annotation.JsonIgnore InputReplacements.Frozen replacements) {

    public MesFrontlineProcessMaterial(Long materialId,
                                          String materialCode,
                                          String materialName,
                                          String materialSpecification,
                                          String materialRole,
                                          BigDecimal bomQuantity,
                                          List<String> batchCodes,
                                          BigDecimal requestedQuantity,
                                          BigDecimal actualQuantity,
                                          BigDecimal baseActualQuantity,
                                          List<Long> sourcePickListIds,
                                          List<String> sourcePickListNos,
                                          List<Long> sourcePickListItemIds,
                                          String sourceSnapshotHash,
                                          BigDecimal quantityFactor,
                                          BigDecimal plannedQuantity,
                                          String balanceClass,
                                          String unitName) {
        this(materialId, materialCode, materialName, materialSpecification, materialRole, bomQuantity, batchCodes,
                requestedQuantity, actualQuantity, baseActualQuantity, sourcePickListIds, sourcePickListNos,
                sourcePickListItemIds, sourceSnapshotHash, quantityFactor, plannedQuantity, balanceClass, unitName, null);
    }

    public MesFrontlineProcessMaterial(Long materialId, String materialCode, String materialName,
            String materialSpecification, String materialRole, BigDecimal bomQuantity, List<String> batchCodes,
            BigDecimal requestedQuantity, BigDecimal actualQuantity, BigDecimal baseActualQuantity,
            List<Long> sourcePickListIds, List<String> sourcePickListNos, List<Long> sourcePickListItemIds,
            String sourceSnapshotHash, BigDecimal quantityFactor, BigDecimal plannedQuantity) {
        this(materialId, materialCode, materialName, materialSpecification, materialRole, bomQuantity, batchCodes,
                requestedQuantity, actualQuantity, baseActualQuantity, sourcePickListIds, sourcePickListNos,
                sourcePickListItemIds, sourceSnapshotHash, quantityFactor, plannedQuantity, null, null);
    }

    public MesFrontlineProcessMaterial(Long materialId, String materialCode, String materialName,
            String materialSpecification, String materialRole, BigDecimal bomQuantity, List<String> batchCodes,
            BigDecimal requestedQuantity, BigDecimal actualQuantity, BigDecimal baseActualQuantity,
            List<Long> sourcePickListIds, List<String> sourcePickListNos, List<Long> sourcePickListItemIds,
            String sourceSnapshotHash) {
        this(materialId, materialCode, materialName, materialSpecification, materialRole, bomQuantity, batchCodes,
                requestedQuantity, actualQuantity, baseActualQuantity, sourcePickListIds, sourcePickListNos,
                sourcePickListItemIds, sourceSnapshotHash, null, null);
    }

    public static final String ROLE_INPUT = "INPUT";
    public static final String ROLE_OUTPUT = "OUTPUT";

    /** 仅输入物料未保存单位时按支计量，保留原始快照值。 */
    public String inputUnitName() {
        if (ROLE_INPUT.equals(materialRole) && (unitName == null || unitName.isBlank())) {
            log.debug("输入物料未保存计量单位，默认按支计算：materialId={}", materialId);
            return "支";
        }
        return unitName;
    }

    public MesFrontlineProcessMaterial(Long materialId, String materialCode, String materialName,
                                       String materialSpecification, BigDecimal bomQuantity,
                                       List<String> batchCodes) {
        this(materialId, materialCode, materialName, materialSpecification, ROLE_OUTPUT,
                bomQuantity, batchCodes, null, null, null, List.of(), List.of(), List.of(), null);
    }

    public MesFrontlineProcessMaterial(Long materialId, String materialCode, String materialName,
                                       String materialSpecification, BigDecimal bomQuantity) {
        this(materialId, materialCode, materialName, materialSpecification, ROLE_OUTPUT,
                bomQuantity, List.of(), null, null, null, List.of(), List.of(), List.of(), null);
    }
}
