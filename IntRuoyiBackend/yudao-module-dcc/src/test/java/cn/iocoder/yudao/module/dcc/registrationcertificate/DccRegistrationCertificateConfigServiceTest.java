package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.DccRegistrationCertificateReminderConfigController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderConfigRespVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.config.DccRegistrationCertificateConfigService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.config.DccRegistrationCertificateReminderConfig;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.config.DccRegistrationCertificateReminderConfigUpdateCommand;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.dto.SystemEntitlementSyncReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import javax.sql.DataSource;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_REMINDER_CONFIG_REVISION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_REMINDER_CONFIG_TIME_INVALID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;

@Import({
        DccRegistrationCertificateConfigService.class,
        DccRegistrationCertificateConfigServiceTest.DbTestConfiguration.class
})
class DccRegistrationCertificateConfigServiceTest extends BaseDbUnitTest {

    @Resource
    private DccRegistrationCertificateConfigService service;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private PermissionApi permissionApi;

    private static Map<String, List<Long>> recipients() {
        return Map.of("T_30", List.of(101L, 102L), "T_8", List.of(102L),
                "T_2", List.of(103L), "T_1", List.of(104L),
                "CE_T_18", List.of(101L), "CE_T_12", List.of(102L), "CE_T_3", List.of(103L), "CHANGE_CONFIRMATION", List.of(104L));
    }

    @Test
    void companyRecipientsAreIsolatedAndMissingCompanyNeverUsesGlobalRecipients() {
        jdbcTemplate.update("INSERT INTO mdm_enterprise(id,name,type,status,tenant_id) VALUES(31,'Company A','OWNED_COMPANY','ENABLE',1)");
        jdbcTemplate.update("INSERT INTO mdm_enterprise(id,name,type,status,tenant_id) VALUES(32,'Company B','OWNED_COMPANY','ENABLE',1)");
        var current = service.getOrCreate(1L);
        var a = service.updateForCompany(1L, 99L, 31L, new DccRegistrationCertificateReminderConfigUpdateCommand(
                true, "09:00", recipients(), current.rowVersion()));
        var bGroups = new java.util.LinkedHashMap<>(recipients());
        bGroups.put("CE_T_18", List.of(901L));
        var b = service.updateForCompany(1L, 99L, 32L, new DccRegistrationCertificateReminderConfigUpdateCommand(
                true, "09:00", bGroups, a.rowVersion()));
        assertEquals(List.of(101L), service.getCompanyRecipientUserIds(b, 31L, "CE_T_18"));
        assertEquals(List.of(901L), service.getCompanyRecipientUserIds(b, 32L, "CE_T_18"));
        assertEquals(List.of(101L), service.companyRecipients(b, 31L).get("CE_T_18"));
        assertThrows(ServiceException.class, () -> service.getCompanyRecipientUserIds(b, 33L, "CE_T_18"));
        assertThrows(ServiceException.class, () -> service.companyRecipients(b, 33L));
        assertThrows(ServiceException.class, () -> service.companyRecipients(b, 0L));
    }

    @Test
    void ceRecipientsAreIndependentFromDomesticRecipients() {
        var current = service.getOrCreate(1L);
        var groups = new java.util.LinkedHashMap<>(recipients());
        groups.put("CE_T_12", List.of(901L, 902L));
        var updated = service.update(1L, 99L, new DccRegistrationCertificateReminderConfigUpdateCommand(
                true, "09:00", groups, current.rowVersion()));
        assertEquals(List.of(901L, 902L), service.getRecipientUserIds(updated, "CE_T_12"));
        assertEquals(List.of(102L), service.getRecipientUserIds(updated, "T_8"));
    }

