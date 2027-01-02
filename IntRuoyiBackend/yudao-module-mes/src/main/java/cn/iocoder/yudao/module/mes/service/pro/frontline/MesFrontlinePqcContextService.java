package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcPatrolItemQuantityDraftSaveReqVO.ReturnSource;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;

import java.util.List;
import java.util.Optional;
import java.time.LocalDate;

public interface MesFrontlinePqcContextService {
    List<MesFrontlineActiveOrderCandidate> listActiveOrders();

    List<MesFrontlineActiveOrderCandidate> projectActiveOrders(
            List<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO> orders);

    void saveDailyInspection(Long loginUserId, MesPqcDailyInspection request);

    void cancelPatrolRound(Long loginUserId, Long activeOrderId, LocalDate businessDate, Integer roundNo);

    void restorePatrolRound(Long loginUserId, Long activeOrderId, LocalDate businessDate, Integer roundNo);

    java.util.Map<String, cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.Evidence>
        previewInspectionSampling(Long taskId, long total);

    java.util.Map<String, Integer> savePatrolInspectionItemQuantityDraft(Long loginUserId, Long activeOrderId,
                                                                          Long pqcTaskId, String itemCode,
                                                                          Integer quantity, ReturnSource returnSource);

    List<MesFrontlinePqcProcessRespVO> listProcessesByActiveOrder(Long activeOrderId);

    List<MesFrontlinePqcProcessRespVO> listProcessesByActiveOrder(Long activeOrderId,
                                                                   Long loginUserId,
                                                                   Long actualEmployeeId);

    List<MesFrontlineEmployeeCandidate> listPqcEmployeeCandidates(Long loginUserId);

    MesFrontlineEmployeeCandidate requirePqcEmployee(Long loginUserId, Long actualEmployeeId);

    MesFrontlinePqcEmployeeSwitchResult switchPqcActualEmployee(Long loginUserId, Long activeOrderId,
                                                                Long regulationVersionId, Long qaProcessId,
                                                                Long pqcTaskId,
                                                                Long actualEmployeeId);

    Optional<MesFrontlinePqcSubmitResult> getSubmittedPqcInspection(Long loginUserId, Long pqcTaskId);

    List<MesFrontlinePqcSubmitResult> submitPqcProcess(Long loginUserId, List<MesFrontlinePqcSubmitCommand> commands);

    MesFrontlinePqcSubmitResult submitPqcInspection(Long loginUserId, MesFrontlinePqcSubmitCommand command);
}
