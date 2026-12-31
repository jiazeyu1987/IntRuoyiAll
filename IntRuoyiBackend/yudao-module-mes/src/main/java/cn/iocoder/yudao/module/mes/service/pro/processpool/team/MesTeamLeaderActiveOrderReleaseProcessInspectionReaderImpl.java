package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.frontline.ActiveOrderSnapshotResolver;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MesTeamLeaderActiveOrderReleaseProcessInspectionReaderImpl
        implements MesTeamLeaderActiveOrderReleaseProcessInspectionReader {

    private final MesPqcInspectionTaskMapper taskMapper;
    private final MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    private final MesProProcessPoolEventMapper eventMapper;
    private final MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    private final MesProcessPoolSubmissionReviewMapper reviewMapper;
    private final MesQaInspectionRegulationMapper regulationMapper;
    private final MesQaInspectionRegulationVersionMapper regulationVersionMapper;
    private final MesQaInspectionRegulationItemMapper regulationItemMapper;
    private final ActiveOrderSnapshotResolver activeOrderSnapshotResolver;
    private final DccProjectCodeMapper dccProjectCodeMapper;
    private final MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort qaProvenancePort;
    private final MesSubmissionSignatureIdentityReader signatureReader;

    public MesTeamLeaderActiveOrderReleaseProcessInspectionReaderImpl(
            MesPqcInspectionTaskMapper taskMapper,
            MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper,
            MesProProcessPoolEventMapper eventMapper,
            MesProProcessPoolPqcRecordMapper pqcRecordMapper,
            MesProcessPoolSubmissionReviewMapper reviewMapper,
            MesQaInspectionRegulationMapper regulationMapper,
            MesQaInspectionRegulationVersionMapper regulationVersionMapper,
            MesQaInspectionRegulationItemMapper regulationItemMapper,
            ActiveOrderSnapshotResolver activeOrderSnapshotResolver,
            DccProjectCodeMapper dccProjectCodeMapper,
            MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort qaProvenancePort,
            MesSubmissionSignatureIdentityReader signatureReader) {
        this.taskMapper = taskMapper;
        this.aggregateDetailMapper = aggregateDetailMapper;
        this.eventMapper = eventMapper;
        this.pqcRecordMapper = pqcRecordMapper;
        this.reviewMapper = reviewMapper;
        this.regulationMapper = regulationMapper;
        this.regulationVersionMapper = regulationVersionMapper;
        this.regulationItemMapper = regulationItemMapper;
        this.activeOrderSnapshotResolver = activeOrderSnapshotResolver;
        this.dccProjectCodeMapper = dccProjectCodeMapper;
        this.qaProvenancePort = qaProvenancePort;
        this.signatureReader = signatureReader;
    }

    @Override
    public SourceBundle read(MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command) {
        LockedDccQa lockedDccQa = resolveLockedDccQa(command);
        List<MesPqcInspectionTaskDO> tasks = taskMapper.selectEffectiveListByActiveOrderId(command.getActiveOrderId());
        List<MesPqcProcessInspectionAggregateDetailDO> details =
                aggregateDetailMapper.selectListByActiveOrderId(command.getActiveOrderId());
        Map<Long, List<MesPqcProcessInspectionAggregateDetailDO>> detailsByTask = details.stream()
                .filter(Objects::nonNull)
                .filter(detail -> detail.getPqcTaskId() != null)
                .collect(Collectors.groupingBy(MesPqcProcessInspectionAggregateDetailDO::getPqcTaskId));
        List<InspectionSource> sources = tasks.stream()
                .filter(Objects::nonNull)
                .map(task -> readSource(command, task, detailsByTask.getOrDefault(task.getId(), List.of()),
                        lockedDccQa))
                .toList();
        attachInspectionTimes(command.getActiveOrderId(), sources);
        return new SourceBundle().setSources(sources);
    }

    private void attachInspectionTimes(Long activeOrderId, List<InspectionSource> sources) {
        var ids = sources.stream().map(InspectionSource::getEvent).filter(Objects::nonNull)
                .filter(event -> !"SIMULATED_PQC_INSPECTION".equals(event.getTemplateType()))
                .map(MesProProcessPoolEventDO::getId).filter(Objects::nonNull).distinct().toList();
        // 与一线 PQC 共用同一批签名完成时间，包含退回后本人重新签署的记录。
        Map<Long, LocalDateTime> completed = ids.isEmpty() ? Map.of() : eventMapper.selectCompletionTimes(ids)
                .stream().filter(time -> time.completedAt() != null)
                .collect(Collectors.toMap(MesProProcessPoolEventMapper.CompletionTime::eventId,
                        MesProProcessPoolEventMapper.CompletionTime::completedAt));
        for (var source : sources) {
            var event = source.getEvent();
            if (event == null || event.getId() == null || event.getSignatureId() == null) continue;
            if ("SIMULATED_PQC_INSPECTION".equals(event.getTemplateType())) {
                source.setInspectedAt(signatureReader.read(event.getSignatureId(), event.getId(), activeOrderId,
                        "PQC_SUBMIT").getSignedAt());
            } else {
                source.setInspectedAt(completed.get(event.getId()));
            }
        }
    }

    private InspectionSource readSource(MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command,
                                        MesPqcInspectionTaskDO task,
                                        List<MesPqcProcessInspectionAggregateDetailDO> details,
                                        LockedDccQa lockedDccQa) {
        DccProjectCodeDO dccProject = lockedDccQa.project();
        Long eventId = uniqueId(details, MesPqcProcessInspectionAggregateDetailDO::getEventId);
        Long reviewId = uniqueId(details, MesPqcProcessInspectionAggregateDetailDO::getReviewId);
        MesProProcessPoolEventDO event = eventId == null ? null : eventMapper.selectById(eventId);
        MesProProcessPoolPqcRecordDO record = eventId == null ? null : pqcRecordMapper.selectByEventId(eventId);
        MesProcessPoolSubmissionReviewDO review = reviewId == null ? null : reviewMapper.selectById(reviewId);
        PublishedQa publishedQa = selectLockedQa(task, lockedDccQa);
        MesQaInspectionRegulationDO regulation = publishedQa.regulation();
        MesQaInspectionRegulationVersionDO version = publishedQa.version();
        List<MesQaInspectionRegulationItemDO> items = version == null ? List.of()
                : regulationItemMapper.selectListByVersionId(version.getId());
        return new InspectionSource()
                .setTask(task)
                .setAggregateDetails(List.copyOf(details))
                .setEvent(event)
                .setPqcRecord(record)
                .setReview(review)
                .setRegulation(regulation)
                .setRegulationVersion(version)
                .setRegulationItems(items == null ? List.of() : List.copyOf(items))
                .setDccProject(dccProject)
                .setRouteProjectCode(lockedDccQa.projectCode())
                .setQaDccProvenance(publishedQa.provenance());
    }

    private LockedDccQa resolveLockedDccQa(
            MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand command) {
        if (command == null) {
            throw new IllegalStateException("活跃订单放行命令不能为空");
        }
        ActiveOrderSnapshotResolver.ActiveOrderSnapshot snapshot =
                activeOrderSnapshotResolver.requireEffective(command.getActiveOrderId());
        if (!Objects.equals(command.getRouteId(), snapshot.routeId())
                || !Objects.equals(command.getRouteVersionId(), snapshot.routeVersionId())
                || (command.getWorkOrderId() != null
                && !Objects.equals(command.getWorkOrderId(), snapshot.workOrderId()))) {
            throw new IllegalStateException("活跃订单冻结路线身份与放行命令不一致，activeOrderId="
                    + command.getActiveOrderId());
        }
        DccProjectCodeDO project = dccProjectCodeMapper.selectById(snapshot.dccProjectCodeId());
        if (project == null || project.getId() == null || Boolean.TRUE.equals(project.getDeleted())
                || (command.getTenantId() != null && !Objects.equals(command.getTenantId(), project.getTenantId()))) {
            throw new IllegalStateException("活跃订单冻结 DCC 项目身份无效，activeOrderId="
                    + command.getActiveOrderId() + "，dccProjectCodeId=" + snapshot.dccProjectCodeId());
        }
        return new LockedDccQa(StrUtil.trim(project.getProjectCode()), project,
                snapshot.qaRegulationId(), snapshot.qaRegulationVersionId());
    }

    private PublishedQa selectLockedQa(MesPqcInspectionTaskDO task, LockedDccQa lockedDccQa) {
        DccProjectCodeDO dccProject = lockedDccQa.project();
        MesQaInspectionRegulationVersionDO version = regulationVersionMapper
                .selectById(task == null ? null : task.getRegulationVersionId());
        MesQaInspectionRegulationDO regulation = version == null || version.getRegulationId() == null
                ? null : regulationMapper.selectById(version.getRegulationId());
        if (!isValidTaskFrozenQa(task, lockedDccQa, regulation, version)) {
            return invalidQa("PQC_QA_REGULATION_REQUIRED",
                    "PQC task 冻结 QA 版本身份无效，pqcTaskId=" + (task == null ? null : task.getId())
                            + "，taskRegulationVersionId="
                            + (task == null ? null : task.getRegulationVersionId()));
        }
        MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort.Resolution provenance =
                qaProvenancePort.verify(dccProject, regulation, version);
        if (provenance != null && provenance.isVerifiedFor(dccProject, regulation, version)) {
            return new PublishedQa(regulation, version, provenance);
        }
        if (provenance == null) {
            provenance = new MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort.Resolution()
                    .setBlockerType("PQC_DCC_QA_PROVENANCE_REQUIRED")
                    .setBlockerMessage("QA 规程缺少可验证的 DCC 项目直接归属关系");
        }
        return new PublishedQa(null, null, provenance);
    }

    private boolean isValidTaskFrozenQa(MesPqcInspectionTaskDO task,
                                        LockedDccQa lockedDccQa,
                                        MesQaInspectionRegulationDO regulation,
                                        MesQaInspectionRegulationVersionDO version) {
        if (task == null || task.getRegulationVersionId() == null
                || regulation == null || regulation.getId() == null
                || version == null || version.getId() == null || version.getPublishedAt() == null
                || !Objects.equals(task.getRegulationVersionId(), version.getId())
                || !Objects.equals(regulation.getId(), version.getRegulationId())
                || !Set.of("PUBLISHED", "RETIRED").contains(version.getLifecycleStatus())
                || !"PUBLISHED".equals(regulation.getLifecycleStatus())) {
            return false;
        }
        if (MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA.equals(regulation.getOwnerModule())) {
            return Objects.equals(lockedDccQa.project().getId(), regulation.getDccProjectCodeId())
                    && Objects.equals(lockedDccQa.qaRegulationId(), regulation.getId())
                    && Objects.equals(lockedDccQa.qaRegulationVersionId(), task.currentRegulationVersionId());
        }
        return MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON.equals(regulation.getOwnerModule());
    }

    private PublishedQa invalidQa(String blockerType, String blockerMessage) {
        return new PublishedQa(null, null,
                new MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort.Resolution()
                        .setBlockerType(blockerType)
                        .setBlockerMessage(blockerMessage));
    }

    private <T> Long uniqueId(List<T> values, Function<T, Long> extractor) {
        List<Long> ids = values.stream().map(extractor).filter(Objects::nonNull).distinct().toList();
        return ids.size() == 1 ? ids.get(0) : null;
    }

    private record PublishedQa(MesQaInspectionRegulationDO regulation,
                               MesQaInspectionRegulationVersionDO version,
                               MesTeamLeaderActiveOrderReleaseProcessInspectionQaProvenancePort.Resolution
                                       provenance) {

        private static final PublishedQa EMPTY = new PublishedQa(null, null, null);
    }

    private record LockedDccQa(String projectCode,
                               DccProjectCodeDO project,
                               Long qaRegulationId,
                               Long qaRegulationVersionId) {
    }
}
