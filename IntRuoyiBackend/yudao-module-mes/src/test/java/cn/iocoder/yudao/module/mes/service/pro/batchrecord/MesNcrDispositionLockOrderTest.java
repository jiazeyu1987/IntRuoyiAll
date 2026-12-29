package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewDisposeReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowSignatureLockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesNcrDispositionLockOrderTest {
    @Mock private MesWorkflowSignatureLockService workflowSignatureLockService;
    @Mock private MesProBatchRecordExecutionSignatureService signatureService;
    @Mock private MesProEdhrNonconformanceReviewMapper reviewMapper;
    @Mock private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @InjectMocks private MesProEdhrNonconformanceReviewServiceImpl service;

    @BeforeEach
    void signIn() {
        var actor = new LoginUser();
        actor.setId(21L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actor, null, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PQC_RELEASE", "PQC_SUBMISSION", "ACTIVE_ORDER"})
    void authenticationAndSharedLocksPrecedeOrderBatchAndReviewLocks(String sourceType) {
        var discovered = review(sourceType);
        stubOwnership(discovered);
        when(reviewMapper.selectByIdForUpdate(101L)).thenReturn(review(sourceType).setReviewStatus("closed"));

        var error = assertThrows(ServiceException.class, () -> service.dispose(request()));

        assertEquals(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID.getCode(), error.getCode());
        var order = inOrder(signatureService, workflowSignatureLockService, activeOrderMapper,
                workOrderMapper, batchExecutionMapper, reviewMapper);
        order.verify(signatureService).authenticateNonconformance(eq(21L), eq("credential"), anyString());
        order.verify(workflowSignatureLockService).acquire(21L);
        order.verify(reviewMapper).selectById(101L);
        order.verify(activeOrderMapper).selectByIdForUpdate(201L);
        order.verify(workOrderMapper).selectByIdForUpdate(301L);
        order.verify(batchExecutionMapper).selectByIdForUpdate(401L);
        order.verify(reviewMapper).selectByIdForUpdate(101L);
        verifyNoWrites();
    }

    @Test
    void changedOwnershipAfterDiscoveryIsRejectedBeforeSignatureOrWrites() {
        stubOwnership(review("ACTIVE_ORDER"));
        when(reviewMapper.selectByIdForUpdate(101L)).thenReturn(review("ACTIVE_ORDER").setActiveOrderId(202L));

        var error = assertThrows(ServiceException.class, () -> service.dispose(request()));

        assertEquals(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID.getCode(), error.getCode());
        verify(activeOrderMapper, never()).selectByIdForUpdate(202L);
        verifyNoWrites();
    }

    @Test
    void failedAuthenticationDoesNotAcquireBusinessOrSharedLocks() {
        var failure = new IllegalArgumentException("authentication rejected");
        when(signatureService.authenticateNonconformance(eq(21L), eq("credential"), anyString())).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> service.dispose(request())));

        verifyNoInteractions(workflowSignatureLockService, reviewMapper, activeOrderMapper,
                workOrderMapper, batchExecutionMapper);
    }

    private void stubOwnership(MesProEdhrNonconformanceReviewDO discovered) {
        when(reviewMapper.selectById(101L)).thenReturn(discovered);
        when(activeOrderMapper.selectByIdForUpdate(201L))
                .thenReturn(new MesProcessPoolActiveOrderDO().setId(201L).setWorkOrderId(301L));
        when(workOrderMapper.selectByIdForUpdate(301L)).thenReturn(new MesProWorkOrderDO().setId(301L));
        when(batchExecutionMapper.selectByIdForUpdate(401L)).thenReturn(new MesProEdhrBatchExecutionDO().setId(401L));
    }

    private void verifyNoWrites() {
        verify(reviewMapper, never()).updateById(any(MesProEdhrNonconformanceReviewDO.class));
        verify(batchExecutionMapper, never()).updateById(any(MesProEdhrBatchExecutionDO.class));
        verify(signatureService, never()).recordAuthenticatedQaDispositionSignature(any(), any(), any(), any(), any());
    }

    private MesProEdhrNonconformanceReviewDO review(String sourceType) {
        return new MesProEdhrNonconformanceReviewDO().setId(101L).setActiveOrderId(201L)
                .setWorkOrderId(301L).setBatchExecutionId(401L).setSourceType(sourceType).setSourceId(501L)
                .setReviewStatus("pending_review");
    }

    private MesProEdhrNonconformanceReviewDisposeReqVO request() {
        return new MesProEdhrNonconformanceReviewDisposeReqVO().setId(101L)
                .setDisposition("concession_release").setReviewOpinion("QA disposition")
                .setSignaturePassword("credential");
    }
}
