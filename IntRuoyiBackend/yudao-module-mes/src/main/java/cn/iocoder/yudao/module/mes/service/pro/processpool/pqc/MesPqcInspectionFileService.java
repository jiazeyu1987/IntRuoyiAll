package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionFileMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionFileMapper.Source;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderWorkbenchService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleasePageItem;
import cn.iocoder.yudao.module.mes.service.pro.route.MesVersionFileService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MesPqcInspectionFileService {
    private final MesPqcInspectionFileMapper mapper;
    private final MesTeamLeaderWorkbenchService workbench;
    private final MesVersionFileService files;

    public record Link(String taskId, String versionNo, boolean common, String fileName, String status) {}
    private record Order(Long activeOrderId, Long workOrderId) {}

    private static Link link(Source source) {
        String status;
        if (source.getVersionId() == null) {
            status = "INVALID_VERSION";
        } else if (source.getFileId() == null || source.getFileId().isBlank()) {
            status = "NOT_UPLOADED";
        } else {
            status = "AVAILABLE";
        }
        return new Link(source.getTaskId().toString(), source.getVersionNo(),
                MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON.equals(source.getOwnerModule()),
                "AVAILABLE".equals(status) ? source.getFileName() : null, status);
    }

    public Map<Long, List<Link>> releaseLinks(List<MesPqcProductionReleasePageItem> page) {
        var ids = page.stream().map(MesPqcProductionReleasePageItem::getActiveOrderId)
                .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        var byOrder = mapper.selectSubmitted(TenantContextHolder.getRequiredTenantId(), ids, null).stream()
                .collect(Collectors.groupingBy(s -> new Order(s.getActiveOrderId(), s.getWorkOrderId()),
                        Collectors.mapping(MesPqcInspectionFileService::link, Collectors.toList())));
        return page.stream().collect(Collectors.toMap(MesPqcProductionReleasePageItem::getApplicationId,
                row -> byOrder.getOrDefault(new Order(row.getActiveOrderId(), row.getWorkOrderId()), List.of())));
    }

    private List<Source> visibleSources(ProcessPoolTimelineDetailRespVO detail) {
        var eventIds = detail.getPqcProcessSubmissions().stream()
                .map(ProcessPoolTimelineDetailRespVO.PqcProcessSubmission::getId).toList();
        if (eventIds.isEmpty()) return List.of();
        return mapper.selectSubmitted(TenantContextHolder.getRequiredTenantId(), List.of(detail.getActiveOrderId()), eventIds)
                .stream().filter(s -> detail.getWorkOrderId().equals(s.getWorkOrderId())).toList();
    }

    public List<Link> leaderLinks(ProcessPoolTimelineDetailRespVO detail) {
        return visibleSources(detail).stream().map(MesPqcInspectionFileService::link).toList();
    }

    @Transactional(readOnly = true)
    public FileDO leaderPreview(Long viewerId, Long eventId, boolean history, Long taskId) {
        // 两次读取均按当前登录人重新校验工序和历史表单范围，不能凭任务编号直接取文件。
        var detail = workbench.getPqcProcessDetail(viewerId, eventId, history);
        var source = visibleSources(detail).stream().filter(s -> s.getTaskId().equals(taskId))
                .findFirst().orElseThrow(() -> new AccessDeniedException("检验任务不属于可查看的工序记录"));
        if (source.getVersionId() == null) throw new AccessDeniedException("检验规程版本无效");
        return files.readSubmittedInspection(source.getRegulationId(), source.getVersionId());
    }
}
