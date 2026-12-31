package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackMaterialDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMaterialMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionSnapshotResolver;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteProcessSopPreviewService;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesPqcReleaseSopServiceTest {
    private final MesPqcReleaseOrderDetailService orders = mock(MesPqcReleaseOrderDetailService.class);
    private final MesProProcessPoolEventMapper events = mock(MesProProcessPoolEventMapper.class);
    private final MesProFeedbackMaterialMapper materials = mock(MesProFeedbackMaterialMapper.class);
    private final MesProRouteVersionSnapshotResolver routes = mock(MesProRouteVersionSnapshotResolver.class);
    private final MesRouteProcessSopPreviewService files = mock(MesRouteProcessSopPreviewService.class);
    private final MesPqcReleaseSopService service = new MesPqcReleaseSopService(orders, events, materials, routes, files);
    private MesProProcessPoolEventDO event;

    @BeforeEach void setup() {
        var application = MesProcessPoolActiveOrderReleaseApplicationDO.builder()
                .id(1L).activeOrderId(10L).workOrderId(11L).routeId(20L).routeVersionId(999L).build();
        when(orders.requireSource(3L, 1L)).thenReturn(new MesPqcReleaseOrderDetailService.ReleaseSource(null, application));
        event = MesProProcessPoolEventDO.builder().id(50L).eventType("PRODUCTION_SUBMIT")
                .workOrderId(11L).routeId(20L).routeProcessId(30L).processId(40L)
                .feedbackSourceType("MES_PRO_FEEDBACK").feedbackSourceId(70L).signatureId(80L).build();
        payload("{\"routeProcessId\":31,\"routeVersionId\":21}");
        when(events.selectById(50L)).thenReturn(event);
        when(events.selectBatchIds(List.of(50L))).thenReturn(List.of(event));
        when(materials.selectList(any(SFunction.class), eq((Object) 70L))).thenReturn(List.of());
        when(materials.selectList(any(SFunction.class), eq(List.of(70L)))).thenReturn(List.of());
        node("/admin-api/infra/file/1/get/mes/route-sop/original.pdf");
    }

    private void payload(String config) {
        event.setRawPayload(JSON.toJSONString(Map.of("activeOrderProcess",
                Map.of("activeOrderId", 10L, "routeProcessId", 30L, "processId", 40L),
                "productionSubmitContext", Map.of("productionConfigSnapshotJson", config,
                        "productionConfigSnapshotSha256", DigestUtil.sha256Hex(config)))));
    }

    private void node(String url) {
        when(routes.resolve(21L, 31L)).thenReturn(new MesProRouteVersionSnapshotResolver.ResolvedRouteProcessSnapshot(
                20L, 21L, 31L, 40L, null, 1, "清洗", JSON.toJSONString(Map.of("sopFileUrl", url)), "hash"));
    }

    @Test void opensExecutedVersionEvenWhenApplicationUsesANewerVersion() {
        var file = FileDO.builder().id(91L).build();
        when(files.submittedSopFile(anyString())).thenReturn(file);
        assertSame(file, service.preview(3L, 1L, 50L));
        verify(routes).resolve(21L, 31L);
        verify(routes, never()).resolve(eq(999L), anyLong());
    }

    @Test void existingMaterialExecutionEvidenceResolvesTheOriginalVersion() {
        payload("{\"routeProcessId\":31}");
        when(materials.selectList(any(SFunction.class), eq((Object) 70L))).thenReturn(List.of(
                MesProFeedbackMaterialDO.builder().feedbackId(70L).activeOrderId(10L).workOrderId(11L)
                        .routeId(20L).routeVersionId(21L).routeProcessId(30L).processId(40L).build()));
        service.preview(3L, 1L, 50L);
        verify(routes).resolve(21L, 31L);
    }

    @Test void missingExecutionVersionIsReportedWithoutReadingCurrentRoute() {
        payload("{\"routeProcessId\":31}");
        assertThrows(ServiceException.class, () -> service.preview(3L, 1L, 50L));
        verifyNoInteractions(routes, files);
    }

    @Test void anotherOrderAndUnauthorizedApplicationsCannotReadFiles() {
        event.setWorkOrderId(12L);
        assertThrows(AccessDeniedException.class, () -> service.preview(3L, 1L, 50L));
        when(orders.requireSource(4L, 1L)).thenThrow(new AccessDeniedException("无权限"));
        assertThrows(AccessDeniedException.class, () -> service.preview(4L, 1L, 50L));
        verifyNoInteractions(routes, files);
    }

    @Test void conflictingVersionsAndDamagedFrozenConfigurationFailExplicitly() {
        when(materials.selectList(any(SFunction.class), eq((Object) 70L))).thenReturn(List.of(
                MesProFeedbackMaterialDO.builder().activeOrderId(10L).workOrderId(11L)
                        .routeId(20L).routeVersionId(22L).routeProcessId(30L).processId(40L).build()));
        assertThrows(ServiceException.class, () -> service.preview(3L, 1L, 50L));
        event.setRawPayload(event.getRawPayload().replace(DigestUtil.sha256Hex("{\"routeProcessId\":31,\"routeVersionId\":21}"), "invalid"));
        assertThrows(ServiceException.class, () -> service.preview(3L, 1L, 50L));
        verifyNoInteractions(files);
    }

    @Test void linksGroupTheSameOriginalAndExplainMissingBindings() {
        var submission = new MesTeamLeaderActiveOrderDetail.SubmissionDetail().setEventId(50L);
        var detail = new MesTeamLeaderActiveOrderDetail().setProcesses(List.of(
                new MesTeamLeaderActiveOrderDetail.ProcessDetail().setProcessName("清洗").setSubmissions(List.of(submission)),
                new MesTeamLeaderActiveOrderDetail.ProcessDetail().setProcessName("复洗").setSubmissions(List.of(submission))));
        var links = service.links(3L, 1L, detail);
        assertEquals(1, links.size());
        assertEquals(List.of("清洗", "复洗"), links.get(0).processNames());
        assertTrue(links.get(0).available());
        node("");
        links = service.links(3L, 1L, detail);
        assertFalse(links.get(0).available());
        assertEquals("本次生产工序未关联 SOP 原件", links.get(0).missingReason());
        verify(events, times(2)).selectBatchIds(List.of(50L));
        verify(events, never()).selectById(anyLong());
    }

    @Test void missingSourceReferencesDoNotHideTheArchivedOrder() {
        event.setFeedbackSourceId(null);
        var process = new MesTeamLeaderActiveOrderDetail.ProcessDetail().setProcessName("清洗");
        var detail = new MesTeamLeaderActiveOrderDetail().setProcesses(List.of(process));
        var submission = new MesTeamLeaderActiveOrderDetail.SubmissionDetail().setEventId(50L);
        process.setSubmissions(List.of(submission));
        assertFalse(service.links(3L, 1L, detail).get(0).available());
        assertThrows(AccessDeniedException.class, () -> service.preview(3L, 1L, 50L));
        submission.setEventId(null);
        assertFalse(service.links(3L, 1L, detail).get(0).available());
        verifyNoInteractions(routes, files);
    }

    @Test void anOldUnsignedRowCannotHideTheRestOfTheOrder() {
        event.setSignatureId(null);
        var submission = new MesTeamLeaderActiveOrderDetail.SubmissionDetail().setEventId(50L);
        var detail = new MesTeamLeaderActiveOrderDetail().setProcesses(List.of(
                new MesTeamLeaderActiveOrderDetail.ProcessDetail().setProcessName("清洗").setSubmissions(List.of(submission))));
        var links = service.links(3L, 1L, detail);
        assertFalse(links.get(0).available());
        assertEquals("本次报工缺少本订单已签署的工序归属证据", links.get(0).missingReason());
        assertThrows(AccessDeniedException.class, () -> service.preview(3L, 1L, 50L));
    }
}
