package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesInputReplacementVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesRouteMaterialGroupVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MappedMaterialEvidence;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderReplenishmentQueryService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFormalProductionPickListSourceResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.ReplacementLotRegistry;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 仅依据草稿和本地已同步的原单预览。预览不创建活跃订单，也不触发 ERP 同步。 */
@Service
@RequiredArgsConstructor
public class InputReplacementPreviewService {
    private final MesProWorkOrderMapper orders;
    private final MesMdItemMapper items;
    private final MesKingdeeProductionMaterialListMapper plans;
    private final MesFormalProductionPickListSourceResolver picks;
    private final MesActiveOrderReplenishmentQueryService supplements;
    private final ReplacementLotRegistry lotRegistry;

    public record Draft(@NotNull Long routeProcessId, @NotNull List<@NotNull Long> inputMaterialIds,
                        List<@NotNull MesRouteMaterialGroupVO> inputMaterialGroups,
                        @NotNull List<@NotNull MesInputReplacementVO> inputReplacements) {}
    public record Request(@NotBlank String orderCode, @NotNull Long routeVersionId, @NotNull Long currentProcessId,
                          @NotNull Boolean inputReplacementEnabled,
                          @NotEmpty List<@NotNull @Valid Draft> processes) {}
    public record Demand(String code, String billNo, String entryId, BigDecimal quantity, String unit) {}
    public record Input(String inputId, List<Demand> demands, MappedMaterialEvidence.Result evidence) {}
    public record Preview(String productCode, List<Input> inputs, List<String> warnings) {}

    @Transactional(readOnly = true)
    public Preview preview(Request request) {
        if (!request.inputReplacementEnabled()) throw invalidParamException("本工艺已关闭物料映射");
        var work = orders.selectByCode(request.orderCode().trim());
        if (work == null) throw invalidParamException("未找到生产订单 {}", request.orderCode());
        var product = work.getProductId() == null ? null : items.selectById(work.getProductId());
        if (product == null || product.getCode() == null) throw invalidParamException("工单缺少产品编码");
        var planned = plans.selectListByWorkOrderId(work.getId());
        List<String> warnings = new ArrayList<>();
        Set<String> pendingCodes = new HashSet<>();
        var snapshots = new ArrayList<MesProcessPoolActiveOrderProcessSnapshotDO>();
        for (var process : request.processes()) {
            InputReplacements.validate(process.inputMaterialIds(), process.inputReplacements(), items::selectByCode);
            var config = new JSONObject(true);
            config.put("routeProcessId", process.routeProcessId());
            config.put("inputMaterialIds", JSON.toJSON(process.inputMaterialIds()));
            InputReplacements.freeze(process.inputReplacements(), config, product.getCode());
            InputReplacements.freezePlan(config, planned, work.getId());
            if (process.inputMaterialGroups() != null) {
                resolveGroups(process, request, config, work, planned, pendingCodes, warnings);
            }
            snapshots.add(new MesProcessPoolActiveOrderProcessSnapshotDO().setRouteProcessId(process.routeProcessId())
                    .setProductionConfigSnapshotJson(config.toJSONString()));
        }
        InputReplacements.freezeConflicts(snapshots, items::selectListByIds);
        var current = snapshots.stream().filter(s -> request.currentProcessId().equals(s.getRouteProcessId()))
                .findFirst().orElseThrow(() -> invalidParamException("未找到预览工序"));
        var config = JSON.parseObject(current.getProductionConfigSnapshotJson());
        var rules = InputReplacements.frozen(config);
        if (rules.rows().isEmpty()) throw invalidParamException("本工序没有适用于产品 {} 的替换关系", product.getCode());
        var checked = picks.inspectForPreview(work);
        checked.exceptions().forEach(issue -> warnings.add(issue.message()));
        var evidence = MappedMaterialEvidence.preview(checked.sources(), supplements.readSources(work.getId()), lotRegistry, true);
        List<Input> inputs = new ArrayList<>();
        for (var id : config.getJSONArray("inputMaterialIds").toJavaList(Long.class)) {
            if (!rules.applies(id)) continue;
            Set<String> codes = rules.rows().stream().filter(r -> r.getInputIds().contains(id.toString()))
                    .map(MesInputReplacementVO::getMaterialCode).collect(Collectors.toSet());
            var demands = planned.stream().filter(row -> Objects.equals(work.getId(), row.getWorkOrderId())
                    && row.getChildMaterialCode() != null && codes.contains(row.getChildMaterialCode().trim()))
                    .map(row -> new Demand(row.getChildMaterialCode(), row.getSourceBillNo(), row.getSourceEntryId(),
                            row.getRequiredQuantity(), row.getChildUnitName())).toList();
            var result = evidence.forInput(rules, id, false);
            var undecided = codes.stream().filter(pendingCodes::contains).sorted().toList();
            if (!undecided.isEmpty()) {
                String warning = "物料 " + String.join("、", undecided) + " 的去向待组长选料后核对";
                result = new MappedMaterialEvidence.Result(
                        result.materials().stream().filter(row -> !pendingCodes.contains(row.materialCode())).toList(),
                        result.supplements().stream().filter(row -> !pendingCodes.contains(row.materialCode())).toList(),
                        result.registrationRequirements(), result.warning() == null ? warning : result.warning() + "，" + warning);
            }
            inputs.add(new Input(id.toString(), demands, result));
        }
        if (inputs.isEmpty() && warnings.isEmpty()) warnings.add("本工单选中的输入物料没有对应的替换关系");
        return new Preview(product.getCode(), inputs, warnings);
    }

