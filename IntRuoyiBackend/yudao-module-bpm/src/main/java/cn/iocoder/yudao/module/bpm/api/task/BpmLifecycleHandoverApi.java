package cn.iocoder.yudao.module.bpm.api.task;

import cn.iocoder.yudao.module.bpm.api.task.dto.BpmLifecycleHandoverRecordReqDTO;

/** Internal, same-transaction personnel handover ledger. Does not transfer business tasks. */
public interface BpmLifecycleHandoverApi {
    /** Call before mutating the task; the registered lifecycle document stays locked until commit. */
    void validateAndLock(Long previousUserId, Long recipientId, String documentType, String documentNo);

    /** Call after the domain has checked and transferred its task; failure rolls the domain change back. */
    void record(BpmLifecycleHandoverRecordReqDTO request);
}
