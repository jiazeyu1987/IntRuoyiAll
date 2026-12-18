package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.MesProFeedbackSaveReqVO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolSubmitEventCreateReqBO;
import lombok.Data;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class MesProFrontlineFeedbackSplitPayload {

    /** 一线执行节点只从已校验的工序池上下文取得，不开放给普通报工表单。 */
    @Getter
    @RequiredArgsConstructor
    public static final class FrontlineFeedback extends MesProFeedbackSaveReqVO {
        private final Long routeProcessId;
    }

    private FrontlineFeedback feedbackPayload;
    private MesProFrontlineRecordbookSourceSnapshot recordbookSourceSnapshot;
    private MesProcessPoolSubmitEventCreateReqBO processPoolEventPayload;

}