    private void resolveGroups(Draft process, Request request, JSONObject config, MesProWorkOrderDO work,
                               List<MesKingdeeProductionMaterialListDO> planned, Set<String> pendingCodes,
                               List<String> warnings) {
        MesRouteMaterialGroups.validate(process.inputMaterialIds(), process.inputMaterialGroups(), List.of(), null, null);
        var determined = new ArrayList<MesRouteMaterialGroupVO>();
        var applicable = InputReplacements.frozen(config);
        for (var group : process.inputMaterialGroups()) {
            if (!"ANY".equals(group.getMode())) {
                determined.add(group);
                continue;
            }
            // 其他工序的任选也可能占用同一张领料分录，未选择前不能断定批号归属。
            var direct = group.getMaterialIds().stream().filter(id -> !applicable.applies(id)).toList();
            if (!direct.isEmpty()) items.selectListByIds(direct).forEach(item -> pendingCodes.add(item.getCode()));
            var pendingIds = group.getMaterialIds().stream().map(String::valueOf).collect(Collectors.toSet());
            applicable.rows().stream().filter(row -> row.getInputIds().stream().anyMatch(pendingIds::contains))
                    .map(MesInputReplacementVO::getMaterialCode).forEach(pendingCodes::add);
            if (process.routeProcessId().equals(request.currentProcessId())
                    && group.getMaterialIds().stream().anyMatch(applicable::applies)) {
                warnings.add("任选组待组长加入订单时选料，暂不计入预览");
            }
        }
        // 仅对已能确定的输入复用正式订单选料。预览不替组长选择，也不计算产出。
        var candidates = determined.stream().flatMap(group -> group.getMaterialIds().stream()).toList();
        config.put("inputMaterialIds", JSON.toJSON(candidates));
        if (determined.isEmpty()) return;
        var route = new JSONObject();
        route.put("inputMaterialIds", JSON.toJSON(candidates));
        route.put("outputMaterialIds", JSON.toJSON(List.of()));
        route.put(MesRouteMaterialGroups.INPUT, JSON.parseArray(JSON.toJSONString(determined)));
        MesRouteMaterialGroups.freeze(route, config, request.routeVersionId(), work.getId(),
                "工序 " + process.routeProcessId(), Map.of(), work.getMaterialSpecification(),
                items::selectListByIds, () -> planned);
    }
}
