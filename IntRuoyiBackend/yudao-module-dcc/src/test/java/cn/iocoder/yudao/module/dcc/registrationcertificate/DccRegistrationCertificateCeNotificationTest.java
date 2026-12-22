package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.event.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.reminder.DccRegistrationCertificateRecipientResolver;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserIdempotentReqDTO;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.access.DccRegistrationCertificateBusinessFileAccessProvider.QUERY_CURRENT_PERMISSION;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 使用真实人员筛选SQL、发送服务和确认记录，权限/站内信平台作为外部边界。 */
class DccRegistrationCertificateCeNotificationTest {
    private JdbcTemplate jdbc;
    private PermissionApi permissions;
    private NotifyMessageSendApi messages;
    private DccRegistrationCertificateBusinessEventNotificationConfigService config;
    private DccRegistrationCertificateViewerRecipientResolver viewers;
    private DccRegistrationCertificateChangeConfirmationService confirmations;
    private DccRegistrationCertificateBusinessEventNotifier notifier;

    @BeforeEach
    void setup() {
        TenantContextHolder.setTenantId(1L);
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:ce-notify-" + System.nanoTime() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("""
                CREATE TABLE system_users (id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL,
                                           status INT NOT NULL, deleted INT NOT NULL)
                """);
        jdbc.execute("""
                INSERT INTO system_users VALUES
                  (11,1,0,0), (12,1,0,0), (13,1,1,0), (14,1,0,1), (15,2,0,0), (21,1,0,0), (99,1,0,0)
                """);
        jdbc.execute("""
                CREATE TABLE dcc_registration_certificate_change_confirmation (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT NOT NULL, certificate_id BIGINT NOT NULL,
                  version_id BIGINT NOT NULL, event_key VARCHAR(160) NOT NULL, recipient_user_id BIGINT NOT NULL,
                  notify_message_id BIGINT NOT NULL, sent_at TIMESTAMP NOT NULL, confirmed_at TIMESTAMP NULL,
                  UNIQUE(tenant_id,event_key,recipient_user_id), UNIQUE(tenant_id,notify_message_id))
                """);
        permissions = mock(PermissionApi.class);
        // 13、14、15 即使有权限也不能越过账号状态、删除和租户边界。
        when(permissions.hasAnyPermissions(anyLong(), eq(QUERY_CURRENT_PERMISSION)))
                .thenAnswer(invocation -> List.of(11L, 13L, 14L, 15L, 21L).contains(invocation.<Long>getArgument(0)));
        messages = mock(NotifyMessageSendApi.class);
        when(messages.sendSingleMessageIdempotentlyToAdmin(any())).thenAnswer(invocation ->
                1000L + invocation.<NotifySendSingleToUserIdempotentReqDTO>getArgument(0).getUserId());
        jdbc.execute("""
                CREATE TABLE dcc_registration_certificate_reminder_config (
                  id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL, deleted INT NOT NULL,
                  threshold_recipient_user_ids_json VARCHAR(1000) NOT NULL)
                """);
        jdbc.execute("""
                INSERT INTO dcc_registration_certificate_reminder_config VALUES
                 (1,1,0,'{"T_30":[12],"CHANGE_CONFIRMATION":[11,21,11]}'),
                 (2,2,0,'{"CHANGE_CONFIRMATION":[15]}'),(3,1,1,'{"CHANGE_CONFIRMATION":[14]}')
                """);
        config = spy(new DccRegistrationCertificateBusinessEventNotificationConfigService(jdbc));
        var notifications = new DccRegistrationCertificateBusinessEventNotificationService(
                mock(DccRegistrationCertificateRecipientResolver.class), messages);
        var clock = mock(DccRegistrationCertificateBusinessClock.class);
        when(clock.now()).thenReturn(LocalDateTime.of(2026, 11, 24, 10, 0));
        confirmations = new DccRegistrationCertificateChangeConfirmationService(jdbc, notifications, clock);
        viewers = new DccRegistrationCertificateViewerRecipientResolver(jdbc, permissions);
        notifier = new DccRegistrationCertificateBusinessEventNotifier(config, notifications, confirmations, viewers);
    }

    @AfterEach
    void cleanup() {
        jdbc.execute("DROP ALL OBJECTS");
        TenantContextHolder.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {"NEW", "RENEWAL_UPLOAD", "ACTIVATION"})
    void effectiveCeEventsReachEveryEnabledViewerAndNoOneElse(String event) {
        // 查看者范围与新建、延续通知配置、变更确认配置分别校验。
        jdbc.update("UPDATE dcc_registration_certificate_reminder_config SET threshold_recipient_user_ids_json=? WHERE id=1",
                "{\"T_30\":[12],\"CHANGE_CONFIRMATION\":[12]}");
        notify(event);

        var captor = ArgumentCaptor.forClass(NotifySendSingleToUserIdempotentReqDTO.class);
        verify(messages, times(2)).sendSingleMessageIdempotentlyToAdmin(captor.capture());
        assertEquals(List.of(11L, 21L), captor.getAllValues().stream().map(NotifySendSingleToUserIdempotentReqDTO::getUserId).toList());
        assertTrue(captor.getAllValues().stream().allMatch(req -> "CE产品".equals(req.getTemplateParams().get("productName"))));
        verifyNoInteractions(config);
        for (Long excluded : List.of(13L, 14L, 15L)) {
            verify(permissions, never()).hasAnyPermissions(excluded, QUERY_CURRENT_PERMISSION);
        }
    }

    @Test
    void ceChangeReachesOnlyConfiguredRecipientsEvenWhenViewerListDiffers() {
        jdbc.update("UPDATE dcc_registration_certificate_reminder_config SET threshold_recipient_user_ids_json=? WHERE id=1",
                "{\"T_30\":[12],\"CHANGE_CONFIRMATION\":[21,21],\"COMPANY_10_CE_T_18\":[11]}");
        notify("CHANGE");
        var captor = ArgumentCaptor.forClass(NotifySendSingleToUserIdempotentReqDTO.class);
        verify(messages, times(1)).sendSingleMessageIdempotentlyToAdmin(captor.capture());
        assertEquals(21L, captor.getValue().getUserId());
        assertEquals("CE产品", captor.getValue().getTemplateParams().get("productName"));
        assertEquals(List.of(21L), confirmations.list(1L, 100L).stream()
                .map(DccRegistrationCertificateChangeConfirmationService.Confirmation::recipientUserId).toList());
        verify(config).resolveChangeConfirmationRecipientUserIds(1L);
        verify(config, never()).resolveRecipientUserIds(anyLong());
        verifyNoInteractions(permissions);
    }

    @Test
    void ceChangeCreatesOnlyConfiguredConfirmationsAndReplayDoesNotDuplicateThem() {
        notifier.validateChangeConfirmationRecipients(1L, "CE");
        notify("CHANGE");
        notify("CHANGE");
        assertEquals(List.of(11L, 21L), confirmations.list(1L, 100L).stream()
                .map(DccRegistrationCertificateChangeConfirmationService.Confirmation::recipientUserId).sorted().toList());
        assertNotNull(confirmations.confirm(1L, 11L, 1011L).confirmedAt());
        assertThrows(ServiceException.class, () -> confirmations.confirm(1L, 12L, 1011L));
        assertThrows(ServiceException.class, () -> confirmations.confirm(1L, 99L, 1011L));
        assertThrows(ServiceException.class, () -> confirmations.confirm(2L, 11L, 1011L));
        verify(config, times(3)).resolveChangeConfirmationRecipientUserIds(1L);
        verify(config, never()).resolveRecipientUserIds(anyLong());
        verifyNoInteractions(permissions);
    }

    @Test
    void permissionChangesAreReflectedOnTheNextEvent() {
        assertEquals(List.of(11L, 21L), viewers.resolve(1L));
        when(permissions.hasAnyPermissions(11L, QUERY_CURRENT_PERMISSION)).thenReturn(false);
        when(permissions.hasAnyPermissions(12L, QUERY_CURRENT_PERMISSION)).thenReturn(true);
        notify("ACTIVATION");
        var captor = ArgumentCaptor.forClass(NotifySendSingleToUserIdempotentReqDTO.class);
        verify(messages, times(2)).sendSingleMessageIdempotentlyToAdmin(captor.capture());
        assertEquals(List.of(12L, 21L), captor.getAllValues().stream().map(NotifySendSingleToUserIdempotentReqDTO::getUserId).toList());
    }

    @Test
    void noAuthorizedViewerDoesNotSendToTheActorOrCreateConfirmationRows() {
        when(permissions.hasAnyPermissions(anyLong(), eq(QUERY_CURRENT_PERMISSION))).thenReturn(false);
        notify("NEW");
        notify("ACTIVATION");
        verifyNoInteractions(messages, config);
        jdbc.update("UPDATE dcc_registration_certificate_reminder_config SET threshold_recipient_user_ids_json=? WHERE id=1",
                "{\"T_30\":[11],\"CHANGE_CONFIRMATION\":[]}");
        var missing = assertThrows(ServiceException.class, () -> notify("CHANGE"));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants
                .REGISTRATION_CERTIFICATE_REMINDER_RECIPIENT_REQUIRED.getCode(), missing.getCode());
        verifyNoInteractions(messages);
        assertTrue(confirmations.list(1L, 100L).isEmpty());
    }

    @Test
    void foreignTenantAndPermissionFailureStopBeforeSending() {
        assertThrows(ServiceException.class, () -> viewers.resolve(2L));
        assertThrows(ServiceException.class, () -> viewers.resolve(null));
        var failure = new IllegalStateException("权限服务故障");
        when(permissions.hasAnyPermissions(11L, QUERY_CURRENT_PERMISSION)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> notify("ACTIVATION")));
        verifyNoInteractions(messages, config);
        TenantContextHolder.setTenantId(2L);
        assertThrows(ServiceException.class, () -> notify("CHANGE"));
        TenantContextHolder.setTenantId(1L);
        var configFailure = new IllegalStateException("确认接收人配置读取失败");
        doThrow(configFailure).when(config).resolveChangeConfirmationRecipientUserIds(1L);
        assertSame(configFailure, assertThrows(IllegalStateException.class, () -> notify("CHANGE")));
        verifyNoInteractions(messages);
        assertTrue(confirmations.list(1L, 100L).isEmpty());
    }

    @Test
    void deliveryFailureIsNotReportedAsAConfirmedSend() {
        var failure = new IllegalStateException("发送失败");
        doThrow(failure).when(messages).sendSingleMessageIdempotentlyToAdmin(any());
        assertSame(failure, assertThrows(ServiceException.class, () -> notify("CHANGE")).getCause());
        verify(messages).sendSingleMessageIdempotentlyToAdmin(any());
        assertTrue(confirmations.list(1L, 100L).isEmpty());
    }

    @Test
    void futureNewCeAndDomesticCandidateKeepTheirUploadNotificationScope() {
        notifier.notifyNewCertificateFormalized(1L, 10L, 100L, 200L, 99L, "future-new", "CE产品", "CE-001",
                LocalDate.of(2026, 12, 1), LocalDate.of(2031, 12, 1), "CE", false);
        notifier.notifyRenewalCandidateUploaded(1L, 10L, 100L, 201L, 99L, "upload", "国内产品", "REG-001", null, null, "DOMESTIC");
        verify(config, times(2)).resolveRecipientUserIds(1L);
        var sent = ArgumentCaptor.forClass(NotifySendSingleToUserIdempotentReqDTO.class);
        verify(messages, times(4)).sendSingleMessageIdempotentlyToAdmin(sent.capture());
        assertEquals(List.of(12L, 99L, 12L, 99L), sent.getAllValues().stream()
                .map(NotifySendSingleToUserIdempotentReqDTO::getUserId).toList());
        assertEquals(List.of("future-new", "future-new", "upload", "upload"), sent.getAllValues().stream()
                .map(req -> req.getTemplateParams().get("eventKey")).toList());
        verify(config, never()).resolveChangeConfirmationRecipientUserIds(anyLong());
        verifyNoInteractions(permissions);
    }

    private void notify(String event) {
        switch (event) {
            case "NEW" -> notifier.notifyNewCertificateFormalized(1L, 10L, 100L, 200L, 99L, "ce-new",
                    "CE产品", "CE-001", null, LocalDate.of(2031, 12, 1), "CE", true);
            case "ACTIVATION" -> notifier.notifyRenewalCandidateActivated(1L, 10L, 100L, 200L, 99L, "ce-activation",
                    "CE产品", "CE-001", null, LocalDate.of(2031, 12, 1), "CE");
            case "RENEWAL_UPLOAD" -> notifier.notifyRenewalCandidateUploaded(1L, 10L, 100L, 200L, 99L, "ce-renewal-upload",
                    "CE产品", "CE-001", null, LocalDate.of(2031, 12, 1), "CE");
            case "CHANGE" -> notifier.notifyChangeApprovalRecorded(1L, 10L, 100L, 200L, 99L, "ce-change",
                    "CE产品", "CE-001", null, LocalDate.of(2031, 12, 1), "CE");
            default -> throw new IllegalArgumentException(event);
        }
    }
}
