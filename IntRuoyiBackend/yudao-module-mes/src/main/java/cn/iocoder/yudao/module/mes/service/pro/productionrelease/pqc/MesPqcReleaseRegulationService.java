package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail;
import cn.iocoder.yudao.module.mes.service.pro.route.MesVersionFileService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MesPqcReleaseRegulationService {
    private final MesPqcReleaseOrderDetailService orders;
    private final MesPqcInspectionTaskMapper tasks;
    private final MesVersionFileService files;

    public record Link(String taskId, List<String> processNames, boolean available) {}

    public List<Link> links(List<PqcSubmissionDetail> submissions) {
        var fileIds = files.inspectionFileIds(submissions.stream()
                .map(PqcSubmissionDetail::getRegulationVersionId).distinct().toList());
        // 多个工序或业务版本可共用同一个原件。缺失的原件按各自的规程分别提示。
        var groups = submissions.stream().collect(Collectors.groupingBy(row -> {
            var fileId = fileIds.get(row.getRegulationVersionId());
            return fileId == null ? "missing:" + row.getRegulationVersionId() : "file:" + fileId;
        }, LinkedHashMap::new, Collectors.toList()));
        return groups.values().stream().map(group -> {
            var first = group.get(0);
            return new Link(first.getPqcTaskId().toString(),
                    group.stream().map(PqcSubmissionDetail::getQaProcessName).distinct().toList(),
                    fileIds.containsKey(first.getRegulationVersionId()));
        }).toList();
    }

    @Transactional(readOnly = true)
    public FileDO preview(Long viewerId, Long applicationId, Long taskId) {
        var application = orders.requireSource(viewerId, applicationId).application();
        var task = tasks.selectById(taskId);
        if (task == null || task.getSubmittedEventId() == null
                || !Objects.equals(task.getActiveOrderId(), application.getActiveOrderId())
                || !Objects.equals(task.getWorkOrderId(), application.getWorkOrderId())
                || task.getQaRegulationId() == null || task.getRegulationVersionId() == null) {
            throw new AccessDeniedException("检验任务不属于本次生产放行的已提交记录");
        }
        // 计划可以升版，已提交的检验始终使用任务原始规程。
        return files.readSubmittedInspection(task.getQaRegulationId(), task.getRegulationVersionId());
    }
}
