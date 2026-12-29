package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDefectReasonOption;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import java.math.BigDecimal;
import java.util.*;

// 行级原因只用于读取已签名的历史明细。新报工的原因按整次报工保存。
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record InputMaterialLoss(Long materialId, String materialCode, String materialName, String balanceClass,
                                String unitName, Long reasonId, String reasonName, BigDecimal quantity) {
    public record Reason(Long reasonId, String reasonName) {}

    public static List<Reason> validateReasons(Object raw, boolean hasLosses,
                                               List<MesFrontlineDefectReasonOption> reasons) {
        if (raw == null && !hasLosses) return List.of();
        if (!(raw instanceof List<?> ids)) throw new IllegalArgumentException("配件损耗原因格式错误");
        if (hasLosses && ids.isEmpty()) throw new IllegalArgumentException("请选择配件损耗原因");
        if (!hasLosses && !ids.isEmpty()) throw new IllegalArgumentException("没有配件损耗时不能提交原因");
        List<Reason> selected = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Object id : ids) {
            var option = reasons.stream().filter(r -> r.reasonId().toString().equals(String.valueOf(id)))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("配件损耗原因不属于当前工序"));
            if (!seen.add(option.reasonId())) throw new IllegalArgumentException("配件损耗原因重复");
            selected.add(new Reason(option.reasonId(), option.reasonName()));
        }
        return List.copyOf(selected);
    }

    public static List<InputMaterialLoss> validate(Object raw, List<MesFrontlineProcessMaterial> inputs) {
        if (raw == null) return List.of();
        if (!(raw instanceof List<?> rows)) throw new IllegalArgumentException("输入物料损耗明细格式错误");
        List<InputMaterialLoss> result = new ArrayList<>();
        Set<Long> keys = new HashSet<>();
        for (Object value : rows) {
            if (!(value instanceof Map<?, ?> row)) throw new IllegalArgumentException("输入物料损耗明细格式错误");
            if (row.containsKey("lot")) throw new IllegalArgumentException("配件批号由完工领料单回填，请刷新生产作业页面");
            var material = inputs.stream().filter(m -> m.materialId().toString().equals(String.valueOf(row.get("materialId"))))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("损耗物料不属于当前工序的输入物料"));
            if (row.containsKey("reasonId") || row.containsKey("reasonName"))
                throw new IllegalArgumentException("配件损耗原因需按本次报工统一选择，请刷新生产作业页面");
            if (material.balanceClass() == null)
                throw new IllegalArgumentException("缺少冻结的物料分类：" + material.materialCode());
            if (!(row.get("quantity") instanceof Number number)) throw new IllegalArgumentException("输入损耗数量格式错误");
            var quantity = new BigDecimal(number.toString());
            if (quantity.signum() <= 0 || quantity.scale() > 12 || quantity.precision() - quantity.scale() > 15)
                throw new IllegalArgumentException("输入损耗数量必须为正数，最多 12 位小数");
            if (!keys.add(material.materialId())) throw new IllegalArgumentException("请合并相同配件的损耗");
            result.add(new InputMaterialLoss(material.materialId(), material.materialCode(), material.materialName(),
                    material.balanceClass(), material.inputUnitName(), null, null, quantity));
        }
        return List.copyOf(result);
    }
}
