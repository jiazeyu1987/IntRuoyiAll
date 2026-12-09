package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;

import java.util.List;
import java.util.Optional;

public interface MesFrontlinePqcContextService {
    Integer createInspectionGroup(Long loginUserId, Long activeOrderId);

    void deleteInspectionGroup(Long loginUserId, Long activeOrderId, Integer inspectionGroupNo);

    List<MesFrontlineActiveOrderCandidate> listActiveOrders();

    void cancelPatrolRound(Long loginUserId, Long activeOrderId, Integer roundNo);

    void restorePatrolRound(Long loginUserId, Long activeOrderId, Integer roundNo);

    void createDailyFirst(Long loginUserId, Long taskId);

    java.util.Map<String, cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.Evidence>
        previewInspectionSampling(Long taskId, long total);

    void createFinalInspection(Long loginUserId, Long activeOrderId);

    Integer createPatrolRound(Long loginUserId, Long activeOrderId, Integer expectedPreviousRoundNo);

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

    MesFrontlinePqcSubmitResult submitPqcInspection(Long loginUserId, MesFrontlinePqcSubmitCommand command);
}
