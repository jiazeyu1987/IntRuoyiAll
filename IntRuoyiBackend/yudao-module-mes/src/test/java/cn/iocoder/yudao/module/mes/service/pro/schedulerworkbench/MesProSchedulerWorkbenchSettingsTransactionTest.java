package cn.iocoder.yudao.module.mes.service.pro.schedulerworkbench;

import cn.iocoder.yudao.module.mes.controller.admin.pro.schedulerworkbench.vo.*;
import cn.iocoder.yudao.module.mes.controller.admin.pro.schedule.vo.calendar.*;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProSchedulerWorkbenchSettingsTransactionTest {
    @Test
    void rollsBackEveryStageAndCommitsOnlyCompleteSettings() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:settings_atomic;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(ds);
        jdbc.execute("create table settings_test (stage varchar(30))");
        class Service extends MesProSchedulerWorkbenchServiceImpl {
            int failure;
            public MesProSchedulerWorkbenchShiftHoursRespVO saveShiftHoursSetting(BigDecimal hours) {
                jdbc.update("insert into settings_test values ('shift')");
                if (failure == 2) throw new IllegalStateException("shift failed");
                return new MesProSchedulerWorkbenchShiftHoursRespVO();
            }
            protected MesProSchedulerWorkbenchPolicySettingsRespVO savePolicySettings(MesProSchedulerWorkbenchPolicySettingsRespVO policy, java.util.function.Consumer<Exception> onSyncFailure, boolean forceSync) {
                jdbc.update("insert into settings_test values ('policy')");
                if (failure == 3) throw new IllegalStateException("policy failed");
                return policy;
            }
        }
        var target = new Service();
        var calendar = mock(cn.iocoder.yudao.module.mes.service.pro.schedule.MesProScheduleCalendarService.class);
        when(calendar.saveRules(any())).thenAnswer(invocation -> {
            jdbc.update("insert into settings_test values ('rules')");
            if (target.failure == 1) throw new IllegalStateException("rules failed");
            return new MesProScheduleCalendarRulesRespVO();
        });
        ReflectionTestUtils.setField(target, "scheduleCalendarService", calendar);
        var factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds), new AnnotationTransactionAttributeSource()));
        var service = (MesProSchedulerWorkbenchService) factory.getProxy();
        var request = new MesProSchedulerWorkbenchSettingsSaveReqVO();
        request.setRules(new MesProScheduleCalendarRulesSaveReqVO());
        request.setShiftHours(new MesProSchedulerWorkbenchShiftHoursSaveReqVO());
        request.getShiftHours().setShiftHours(BigDecimal.TEN);
        request.setPolicy(new MesProSchedulerWorkbenchPolicySettingsRespVO());
        for (int stage = 1; stage <= 3; stage++) {
            target.failure = stage;
            assertThrows(IllegalStateException.class, () -> service.saveSettings(request));
            assertEquals(0, jdbc.queryForObject("select count(*) from settings_test", Integer.class));
        }
        target.failure = 0;
        service.saveSettings(request);
        assertEquals(3, jdbc.queryForObject("select count(*) from settings_test", Integer.class));
    }

    @Test
    void validatesNestedInputsAndRequiresBothExistingPermissions() throws Exception {
        try (var validators = Validation.buildDefaultValidatorFactory()) {
            var request = new MesProSchedulerWorkbenchSettingsSaveReqVO();
            assertEquals(3, validators.getValidator().validate(request).size());
            request.setShiftHours(new MesProSchedulerWorkbenchShiftHoursSaveReqVO());
            request.setRules(new MesProScheduleCalendarRulesSaveReqVO());
            request.setPolicy(new MesProSchedulerWorkbenchPolicySettingsRespVO());
            var violations = validators.getValidator().validate(request);
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("shiftHours.shiftHours")));
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("rules.skipStatutoryHolidays")));
            assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("policy.manualReplanStartOffsetDays")));
        }
        var method = cn.iocoder.yudao.module.mes.controller.admin.pro.schedulerworkbench.MesProSchedulerWorkbenchController.class
                .getMethod("saveSettings", MesProSchedulerWorkbenchSettingsSaveReqVO.class);
        assertEquals("@ss.hasPermission('mes:pro-scheduler-workbench:update') and @ss.hasPermission('mes:pro-task:create')",
                method.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value());
    }
}
