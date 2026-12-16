package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionDiffMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProcessPoolProductionReportRevisionPolicyTest {

    @Mock
    private MesProProcessPoolEventMapper eventMapper;
    @Mock
    private MesProProcessPoolEventRevisionMapper revisionMapper;
    @Mock
    private MesProProcessPoolEventRevisionDiffMapper revisionDiffMapper;
    @Mock
    private MesProcessPoolFifoAllocationService fifoAllocationService;
    @Mock
    private MesProcessPoolSubmissionReviewMapper reviewMapper;
    @Mock
    private MesProBatchRecordExecutionSignatureService signatureService;

    private MesProcessPoolEventRevisionService service;

    @BeforeEach
    void setUp() {
        service = new MesProcessPoolEventRevisionServiceImpl(
                eventMapper, revisionMapper, revisionDiffMapper, fifoAllocationService, reviewMapper,
                signatureService);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "nonconformanceReviewService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.class));
    }

    @Test
    void productionLeaderCanCorrectAnUnreviewedProductionReport() {
        MesProProcessPoolEventDO event = productionEvent();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(eventMapper.selectBySignatureId(9002L)).thenReturn(null);
        when(revisionMapper.selectBySignatureId(9002L)).thenReturn(null);
        when(revisionMapper.insert(any(MesProProcessPoolEventRevisionDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProProcessPoolEventRevisionDO.class).setId(7010L);
            return 1;
        });

        assertEquals(7010L, service.updateProductionReportRecord(
                productionCorrection()));

        verify(revisionMapper).insert(any(MesProProcessPoolEventRevisionDO.class));
    }

    @Test
    void productionLeaderCanCorrectAnApprovedProductionReport() {
        MesProProcessPoolEventDO event = productionEvent();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(eventMapper.selectBySignatureId(9002L)).thenReturn(null);
        when(revisionMapper.selectBySignatureId(9002L)).thenReturn(null);
        when(revisionMapper.insert(any(MesProProcessPoolEventRevisionDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProProcessPoolEventRevisionDO.class).setId(7011L);
            return 1;
        });

        assertEquals(7011L, service.updateProductionReportRecord(
                productionCorrection()));

        verify(revisionMapper).insert(any(MesProProcessPoolEventRevisionDO.class));
    }

    @Test
    void productionReportCorrectionCannotChangeSubmittedActiveOrder() {
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(productionEvent());

        var failure = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.updateProductionReportRecord(productionCorrection().setAfterPayload(
                        "{\"activeOrderId\":8102,\"activeOrderProcess\":{\"activeOrderId\":8102},"
                                + "\"outputQuantity\":12,\"equipmentPressure\":\"22\"}")));

        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED.getCode(),
                failure.getCode());
        org.mockito.Mockito.verifyNoInteractions(signatureService, revisionMapper, revisionDiffMapper);
    }

    private MesProProcessPoolEventDO productionEvent() {
        return MesProcessPoolEventRevisionServiceTest.event()
                .setEventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .setRawPayload("{\"activeOrderId\":8101,\"activeOrderProcess\":{\"activeOrderId\":8101},"
                        + "\"outputQuantity\":10,\"equipmentPressure\":\"20\"}");
    }

    private cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolEventRevisionUpdateReqBO productionCorrection() {
        return MesProcessPoolEventRevisionServiceTest.updateReq().setAfterPayload(
                "{\"activeOrderId\":8101,\"activeOrderProcess\":{\"activeOrderId\":8101},"
                        + "\"outputQuantity\":12,\"equipmentPressure\":\"22\"}");
    }
}
