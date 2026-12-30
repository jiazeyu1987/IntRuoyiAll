package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesPqcProductionMappingMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOutputMaterialProgressCalculator;
import cn.iocoder.yudao.module.mes.service.pro.route.MesPqcProductionMappingService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesPqcProductionMappingService.Binding;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 只累计当前订单分到的有效数量。已签记录按签署当时的来源比较，不受后来配置变更影响。 */
@Component
@RequiredArgsConstructor
public class MesPqcDailyProduction {
    private static final String MISSING_SOURCE =
            "本单使用的版本缺少产量来源，请联系项目编辑人员在「在制工单」中找到本单，打开「检验关联」补齐。";
    private final MesPqcProductionMappingMapper mappings;
    private final MesProcessPoolReportAllocationMapper allocations;
    private final MesProcessPoolSubmissionReviewMapper reviews;
    private final MesProProcessPoolEventMapper events;

    public record Day(String date, long quantity, String evidence) {}
    public record Line(String event, String allocation, String review, String quantity) {}
    public record Evidence(String source, List<String> related, List<Line> lines) {}
    private record Key(Long version, String process) {}
    record Reports(Map<String, Map<LocalDate, List<Line>>> steps, Set<String> undated) {
        Map<LocalDate, Day> days(Binding binding) {
            Map<LocalDate, Day> days = new TreeMap<>();
            if (undated.contains(binding.source())) return days;
            steps.getOrDefault(binding.source(), Map.of()).forEach((date, lines) -> {
                var total = lines.stream().map(l -> new BigDecimal(l.quantity())).reduce(BigDecimal.ZERO, BigDecimal::add);
                if (total.signum() <= 0 || total.stripTrailingZeros().scale() > 0)
                    throw invalidParamException("当天有效报工合计必须为正整数，请核对生产报工");
                var evidence = new Evidence(binding.source(), binding.related(), lines);
                days.put(date, new Day(date.toString(), total.longValueExact(), JsonUtils.toJsonString(evidence)));
            });
            return days;
        }
    }

    private Map<Key, Binding> bindings(Long route, Set<Long> versions) {
        Map<Key, Binding> result = new HashMap<>();
        for (Long version : versions) {
            var row = mappings.latest(route, version);
            if (row == null) continue;
            for (var binding : MesPqcProductionMappingService.decode(row))
                result.put(new Key(version, binding.qaId()), binding);
        }
        return result;
    }

    Reports reports(Long orderId) {
        var current = allocations.selectListByActiveOrderIds(List.of(orderId));
        var reviewIds = current.stream().map(MesProcessPoolReportAllocationDO::getReviewId)
                .filter(Objects::nonNull).distinct().toList();
        if (reviewIds.isEmpty()) return new Reports(Map.of(), Set.of());
        var approved = MesOutputMaterialProgressCalculator.approvedAllocations(current, reviews.selectBatchIds(reviewIds));
        var ids = approved.stream().map(MesProcessPoolReportAllocationDO::getEventId).distinct().toList();
        if (ids.isEmpty()) return new Reports(Map.of(), Set.of());
        var dates = events.selectReportDays(ids).stream().collect(Collectors.toMap(
                MesProProcessPoolEventMapper.ReportDay::eventId, MesProProcessPoolEventMapper.ReportDay::productionDate));
        var byId = events.selectProductionSubmitsByIds(ids).stream()
                .collect(Collectors.toMap(e -> e.getId(), e -> e));
        Map<String, Map<LocalDate, List<Line>>> steps = new HashMap<>();
        Set<String> undated = new HashSet<>();
        for (var a : approved.stream().sorted(Comparator.comparing(MesProcessPoolReportAllocationDO::getId)).toList()) {
            var e = byId.get(a.getEventId());
            if (e == null || !orderId.equals(a.getActiveOrderId()) || !Objects.equals(a.getProcessId(), e.getProcessId())
                    || !Objects.equals(a.getRouteProcessId(), e.getRouteProcessId()))
                throw invalidParamException("生产报工与分配工序不一致");
            if (a.getAllocatedQuantity() == null || a.getAllocatedQuantity().signum() < 0)
                throw invalidParamException("生产分配数量无效");
            if (a.getAllocatedQuantity().signum() == 0) continue;
            String step = a.getRouteProcessId().toString();
            LocalDate date = dates.get(a.getEventId());
            if (date == null) {
                undated.add(step);
                continue;
            }
            steps.computeIfAbsent(step, key -> new TreeMap<>()).computeIfAbsent(date, key -> new ArrayList<>())
                    .add(new Line(e.getId().toString(), a.getId().toString(), a.getReviewId().toString(),
                            a.getAllocatedQuantity().stripTrailingZeros().toPlainString()));
        }
        return new Reports(steps, undated);
    }

