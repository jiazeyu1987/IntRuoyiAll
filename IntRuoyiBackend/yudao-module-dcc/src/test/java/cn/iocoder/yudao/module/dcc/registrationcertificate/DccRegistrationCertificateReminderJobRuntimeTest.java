package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.service.TenantFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.dcc.registrationcertificate.job.DccRegistrationCertificateReminderDailyJob;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.activation.DccRegistrationCertificateActivationCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.activation.DccRegistrationCertificateActivationResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.activation.DccRegistrationCertificateActivationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.config.DccRegistrationCertificateConfigService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.dailyrun.DccRegistrationCertificateDailyRunService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.threshold.DccRegistrationCertificateThresholdNotificationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.reminder.DccRegistrationCertificateRecipientResolver;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.reminder.DccRegistrationCertificateReminderService;
import cn.iocoder.yudao.module.mdm.api.companyscope.MdmCompanyScopeApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_REMINDER_JOB_NOT_CONFIGURED;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Import({
        DccRegistrationCertificateReminderDailyJob.class,
        DccRegistrationCertificateConfigService.class,
        DccRegistrationCertificateDailyRunService.class,
        DccRegistrationCertificateReminderService.class,
        DccRegistrationCertificateRecipientResolver.class,
        DccRegistrationCertificateThresholdNotificationService.class,
        DccRegistrationCertificateReminderJobRuntimeTest.DbTestConfiguration.class
})
class DccRegistrationCertificateReminderJobRuntimeTest extends BaseDbUnitTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.handling.DccRegistrationHandlingTaskService registrationHandlingTasks;

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 8, 18);
    private static final String PERMISSION = "dcc:registration-certificate:reminder:receive";
    private static final String PARAM = """
            {"actorId":99,"roleIds":[1001],"permission":"dcc:registration-certificate:reminder:receive"}
            """;

    @Resource
    private DccRegistrationCertificateReminderDailyJob job;
    @Resource
    private TenantFrameworkService tenantFrameworkService;
    @Resource
    private MdmCompanyScopeApi companyScopeApi;
    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;
    @Resource
    private DccRegistrationCertificateActivationService activationService;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private PermissionApi permissionApi;

    @BeforeEach
    void resetMocks() {
        reset(tenantFrameworkService, companyScopeApi, notifyMessageSendApi, activationService);
        when(companyScopeApi.getEnabledCompanyIdsForUser(any())).thenAnswer(invocation ->
                new java.util.HashSet<>(jdbcTemplate.queryForList(
                        "SELECT DISTINCT owner_company_id FROM dcc_registration_certificate", Long.class)));
    }

    @Test
    void recipientsConfiguredForAnotherCompanyGetNoDelivery() {
        insertActiveCertificate(1L, 3001L, 3301L, null, 530L, LocalDate.of(2026, 8, 26));
        insertReminderConfig(1L, 7001L);
        when(tenantFrameworkService.getTenantIds()).thenReturn(List.of(1L));
        jdbcTemplate.update("UPDATE dcc_registration_certificate_reminder_config SET threshold_recipient_user_ids_json=? WHERE tenant_id=1",
                "{\"COMPANY_999_T_8\":[7001]}");
        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> job.execute(PARAM));
        assertTrue(failure.getMessage().contains("tenantId=1"));
        assertEquals("FAILED", dailyStatus(1L));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dcc_registration_certificate_reminder_delivery WHERE recipient_user_id = 7001",
                Integer.class));
        org.mockito.Mockito.verifyNoInteractions(notifyMessageSendApi);
    }

    @Test
    void missingCompanyRecipientsDoNotBlockConfiguredCompanyAndRetryDoesNotDuplicate() {
        insertActiveCertificate(1L, 3001L, 3301L, null, 530L, BUSINESS_DATE.plusMonths(8));
        insertActiveCertificate(1L, 3002L, 3302L, null, 531L, BUSINESS_DATE.plusMonths(8));
        insertReminderConfig(1L, 7001L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_reminder_config SET threshold_recipient_user_ids_json=? WHERE tenant_id=1",
                "{\"COMPANY_531_T_8\":[7001]}");
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any())).thenReturn(99001L);
        for (int attempt = 0; attempt < 2; attempt++) {
            ServiceException failure = assertThrows(ServiceException.class,
                    () -> job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM));
            assertTrue(failure.getMessage().contains("companyId=530"), failure::getMessage);
            assertTrue(failure.getMessage().contains("thresholdLevel=T_8"), failure::getMessage);
            assertEquals("FAILED", dailyStatus(1L));
            assertEquals(1, sentDeliveryCount(1L));
            assertEquals("PENDING_DELIVERY", jdbcTemplate.queryForObject(
                    "SELECT status FROM dcc_registration_certificate_reminder_occurrence WHERE certificate_id=3001 AND threshold_level='T_8'", String.class));
            assertEquals("DELIVERED", jdbcTemplate.queryForObject(
                    "SELECT status FROM dcc_registration_certificate_reminder_occurrence WHERE certificate_id=3002 AND threshold_level='T_8'", String.class));
            String detail = jdbcTemplate.queryForObject(
                    "SELECT detail_json FROM dcc_registration_certificate_daily_run WHERE tenant_id=1", String.class);
            assertTrue(detail.contains("recipientFailures"));
            assertTrue(detail.contains("530"));
        }
        verify(notifyMessageSendApi, times(1)).sendSingleMessageIdempotentlyToAdmin(any());
        updateReminderConfigRecipients(1L, 7001L);
        job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM);
        assertEquals("SUCCESS", dailyStatus(1L));
        assertEquals(2, sentDeliveryCount(1L));
        verify(notifyMessageSendApi, times(2)).sendSingleMessageIdempotentlyToAdmin(any());
    }

    @Test
    void brokenCandidatesAreReportedWhileHealthyActivationAndNotificationsContinueWithoutDuplicates() {
        insertTenantOneDueCandidate();
        for (long id = 2001; id <= 2004; id++) {
            long version = id + 10000;
            insertActiveCertificate(1L, id, version, null, id + 20000, LocalDate.of(2026, 8, 26));
            insertVersion(1L, id, version + 1000, "PENDING_EFFECTIVE", LocalDate.of(2027, 8, 26), BUSINESS_DATE);
            jdbcTemplate.update("UPDATE dcc_registration_certificate SET pending_version_id=? WHERE id=?",
                    version + 1000, id);
        }
        insertReminderConfig(1L, 7001L);
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any())).thenReturn(99001L);
        when(activationService.activateDueCandidate(any())).thenAnswer(invocation -> {
            DccRegistrationCertificateActivationCommand command = invocation.getArgument(0);
            if (command.certificateId() != 1001L) throw new ServiceException(400, "缺少原申请审批履历");
            activateTenantOneCandidate(command);
            return new DccRegistrationCertificateActivationResult(1001L, 1101L, 1102L, 4102L, true);
        });
        for (int attempt = 0; attempt < 2; attempt++) {
            ServiceException failure = assertThrows(ServiceException.class,
                    () -> job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM));
            for (long id = 2001; id <= 2004; id++) {
                assertTrue(failure.getMessage().contains("certificateId=" + id));
                assertEquals(id + 10000, jdbcTemplate.queryForObject(
                        "SELECT current_version_id FROM dcc_registration_certificate WHERE id=?", Long.class, id));
                assertEquals(id + 11000, jdbcTemplate.queryForObject(
                        "SELECT pending_version_id FROM dcc_registration_certificate WHERE id=?", Long.class, id));
            }
            assertEquals("FAILED", dailyStatus(1L));
            String detail = jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_daily_run WHERE tenant_id=1", String.class);
            assertTrue(detail.contains("缺少原申请审批履历"));
            for (long id = 2001; id <= 2004; id++) assertTrue(detail.contains(String.valueOf(id)));
            assertTrue(failure.getMessage().contains("提醒已处理"));
            assertEquals(1, sentDeliveryCount(1L));
        }
        assertEquals(1102L, jdbcTemplate.queryForObject(
                "SELECT current_version_id FROM dcc_registration_certificate WHERE id=1001", Long.class));
        assertEquals(1, dailyRetryCount(1L));
        verify(notifyMessageSendApi, times(1)).sendSingleMessageIdempotentlyToAdmin(any());
    }

    @Test
    void scheduledTimeWaitsWithoutConsumingRunThenCatchesUpOnce() {
        insertActiveCertificate(1L, 3001L, 3301L, null, 530L, LocalDate.of(2026, 8, 26));
        insertReminderConfig(1L, 7301L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_reminder_config SET daily_run_time='10:30' WHERE tenant_id=1");
        when(tenantFrameworkService.getTenantIds()).thenReturn(List.of(1L));
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any())).thenReturn(99001L);
        DccRegistrationCertificateBusinessClock clock =
                (DccRegistrationCertificateBusinessClock) org.springframework.test.util.ReflectionTestUtils.getField(job, "businessClock");
        assertDoesNotThrow(() -> clock.runAt(BUSINESS_DATE.atTime(10, 29), () -> job.execute(PARAM)));
        assertEquals(0, countDailyRuns());
        assertEquals(0, deliveryCount(1L));
        clock.runAt(BUSINESS_DATE.atTime(10, 45), () -> {
            job.execute(PARAM);
            job.execute(PARAM);
            return null;
        });
        assertEquals("SUCCESS", dailyStatus(1L));
        assertEquals(1, sentDeliveryCount(1L));
        verify(notifyMessageSendApi, times(1)).sendSingleMessageIdempotentlyToAdmin(any());
    }

    @Test
    void laterActivationFailureChangesSuccessfulAuditToFailedWithoutResending() {
        insertActiveCertificate(1L, 3001L, 3301L, null, 530L, LocalDate.of(2026, 8, 26));
        insertReminderConfig(1L, 7301L);
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any())).thenReturn(99001L);
        job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM);
        assertEquals("SUCCESS", dailyStatus(1L));
        insertTenantOneDueCandidate();
        when(activationService.activateDueCandidate(any())).thenThrow(new ServiceException(400, "缺少审批履历"));

        ServiceException failure = assertThrows(ServiceException.class,
                () -> job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM));

        assertTrue(failure.getMessage().contains("certificateId=1001"));
        assertEquals("FAILED", dailyStatus(1L));
        String detail = jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_daily_run WHERE tenant_id=1", String.class);
        assertTrue(detail.contains("1001"));
        assertTrue(detail.contains("缺少审批履历"));
        verify(notifyMessageSendApi, times(1)).sendSingleMessageIdempotentlyToAdmin(any());
    }

    @Test
    void activationFailureDoesNotModifyAnotherRunningAuditAndSuccessCasRejectsIt() {
        insertTenantOneDueCandidate();
        insertReminderConfig(1L, 7301L);
        DccRegistrationCertificateDailyRunService runs =
                (DccRegistrationCertificateDailyRunService) org.springframework.test.util.ReflectionTestUtils.getField(job, "dailyRunService");
        var run = runs.startTenantRun(1L, BUSINESS_DATE).run();
        String before = jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_daily_run WHERE id=?", String.class, run.id());
        when(activationService.activateDueCandidate(any())).thenThrow(new ServiceException(400, "缺少审批履历"));

        assertThrows(ServiceException.class, () -> job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM));
        assertEquals("RUNNING", dailyStatus(1L));
        assertEquals(before, jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_daily_run WHERE id=?", String.class, run.id()));
        assertThrows(ServiceException.class, () -> runs.recordActivationFailureAfterSuccess(
                1L, run.id(), "不得接管运行中的任务", "{}"));
        assertEquals("RUNNING", dailyStatus(1L));
        assertEquals(0, dailyRetryCount(1L));
        org.mockito.Mockito.verifyNoInteractions(notifyMessageSendApi);
    }

    @Test
    void manualSimulationPreservesActionableBusinessError() {
        LocalDate simulatedDate = LocalDate.of(2026, 11, 23);
        ServiceException missingConfig = new ServiceException(400,
                "请先在注册证配置中设置注册证负责人、项目上传期限和失效换证期限");
        org.mockito.Mockito.doThrow(missingConfig).when(registrationHandlingTasks)
                .createExpiredTasks(1L, simulatedDate);

        ServiceException actual = assertThrows(ServiceException.class,
                () -> job.executeTenantAtBusinessDate(1L, simulatedDate, PARAM));

        org.junit.jupiter.api.Assertions.assertSame(missingConfig, actual);
        assertEquals(400, actual.getCode());
        assertEquals(missingConfig.getMessage(), actual.getMessage());
        assertEquals(0, countDailyRuns());
        org.mockito.Mockito.verifyNoInteractions(activationService, notifyMessageSendApi);
    }

    @Test
    void filingAsSourceOrTargetLeavesPendingRenewalUntouched() {
        insertTenantOneDueCandidate();
        insertReminderConfig(1L, 7001L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_reminder_config SET enabled = FALSE WHERE tenant_id = 1");
        when(tenantFrameworkService.getTenantIds()).thenReturn(List.of(1L));
        String original = jdbcTemplate.queryForObject(
                "SELECT facts_json FROM dcc_registration_certificate_snapshot WHERE id=4101", String.class);
        for (long id : List.of(4101L, 4102L)) {
            markHistoricalFiling(id);
            assertDoesNotThrow(() -> job.execute(PARAM));
            assertEquals(1101L, jdbcTemplate.queryForObject(
                    "SELECT current_version_id FROM dcc_registration_certificate WHERE id=1001", Long.class));
            assertEquals(1102L, jdbcTemplate.queryForObject(
                    "SELECT pending_version_id FROM dcc_registration_certificate WHERE id=1001", Long.class));
            jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=4101", original);
        }
        org.mockito.Mockito.verifyNoInteractions(activationService, notifyMessageSendApi);
    }

    @Test
    void retrySkipsPreviouslyPendingFilingWithoutDeletingOrSendingIt() {
        insertActiveCertificate(1L, 3001L, 3301L, null, 530L, BUSINESS_DATE.plusMonths(8));
        insertReminderConfig(1L, 7001L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_reminder_config SET threshold_recipient_user_ids_json=? WHERE tenant_id=1",
                "{\"COMPANY_531_T_8\":[7001]}");
        assertThrows(ServiceException.class, () -> job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM));
        assertEquals("FAILED", dailyStatus(1L));
        markHistoricalFiling(6301L);
        updateReminderConfigRecipients(1L, 7001L);
        job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM);
        assertEquals("SUCCESS", dailyStatus(1L));
        assertEquals("PENDING_DELIVERY", jdbcTemplate.queryForObject(
                "SELECT status FROM dcc_registration_certificate_reminder_occurrence WHERE certificate_id=3001 AND threshold_level='T_8'", String.class));
        assertEquals(0, deliveryCount(1L));
        org.mockito.Mockito.verifyNoInteractions(notifyMessageSendApi);
    }

    private void markHistoricalFiling(long snapshotId) {
        assertEquals(1, jdbcTemplate.update("UPDATE dcc_registration_certificate_snapshot SET facts_json=? WHERE id=?", """
                {"certificateType":"DOMESTIC","classification":"Ⅰ类","certificateNo":"备-历史",
                 "approvalDate":"2020-01-01","expiryDate":"2021-01-01","ownProduct":true}
                """, snapshotId));
    }

    @Test
    void disabledNotificationsStillActivateDueCandidates() {
        insertTenantOneDueCandidate();
        insertReminderConfig(1L, 7001L);
        jdbcTemplate.update("UPDATE dcc_registration_certificate_reminder_config SET enabled = FALSE WHERE tenant_id = 1");
        when(tenantFrameworkService.getTenantIds()).thenReturn(List.of(1L));

        assertDoesNotThrow(() -> job.execute(PARAM));

        verify(activationService).activateDueCandidate(any());
        assertEquals(0, countDailyRuns());
        org.mockito.Mockito.verifyNoInteractions(notifyMessageSendApi);
    }
    @Test
    void jobBeanUsesSeededHandlerNameAndFailsFastWithoutRecipientContract() {
        assertInstanceOf(JobHandler.class, job);

        ServiceException exception = assertThrows(ServiceException.class, () -> job.execute(" "));

        assertEquals(REGISTRATION_CERTIFICATE_REMINDER_JOB_NOT_CONFIGURED.getCode(), exception.getCode());
        assertEquals(0, countDailyRuns());
    }

    @Test
    void oneTenantFailureFailsTopLevelAndRetryDoesNotDuplicateSuccessfulTenant() {
        insertTenantOneDueCandidate();
        insertActiveCertificate(2L, 2001L, 2201L, null, 520L, LocalDate.of(2026, 8, 26));
        insertReminderConfig(1L, 7001L);
        insertReminderConfigWithoutRecipients(2L);
        when(tenantFrameworkService.getTenantIds()).thenReturn(List.of(1L, 2L));
        when(companyScopeApi.resolveRecipientUserIds(eq(501L), eq(List.of(1001L)), eq(PERMISSION)))
                .thenReturn(new LinkedHashSet<>(List.of(7001L)));
        when(companyScopeApi.resolveRecipientUserIds(eq(520L), eq(List.of(1001L)), eq(PERMISSION)))
                .thenThrow(new IllegalStateException("tenant-2 recipient source unavailable"))
                .thenReturn(new LinkedHashSet<>(List.of(7002L)));
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any()))
                .thenReturn(99001L, 99002L);

        AtomicBoolean activatedBeforeNotify = new AtomicBoolean(false);
        when(activationService.activateDueCandidate(any())).thenAnswer(invocation -> {
            DccRegistrationCertificateActivationCommand command = invocation.getArgument(0);
            assertEquals(1L, command.tenantId());
            assertEquals(1001L, command.certificateId());
            activateTenantOneCandidate(command);
            activatedBeforeNotify.set(true);
            return new DccRegistrationCertificateActivationResult(1001L, 1101L, 1102L, 4102L, true);
        });
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any())).thenAnswer(invocation -> {
            assertTrue(activatedBeforeNotify.get(), "candidate activation must happen before threshold delivery");
            return deliveryCount(1L) == 0 ? 99001L : 99002L;
        });

        IllegalStateException firstFailure = assertThrows(IllegalStateException.class, () -> job.execute(PARAM));

        assertTrue(firstFailure.getMessage().contains("tenantId=2"));
        assertEquals("SUCCESS", dailyStatus(1L));
        assertEquals("FAILED", dailyStatus(2L));
        assertEquals(0, dailyRetryCount(2L));
        assertEquals(1, sentDeliveryCount(1L));
        assertEquals(0, deliveryCount(2L));
        verify(activationService, times(1)).activateDueCandidate(any());

        updateReminderConfigRecipients(2L, 7002L);
        String retrySummary = assertDoesNotThrow(() -> job.execute(PARAM));

        assertTrue(retrySummary.contains("成功=1"));
        assertEquals("SUCCESS", dailyStatus(1L));
        assertEquals("SUCCESS", dailyStatus(2L));
        assertEquals(1, dailyRetryCount(2L));
        assertEquals(1, sentDeliveryCount(1L), "successful tenant must not duplicate deliveries on retry");
        assertEquals(1, sentDeliveryCount(2L));
        verify(notifyMessageSendApi, times(2)).sendSingleMessageIdempotentlyToAdmin(any());
        ArgumentCaptor<DccRegistrationCertificateActivationCommand> captor =
                ArgumentCaptor.forClass(DccRegistrationCertificateActivationCommand.class);
        verify(activationService).activateDueCandidate(captor.capture());
        assertEquals("registration-certificate-reminder-activation:1001:1102:2026-08-18",
                captor.getValue().idempotencyKey());
    }

    @Test
    void retryWithFailedDeliveryKeepsTenantFailedAndDoesNotClaimSuccess() {
        insertActiveCertificate(1L, 3001L, 3301L, null, 530L, LocalDate.of(2026, 8, 26));
        insertReminderConfig(1L, 7301L);
        when(tenantFrameworkService.getTenantIds()).thenReturn(List.of(1L));
        when(companyScopeApi.resolveRecipientUserIds(eq(530L), eq(List.of(1001L)), eq(PERMISSION)))
                .thenReturn(new LinkedHashSet<>(List.of(7301L)));
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any()))
                .thenReturn(null);

        assertThrows(IllegalStateException.class, () -> job.execute(PARAM));

        assertEquals("FAILED", dailyStatus(1L));
        assertEquals(0, dailyRetryCount(1L));
        assertEquals(1, failedDeliveryCount(1L));

        IllegalStateException retryFailure = assertThrows(IllegalStateException.class, () -> job.execute(PARAM));

        assertTrue(retryFailure.getMessage().contains("tenantId=1"));
        assertEquals("FAILED", dailyStatus(1L));
        assertEquals(1, dailyRetryCount(1L));
        assertEquals(0, sentDeliveryCount(1L));
        assertEquals(1, failedDeliveryCount(1L));
        verify(notifyMessageSendApi, times(1)).sendSingleMessageIdempotentlyToAdmin(any());
    }

    @Test
    void manualTenantRunUsesSelectedBusinessDateAndNineOClockBusinessTime() {
        LocalDate simulatedDate = LocalDate.of(2026, 9, 1);
        insertTenantOneDueCandidate();
        insertReminderConfig(1L, 7001L, 7002L);
        when(companyScopeApi.resolveRecipientUserIds(eq(501L), eq(List.of(1001L)), eq(PERMISSION)))
                .thenReturn(new LinkedHashSet<>(List.of(7001L)));
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any()))
                .thenReturn(99001L, 99002L);
        when(activationService.activateDueCandidate(any())).thenAnswer(invocation -> {
            DccRegistrationCertificateActivationCommand command = invocation.getArgument(0);
            assertEquals(1L, command.tenantId());
            assertEquals(99L, command.actorId());
            assertEquals("registration-certificate-reminder-activation:1001:1102:2026-09-01",
                    command.idempotencyKey());
            activateTenantOneCandidate(command);
            return new DccRegistrationCertificateActivationResult(1001L, 1101L, 1102L, 4102L, true);
        });

        String summary = assertDoesNotThrow(() -> job.executeTenantAtBusinessDate(1L, simulatedDate, PARAM));

        assertTrue(summary.contains("tenantId=1"));
        assertTrue(summary.contains("businessDate=2026-09-01"));
        assertTrue(summary.contains("successes=1"));
        assertEquals("SUCCESS", dailyStatus(1L));
        assertEquals(LocalDateTime.of(2026, 9, 1, 9, 0), dailyStartedAt(1L));
        assertEquals(2, sentDeliveryCount(1L));
        verify(activationService, times(1)).activateDueCandidate(any());
    }

    @Test
    void manualTenantRunIgnoresHistoricalFailedPendingOccurrencesFromOtherRuns() {
        LocalDate simulatedDate = LocalDate.of(2026, 9, 1);
        insertHistoricalFailedPendingOccurrence(1L);
        insertTenantOneDueCandidate();
        insertReminderConfig(1L, 7001L);
        when(companyScopeApi.resolveRecipientUserIds(eq(501L), eq(List.of(1001L)), eq(PERMISSION)))
                .thenReturn(new LinkedHashSet<>(List.of(7001L)));
        when(notifyMessageSendApi.sendSingleMessageIdempotentlyToAdmin(any()))
                .thenReturn(99001L);
        when(activationService.activateDueCandidate(any())).thenAnswer(invocation -> {
            DccRegistrationCertificateActivationCommand command = invocation.getArgument(0);
            activateTenantOneCandidate(command);
            return new DccRegistrationCertificateActivationResult(1001L, 1101L, 1102L, 4102L, true);
        });

        String summary = assertDoesNotThrow(() -> job.executeTenantAtBusinessDate(1L, simulatedDate, PARAM));

        assertTrue(summary.contains("successes=1"));
        assertEquals("SUCCESS", dailyStatus(1L, simulatedDate));
        assertEquals(1, sentDeliveryCount(1L, simulatedDate));
        assertEquals(1, failedDeliveryCount(1L, BUSINESS_DATE));
        assertEquals(1, pendingOccurrenceCount(1L, BUSINESS_DATE));
    }

    @Test
    void compensationDispatchesFirstPendingPublicationWithANullOriginalVersion() {
        insertTenantOneDueCandidate();
        jdbcTemplate.update("UPDATE dcc_registration_certificate SET status='PENDING_FIRST_EFFECTIVE', current_version_id=NULL, current_snapshot_id=NULL WHERE id=1001");
        insertReminderConfig(1L, 7001L);
        when(activationService.activateDueCandidate(any())).thenAnswer(invocation -> {
            DccRegistrationCertificateActivationCommand command = invocation.getArgument(0);
            assertNull(command.currentVersionId());
            assertEquals(1102L, command.pendingVersionId());
            throw new ServiceException(400, "first-publication-dispatched");
        });
        var failure = assertThrows(ServiceException.class,
                () -> job.executeTenantAtBusinessDate(1L, BUSINESS_DATE, PARAM));
        assertTrue(failure.getMessage().contains("first-publication-dispatched"));
        verify(activationService).activateDueCandidate(any());
    }

    private void insertTenantOneDueCandidate() {
        jdbcTemplate.update("INSERT INTO mdm_enterprise(id,name,type,status,tenant_id) SELECT 501,'测试公司','OWNED_COMPANY','ENABLE',1 WHERE NOT EXISTS (SELECT 1 FROM mdm_enterprise WHERE id=501)");
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate
                  (id, tenant_id, owner_company_id, product_master_id, first_obtained_date,
                   current_version_id, pending_version_id, current_snapshot_id, status, row_version)
                VALUES (1001, 1, 501, 601, DATE '2023-01-01', 1101, 1102, 4101, 'ACTIVE', 3)
                """);
        insertVersion(1L, 1001L, 1101L, "CURRENT", LocalDate.of(2026, 12, 31),
                LocalDate.of(2023, 1, 2));
        insertVersion(1L, 1001L, 1102L, "PENDING_EFFECTIVE", LocalDate.of(2026, 9, 17),
                BUSINESS_DATE);
    }

    private void insertHistoricalFailedPendingOccurrence(Long tenantId) {
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_daily_run
                  (id, tenant_id, business_date, run_key, status, retry_count, started_at, finished_at,
                   failure_reason, detail_json)
                VALUES (9001, ?, ?, 'historical:failed:20260818', 'FAILED', 1,
                        TIMESTAMP '2026-08-18 09:00:00', TIMESTAMP '2026-08-18 09:01:00',
                        'historical notify failure', '{}')
                """, tenantId, BUSINESS_DATE);
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_reminder_occurrence
                  (id, tenant_id, run_id, owner_company_id, certificate_id, version_id,
                   reminder_type, threshold_level, business_date, due_date, event_key,
                   status, detail_json)
                VALUES (9101, ?, 9001, 501, 9901, 9902, 'CERTIFICATE_EXPIRY', 'T_30',
                        ?, DATE '2026-09-17', 'historical:occurrence:failed', 'PENDING_DELIVERY', '{}')
                """, tenantId, BUSINESS_DATE);
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_reminder_delivery
                  (id, tenant_id, occurrence_id, recipient_user_id, delivery_key, status,
                   attempt_count, last_failure_code, last_failure_reason, detail_json)
                VALUES (9201, ?, 9101, 7001, 'historical:delivery:failed', 'FAILED',
                        1, '108000270', '站内信模版不存在', '{}')
                """, tenantId);
    }

    private void insertActiveCertificate(Long tenantId, Long certificateId, Long versionId,
                                         Long pendingVersionId, Long ownerCompanyId, LocalDate expiryDate) {
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate
                  (id, tenant_id, owner_company_id, product_master_id, first_obtained_date,
                   current_version_id, pending_version_id, current_snapshot_id, status, row_version)
                VALUES (?, ?, ?, 601, DATE '2023-01-01', ?, ?, ?, 'ACTIVE', 1)
                """, certificateId, tenantId, ownerCompanyId, versionId, pendingVersionId, versionId + 3000);
        jdbcTemplate.update("""
                INSERT INTO mdm_enterprise(id, name, type, status, tenant_id)
                SELECT ?, '测试公司', 'OWNED_COMPANY', 'ENABLE', ?
                WHERE NOT EXISTS (SELECT 1 FROM mdm_enterprise WHERE id = ?)
                """, ownerCompanyId, tenantId, ownerCompanyId);
        insertVersion(tenantId, certificateId, versionId, "CURRENT", expiryDate, LocalDate.of(2023, 1, 2));
    }

    private void insertVersion(Long tenantId, Long certificateId, Long versionId, String status,
                               LocalDate expiryDate, LocalDate effectiveDate) {
        Integer currentFlag = "CURRENT".equals(status) ? 1 : null;
        Integer pendingFlag = "PENDING_EFFECTIVE".equals(status) ? 1 : null;
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_version
                  (id, tenant_id, certificate_id, version_no, version_type, certificate_no,
                   approval_date, effective_date, expiry_date, classification, category_changed,
                   status, current_unique_flag, pending_unique_flag, formalized_at, formalized_by)
                VALUES (?, ?, ?, ?, 'INITIAL_CERTIFICATE', ?, DATE '2023-01-01',
                        ?, ?, 'CLASS-III', 0, ?, ?, ?, CURRENT_TIMESTAMP, 9)
                """, versionId, tenantId, certificateId,
                "PENDING_EFFECTIVE".equals(status) ? 2 : 1,
                "CERT-" + certificateId + "-" + versionId,
                effectiveDate, expiryDate, status, currentFlag, pendingFlag);
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_snapshot
                  (id,tenant_id,version_id,revision_no,product_name,registrant_name,model_specification,
                   structure_composition,intended_use,technical_requirements,residence_address,production_address,
                   entrusted_production,self_production,entrusted_enterprises_json,effective_at,facts_json)
                VALUES (?,?,?,1,'产品','注册人','型号','结构','用途','要求','住所','生产地址',FALSE,TRUE,'[]',CURRENT_TIMESTAMP,?)
                """,versionId+3000,tenantId,versionId,DccRegistrationCertificateTestFacts.domestic(jdbcTemplate,versionId));
    }

    private void activateTenantOneCandidate(DccRegistrationCertificateActivationCommand command) {
        jdbcTemplate.update("""
                UPDATE dcc_registration_certificate
                   SET current_version_id = ?, pending_version_id = NULL, current_snapshot_id = ?,
                       row_version = row_version + 1
                 WHERE tenant_id = ? AND id = ?
                """, command.pendingVersionId(), command.pendingVersionId()+3000, command.tenantId(), command.certificateId());
        jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_version
                   SET status = 'OLD', current_unique_flag = NULL
                 WHERE tenant_id = ? AND id = ?
                """, command.tenantId(), command.currentVersionId());
        jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_version
                   SET status = 'CURRENT', current_unique_flag = 1, pending_unique_flag = NULL
                 WHERE tenant_id = ? AND id = ?
                """, command.tenantId(), command.pendingVersionId());
    }

    private void insertReminderConfig(Long tenantId, Long... recipientUserIds) {
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_reminder_config
                  (tenant_id, enabled, daily_run_time, timezone, threshold_days_json,
                   threshold_recipient_user_ids_json, row_version)
                VALUES (?, TRUE, '09:00', 'Asia/Shanghai', '[30,8,2,1]', ?, 1)
                """, tenantId, recipientJson(tenantId, recipientUserIds));
    }

    private void insertReminderConfigWithoutRecipients(Long tenantId) {
        jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_reminder_config
                  (tenant_id, enabled, daily_run_time, timezone, threshold_days_json,
                   threshold_recipient_user_ids_json, row_version)
                VALUES (?, TRUE, '09:00', 'Asia/Shanghai', '[30,8,2,1]', '{}', 1)
                """, tenantId);
    }

    private void updateReminderConfigRecipients(Long tenantId, Long recipientUserId) {
        jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_reminder_config
                   SET threshold_recipient_user_ids_json = ?
                 WHERE tenant_id = ?
                """, recipientJson(tenantId, recipientUserId), tenantId);
    }

    private String recipientJson(Long tenantId, Long... recipientUserIds) {
        var recipients = new java.util.LinkedHashMap<String, List<Long>>();
        for (Long companyId : jdbcTemplate.queryForList(
                "SELECT DISTINCT owner_company_id FROM dcc_registration_certificate WHERE tenant_id=?",
                Long.class, tenantId)) {
            for (String level : List.of("T_30", "T_8", "T_2", "T_1", "CE_T_18", "CE_T_12", "CE_T_3")) {
                recipients.put("COMPANY_" + companyId + "_" + level, List.of(recipientUserIds));
            }
        }
        return cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(recipients);
    }

    private int countDailyRuns() {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM dcc_registration_certificate_daily_run
                """, Integer.class);
        return count == null ? 0 : count;
    }

    private String dailyStatus(Long tenantId) {
        return jdbcTemplate.queryForObject("""
                SELECT status FROM dcc_registration_certificate_daily_run WHERE tenant_id = ?
                """, String.class, tenantId);
    }

    private String dailyStatus(Long tenantId, LocalDate businessDate) {
        return jdbcTemplate.queryForObject("""
                SELECT status FROM dcc_registration_certificate_daily_run
                 WHERE tenant_id = ? AND business_date = ?
                """, String.class, tenantId, businessDate);
    }

    private int dailyRetryCount(Long tenantId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT retry_count FROM dcc_registration_certificate_daily_run WHERE tenant_id = ?
                """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    private LocalDateTime dailyStartedAt(Long tenantId) {
        return jdbcTemplate.queryForObject("""
                SELECT started_at FROM dcc_registration_certificate_daily_run WHERE tenant_id = ?
                """, LocalDateTime.class, tenantId);
    }

    private int deliveryCount(Long tenantId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM dcc_registration_certificate_reminder_delivery WHERE tenant_id = ?
                """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    private int sentDeliveryCount(Long tenantId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM dcc_registration_certificate_reminder_delivery
                 WHERE tenant_id = ? AND status = 'SENT'
                """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    private int sentDeliveryCount(Long tenantId, LocalDate businessDate) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                  FROM dcc_registration_certificate_reminder_delivery d
                  JOIN dcc_registration_certificate_reminder_occurrence o
                    ON o.id = d.occurrence_id
                   AND o.tenant_id = d.tenant_id
                 WHERE d.tenant_id = ?
                   AND o.business_date = ?
                   AND d.status = 'SENT'
                """, Integer.class, tenantId, businessDate);
        return count == null ? 0 : count;
    }

    private int failedDeliveryCount(Long tenantId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM dcc_registration_certificate_reminder_delivery
                 WHERE tenant_id = ? AND status = 'FAILED'
                """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    private int failedDeliveryCount(Long tenantId, LocalDate businessDate) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                  FROM dcc_registration_certificate_reminder_delivery d
                  JOIN dcc_registration_certificate_reminder_occurrence o
                    ON o.id = d.occurrence_id
                   AND o.tenant_id = d.tenant_id
                 WHERE d.tenant_id = ?
                   AND o.business_date = ?
                   AND d.status = 'FAILED'
                """, Integer.class, tenantId, businessDate);
        return count == null ? 0 : count;
    }

    private int pendingOccurrenceCount(Long tenantId, LocalDate businessDate) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                  FROM dcc_registration_certificate_reminder_occurrence
                 WHERE tenant_id = ?
                   AND business_date = ?
                   AND status = 'PENDING_DELIVERY'
                """, Integer.class, tenantId, businessDate);
        return count == null ? 0 : count;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DbTestConfiguration {

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }

        @Bean
        DccRegistrationCertificateBusinessClock registrationCertificateBusinessClock() {
            return new DccRegistrationCertificateBusinessClock(
                    Clock.fixed(Instant.parse("2026-08-18T01:00:00Z"), BUSINESS_ZONE));
        }

        @Bean
        TenantFrameworkService tenantFrameworkService() {
            return mock(TenantFrameworkService.class);
        }

        @Bean
        MdmCompanyScopeApi mdmCompanyScopeApi() {
            return mock(MdmCompanyScopeApi.class);
        }

        @Bean
        NotifyMessageSendApi notifyMessageSendApi() {
            return mock(NotifyMessageSendApi.class);
        }

        @Bean
        DccRegistrationCertificateActivationService dccRegistrationCertificateActivationService() {
            return mock(DccRegistrationCertificateActivationService.class);
        }
    }
}
