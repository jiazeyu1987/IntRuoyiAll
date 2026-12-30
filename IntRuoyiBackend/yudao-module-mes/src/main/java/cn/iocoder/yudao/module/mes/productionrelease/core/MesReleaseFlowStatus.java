package cn.iocoder.yudao.module.mes.productionrelease.core;

import java.util.Set;

public final class MesReleaseFlowStatus {

    public static final String PQC_RELEASE_PENDING = "PQC_RELEASE_PENDING";
    public static final String PQC_RELEASE_WITHDRAWN = "PQC_RELEASE_WITHDRAWN";
    public static final String PQC_APPROVAL_REVOKED = "PQC_APPROVAL_REVOKED";
    public static final String PQC_RELEASE_REJECTED = "PQC_RELEASE_REJECTED";
    public static final String REPORT_UPLOAD_PENDING = "REPORT_UPLOAD_PENDING";
    public static final String MANAGER_RELEASE_PENDING = "MANAGER_RELEASE_PENDING";
    public static final String MARKET_RELEASE_REJECTED = "MARKET_RELEASE_REJECTED";
    public static final String MARKET_RELEASE_WITHDRAWN = "MARKET_RELEASE_WITHDRAWN";
    public static final String RELEASED = "RELEASED";
    public static final String NONCONFORMANCE_REWORK = "NONCONFORMANCE_REWORK";
    public static final String NONCONFORMANCE_VOID = "NONCONFORMANCE_VOID";

    private static final Set<String> PERSISTENT_STATUSES = Set.of(
            PQC_RELEASE_PENDING, PQC_RELEASE_WITHDRAWN, PQC_APPROVAL_REVOKED,
            PQC_RELEASE_REJECTED,
            REPORT_UPLOAD_PENDING,
            MANAGER_RELEASE_PENDING,
            MARKET_RELEASE_REJECTED, MARKET_RELEASE_WITHDRAWN, RELEASED, NONCONFORMANCE_REWORK, NONCONFORMANCE_VOID);

    private MesReleaseFlowStatus() {
    }

    public static boolean isPersistentStatus(String status) {
        return PERSISTENT_STATUSES.contains(status);
    }

    public static boolean isAllowedTransition(String fromStatus, String toStatus) {
        return switch (fromStatus) {
            case PQC_RELEASE_PENDING -> PQC_RELEASE_REJECTED.equals(toStatus)
                    || PQC_RELEASE_WITHDRAWN.equals(toStatus)
                    || REPORT_UPLOAD_PENDING.equals(toStatus);
            case REPORT_UPLOAD_PENDING -> PQC_APPROVAL_REVOKED.equals(toStatus) || REPORT_UPLOAD_PENDING.equals(toStatus)
                    || MANAGER_RELEASE_PENDING.equals(toStatus);
            case MANAGER_RELEASE_PENDING -> PQC_APPROVAL_REVOKED.equals(toStatus) || RELEASED.equals(toStatus)
                    || MARKET_RELEASE_REJECTED.equals(toStatus) || MARKET_RELEASE_WITHDRAWN.equals(toStatus);
            default -> false;
        };
    }
}
