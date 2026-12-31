package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class MesPqcMarketWithdrawalContextTest {
    private MesProcessPoolActiveOrderReleaseApplicationDO approved() {
        return new MesProcessPoolActiveOrderReleaseApplicationDO().setApplicationStatus("MANAGER_RELEASE_PENDING")
                .setPqcDecision("APPROVE").setPqcDecidedBy(7L).setPqcDecidedAt(LocalDateTime.now())
                .setReleaseTransactionId(10L).setReleaseApprovalWorkTaskId(11L);
    }
    @Test void authorizedCallerCanCancelMarketHandoffWithoutBeingTheOriginalSigner() {
        assertDoesNotThrow(() -> MesProEdhrReleaseServiceImpl.requirePqcMarketWithdrawalContext(approved(), 9L, 9L));
    }
    @Test void originalSignatureAndCurrentSessionMustRemainValid() {
        assertThrows(ServiceException.class, () -> MesProEdhrReleaseServiceImpl.requirePqcMarketWithdrawalContext(approved(), 9L, 8L));
        assertThrows(ServiceException.class, () -> MesProEdhrReleaseServiceImpl.requirePqcMarketWithdrawalContext(approved().setPqcDecidedBy(null), 9L, 9L));
        assertThrows(ServiceException.class, () -> MesProEdhrReleaseServiceImpl.requirePqcMarketWithdrawalContext(approved().setPqcDecidedAt(null), 9L, 9L));
        assertThrows(ServiceException.class, () -> MesProEdhrReleaseServiceImpl.requirePqcMarketWithdrawalContext(approved().setApplicationStatus("RELEASED"), 9L, 9L));
    }
}
