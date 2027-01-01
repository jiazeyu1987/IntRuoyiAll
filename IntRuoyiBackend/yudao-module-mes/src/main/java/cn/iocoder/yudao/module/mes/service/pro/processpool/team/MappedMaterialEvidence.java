package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements;
import com.alibaba.fastjson.JSONObject;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/** 工序引用真实单据。保持单据行身份，领料、补料分开，不把同一行复制为另一种库存物料。 */
public record MappedMaterialEvidence(List<Pick> picks, List<Supplement> supplements, MappedLotNumbers numbers) {
    public MappedMaterialEvidence {
        picks.forEach(pick -> numbers.exclude(pick.lotNumber()));
        supplements.forEach(line -> numbers.exclude(line.lot()));
    }

    public record Pick(String materialCode, String materialName, String lotNumber, BigDecimal quantity,
                       String unit, String billNo, String lineKey, Long documentId, Long itemId, String mappedLotNumber) {
        Pick forInput(MappedLotNumbers numbers, Long node, Long input) {
            return new Pick(materialCode, materialName, lotNumber, quantity, unit, billNo, lineKey, documentId, itemId,
                    numbers.get(node, input, materialCode, lotNumber));
        }
    }
    public record Supplement(String materialCode, String name, String lot, BigDecimal quantity,
                             String billNo, Long documentId, Long itemId, String documentStatus,
                             String mappedLotNumber) {
        Supplement forInput(MappedLotNumbers numbers, Long node, Long input) {
            return new Supplement(materialCode, name, lot, quantity, billNo, documentId, itemId, documentStatus,
                    numbers.get(node, input, materialCode, lot));
        }
    }
    public record Replacement(String materialCode, BigDecimal perSet, String unit, boolean shared,
                              List<Pick> picks, String registrationRequirement) {}
    public record Result(List<Replacement> materials, List<Supplement> supplements, List<String> registrationRequirements, String warning) {}

    /**
     * 只作对照，原行与完工签名数据不变。采用发布工序、输入物料和实际编码标识一个对应关系。
     * 前两项用 36 进制缩短，编码内的 % 和 - 转义，第一个 - 后完整保留 ERP 批号。
     */
    static String legacyMappedLot(Long node, Long input, String actualCode, String lot) {
        if (lot == null || lot.isBlank()) return null;
        String code = actualCode.replace("%", "%25").replace("-", "%2D");
        return "M" + Long.toUnsignedString(node, 36).toUpperCase(Locale.ROOT)
                + "." + Long.toUnsignedString(input, 36).toUpperCase(Locale.ROOT) + "." + code + "-" + lot;
    }

    public static MappedMaterialEvidence preview(List<MesFormalProductionPickListSourceResolver.Source> sources,
                                                 List<MesActiveOrderReplenishmentQueryService.Line> supplements,
                                                 ReplacementLotRegistry registry, boolean draft) {
        var picks = sources.stream().flatMap(s -> s.items().stream().map(i -> new Pick(i.getMaterialNumber().trim(),
                i.getMaterialName(), i.getLotNumber(), i.getActualQuantity(), i.getUnitName(), s.header().getSourceBillNo(),
                i.getSourceLineKey(), s.header().getId(), i.getId(), null))).toList();
        return new MappedMaterialEvidence(picks, supplements.stream().map(s -> new Supplement(s.materialCode(),
                s.materialName(), s.lotNumber(), s.actualQuantity(), s.billNo(), Long.valueOf(s.documentId()),
                Long.valueOf(s.itemId()), s.documentStatus(), null)).toList(),
                new MappedLotNumbers(draft ? registry::preview : registry::issue));
    }

    public static MappedMaterialEvidence frozen(JSONObject sources) {
        return read(sources, MappedLotNumbers.archived(sources));
    }

    static MappedMaterialEvidence read(JSONObject sources, MappedLotNumbers numbers) {
        List<Pick> picks = new ArrayList<>();
        List<Supplement> supplements = new ArrayList<>();
        var rows = sources.getJSONObject("pickListBindingItems");
        for (Object value : sources.getJSONArray("pickListBindings")) {
            var header = (JSONObject) value;
            for (Object raw : rows.getJSONArray(header.getString("id"))) {
                var item = (JSONObject) raw;
                picks.add(new Pick(item.getString("materialNumber").trim(), item.getString("materialName"),
                        item.getString("lotNumber"), item.getBigDecimal("actualQuantity"), item.getString("unitName"),
                        header.getString("sourceBillNo"), item.getString("sourceLineKey"), header.getLong("pickListId"),
                        item.getLong("pickListItemId"), null));
            }
        }
        var documents = sources.getJSONArray("replenishmentDocuments");
        if (documents != null) for (Object raw : documents) {
            var item = (JSONObject) raw;
            supplements.add(new Supplement(item.getString("materialCode"), item.getString("materialName"),
                    item.getString("lotNumber"), item.getBigDecimal("actualQuantity"), item.getString("billNo"),
                    item.getLong("documentId"), item.getLong("itemId"), item.getString("documentStatus"), null));
        }
        return new MappedMaterialEvidence(List.copyOf(picks), List.copyOf(supplements), numbers);
    }

