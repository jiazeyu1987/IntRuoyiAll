package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper.Binding;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper.Inspector;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper.Report;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserIdempotentReqDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesPqcProjectNotificationServiceTest {
    @Mock DccProjectCodeMapper projects;
    @Mock MesPqcProjectNotificationMapper mapper;
    @Mock NotifyMessageSendApi messages;
    private MesPqcProjectNotificationService service;
    private final Report report = new Report(20L, "XM01", "MO101", "B001", "王明", "粗洗工序",
            LocalDateTime.of(2026, 12, 30, 9, 7, 5), new BigDecimal("40.000000"));
    private final List<Inspector> inspectors = List.of(new Inspector(51L, "a", "甲"), new Inspector(52L, "b", "乙"));

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(7L);
        service = new MesPqcProjectNotificationService(projects, mapper, messages);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    private DccProjectCodeDO project(Long id) {
        var project = DccProjectCodeDO.builder().id(id).projectCode("P" + id).projectName("项目" + id)
                .status("ENABLE").libraryScope("PROJECT").build();
        project.setTenantId(7L);
        return project;
    }

    @Test
    void returnsSeveralProjectsPerUserAndUnassignedProjects() {
        when(projects.selectEnabledList()).thenReturn(List.of(project(20L), project(21L), project(22L)));
        when(mapper.selectInspectors(7L, 10L)).thenReturn(inspectors);
        when(mapper.selectBindings(7L, 10L)).thenReturn(List.of(
                new Binding(20L, 51L), new Binding(20L, 52L), new Binding(21L, 51L)));
        var result = service.settings(10L);
        assertEquals(inspectors, result.inspectors());
        assertEquals(List.of(51L, 52L), result.projects().get(0).userIds());
        assertEquals(List.of(51L), result.projects().get(1).userIds());
        assertTrue(result.projects().get(2).userIds().isEmpty());
    }

    @Test
    void replacesOnlyCurrentGroupAndDeduplicatesSelections() {
        when(projects.selectByIdForUpdate(20L)).thenReturn(project(20L));
        when(mapper.selectInspectors(7L, 10L)).thenReturn(inspectors);
        when(mapper.insertRecipients(7L, 10L, 20L, List.of(51L, 52L))).thenReturn(2);
        service.replace(10L, 20L, List.of(51L, 52L, 51L));
        var writes = inOrder(mapper);
        writes.verify(mapper).clearProject(7L, 10L, 20L);
        writes.verify(mapper).insertRecipients(7L, 10L, 20L, List.of(51L, 52L));
    }

    @Test
    void emptySelectionClearsOnlyThisProjectAndGroup() {
        when(projects.selectByIdForUpdate(20L)).thenReturn(project(20L));
        service.replace(10L, 20L, List.of());
        verify(mapper).clearProject(7L, 10L, 20L);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void rejectsUnavailableInspectorBeforeDeletingExistingBindings() {
        when(projects.selectByIdForUpdate(20L)).thenReturn(project(20L));
        when(mapper.selectInspectors(7L, 10L)).thenReturn(inspectors);
        assertThrows(ServiceException.class, () -> service.replace(10L, 20L, List.of(51L, 53L)));
        verify(mapper, never()).clearProject(any(), any(), any());
    }

    @Test
    void rejectsOtherTenantDisabledAndNonProjectCodes() {
        var foreign = project(20L);
        foreign.setTenantId(8L);
        var disabled = project(21L);
        disabled.setStatus("DISABLE");
        var library = project(22L);
        library.setLibraryScope("QMS");
        for (var p : List.of(foreign, disabled, library)) {
            when(projects.selectByIdForUpdate(p.getId())).thenReturn(p);
            assertThrows(ServiceException.class, () -> service.replace(10L, p.getId(), List.of()));
        }
        verifyNoInteractions(mapper);
    }

    @Test
    void sendsOneStationMessagePerRecipientWithStableOrderKey() {
        when(mapper.selectFirstReport(7L, 101L, 300L)).thenReturn(report);
        when(mapper.selectRecipients(7L, 20L)).thenReturn(List.of(51L, 52L));
        when(messages.sendSingleMessageIdempotentlyToAdmin(any())).thenReturn(81L, 82L);
        service.notifyFirstReport(101L, 300L);
        service.notifyFirstReport(101L, 301L);
        var captured = ArgumentCaptor.forClass(NotifySendSingleToUserIdempotentReqDTO.class);
        verify(messages, times(2)).sendSingleMessageIdempotentlyToAdmin(captured.capture());
        assertEquals(List.of(51L, 52L), captured.getAllValues().stream()
                .map(NotifySendSingleToUserIdempotentReqDTO::getUserId).toList());
        for (var message : captured.getAllValues()) {
            assertEquals("MES_PQC_PROJECT_REPORTED", message.getTemplateCode());
            assertEquals("mes:pqc:reported:7:101:" + message.getUserId(), message.getBusinessKey());
            assertEquals(Map.of("workOrderCode", "MO101", "projectCode", "XM01", "batchInfo", " · 批号 B001",
                    "reporterName", "王明", "processName", "粗洗工序", "submittedAt", "2026-12-30 09:07:05",
                    "productionQuantity", "40"), message.getTemplateParams());
        }
    }

    @Test
    void missingReporterDoesNotSendAnIncompleteMessage() {
        when(mapper.selectFirstReport(7L, 101L, 300L)).thenReturn(new Report(20L, "XM01", "MO101", null,
                null, "粗洗工序", report.submittedAt(), report.productionQuantity()));
        when(mapper.selectRecipients(7L, 20L)).thenReturn(List.of(51L));
        assertThrows(IllegalStateException.class, () -> service.notifyFirstReport(101L, 300L));
        verifyNoInteractions(messages);
    }

    @Test
    void noRecipientsDoesNotBroadcast() {
        when(mapper.selectFirstReport(7L, 101L, 300L)).thenReturn(report);
        when(mapper.selectRecipients(7L, 20L)).thenReturn(List.of());
        service.notifyFirstReport(101L, 300L);
        verifyNoInteractions(messages);
    }

    @Test
    void deliveryFailureIsVisibleToIndependentNotificationTransaction() {
        when(mapper.selectFirstReport(7L, 101L, 300L)).thenReturn(report);
        when(mapper.selectRecipients(7L, 20L)).thenReturn(List.of(51L, 52L));
        when(messages.sendSingleMessageIdempotentlyToAdmin(any())).thenReturn(81L).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> service.notifyFirstReport(101L, 300L));
    }
}
