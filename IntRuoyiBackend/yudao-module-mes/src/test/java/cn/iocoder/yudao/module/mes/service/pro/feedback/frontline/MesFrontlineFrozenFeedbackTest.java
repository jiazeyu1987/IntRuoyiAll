package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.workstation.MesMdWorkstationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationService;
import cn.iocoder.yudao.module.mes.service.pro.feedback.MesProFeedbackServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProcessServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesFrontlineFrozenFeedbackTest {
    private final MesProFeedbackServiceImpl service = new MesProFeedbackServiceImpl();
    private final MesProRouteProcessMapper nodes = mock(MesProRouteProcessMapper.class);
    private final MesProFeedbackMapper feedback = mock(MesProFeedbackMapper.class);
    private final MesMdWorkstationService workstations = mock(MesMdWorkstationService.class);

    @BeforeEach
    void setup() {
        var routes = new MesProRouteProcessServiceImpl();
        var processes = mock(MesProProcessMapper.class);
        when(processes.selectByIdIgnoreDeleted(31L)).thenReturn(MesProProcessDO.builder().id(31L).code("ID-GX-0003").build());
        when(processes.selectByIdIgnoreDeleted(32L)).thenReturn(MesProProcessDO.builder().id(32L).code("ID-GX-0003").build());
        ReflectionTestUtils.setField(routes, "processMapper", processes);
        ReflectionTestUtils.setField(routes, "routeProcessMapper", nodes);
        ReflectionTestUtils.setField(service, "routeProcessService", routes);
        ReflectionTestUtils.setField(service, "feedbackMapper", feedback);
        ReflectionTestUtils.setField(service, "workstationService", workstations);
        when(workstations.validateWorkstationExists(11L)).thenReturn(MesMdWorkstationDO.builder().processId(31L).build());
    }

    private MesProFrontlineFeedbackSplitPayload split(Long nodeId) {
        var request = MesProFrontlineFeedbackSubmitTestData.buildSubmitReq();
        request.getProcessPoolContext().setRouteProcessId(nodeId);
        request.getFeedbackPayload().setOutputQuantity(new BigDecimal("1015")).setLossQuantity(BigDecimal.ONE);
        return new MesProFrontlineFeedbackPayloadSplitter().split(request, 9001L, LocalDateTime.of(2026, 12, 18, 16, 0));
    }

    @Test
    void supplementaryReportUsesOriginalNodeAfterRepublish() {
        when(nodes.selectByIdIgnoreDeleted(71L)).thenReturn(MesProRouteProcessDO.builder()
                .id(71L).routeId(21L).processId(31L).build());
        var submission = split(71L);
        service.createFrontlineFeedback(submission.getFeedbackPayload());
        verify(nodes).selectByIdIgnoreDeleted(submission.getProcessPoolEventPayload().getRouteProcessId());
        verify(nodes, never()).selectByRouteIdAndProcessId(any(), any());
        verify(feedback).insert(argThat((MesProFeedbackDO row) -> row.getRouteId().equals(21L)
                && row.getProcessId().equals(31L) && row.getQualifiedQuantity().intValueExact() == 1015
                && row.getUnqualifiedQuantity().intValueExact() == 1 && row.getFeedbackQuantity().intValueExact() == 1016));
    }

    @Test
    void missingNodeIdCannotUseLiveProcess() {
        assertThrows(ServiceException.class, () -> service.createFrontlineFeedback(split(null).getFeedbackPayload()));
        verifyNoInteractions(nodes, feedback);
    }

    @Test
    void missingFrozenNodeCannotUseNewNodeWithSameProcess() {
        when(nodes.selectByRouteIdAndProcessId(21L, 31L)).thenReturn(MesProRouteProcessDO.builder()
                .id(72L).routeId(21L).processId(31L).build());
        assertThrows(ServiceException.class, () -> service.createFrontlineFeedback(split(71L).getFeedbackPayload()));
        verify(nodes, never()).selectByRouteIdAndProcessId(any(), any());
        verifyNoInteractions(feedback);
    }

    @Test
    void nodeFromAnotherRouteIsRejected() {
        when(nodes.selectById(71L)).thenReturn(MesProRouteProcessDO.builder().id(71L).routeId(22L).processId(31L).build());
        assertThrows(ServiceException.class, () -> service.createFrontlineFeedback(split(71L).getFeedbackPayload()));
        verify(nodes).selectById(71L);
        verifyNoInteractions(feedback);
    }

    @Test
    void sameCodeDifferentProcessCannotReplaceSignedIdentity() {
        when(nodes.selectById(71L)).thenReturn(MesProRouteProcessDO.builder().id(71L).routeId(21L).processId(32L).build());
        assertThrows(ServiceException.class, () -> service.createFrontlineFeedback(split(71L).getFeedbackPayload()));
        verify(nodes).selectById(71L);
        verifyNoInteractions(feedback);
    }

    @Test
    void workstationMustStillMatchTheSignedProcess() {
        when(nodes.selectById(71L)).thenReturn(MesProRouteProcessDO.builder().id(71L).routeId(21L).processId(31L).build());
        when(workstations.validateWorkstationExists(11L)).thenReturn(MesMdWorkstationDO.builder().processId(32L).build());
        assertThrows(ServiceException.class, () -> service.createFrontlineFeedback(split(71L).getFeedbackPayload()));
        verify(workstations).validateWorkstationExists(11L);
        verifyNoInteractions(feedback);
    }
}
