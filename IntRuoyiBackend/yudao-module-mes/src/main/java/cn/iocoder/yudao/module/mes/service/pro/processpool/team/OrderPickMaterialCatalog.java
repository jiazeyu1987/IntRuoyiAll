package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.RequiredArgsConstructor;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceMapper;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Consumer;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection.invalid;

/** Manual picking merges this order's material list, pick-list materials and frozen process inputs. */
@Service
@RequiredArgsConstructor
public class OrderPickMaterialCatalog {
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processes;
    private final MesMdItemMapper items;
    private final MesMdUnitMeasureMapper units;
    private final MesProWorkOrderMapper works;
    private final MesKingdeeProductionMaterialListMapper materialLists;
    private final ErpKingdeeProductionPickListItemMapper pickItems;
    private final MesProcessPoolActiveOrderTransferTraceMapper pickListHistory;

    public record Process(Long routeProcessId, String code, String name) {}
    public record Material(Long materialId, String code, String name, String specification, String unit,
                           List<Process> processes) {}

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.OrderMaterialRegistrationMapper registrations;

    public List<Material> list(MesProcessPoolActiveOrderDO order) {
        var selection = OrderMaterialRegistrationService.read(registrations.latest(order.getTenantId(), order.getId()));
        if (selection != null) {
            var work = works.selectById(order.getWorkOrderId());
            if (work == null || !Objects.equals(work.getCode(), selection.productionOrderNo()))
                throw invalid("手工生产用料清单与工单不一致");
            return selection.rows().stream().filter(row -> "ISSUE".equals(row.usage())).map(OrderMaterialRegistrationService.Line::material).toList();
        }
        return list(order, false);
    }

    public List<Material> frozenInputs(MesProcessPoolActiveOrderDO order) {
        return list(order, true);
    }

    private record InputScope(Map<Long, List<Process>> inputs, Set<Long> groupedInputs,
                              Set<Long> groupedCandidates, Map<Long, String> groupedInputCodes,
                              Map<Long, List<InputReplacements.Frozen>> groupedRules, Set<String> actualCodes) {}

    private InputScope readScope(MesProcessPoolActiveOrderDO order) {
        var snapshots = processes.selectListByActiveOrderId(order.getId());
        if (snapshots.isEmpty()) throw invalid("工单缺少已确定的工序，请先确认工艺路线");
        Map<Long, List<Process>> inputs = new LinkedHashMap<>();
        Set<Long> groupedCandidates = new HashSet<>();
        Set<Long> groupedInputs = new LinkedHashSet<>();
        Map<Long, String> groupedInputCodes = new LinkedHashMap<>();
        Map<Long, List<InputReplacements.Frozen>> groupedRules = new LinkedHashMap<>();
        Set<String> actualCodes = new HashSet<>();
        for (var p : snapshots) {
            if (!Objects.equals(p.getActiveOrderId(), order.getId())
                    || !Objects.equals(p.getWorkOrderId(), order.getWorkOrderId())
                    || !Objects.equals(p.getRouteId(), order.getRouteId())
                    || !Objects.equals(p.getRouteVersionId(), order.getRouteVersionId()))
                throw invalid("工单工序与已确定的工艺版本不一致");
            String json = p.getProductionConfigSnapshotJson();
            if (json == null || !DigestUtil.sha256Hex(json).equals(p.getProductionConfigSnapshotSha256()))
                throw invalid("工单工序用料配置缺失或校验失败，请核对工艺版本");
            JSONObject config;
            try { config = JSON.parseObject(json); }
            catch (RuntimeException ex) { throw invalid("工单工序用料配置格式无效"); }
            if (config == null || !Objects.equals(config.getLong("routeProcessId"), p.publishedNodeId())
                    || !Objects.equals(config.getLong("processId"), p.getProcessId()))
                throw invalid("工单工序用料配置身份不一致");
            var process = new Process(p.getRouteProcessId(), p.getProcessCodeSnapshot(), p.getProcessNameSnapshot());
            var inputIds = ids(config, "inputMaterialIds");
            var rules = InputReplacements.frozen(config);
            if (config.containsKey(InputReplacements.KEY)) {
                if (OrderPickSelection.manual(OrderPickSelection.read(order.getPickSelectionJson()))) {
                    rules = InputReplacements.frozen(new JSONObject());
                } else {
                    for (var row : rules.rows()) {
                        if (inputIds.stream().anyMatch(id -> row.getInputIds().contains(id.toString()))) {
                            actualCodes.add(row.getMaterialCode());
                        }
                    }
                }
            }
            var outputIds = ids(config, "outputMaterialIds");
            MesRouteMaterialGroups.validateSnapshot(config, p);
            if (config.get(MesRouteMaterialGroups.INPUT) != null) {
                groupedInputs.addAll(inputIds);
                for (Long input : inputIds) {
                    groupedRules.computeIfAbsent(input, ignored -> new ArrayList<>()).add(rules);
                }
                config.getJSONObject(MesRouteMaterialGroups.INPUT_CODES).forEach((id, code) -> {
                    String existing = groupedInputCodes.putIfAbsent(Long.valueOf(id), code.toString());
                    if (existing != null && !existing.equals(code)) throw invalid("不同工序冻结的物料编码不一致");
                });
            }
            if (config.get(MesRouteMaterialGroups.OUTPUT) != null) {
                groupedCandidates.addAll(MesRouteMaterialGroups.candidates(config, MesRouteMaterialGroups.OUTPUT, outputIds));
            }
            if (inputIds.stream().anyMatch(outputIds::contains)) throw invalid("同一工序的输入输出物料重复");
            for (Long id : inputIds)
                inputs.computeIfAbsent(id, ignored -> new ArrayList<>()).add(process);
        }
        groupedCandidates.addAll(groupedInputCodes.keySet());
        return new InputScope(inputs, groupedInputs, groupedCandidates, groupedInputCodes, groupedRules, actualCodes);
    }

