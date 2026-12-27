package cn.iocoder.yudao.module.mes.service.pro.frontline;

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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 仅为填报页提供颜色提示，不绑定生产工序，不参与签名、审批或放行。 */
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
        var times = approvedReportTimes(orderId);
        inspections.forEach((name, matches) -> {
            var steps = production.get(name);
            if (name.isBlank() || matches.size() != 1 || steps == null || steps.size() != 1) return;
            var step = new Step(steps.get(0).getRouteProcessId(), steps.get(0).getProcessId());
            for (var task : matches.get(0).getPqcTaskOptions()) {
                // 有报工依据时按关联工序和实际生产日期提示，不能再按同名工序的提交时间标红。
                if (task.getProductionEvidence() != null) continue;
                // 未分日的订单不能用入池日期代替实际生产日期。
                LocalDate day = task.getDailyProductionQuantity() == null ? null : task.getBusinessDate();
                var latest = times.get(new Report(step, day));
                task.setProductionTimeWarning(latest == null ||
                        (task.getSubmittedAt() != null && task.getSubmittedAt().isBefore(latest)));
            }
        });
    }

    private Map<Report, LocalDateTime> approvedReportTimes(Long orderId) {
        var current = allocations.selectListByActiveOrderIds(List.of(orderId));
        var reviewIds = current.stream().map(MesProcessPoolReportAllocationDO::getReviewId)
                .filter(Objects::nonNull).distinct().toList();
        if (reviewIds.isEmpty()) return Map.of();
        var approved = MesOutputMaterialProgressCalculator.approvedAllocations(current, reviews.selectBatchIds(reviewIds));
        var eventIds = approved.stream().map(MesProcessPoolReportAllocationDO::getEventId).distinct().toList();
        if (eventIds.isEmpty()) return Map.of();
        var byId = events.selectProductionSubmitsByIds(eventIds).stream()
                .collect(Collectors.toMap(MesProProcessPoolEventDO::getId, event -> event));
        Map<Report, LocalDateTime> times = new HashMap<>();
        for (var allocation : approved) {
            var event = byId.get(allocation.getEventId());
            if (event == null || event.getServerSubmitTime() == null ||
                    !Objects.equals(allocation.getRouteProcessId(), event.getRouteProcessId()) ||
                    !Objects.equals(allocation.getProcessId(), event.getProcessId())) continue;
            var step = new Step(allocation.getRouteProcessId(), allocation.getProcessId());
            var at = event.getServerSubmitTime();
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
