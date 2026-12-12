package cn.iocoder.yudao.module.dcc.service.file;

/** Authoritative first-reviewer contract: the initiating department's configured leader. */
public interface DccDirectSupervisorSource {
    record Context(Long tenantId,Long requesterId,Long controlledFileId,Long projectId,String applicationType) { }
    record Evidence(Long tenantId,Long requesterId,Long supervisorUserId,String sourceSystem,String sourceIdentity,String sourceVersion) { }
    /** Must reject missing/ambiguous source, cross-tenant identity, disabled or invalid account.
     * Caller additionally verifies the enabled account and freezes this exact source evidence.
     * The leader may be the requester; the fixed review stage is never skipped. */
    Evidence require(Context context);
}
