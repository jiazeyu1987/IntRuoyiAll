package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.ProcessPoolTimelineEventReadDO;
import lombok.Data;
import lombok.experimental.Accessors;

/** Explicit context of the exact member bytes and review round displayed to the reviewer. */
@Data
@Accessors(chain=true)
public class MesSubmissionReviewExpectedContext {
    private Long eventId;
    private String payloadHash;
    private Long revisionId;
    private Long reviewId;
    private Integer reviewRound;
    private String reviewStatus;
    private Integer allocationVersion;
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private String internalReviewHash;

    public static MesSubmissionReviewExpectedContext fromDisplayedEvent(ProcessPoolTimelineEventReadDO event) {
        if(event.getOriginalPayloadJson()==null || event.getDisplayedReviewId()==null
                || event.getDisplayedReviewRound()==null || event.getDisplayedRevisionId()==null)
            throw new IllegalStateException("PQC展示记录缺少正式审核上下文，请刷新");
        if (event.getDisplayedReviewStatus() == null)
            throw new IllegalStateException("提交展示缺少正式复核状态，请刷新");
        var context = new MesSubmissionReviewExpectedContext().setEventId(event.getId())
                .setPayloadHash(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher.sha256(event.getOriginalPayloadJson()))
                .setRevisionId(event.getDisplayedRevisionId()).setReviewId(event.getDisplayedReviewId()).setReviewRound(event.getDisplayedReviewRound())
                .setReviewStatus(event.getDisplayedReviewStatus());
        if (MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())) {
            if (event.getDisplayedAllocationVersion() == null)
                throw new IllegalStateException("生产展示缺少正式复核状态或分配版本");
            context.setAllocationVersion(event.getDisplayedAllocationVersion());
        }
        return context;
    }
}
