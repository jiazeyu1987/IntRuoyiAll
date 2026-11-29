package cn.iocoder.yudao.module.erp.service.sync.admin;

/** Only handlers with a durable, complete-business-key checkpoint implement this contract. */
public interface ErpKingdeeResumableSyncHandler {
    String RESUME_SYNC_JOB_PREFIX = "RESUME_SYNC|";

    String executeResume(Long runId);
}
