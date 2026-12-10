package cn.iocoder.yudao.module.mes.productionrelease.core;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Slf4j
public class MesReleaseFlowExceptionAdvice {

    @ExceptionHandler(MesReleaseFlowBlockerException.class)
    public CommonResult<MesReleaseFlowFailureRespVO> handleBlocker(MesReleaseFlowBlockerException exception) {
        MesReleaseFlowFailureRespVO failure = exception.getFailure();
        String blockers = failure.getBlockers() == null ? "" : failure.getBlockers().stream()
                .map(blocker -> "type=" + blocker.getBlockerType()
                        + ", objectType=" + blocker.getObjectType()
                        + ", objectId=" + blocker.getObjectId()
                        + ", objectCode=" + blocker.getObjectCode()
                        + ", fieldCode=" + blocker.getFieldCode()
                        + ", routeProcessId=" + blocker.getRouteProcessId()
                        + ", processId=" + blocker.getProcessId()
                        + ", reason=" + blocker.getReason())
                .collect(java.util.stream.Collectors.joining(" | "));
        log.warn("Production release flow blocked: stage={}, currentStatus={}, reason={}, blockers={}",
                failure.getStage(), failure.getCurrentStatus(), exception.getMessage(), blockers);
        return toResult(exception);
    }

    public static CommonResult<MesReleaseFlowFailureRespVO> toResult(
            MesReleaseFlowBlockerException exception) {
        CommonResult<MesReleaseFlowFailureRespVO> result = CommonResult.error(
                MesReleaseFlowErrorCodeConstants.RELEASE_FLOW_BLOCKED.getCode(), exception.getMessage());
        result.setData(exception.getFailure());
        return result;
    }
}
