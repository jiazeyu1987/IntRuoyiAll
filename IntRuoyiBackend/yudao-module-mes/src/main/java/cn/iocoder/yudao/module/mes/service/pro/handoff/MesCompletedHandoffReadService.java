package cn.iocoder.yudao.module.mes.service.pro.handoff;

import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.ProcessPoolTimelineService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffContract.*;

/** Reads the event that completed the original personal handoff, never the current editable cycle. */
@Service
public class MesCompletedHandoffReadService {
    @Resource private MesActiveOrderHandoffService handoffs;
    @Resource private MesActiveOrderHandoffOwnerResolver owners;
    @Resource private MesProProcessPoolEventMapper events;
    @Resource private ProcessPoolTimelineService timeline;

    public record Detail(MesActiveOrderHandoffTaskDO task, ProcessPoolTimelineDetailRespVO submission) { }

    @Transactional(readOnly = true)
    public Detail read(Long taskId, Long actor) {
        // Includes tenant, frozen candidates, formal URL and completed/closed-cycle checks.
        var context = handoffs.navigationContext(taskId, actor);
        var task = context.task();
        require(Set.of("PRODUCTION_HANDOFF", "PQC_HANDOFF").contains(task.getTaskType())
                && "DONE".equals(task.getStatus()) && !context.processable()
                && task.getCompletedAt() != null && task.getCompletedBy() != null
                && task.getCompletionSourceId() != null, "只有正式完成的生产或PQC交接可以查看提交记录");
        var event = events.selectById(task.getCompletionSourceId());
        boolean pqc = "PQC_HANDOFF".equals(task.getTaskType());
        require(event != null && Objects.equals(event.getTenantId(), tenant())
                && Objects.equals(event.getWorkOrderId(), task.getWorkOrderId())
                && (pqc ? "PQC_INSPECTION" : "PRODUCTION_SUBMIT").equals(event.getEventType()),
                "交接完成事件与原租户、工单或类型不一致");
        require(Objects.equals(handoffs.active(event), task.getActiveOrderId())
                && Objects.equals(owners.originalActor(event), task.getCompletedBy()),
                "交接完成事件与原周期或正式签名人不一致");
        require(pqc
                        ? "PQC_INSPECTION_TASK".equals(task.getSourceType())
                            && Objects.equals(event.getFeedbackSourceId(), task.getSourceId())
                            && Objects.equals(task.getRoundId(), task.getSourceId())
                        : "ACTIVE_ORDER".equals(task.getSourceType())
                            && Objects.equals(task.getSourceId(), task.getActiveOrderId()),
                "已办交接与原提交来源或轮次不一致");
        var detail = timeline.getTimelineDetail(event.getId());
        require(detail != null && Objects.equals(detail.getId(), event.getId())
                && Objects.equals(detail.getWorkOrderId(), task.getWorkOrderId()),
                "已办交接的提交详情来源不一致");
        detail.setReadonlyActions(new ProcessPoolTimelineDetailRespVO.ReadonlyActions()
                .setCanModifyOriginalRecord(false).setCanGenerateAuditCopy(false).setCanExecuteFifoAllocation(false));
        return new Detail(task, detail);
    }
}
