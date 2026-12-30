package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOutputMaterialProgressCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 为检验填报页提供签名完成时间和颜色提示，不参与签名、审批或放行。 */
@Component
@RequiredArgsConstructor
class MesPqcProductionTimeReader {
    private final MesProcessPoolActiveOrderProcessSnapshotMapper snapshots;
    private final MesProcessPoolReportAllocationMapper allocations;
    private final MesProcessPoolSubmissionReviewMapper reviews;
    private final MesProProcessPoolEventMapper events;

    private record Step(Long routeProcessId, Long processId) {}
    private record Report(Step step, LocalDate day) {}

    void apply(Long orderId, List<MesFrontlinePqcProcessRespVO> processes) {
        var production = snapshots.selectListByActiveOrderId(orderId).stream()
                .collect(Collectors.groupingBy(row -> nameKey(row.getProcessNameSnapshot())));
        var inspections = processes.stream().collect(Collectors.groupingBy(row -> nameKey(row.getQaProcessName())));
        var approved = approvedReports(orderId);
        var ids = new LinkedHashSet<>(approved.keySet());
        processes.forEach(process -> process.getPqcTaskOptions().forEach(task -> {
            if (task.getSubmittedEventId() != null) ids.add(task.getSubmittedEventId());
        }));
        // 查询已按本次电子签名解析完成时间。没有匹配签名时不能用事件提交时间代替。
        var signatures = ids.isEmpty() ? Map.<Long, MesProProcessPoolEventMapper.CompletionTime>of()
                : events.selectCompletionTimes(ids).stream().collect(Collectors.toMap(
                        MesProProcessPoolEventMapper.CompletionTime::eventId, row -> row));
        Map<Long, LocalDateTime> completed = signatures.values().stream().filter(row -> row.completedAt() != null)
                .collect(Collectors.toMap(MesProProcessPoolEventMapper.CompletionTime::eventId,
                        MesProProcessPoolEventMapper.CompletionTime::completedAt));
        var times = approvedReportTimes(approved, completed);
        inspections.forEach((name, matches) -> {
            var steps = production.get(name);
            Step sameName = !name.isBlank() && matches.size() == 1 && steps != null && steps.size() == 1
                    ? new Step(steps.get(0).getRouteProcessId(), steps.get(0).getProcessId()) : null;
            for (var process : matches) {
                for (var task : process.getPqcTaskOptions()) {
                    var inspectedAt = task.getSubmittedEventId() == null ? null : completed.get(task.getSubmittedEventId());
                    task.setBusinessOccurredAt(inspectedAt);
                    var signature = task.getSubmittedEventId() == null ? null : signatures.get(task.getSubmittedEventId());
                    task.setSignedAt(signature == null ? null : signature.signedAt());
                    if (task.getProductionEvidence() != null) {
                        // 分日签名只比较签署时引用的有效报工，独立于工序名称和后来的配置变动。
                        if (inspectedAt == null) continue;
                        var latest = latestLinkedCompletion(task, approved, completed);
                        task.setProductionTimeWarning(latest != null && inspectedAt.isBefore(latest));
                    } else if (sameName != null) {
                        // 未分日的订单不能用入池日期代替实际生产日期。
                        LocalDate day = task.getDailyProductionQuantity() == null ? null : task.getBusinessDate();
                        var latest = times.get(new Report(sameName, day));
                        task.setProductionTimeWarning(latest == null ||
                                (inspectedAt != null && inspectedAt.isBefore(latest)));
                    }
                }
            }
        });
    }

    private static LocalDateTime latestLinkedCompletion(MesFrontlinePqcProcessRespVO.PqcTaskOption task,
                                                        Map<Long, MesProProcessPoolEventDO> approved,
                                                        Map<Long, LocalDateTime> completed) {
        var evidence = JsonUtils.parseObject(task.getProductionEvidence(), MesPqcDailyProduction.Evidence.class);
        // 与分日报工的 selectReportDays 一致。缺失生产实际完成时间时保留日期核对提示，不能用提交日补齐。
        return evidence.lines().stream().map(line -> approved.get(Long.valueOf(line.event())))
                .filter(event -> event != null && evidence.source().equals(event.getRouteProcessId().toString()))
                .map(event -> completed.get(event.getId()))
                .filter(at -> at != null && at.toLocalDate().equals(task.getBusinessDate()))
                .max(LocalDateTime::compareTo).orElse(null);
    }

    private Map<Long, MesProProcessPoolEventDO> approvedReports(Long orderId) {
        var current = allocations.selectListByActiveOrderIds(List.of(orderId));
        var reviewIds = current.stream().map(MesProcessPoolReportAllocationDO::getReviewId)
                .filter(Objects::nonNull).distinct().toList();
        if (reviewIds.isEmpty()) return Map.of();
        var approved = MesOutputMaterialProgressCalculator.approvedAllocations(current, reviews.selectBatchIds(reviewIds));
        var eventIds = approved.stream().map(MesProcessPoolReportAllocationDO::getEventId).distinct().toList();
        if (eventIds.isEmpty()) return Map.of();
        var byId = events.selectProductionSubmitsByIds(eventIds).stream()
                .collect(Collectors.toMap(MesProProcessPoolEventDO::getId, event -> event));
        Map<Long, MesProProcessPoolEventDO> reports = new HashMap<>();
        for (var allocation : approved) {
            var event = byId.get(allocation.getEventId());
            if (event == null ||
                    !Objects.equals(allocation.getRouteProcessId(), event.getRouteProcessId()) ||
                    !Objects.equals(allocation.getProcessId(), event.getProcessId())) continue;
            reports.put(event.getId(), event);
        }
        return reports;
    }

    private static Map<Report, LocalDateTime> approvedReportTimes(Map<Long, MesProProcessPoolEventDO> reports,
                                                                 Map<Long, LocalDateTime> completed) {
        Map<Report, LocalDateTime> times = new HashMap<>();
        for (var event : reports.values()) {
            var step = new Step(event.getRouteProcessId(), event.getProcessId());
            var at = completed.get(event.getId());
            if (at == null) continue;
            times.merge(new Report(step, at.toLocalDate()), at, MesPqcProductionTimeReader::later);
            times.merge(new Report(step, null), at, MesPqcProductionTimeReader::later);
        }
        return times;
    }

    private static LocalDateTime later(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static String nameKey(String name) {
        if (name == null) return "";
        return Normalizer.normalize(name, Normalizer.Form.NFKC).strip().replaceFirst("工序$", "").strip();
    }
}
