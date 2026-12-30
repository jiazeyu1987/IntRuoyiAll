package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseRevocationService.*;
import static org.junit.jupiter.api.Assertions.*;

class MesPqcProductionReleaseRevocationServiceTest {
    private final Request request = new Request(5L, 6L, 4, "误操作");
    private MesProcessPoolActiveOrderReleaseApplicationDO approved(String status) {
        var row = new MesProcessPoolActiveOrderReleaseApplicationDO().setId(5L).setPqcReleaseWorkTaskId(6L)
                .setPqcDecidedBy(7L).setPqcDecision("APPROVE").setPqcDecidedAt(LocalDateTime.now())
                .setVersion(4).setApplicationStatus(status);
        row.setTenantId(8L);
        return row;
    }

    @Test void onlySignerOfTheCurrentDecisionBeforeMarketRelease() {
        for (var status : List.of("MANAGER_RELEASE_PENDING", "REPORT_UPLOAD_PENDING")) {
            var app = approved(status);
            assertDoesNotThrow(() -> requireRevocable(app, 7L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(app, 9L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(app, 7L, request, 9L));
            assertThrows(ServiceException.class, () -> requireRevocable(app.setVersion(5), 7L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(approved(status).setPqcReleaseWorkTaskId(9L), 7L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(approved(status).setPqcDecision("REJECT"), 7L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(approved(status).setQaClosureReviewId(19L), 7L, request, 8L));
        }
    }

    @Test void releasedCancelledAndPendingRoundsCannotBeRevoked() {
        for (var status : List.of("RELEASED", "MARKET_RELEASE_REJECTED", "MARKET_RELEASE_WITHDRAWN",
                "PQC_RELEASE_WITHDRAWN", "PQC_APPROVAL_REVOKED", "PQC_RELEASE_REJECTED", "PQC_RELEASE_PENDING",
                "NONCONFORMANCE_VOID", "NONCONFORMANCE_REWORK", "BATCH_VOIDED")) {
            assertThrows(ServiceException.class, () -> requireRevocable(approved(status), 7L, request, 8L), status);
        }
    }
}
