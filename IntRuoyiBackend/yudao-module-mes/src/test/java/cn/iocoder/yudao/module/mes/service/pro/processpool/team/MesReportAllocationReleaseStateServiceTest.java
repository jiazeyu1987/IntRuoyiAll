package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesReportAllocationReleaseStateServiceTest {

    @Mock private MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    @Mock private MesProEdhrReleaseTransactionMapper transactionMapper;

    private MesReportAllocationReleaseStateService service;

    @BeforeEach
    void setUp() {
        service = new MesReportAllocationReleaseStateService(applicationMapper, transactionMapper);
    }

    @Test
    void laterPendingApplicationMustNotHideHistoricalReleasedTransaction() {
        List<Long> ids = List.of(8101L, 8102L);
        when(applicationMapper.selectListByActiveOrderIds(ids)).thenReturn(List.of(
                application(8101L, 9101L), application(8101L, 9102L), application(8102L, 9103L)));
        when(transactionMapper.selectListByIds(List.of(9101L, 9102L, 9103L))).thenReturn(List.of(
                transaction(9101L, "RELEASED"), transaction(9102L, "PENDING_APPROVAL"),
                transaction(9103L, "PRECHECK_PASSED")));

        assertEquals(Set.of(8101L), service.findReleasedActiveOrderIds(ids));
    }

    @Test
    void lockPathMustUseSameHistoricalExistenceSemantics() {
        List<Long> ids = List.of(8101L);
        when(applicationMapper.selectListByActiveOrderIdsForUpdate(ids))
                .thenReturn(List.of(application(8101L, 9101L), application(8101L, 9102L)));
        when(transactionMapper.selectListByIdsForUpdate(List.of(9101L, 9102L))).thenReturn(List.of(
                transaction(9101L, "RELEASED"), transaction(9102L, "PENDING_APPROVAL")));

        assertEquals(Set.of(8101L), service.findReleasedActiveOrderIdsForUpdate(ids));
    }

    @Test
    void productionWriteLockMustTreatAnyReleaseApplicationAsClosedSourceBoundary() {
        List<Long> ids = List.of(8101L, 8102L);
        when(applicationMapper.selectListByActiveOrderIdsForUpdate(ids))
                .thenReturn(List.of(application(8101L, 9101L), application(8102L, null)));

        assertEquals(Set.of(8101L, 8102L), service.findReleaseApplicationLockedActiveOrderIdsForUpdate(ids));
    }

    @Test
    void withdrawnLocksNeitherPickerNorSubmissionButNextRoundLocksBoth() {
        List<Long> ids = List.of(8101L, 8102L);
        var rounds = List.of(application(8101L, null).setApplicationStatus("PQC_RELEASE_WITHDRAWN"),
                application(8102L, null).setApplicationStatus("PQC_RELEASE_WITHDRAWN"),
                application(8102L, null).setApplicationStatus("PQC_RELEASE_PENDING"));
        when(applicationMapper.selectListByActiveOrderIds(ids)).thenReturn(rounds);
        when(applicationMapper.selectListByActiveOrderIdsForUpdate(ids)).thenReturn(rounds);
        assertEquals(Set.of(8102L), service.findReleaseApplicationLockedActiveOrderIds(ids));
        assertEquals(Set.of(8102L), service.findReleaseApplicationLockedActiveOrderIdsForUpdate(ids));
    }

    @Test
    void onlyRevokedAncestorsOfWithdrawnCompletionUnlockInspectionAndNextCompletionLocksAgain() {
        var ids = List.of(8101L, 8102L, 8103L, 8104L, 8105L);
        var rounds = List.of(
                revoked(8101L, 1L), revoked(8101L, 2L).setRequestIdempotencyKey("PQC_REOPEN:1"),
                withdrawn(8101L, 3L, 2L),
                revoked(8102L, 4L), withdrawn(8102L, 5L, 4L).setBatchExecutionId(999L),
                revoked(8103L, 6L), withdrawn(8103L, 7L, 6L).setSourceSnapshotHash("other"),
                revoked(8104L, 8L), withdrawn(8104L, 9L, 8L),
                application(8104L, null).setId(10L).setApplicationStatus("PQC_RELEASE_PENDING"),
                revoked(8105L, 11L), withdrawn(8105L, 12L, 99L));
        when(applicationMapper.selectListByActiveOrderIds(ids)).thenReturn(rounds);
        when(applicationMapper.selectListByActiveOrderIdsForUpdate(ids)).thenReturn(rounds);
        var locked = Set.of(8102L, 8103L, 8104L, 8105L);
        assertEquals(locked, service.findReleaseApplicationLockedActiveOrderIds(ids));
        assertEquals(locked, service.findReleaseApplicationLockedActiveOrderIdsForUpdate(ids));
    }

    private static MesProcessPoolActiveOrderReleaseApplicationDO revoked(Long order, Long id) {
        var row = application(order, null).setId(id).setBatchExecutionId(order + 100L)
                .setSourceSnapshotHash("source").setApplicationStatus("PQC_APPROVAL_REVOKED");
        row.setTenantId(8L);
        return row;
    }

    private static MesProcessPoolActiveOrderReleaseApplicationDO withdrawn(Long order, Long id, Long previous) {
        return revoked(order, id).setApplicationStatus("PQC_RELEASE_WITHDRAWN")
                .setRequestIdempotencyKey("PQC_REOPEN:" + previous);
    }

    private static MesProcessPoolActiveOrderReleaseApplicationDO application(Long activeOrderId, Long transactionId) {
        return MesProcessPoolActiveOrderReleaseApplicationDO.builder()
                .activeOrderId(activeOrderId).releaseTransactionId(transactionId).build();
    }

    private static MesProEdhrReleaseTransactionDO transaction(Long id, String status) {
        return MesProEdhrReleaseTransactionDO.builder().id(id).releaseStatus(status).build();
    }
}
