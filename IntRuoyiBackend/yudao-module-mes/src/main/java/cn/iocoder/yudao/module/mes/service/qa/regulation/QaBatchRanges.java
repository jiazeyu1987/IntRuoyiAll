package cn.iocoder.yudao.module.mes.service.qa.regulation;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.BatchRange;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_ITEM_INVALID;

/** 分段依据完整规程，不按当天任务、表格行号或检验员筛选后的顺序划分。 */
public final class QaBatchRanges {
    private QaBatchRanges() {}

    public record Step(Long id, Long commonVersionId, String code, String name, Integer sort) {
        String key() {
            return (commonVersionId == null ? "P:" : "C:" + commonVersionId + ":") + code.trim();
        }
    }

    public static void validateDraft(MesQaInspectionRegulationSaveReqVO request,
                                     List<MesQaInspectionRegulationProcessDO> common) {
        List<Step> steps = new ArrayList<>();
        for (var process : request.getProcesses()) {
            // 草稿工序尚未落库，使用临时负编号，仅用于校验。
            steps.add(new Step(-1L - steps.size(), null, process.getProcessCode(), process.getProcessName(), process.getSort()));
        }
        appendCommon(steps, request.getCommonRegulationVersionIds(), common);
        resolve(request.getBatchRanges(), steps);
    }

    public static void appendCommon(List<Step> steps, List<Long> versionIds,
                                    List<MesQaInspectionRegulationProcessDO> common) {
        for (Long versionId : versionIds) {
            int before = steps.size();
            for (var process : common) {
                if (versionId.equals(process.getRegulationVersionId())) {
                    steps.add(new Step(process.getId(), versionId, process.getProcessCode(), process.getProcessName(), process.getSort()));
                }
            }
            if (steps.size() == before) throw invalid("关联的通用规程缺少工序：" + versionId);
        }
    }

    // 与检验填写页 pqcProjection 的通用规程显示次序一致，其他通用工序保留绑定顺序。
    private static int commonRank(Step step) {
        return switch (step.name().trim()) {
            case "初包装", "初包装过程检验规程", "小包装" -> 1;
            case "大中包装", "大中包装过程检验规程", "中大包装" -> 2;
            default -> 3;
        };
    }

    public static Map<Long, String> resolve(List<BatchRange> ranges, List<Step> steps) {
        if (ranges == null || ranges.isEmpty()) return Map.of();
        List<Step> ordered = new ArrayList<>();
        steps.stream().filter(s -> s.commonVersionId() == null)
                .sorted(Comparator.comparing(Step::sort).thenComparing(Step::id)).forEach(ordered::add);
        steps.stream().filter(s -> s.commonVersionId() != null).sorted((a, b) -> {
            int left = commonRank(a), right = commonRank(b);
            return left == right && left != 3 ? a.id().compareTo(b.id()) : Integer.compare(left, right);
        }).forEach(ordered::add);
        List<String> keys = ordered.stream().map(Step::key).toList();
        if (keys.isEmpty() || new HashSet<>(keys).size() != keys.size()) throw invalid("工序为空或工序编码重复");
        var names = new HashSet<String>();
        Map<Long, String> result = new LinkedHashMap<>();
        for (var rule : ranges) {
            if (rule == null || rule.getName() == null || rule.getName().isBlank() || rule.getMode() == null) {
                throw invalid("请填写范围名称和分段条件");
            }
            String name = rule.getName().trim();
            if (!names.add(name)) throw invalid("范围名称重复：" + name);
            var members = members(rule, keys);
            if (members == null || members.isEmpty()) throw invalid(name + " 未包含任何工序");
            for (String key : members) {
                var step = ordered.get(position(keys, key, name));
                if (result.putIfAbsent(step.id(), name) != null) throw invalid(step.name() + " 被重复划分");
            }
        }
        for (Step step : ordered) {
            if (!result.containsKey(step.id())) throw invalid(step.name() + " 未划入任何范围");
        }
        return result;
    }

    private static List<String> members(BatchRange rule, List<String> keys) {
        if ("CUSTOM".equals(rule.getMode())) return rule.getProcessKeys();
        int start = position(keys, rule.getStartKey(), rule.getName());
        return switch (rule.getMode()) {
            case "BEFORE" -> keys.subList(0, start);
            case "THROUGH" -> keys.subList(0, start + 1);
            case "ONLY" -> List.of(keys.get(start));
            case "AFTER" -> keys.subList(start + 1, keys.size());
            case "FROM" -> keys.subList(start, keys.size());
            case "BETWEEN" -> {
                int end = position(keys, rule.getEndKey(), rule.getName());
                if (end <= start || rule.getIncludeStart() == null || rule.getIncludeEnd() == null) {
                    throw invalid(rule.getName() + " 请按先后顺序选择起止工序，并指定是否包含首尾");
                }
                yield keys.subList(start + (rule.getIncludeStart() ? 0 : 1), end + (rule.getIncludeEnd() ? 1 : 0));
            }
            default -> throw invalid(rule.getName() + " 的条件无效");
        };
    }

    private static int position(List<String> keys, String key, String name) {
        int index = key == null ? -1 : keys.indexOf(key);
        if (index < 0) throw invalid(name + " 的工序不存在，请重新选择");
        return index;
    }

    private static ServiceException invalid(String reason) {
        return exception(QA_INSPECTION_REGULATION_ITEM_INVALID, "检验范围：" + reason);
    }
}