    public Result forInput(InputReplacements.Frozen rules, Long inputId, boolean completed) {
        var present = picks.stream().filter(row -> row.quantity() != null && row.quantity().signum() > 0)
                .map(Pick::materialCode).collect(Collectors.toSet());
        var match = rules.resolve(inputId, present);
        List<String> warnings = new ArrayList<>();
        // 补料按用户指定的工序输入独立关联，不用补料选择领料方案或生成领料批号。
        var configured = rules.rows().stream().filter(rule -> rule.getInputIds().contains(inputId.toString()))
                .map(rule -> rule.getMaterialCode()).filter(code -> !rules.conflicts().contains(code))
                .collect(Collectors.toSet());
        var related = supplements.stream().filter(row -> configured.contains(row.materialCode()))
                .map(row -> row.forInput(numbers, rules.routeProcessId(), inputId)).toList();
        var requirements = match.lines().stream()
                .filter(rule -> rule.getRegistrationRequirements() != null)
                .map(rule -> rule.getRegistrationRequirements().get(inputId.toString()))
                .filter(Objects::nonNull).map(String::trim).filter(value -> !value.isEmpty()).distinct().toList();
        if (match.warning() != null) return new Result(List.of(), related, requirements, match.warning());
        List<Replacement> materials = new ArrayList<>();
        for (var rule : match.lines()) {
            String code = rule.getMaterialCode();
            var issued = picks.stream().filter(row -> code.equals(row.materialCode()) && row.quantity() != null
                    && row.quantity().signum() > 0).map(row -> row.forInput(numbers, rules.routeProcessId(), inputId)).toList();
            if (issued.isEmpty() && completed) warnings.add(code + " 未匹配实领记录");
            if (issued.stream().anyMatch(row -> row.lotNumber() == null || row.lotNumber().isBlank())) {
                warnings.add(code + " 领料单缺少批号");
            }
            materials.add(new Replacement(code, rule.getQuantity(), rule.getUnit(), rule.getInputIds().size() > 1,
                    issued, rule.getRegistrationRequirements() == null ? null
                            : rule.getRegistrationRequirements().get(inputId.toString())));
        }
        return new Result(List.copyOf(materials), related, requirements, warnings.isEmpty() ? null : String.join("，", warnings));
    }

    public static void apply(MesTeamLeaderActiveOrderDetail.InputMaterialDetail detail, Result result, String hash) {
        detail.setReplacements(result.materials()).setMappedSupplements(result.supplements())
                .setRegistrationRequirements(result.registrationRequirements())
                .setSourceMatchWarning(result.warning());
        if (hash == null) return; // 完工前仅供查看，不改变已签的报工批号。
        var lines = result.materials().stream().flatMap(r -> r.picks().stream()).toList();
        if (lines.isEmpty()) return;
        detail.setBatchCodes(lines.stream().map(Pick::lotNumber).filter(s -> s != null && !s.isBlank())
                        .map(String::trim).distinct().sorted().toList())
                .setSourcePickListIds(lines.stream().map(Pick::documentId).distinct().toList())
                .setSourcePickListNos(lines.stream().map(Pick::billNo).distinct().toList())
                .setSourcePickListItemIds(lines.stream().map(Pick::itemId).distinct().toList())
                .setSourceSnapshotHash(hash);
        // 只汇总同料同单位的实发，配套件的分量留在各自明细。
        var unit = lines.get(0).unit();
        if (result.materials().size() == 1 && unit != null && !unit.isBlank()
                && lines.stream().allMatch(row -> unit.equals(row.unit()))) {
            detail.setUnitName(unit).setActualQuantity(lines.stream().map(Pick::quantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
    }

    public static List<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail> supplementDetails(
            List<MesTeamLeaderActiveOrderDetail.InputMaterialDetail> materials) {
        var lines = new LinkedHashMap<Long,MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail>();
        for (var material : materials) {
            if (material.getMappedSupplements() == null) continue;
            for (var row : material.getMappedSupplements()) {
                lines.putIfAbsent(row.itemId(), new MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail()
                        .setMaterialCode(row.materialCode()).setMaterialName(row.name()).setActualQuantity(row.quantity())
                        .setBatchCodes(row.lot() == null ? List.of() : List.of(row.lot()))
                        .setDocumentStatus(row.documentStatus())
                        .setSourceReplenishmentListIds(List.of(row.documentId()))
                        .setSourceReplenishmentListNos(Collections.singletonList(row.billNo()))
                        .setSourceReplenishmentListItemIds(List.of(row.itemId())));
            }
        }
        return List.copyOf(lines.values());
    }
}