    /** 完工只核对本单的物料编码和实领证据，不读取历史领料，也不校验计量单位。 */
    List<MesOrderException> inspectForCompletion(MesProcessPoolActiveOrderDO order, String productionOrderNo,
                                                 Set<String> issuedCodes) {
        var scope = readScope(order);
        var registration = OrderMaterialRegistrationService.read(registrations.latest(order.getTenantId(), order.getId()));
        var issues = new LinkedHashSet<MesOrderException>();
        boolean hasMaterialList;
        if (registration == null) {
            var rows = materialRows(order, productionOrderNo);
            hasMaterialList = !rows.isEmpty();
            for (var row : rows) inspectCode(row.getChildMaterialCode(), issues);
            for (var row : pickRows(productionOrderNo)) inspectCode(row.getMaterialNumber(), issues);
        } else {
            if (!Objects.equals(productionOrderNo, registration.productionOrderNo()))
                throw invalid("手工生产用料清单与工单不一致");
            hasMaterialList = !registration.rows().isEmpty();
            for (var line : registration.rows()) {
                if (!"TRANSFER".equals(line.usage()) && !"ISSUE".equals(line.usage()))
                    throw invalid("手工生产用料清单用途无效");
                inspectCode(line.material().code(), issues);
            }
        }
        // 没有工序输入、只有历史领料或只有实领行，都不能证明本单有生产用料清单。
        if (!hasMaterialList) {
            issues.add(new MesOrderException("MATERIAL_LIST_MISSING", "生产订单(" + productionOrderNo + ")缺少生产用料清单"));
        }
        inspectGroupedIssues(scope, issuedCodes, registration, issues::add);
        return List.copyOf(issues);
    }

    private static void inspectCode(String code, Set<MesOrderException> issues) {
        if (code == null || code.isBlank()) {
            issues.add(new MesOrderException("PICK_LIST_MATERIAL_MISSING", "工单用料缺少物料编码"));
        }
    }

    private static void reject(MesOrderException issue) {
        throw invalid(issue.message());
    }

    /** 严格路径仍在首个业务问题处抛错。 */
    void validateGroupedIssues(MesProcessPoolActiveOrderDO order, java.util.function.Supplier<Set<String>> issued) {
        var scope = readScope(order);
        if (scope.groupedInputs().isEmpty()) return;
        var registration = OrderMaterialRegistrationService.read(registrations.latest(order.getTenantId(), order.getId()));
        inspectGroupedIssues(scope, issued.get(), registration, OrderPickMaterialCatalog::reject);
    }

    /** 分组输入只承认冻结规格的实领记录。明确登记为工序间流转的物料不要求仓库领料。 */
    private void inspectGroupedIssues(InputScope scope, Set<String> issuedCodes,
                                      OrderMaterialRegistrationService.Selection registration,
                                      Consumer<MesOrderException> report) {
        if (scope.groupedInputs().isEmpty()) return;
        Set<Long> transfers = new HashSet<>();
        if (registration != null) {
            for (var line : registration.rows()) {
                if ("TRANSFER".equals(line.usage())) transfers.add(line.material().materialId());
            }
        }
        var codes = scope.groupedInputCodes();
        if (new HashSet<>(codes.values()).size() != codes.size()) throw invalid("冻结输入物料编码不唯一");
        for (var id : codes.keySet()) {
            String code = codes.get(id);
            if (!scope.inputs().containsKey(id) && !scope.actualCodes().contains(code) && issuedCodes.contains(code)) {
                report.accept(new MesOrderException("PICK_LIST_MATERIAL_CONFLICT", "领料含本单未选用的分组物料：" + code));
            }
            if (!scope.groupedInputs().contains(id) || transfers.contains(id)) continue;
            boolean issued = scope.groupedRules().get(id).stream().allMatch(rule -> rule.applies(id)
                    ? rule.resolve(id, issuedCodes).complete(issuedCodes) : issuedCodes.contains(code));
            if (!issued) {
                report.accept(new MesOrderException("PICK_LIST_MATERIAL_MISSING",
                        "冻结输入物料缺少实领记录，请核对领料或工序间流转登记：" + code));
            }
        }
    }