    @Test
    void missingChangeConfirmationRecipientsCannotBeSaved() {
        var current = service.getOrCreate(1L);
        for (int variant = 0; variant < 3; variant++) {
            var configured = new java.util.LinkedHashMap<>(recipients());
            if (variant == 0) configured.remove("CHANGE_CONFIRMATION");
            if (variant == 1) configured.put("CHANGE_CONFIRMATION", null);
            if (variant == 2) configured.put("CHANGE_CONFIRMATION", List.of());
            var error = assertThrows(ServiceException.class, () -> service.update(1L, 99L,
                    new DccRegistrationCertificateReminderConfigUpdateCommand(
                            true, "09:00", configured, current.rowVersion())));
            assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants
                    .REGISTRATION_CERTIFICATE_REMINDER_RECIPIENT_REQUIRED.getCode(), error.getCode());
            assertEquals(current.rowVersion(), service.getOrCreate(1L).rowVersion());
            assertEquals("{}", service.getOrCreate(1L).thresholdRecipientUserIdsJson());
        }
    }

    @Test
    void changeConfirmationRecipientsPersistWithoutReceivingReminderVisibilityEntitlements() {
        var current=service.getOrCreate(1L);
        var configured=new java.util.LinkedHashMap<>(recipients());
        configured.put("CHANGE_CONFIRMATION",List.of(901L,902L,901L));
        var result=service.update(1L,99L,new DccRegistrationCertificateReminderConfigUpdateCommand(
                true,"09:00",configured,current.rowVersion()));
        assertEquals(List.of(901L,902L),DccRegistrationCertificateConfigService.parseThresholdRecipientUserIds(
                result.thresholdRecipientUserIdsJson()).get("CHANGE_CONFIRMATION"));
        var claim=ArgumentCaptor.forClass(SystemEntitlementSyncReqDTO.class);
        verify(permissionApi).syncEntitlementClaims(claim.capture());
        assertEquals(java.util.Set.of(101L,102L,103L,104L),claim.getValue().getResolvedUserIds());
        verify(adminUserApi).validateUserList(java.util.Set.of(101L,102L,103L,104L,901L,902L));
    }

    @Test
    void defaultRecipientsAreExplicitEmptyListsForConfigurationWithoutChangingStoredDefault() {
        var config = service.getOrCreate(1L);
        var response = DccRegistrationCertificateReminderConfigRespVO.of(config);
        assertEquals(Map.of("T_30", List.of(), "T_8", List.of(), "T_2", List.of(), "T_1", List.of()),
                response.getThresholdRecipientUserIds());
        var serialized = JsonUtils.parseTree(JsonUtils.toJsonString(response)).get("thresholdRecipientUserIds");
        for (String threshold : List.of("T_30", "T_8", "T_2", "T_1")) {
            assertEquals(true, serialized.get(threshold).isArray());
            assertEquals(0, serialized.get(threshold).size());
        }
        assertEquals("{}", service.getOrCreate(1L).thresholdRecipientUserIdsJson());
    }

    @Test
    void malformedRecipientShapeIsNotTreatedAsUnconfigured() {
        var config = service.getOrCreate(1L);
        var invalid = new DccRegistrationCertificateReminderConfig(config.id(), config.tenantId(), config.enabled(),
                config.dailyRunTime(), config.timezone(), config.thresholdDaysJson(), "{\"T_30\":true}", config.rowVersion());
        assertThrows(ServiceException.class, () -> DccRegistrationCertificateReminderConfigRespVO.of(invalid));
        var partial = new DccRegistrationCertificateReminderConfig(config.id(), config.tenantId(), config.enabled(),
                config.dailyRunTime(), config.timezone(), config.thresholdDaysJson(), "{\"T_30\":[101]}", config.rowVersion());
        assertEquals(Map.of("T_30", List.of(101L)),
                DccRegistrationCertificateReminderConfigRespVO.of(partial).getThresholdRecipientUserIds());
    }

    @Test
    void getOrCreateCreatesTenantDefaultOnce() {
        DccRegistrationCertificateReminderConfig config = assertDoesNotThrow(() -> service.getOrCreate(1L));

        assertNotNull(config.id());
        assertEquals(1L, config.tenantId());
        assertEquals(Boolean.TRUE, config.enabled());
        assertEquals("09:00", config.dailyRunTime());
        assertEquals("Asia/Shanghai", config.timezone());
        assertEquals("[30,8,2,1]", config.thresholdDaysJson());
        assertEquals("{}", config.thresholdRecipientUserIdsJson());
        assertEquals(1, config.rowVersion());
        assertEquals(1, countConfigs(1L));

        DccRegistrationCertificateReminderConfig replay = assertDoesNotThrow(() -> service.getOrCreate(1L));
        assertEquals(config.id(), replay.id());
        assertEquals(1, countConfigs(1L));
    }

    @Test
    void updateUsesTenantAndRevisionAndNeverTouchesAnotherTenant() {
        DccRegistrationCertificateReminderConfig tenantOne = service.getOrCreate(1L);
        DccRegistrationCertificateReminderConfig tenantTwo = service.getOrCreate(2L);

        DccRegistrationCertificateReminderConfig updated = assertDoesNotThrow(() -> service.update(
                1L, 99L, new DccRegistrationCertificateReminderConfigUpdateCommand(
                        false, "10:30", recipients(), tenantOne.rowVersion())));

        assertEquals(tenantOne.id(), updated.id());
        assertEquals(Boolean.FALSE, updated.enabled());
        assertEquals("10:30", updated.dailyRunTime());
        assertEquals("Asia/Shanghai", updated.timezone());
        assertEquals(tenantOne.rowVersion() + 1, updated.rowVersion());
        assertEquals(recipients(), DccRegistrationCertificateConfigService.parseThresholdRecipientUserIds(
                updated.thresholdRecipientUserIdsJson()));
        assertEquals("09:00", service.getOrCreate(2L).dailyRunTime());
        assertEquals(tenantTwo.rowVersion(), service.getOrCreate(2L).rowVersion());

        ArgumentCaptor<SystemEntitlementSyncReqDTO> entitlementCaptor =
                ArgumentCaptor.forClass(SystemEntitlementSyncReqDTO.class);
        verify(permissionApi).syncEntitlementClaims(entitlementCaptor.capture());
        assertEquals("DCC_REGISTRATION_CERTIFICATE_REMINDER_VIEW",
                entitlementCaptor.getValue().getPolicyCode());
        assertEquals(java.util.Set.of(101L, 102L, 103L, 104L),
                entitlementCaptor.getValue().getResolvedUserIds());
    }

    @Test
    void staleOrInvalidUpdateFailsUnchanged() {
        DccRegistrationCertificateReminderConfig config = service.getOrCreate(1L);

        ServiceException stale = assertThrows(ServiceException.class, () -> service.update(
                1L, 99L, new DccRegistrationCertificateReminderConfigUpdateCommand(
                        false, "10:30", recipients(), config.rowVersion() + 1)));
        assertEquals(REGISTRATION_CERTIFICATE_REMINDER_CONFIG_REVISION_CONFLICT.getCode(), stale.getCode());
        assertEquals("09:00", service.getOrCreate(1L).dailyRunTime());
        assertEquals(config.rowVersion(), service.getOrCreate(1L).rowVersion());

        ServiceException invalidTime = assertThrows(ServiceException.class, () -> service.update(
                1L, 99L, new DccRegistrationCertificateReminderConfigUpdateCommand(
                        false, "9:00", recipients(), config.rowVersion())));
        assertEquals(REGISTRATION_CERTIFICATE_REMINDER_CONFIG_TIME_INVALID.getCode(), invalidTime.getCode());
        assertEquals("09:00", service.getOrCreate(1L).dailyRunTime());
    }

    @Test
    void controllerUsesIndependentRegistrationCertificateConfigPermissions() throws Exception {
        RequestMapping classMapping = DccRegistrationCertificateReminderConfigController.class
                .getAnnotation(RequestMapping.class);
        assertEquals("/dcc/registration-certificates/reminder-config", classMapping.value()[0]);

        Method getConfig = DccRegistrationCertificateReminderConfigController.class.getMethod("getConfig");
        assertEquals("@ss.hasPermission('dcc:registration-certificate:config:query')",
                getConfig.getAnnotation(PreAuthorize.class).value());
        assertNotNull(getConfig.getAnnotation(GetMapping.class));

        Method updateConfig = DccRegistrationCertificateReminderConfigController.class.getMethod(
                "updateConfig",
                cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo
                        .DccRegistrationCertificateReminderConfigUpdateReqVO.class);
        assertEquals("@ss.hasPermission('dcc:registration-certificate:config:update')",
                updateConfig.getAnnotation(PreAuthorize.class).value());
        assertNotNull(updateConfig.getAnnotation(PutMapping.class));
    }

    @Test
    void scheduleCanBeSavedWithoutRecipientsAndDoesNotChangeAnotherTenantOrEntitlements() {
        var current = service.getOrCreate(1L);
        var other = service.getOrCreate(2L);
        var updated = service.updateSchedule(1L, 99L, false, "10:30", current.rowVersion());
        assertEquals(false, updated.enabled());
        assertEquals("10:30", updated.dailyRunTime());
        assertEquals(current.rowVersion() + 1, updated.rowVersion());
        assertEquals("{}", updated.thresholdRecipientUserIdsJson());
        assertEquals(current.thresholdDaysJson(), updated.thresholdDaysJson());
        assertEquals(other, service.getOrCreate(2L));
        org.mockito.Mockito.verifyNoInteractions(adminUserApi, permissionApi);
    }

    @Test
    void schedulePreservesIncompleteRecipientConfigurationByteForByte() {
        var current = service.getOrCreate(1L);
        String partial = "{\"T_30\":[101],\"T_8\":[102],\"T_2\":[103],\"T_1\":[104],\"CE_T_18\":[],\"CE_T_12\":[],\"CE_T_3\":[],\"CHANGE_CONFIRMATION\":[901]}";
        jdbcTemplate.update("UPDATE dcc_registration_certificate_reminder_config SET threshold_recipient_user_ids_json = ? WHERE tenant_id = ?", partial, 1L);
        var updated = service.updateSchedule(1L, 99L, true, "00:00", current.rowVersion());
        assertEquals(partial, updated.thresholdRecipientUserIdsJson());
        org.mockito.Mockito.verifyNoInteractions(adminUserApi, permissionApi);
    }

    @Test
    void staleScheduleCannotOverwriteNewerScheduleOrRecipientUpdate() {
        var current = service.getOrCreate(1L);
        var schedule = service.updateSchedule(1L, 99L, true, "10:30", current.rowVersion());
        var staleRecipients = assertThrows(ServiceException.class, () -> service.update(1L, 99L,
                new DccRegistrationCertificateReminderConfigUpdateCommand(true, "09:00", recipients(), current.rowVersion())));
        assertEquals(REGISTRATION_CERTIFICATE_REMINDER_CONFIG_REVISION_CONFLICT.getCode(), staleRecipients.getCode());
        var configured = service.update(1L, 99L,
                new DccRegistrationCertificateReminderConfigUpdateCommand(true, "10:30", recipients(), schedule.rowVersion()));
        var staleSchedule = assertThrows(ServiceException.class,
                () -> service.updateSchedule(1L, 99L, false, "11:30", schedule.rowVersion()));
        assertEquals(REGISTRATION_CERTIFICATE_REMINDER_CONFIG_REVISION_CONFLICT.getCode(), staleSchedule.getCode());
        assertEquals(configured, service.getOrCreate(1L));
    }

    @Test
    void invalidScheduleFailsWithoutChangingPersistedData() {
        var current = service.getOrCreate(1L);
        for (String time : new String[] {null, "9:00", "24:00", "09:60", " 09:00", "09:00 "}) {
            var error = assertThrows(ServiceException.class,
                    () -> service.updateSchedule(1L, 99L, true, time, current.rowVersion()));
            assertEquals(REGISTRATION_CERTIFICATE_REMINDER_CONFIG_TIME_INVALID.getCode(), error.getCode());
        }
        assertThrows(ServiceException.class, () -> service.updateSchedule(1L, null, true, "09:00", 1));
        assertThrows(ServiceException.class, () -> service.updateSchedule(1L, 99L, null, "09:00", 1));
        assertThrows(ServiceException.class, () -> service.updateSchedule(1L, 99L, true, "09:00", 0));
        assertEquals(current, service.getOrCreate(1L));
        org.mockito.Mockito.verifyNoInteractions(adminUserApi, permissionApi);
    }

    @Test
    void scheduleEndpointRequiresExistingConfigurationUpdatePermission() throws Exception {
        var method = DccRegistrationCertificateReminderConfigController.class.getMethod("updateSchedule",
                cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderScheduleUpdateReqVO.class);
        assertEquals("/schedule", method.getAnnotation(PutMapping.class).value()[0]);
        assertEquals("@ss.hasPermission('dcc:registration-certificate:config:update')",
                method.getAnnotation(PreAuthorize.class).value());
    }

    private Integer countConfigs(Long tenantId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                  FROM dcc_registration_certificate_reminder_config
                 WHERE tenant_id = ?
                """, Integer.class, tenantId);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DbTestConfiguration {

        @Bean
        JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }
    }
}