    Map<LocalDate, Day> requireDays(MesPqcInspectionTaskDO task) {
        var version = task.currentRegulationVersionId();
        var binding = bindings(task.currentRouteVersionId(), Set.of(version))
                .get(new Key(version, task.currentQaProcessId().toString()));
        if (binding == null) throw invalidParamException(MISSING_SOURCE);
        var data = reports(task.getActiveOrderId());
        if (data.undated().contains(binding.source())) throw invalidParamException("该工序有报工缺少有效的签名时间和实际完成时间，无法按日汇总");
        return data.days(binding);
    }

    static Day require(Map<LocalDate, Day> days, LocalDate date, Long expected) {
        var day = days.get(date);
        if (day == null) throw invalidParamException("所选日期没有已审核通过的生产报工");
        if (!Objects.equals(expected, day.quantity())) throw invalidParamException("当日产量已变化，请刷新后核对");
        return day;
    }

    void apply(MesProcessPoolActiveOrderDO order, List<MesFrontlinePqcProcessRespVO> processes) {
        var config = bindings(order.getRouteVersionId(), processes.stream()
                .map(MesFrontlinePqcProcessRespVO::getRegulationVersionId).collect(Collectors.toSet()));
        var data = reports(order.getId());
        for (var process : processes) {
            var binding = config.get(new Key(process.getRegulationVersionId(), process.getQaProcessId().toString()));
            var days = binding == null ? Map.<LocalDate, Day>of() : data.days(binding);
            process.setProductionDays(List.copyOf(days.values()));
            if (binding == null) process.setProductionProblem(MISSING_SOURCE);
            else if (data.undated().contains(binding.source())) process.setProductionProblem("生产报工缺少有效的签名时间和实际完成时间，无法按日汇总");
            for (var task : process.getPqcTaskOptions()) {
                if (task.getDailyProductionQuantity() == null) continue;
                if (task.getProductionEvidence() != null) {
                    var original = JsonUtils.parseObject(task.getProductionEvidence(), Evidence.class);
                    if (data.undated().contains(original.source())) {
                        task.setProductionNotice("生产日期待核对");
                        continue;
                    }
                    var now = data.steps().getOrDefault(original.source(), Map.of()).getOrDefault(task.getBusinessDate(), List.of());
                    task.setProductionNotice(notice(original.lines(), now));
                } else if ("PENDING".equals(task.getTaskStatus())) {
                    var day = days.get(task.getBusinessDate());
                    if (day != null) {
                        task.setReportedDailyQuantity(day.quantity());
                        task.setProductionEvidence(day.evidence());
                    }
                }
            }
        }
    }

    String notice(List<Line> original, List<Line> now) {
        if (original.equals(now)) return null;
        var current = now.stream().map(Line::event).collect(Collectors.toSet());
        for (var line : original) {
            if (current.contains(line.event())) continue;
            MesProcessPoolSubmissionReviewDO latest = reviews.selectLatestByEventId(Long.valueOf(line.event()));
            if (latest != null && latest.withdrawsProductionApproval()) return "生产已撤回";
        }
        return now.containsAll(original) ? "生产已补报" : "生产已更正";
    }
}