    private List<Material> list(MesProcessPoolActiveOrderDO order, boolean frozenOnly) {
        var scope = readScope(order);
        var inputs = scope.inputs();
        var work = works.selectById(order.getWorkOrderId());
        if (work == null || work.getCode() == null || work.getCode().isBlank())
            throw invalid("工单缺少生产订单编号");
        Map<String, Material> merged = new LinkedHashMap<>();
        if (!frozenOnly) {
            catalogUnits(order, work.getCode()).forEach((code, unit) -> {
                var item = items.selectByCode(code);
                if (item == null || item.getId() == null || !code.equals(item.getCode())
                        || item.getName() == null || item.getName().isBlank())
                    throw invalid("工单物料主档不完整：" + code);
                merged.put(code, new Material(item.getId(), code, item.getName(), item.getSpecification(), unit, List.of()));
            });
        }
        // 清单、历史领料和实领记录不能把未选规格重新带回。其他工序确需领用的输入在下方保留。
        merged.values().removeIf(item -> scope.groupedCandidates().contains(item.materialId()) && !inputs.containsKey(item.materialId()));
        for (var input : inputs.entrySet()) {
            var item = items.selectById(input.getKey());
            if (item == null || item.getCode() == null || item.getCode().isBlank()
                    || item.getName() == null || item.getName().isBlank())
                throw invalid("工序输入物料主档不完整：" + input.getKey());
            String frozenCode = scope.groupedInputCodes().get(input.getKey());
            if (frozenCode != null && !frozenCode.equals(item.getCode().trim())) throw invalid("输入物料编码与冻结记录不一致：" + frozenCode);
            var unit = item.getUnitMeasureId() == null ? null : units.selectById(item.getUnitMeasureId());
            if (unit == null || unit.getName() == null || unit.getName().isBlank())
                throw invalid("物料缺少计量单位：" + item.getCode());
            var existing = merged.get(item.getCode());
            if (existing != null && !Objects.equals(existing.materialId(), item.getId()))
                throw invalid("物料身份或计量单位不一致：" + item.getCode());
            merged.put(item.getCode(), new Material(item.getId(), item.getCode(), item.getName(), item.getSpecification(),
                    existing == null ? unit.getName() : existing.unit(), List.copyOf(input.getValue())));
        }
        return List.copyOf(merged.values());
    }

    private List<MesKingdeeProductionMaterialListDO> materialRows(MesProcessPoolActiveOrderDO order, String number) {
        var rows = materialLists.selectListByProductionOrderNo(number);
        for (var row : rows) {
            if (!Objects.equals(number, row.getProductionOrderNo())
                    || row.getWorkOrderId() != null && !Objects.equals(order.getWorkOrderId(), row.getWorkOrderId()))
                throw invalid("生产用料清单与当前工单不一致");
        }
        return rows;
    }

    private List<ErpKingdeeProductionPickListItemDO> pickRows(String number) {
        var rows = pickItems.selectListByProductionOrderNo(number);
        for (var row : rows) {
            if (!Objects.equals(number, row.getProductionOrderNo())) throw invalid("领料明细与当前工单不一致");
        }
        return rows;
    }

    /** 仅供手工领料选料。存在实领时沿用实领单位，不换算。 */
    private Map<String, String> catalogUnits(MesProcessPoolActiveOrderDO order, String number) {
        Map<String, String> planned = new LinkedHashMap<>();
        for (var trace : pickListHistory.selectPickListHistoryByRoute(order.getRouteId(), order.getRouteVersionId())) {
            var item = JSON.parseObject(trace.getSourceSnapshotJson()).getJSONObject("pickListItem");
            mergeUnit(planned, item.getString("materialNumber"), item.getString("unitName"));
        }
        for (var row : materialRows(order, number)) {
            mergeUnit(planned, row.getChildMaterialCode(), row.getChildUnitName());
        }
        Map<String, String> issued = new LinkedHashMap<>();
        for (var row : pickRows(number)) {
            mergeUnit(issued, row.getMaterialNumber(), row.getUnitName());
        }
        planned.putAll(issued);
        return planned;
    }

    private void mergeUnit(Map<String, String> unitsByCode, String code, String unit) {
        if (code == null || code.isBlank()) {
            throw invalid("工单用料缺少物料编码");
        }
        if (unit == null || unit.isBlank()) {
            throw invalid("工单用料缺少计量单位：" + code);
        }
        String existing = unitsByCode.putIfAbsent(code, unit);
        if (existing != null && !existing.equals(unit)) {
            throw invalid("同一物料的工单用料单位不一致：" + code + "（" + existing + "、" + unit + "）");
        }
    }

    private List<Long> ids(JSONObject config, String key) {
        if (!(config.get(key) instanceof com.alibaba.fastjson.JSONArray array))
            throw invalid("工单工序缺少输入或输出物料配置");
        Set<Long> ids = new LinkedHashSet<>();
        for (Object value : array) {
            if (!(value instanceof Number n) || n.longValue() <= 0
                    || new java.math.BigDecimal(n.toString()).compareTo(java.math.BigDecimal.valueOf(n.longValue())) != 0
                    || !ids.add(n.longValue()))
                throw invalid("工单工序物料身份无效或重复");
        }
        return List.copyOf(ids);
    }
}
