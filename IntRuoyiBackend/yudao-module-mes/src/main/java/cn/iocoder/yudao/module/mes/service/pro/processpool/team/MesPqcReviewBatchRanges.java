package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineEventRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources;
import cn.iocoder.yudao.module.mes.service.qa.regulation.QaBatchRanges;
import com.alibaba.fastjson.JSON;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 只为已经过组长责任范围过滤的当前页标注检验范围，不改变审批权限或分页。 */
@Service
@RequiredArgsConstructor
public class MesPqcReviewBatchRanges {
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesQaInspectionRegulationVersionMapper versions;
    private final MesQaInspectionRegulationProcessMapper processes;
    private final MesPqcInspectionTaskMapper tasks;

    public void annotate(List<ProcessPoolTimelineEventRespVO> rows) {
        if (rows.stream().anyMatch(row -> row.getActiveOrderId() == null || row.getGroupedEventIds() == null
                || row.getGroupedEventIds().isEmpty())) {
            throw invalidParamException("缺少活跃订单或复核组明细，无法确认检验范围");
        }
        var byOrder = rows.stream().collect(Collectors.groupingBy(ProcessPoolTimelineEventRespVO::getActiveOrderId));
        var active = orders.selectByIds(byOrder.keySet());
        if (active.size() != byOrder.size()) throw invalidParamException("检验范围对应订单已变化，请刷新");
        var productIds = active.stream().map(o -> o.getQaRegulationVersionId()).distinct().toList();
        var rules = new HashMap<Long, List<MesQaInspectionRegulationSaveReqVO.BatchRange>>();
        for (var version : versions.selectByIds(productIds)) {
            var snapshot = JSON.parseObject(version.getSnapshotJson(), MesQaInspectionRegulationSaveReqVO.class);
            if (snapshot == null) throw invalidParamException("缺少检验规程快照，无法确认复核范围");
            rules.put(version.getId(), snapshot.getBatchRanges() == null ? List.of() : snapshot.getBatchRanges());
        }
        if (rules.size() != productIds.size()) throw invalidParamException("缺少订单锁定的检验规程版本");
        var segmented = active.stream().filter(o -> !rules.get(o.getQaRegulationVersionId()).isEmpty()).toList();
        if (segmented.isEmpty()) return;
        var versionIds = segmented.stream().flatMap(o -> MesPqcQaSources.requireVersionIds(o).stream()).distinct().toList();
        var allSteps = processes.selectListByVersionIds(versionIds);
        var eventIds = segmented.stream().flatMap(o -> byOrder.get(o.getId()).stream())
                .flatMap(row -> row.getGroupedEventIds().stream()).distinct().toList();
        var byEvent = tasks.selectList(new LambdaQueryWrapperX<MesPqcInspectionTaskDO>()
                .in(MesPqcInspectionTaskDO::getSubmittedEventId, eventIds)
                .select(MesPqcInspectionTaskDO::getSubmittedEventId, MesPqcInspectionTaskDO::getActiveOrderId,
                        MesPqcInspectionTaskDO::getQaProcessId, MesPqcInspectionTaskDO::getPlanQaProcessId))
                .stream().collect(Collectors.toMap(MesPqcInspectionTaskDO::getSubmittedEventId, task -> task));
        for (var order : segmented) {
            Long productId = order.getQaRegulationVersionId();
            var steps = new ArrayList<QaBatchRanges.Step>();
            allSteps.stream().filter(p -> productId.equals(p.getRegulationVersionId())).forEach(p -> steps.add(
                    new QaBatchRanges.Step(p.getId(), null, p.getProcessCode(), p.getProcessName(), p.getSort())));
            QaBatchRanges.appendCommon(steps, MesPqcQaSources.requireVersionIds(order).stream()
                    .filter(id -> !productId.equals(id)).toList(), allSteps);
            Map<Long, String> membership = QaBatchRanges.resolve(rules.get(productId), steps);
            for (var row : byOrder.get(order.getId())) {
                // 同一复核组的全部提交必须同属一段，不能只按代表行批准整个组。
                for (Long eventId : row.getGroupedEventIds()) {
                    var task = byEvent.get(eventId);
                    if (task == null || !Objects.equals(task.getActiveOrderId(), order.getId())
                            || !membership.containsKey(task.currentQaProcessId())) {
                        throw invalidParamException("复核组的检验工序已变化，请刷新核对");
                    }
                    String name = membership.get(task.currentQaProcessId());
                    if (row.getBatchRangeName() != null && !name.equals(row.getBatchRangeName())) {
                        throw invalidParamException("复核组包含不同检验范围，不能整组批准");
                    }
                    row.setBatchRangeName(name);
                }
            }
        }
    }
}
